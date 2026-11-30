package com.ajustor.minecities.town;

import com.ajustor.minecities.citizen.Action;
import com.ajustor.minecities.citizen.CitizenEntity;
import com.ajustor.minecities.citizen.SleepInBedGoal;
import com.ajustor.minecities.compat.EntityCompat;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Les souhaits des citoyens, côté serveur : de temps en temps, de jour et hors des raids, un adulte
 * souhaite un objet ({@link Wish}) ; le joueur qui le lui apporte le rend content et reçoit quelques
 * émeraudes du grenier. Un souhait oublié s'éteint au bout de trois jours, sans rancune.
 */
public final class Wishes {
	private Wishes() {
	}

	/** Le relevé (toutes les 5 s) : les souhaits passés s'éteignent, de nouveaux naissent. */
	public static void tick(ServerLevel level, Town town, long now) {
		int open = 0;
		for (Map.Entry<UUID, Resident> e : town.residents().entrySet()) {
			Optional<Wish> wish = e.getValue().wish();
			if (wish.isEmpty()) {
				continue;
			}
			if (wish.get().expired(now)) {
				town.updateResident(e.getKey(), r -> r.wishing(Optional.empty()));
				if (level.getEntity(e.getKey()) instanceof CitizenEntity citizen) {
					citizen.say("wish_expired", Component.translatable("speech.minecities.wish_expired"));
				}
			} else {
				open++;
			}
		}
		if (SleepInBedGoal.isNight(level) || Raids.underAttack(town.id())) {
			return;
		}
		for (Map.Entry<UUID, Resident> e : town.residents().entrySet()) {
			Resident r = e.getValue();
			if (open >= Wish.MAX_OPEN) {
				return;
			}
			if (r.isChild() || r.wish().isPresent() || r.wishGranted() > now
					|| level.getRandom().nextInt(Wish.ODDS) != 0
					|| !(level.getEntity(e.getKey()) instanceof CitizenEntity citizen)) {
				continue;
			}
			wish(town, citizen, Wish.draw(town.tier().ordinal(), r.job().map(j -> j.job().serializedName()).orElse(""),
					now, level.getRandom()::nextInt));
			open++;
		}
	}

	/** Le citoyen fait ce souhait, et le dit. */
	public static void wish(Town town, CitizenEntity citizen, Wish wish) {
		Optional<Item> item = item(wish);
		if (item.isEmpty()) {
			return;
		}
		town.updateResident(citizen.getUUID(), r -> r.wishing(Optional.of(wish)));
		citizen.say("wish", Component.translatable("speech.minecities.wish", new ItemStack(item.get()).getHoverName()));
	}

	/** L'objet d'un souhait (vide s'il n'existe pas dans ce jeu). */
	public static Optional<Item> item(Wish wish) {
		Identifier id = Identifier.tryParse(wish.item());
		return id == null ? Optional.empty() : BuiltInRegistries.ITEM.getOptional(id);
	}

	/**
	 * Le joueur tend {@code stack} au citoyen : si c'est ce qu'il souhaitait, il en prend un, remercie,
	 * et donne une à trois émeraudes du grenier s'il y en a (et si le joueur a le droit d'ouvrir le
	 * grenier). Renvoie vrai si le souhait est exaucé.
	 */
	public static boolean grant(ServerLevel level, CitizenEntity citizen, Player player, ItemStack stack) {
		Optional<Town> town = citizen.town();
		Optional<Wish> wish = town.flatMap(t -> t.resident(citizen.getUUID())).flatMap(Resident::wish);
		long now = level.getGameTime();
		if (wish.isEmpty() || wish.get().expired(now) || item(wish.get()).filter(stack::is).isEmpty()) {
			return false;
		}
		stack.consume(1, player);
		town.get().updateResident(citizen.getUUID(), r -> r.granted(now + Wish.JOY));
		// Les émeraudes sortent du grenier : seulement pour qui a le droit de l'ouvrir (pas un visiteur de passage).
		boolean paid = town.get().may(player.getUUID(), Membership.Permission.GRANARY);
		ItemStack reward = paid ? TownService.granary(level, town.get())
				.map(g -> Stock.take(g, s -> s.is(Items.EMERALD), 1 + level.getRandom().nextInt(3)))
				.orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
		if (!paid) {
			citizen.say("wish_granted", Component.translatable("speech.minecities.wish_granted.thanks"));
		} else if (reward.isEmpty()) {
			citizen.say("wish_granted", Component.translatable("speech.minecities.wish_granted.poor"));
		} else {
			citizen.say("wish_granted", Component.translatable("speech.minecities.wish_granted", reward.getCount()));
			EntityCompat.placeBack(player, reward);
		}
		citizen.act(Action.CHEER, 60);
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, citizen.getX(), citizen.getY() + 1.5, citizen.getZ(), 8,
				0.4, 0.4, 0.4, 0);
		Towns.get(level.getServer()).changed();
		return true;
	}
}
