package com.ajustor.minecities.compat;

import com.ajustor.minecities.citizen.CitizenEntity;
import com.ajustor.minecities.town.Resident;
import com.ajustor.minecities.town.Town;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Hearthborn (familles et génétique), s'il est installé : les citoyens y sont des humains (compat/hearthborn), la
 * ville garde la main sur leurs couples et leurs naissances, et Hearthborn les inscrit dans son arbre et transmet les
 * gènes. Rien ici ne nomme une classe de Hearthborn hors de {@link Api}, chargée seulement s'il est là.
 */
public final class HearthbornCompat {
	public static final String MOD_ID = "hearthborn";
	private static final boolean LOADED = FabricLoader.getInstance().isModLoaded(MOD_ID);
	/** L'affinité gagnée avec un joueur qui exauce un souhait, ou qui offre à manger à un citoyen qui a faim. */
	public static final int WISH_AFFINITY = 15;
	public static final int FOOD_AFFINITY = 4;

	private HearthbornCompat() {
	}

	public static boolean loaded() {
		return LOADED;
	}

	/** Un objet de Hearthborn (bouquet, bague, livre de famille…) : le citoyen le laisse agir au lieu de répondre. */
	public static boolean isHearthbornItem(ItemStack stack) {
		return LOADED && !stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals(MOD_ID);
	}

	/** Ni l'un ni l'autre n'est déjà en couple sous Hearthborn (avec un joueur), et Hearthborn ne s'y oppose pas. */
	public static boolean mayMarry(CitizenEntity a, CitizenEntity b) {
		return !LOADED || Api.mayMarry(a, b);
	}

	/** La ville a changé le sexe d'un citoyen : son corps de Hearthborn suit. */
	public static void genderChanged(CitizenEntity citizen) {
		if (LOADED) {
			Api.genderChanged(citizen);
		}
	}

	/** Le maire a marié ces deux citoyens. */
	public static void married(ServerLevel level, UUID a, UUID b) {
		if (LOADED && level.getEntity(a) instanceof CitizenEntity ca && level.getEntity(b) instanceof CitizenEntity cb) {
			Api.married(ca, cb);
		}
	}

	/** Un couple de la ville s'est séparé. */
	public static void divorced(ServerLevel level, UUID a) {
		if (LOADED && level.getEntity(a) instanceof CitizenEntity citizen) {
			Api.divorced(citizen);
		}
	}

	/** Une citoyenne attend un enfant : son génome est tiré maintenant, si les deux parents sont là. */
	public static void conceived(ServerLevel level, UUID mother, UUID father) {
		if (LOADED && level.getEntity(mother) instanceof CitizenEntity m && level.getEntity(father) instanceof CitizenEntity f) {
			Api.conceived(m, f);
		}
	}

	/** Un enfant de la ville est né : il hérite de ses parents et entre dans l'arbre. */
	public static void born(CitizenEntity child, CitizenEntity mother) {
		if (LOADED) {
			Api.born(child, mother);
		}
	}

	/**
	 * Les citoyens qui portent encore la tunique par défaut de Hearthborn (ou la tenue d'une autre variante) prennent
	 * la tenue de la ville qui est la leur ; une tenue choisie ailleurs (l'éditeur de Hearthborn) n'est pas touchée.
	 */
	public static void dress(java.util.List<CitizenEntity> citizens) {
		if (LOADED) {
			citizens.forEach(Api::dress);
		}
	}

	/**
	 * Les couples de la ville qui ne sont pas encore dans l'arbre (mariés avant l'installation de Hearthborn, ou
	 * pendant que l'un d'eux était loin) y entrent, quand les deux sont là.
	 */
	public static void mirrorCouples(ServerLevel level, Town town) {
		if (!LOADED) {
			return;
		}
		for (Map.Entry<UUID, Resident> e : town.residents().entrySet()) {
			Optional<UUID> spouse = e.getValue().spouse();
			if (spouse.isPresent() && e.getKey().compareTo(spouse.get()) < 0
					&& level.getEntity(e.getKey()) instanceof CitizenEntity a
					&& level.getEntity(spouse.get()) instanceof CitizenEntity b) {
				Api.married(a, b);
			}
		}
	}

	private static final class Api {
		private static Optional<com.ajustor.hearthborn.api.HearthbornHuman> human(Entity entity) {
			return com.ajustor.hearthborn.api.Humans.of(entity);
		}

		static boolean mayMarry(CitizenEntity a, CitizenEntity b) {
			var services = com.ajustor.hearthborn.api.HearthbornApi.get();
			if (services.partner(a).isPresent() || services.partner(b).isPresent()) {
				return false;
			}
			var ha = human(a);
			var hb = human(b);
			return ha.isEmpty() || hb.isEmpty()
					|| services.refusal(ha.get(), hb.get(), com.ajustor.hearthborn.api.family.Request.COURT).isEmpty();
		}

		static void genderChanged(CitizenEntity citizen) {
			human(citizen).ifPresent(h -> {
				var a = h.appearance();
				var sex = citizen.isFemale() ? com.ajustor.hearthborn.api.Sex.FEMALE : com.ajustor.hearthborn.api.Sex.MALE;
				if (a.sex() != sex) {
					boolean female = sex == com.ajustor.hearthborn.api.Sex.FEMALE;
					h.setAppearance(new com.ajustor.hearthborn.api.Appearance(sex, a.shoulders(), a.hips(), female ? 0.5 : 0,
							female ? "hearthborn:long" : "hearthborn:short", a.facialHair(),
							com.ajustor.minecities.compat.hearthborn.CitizenHuman.cityOutfit(a.outfit())
									? com.ajustor.minecities.compat.hearthborn.CitizenHuman.outfit(citizen) : a.outfit(),
							false, true, a.accessory(), a.marks(), a.hairDye(), a.outfitColor()));
				}
			});
		}

		static void dress(CitizenEntity citizen) {
			human(citizen).ifPresent(h -> {
				var a = h.appearance();
				String outfit = com.ajustor.minecities.compat.hearthborn.CitizenHuman.outfit(citizen);
				if (!com.ajustor.minecities.compat.hearthborn.CitizenHuman.cityOutfit(a.outfit()) || a.outfit().equals(outfit)) {
					return;
				}
				// Un homme habillé par la ville n'a pas de poitrine (les premières versions lui en donnaient un soupçon).
				h.setAppearance(new com.ajustor.hearthborn.api.Appearance(a.sex(), a.shoulders(), a.hips(),
						citizen.isFemale() ? a.chest() : 0, a.hair(), a.facialHair(), outfit, a.mojangSkin(), a.customized(),
						a.accessory(), a.marks(), a.hairDye(), a.outfitColor()));
			});
		}

		static void married(CitizenEntity a, CitizenEntity b) {
			var ha = human(a);
			var hb = human(b);
			if (ha.isPresent() && hb.isPresent()) {
				com.ajustor.hearthborn.api.HearthbornApi.get().record(ha.get(), hb.get(),
						com.ajustor.hearthborn.api.family.Request.MARRY);
			}
		}

		static void divorced(CitizenEntity citizen) {
			human(citizen).ifPresent(com.ajustor.hearthborn.api.HearthbornApi.get()::separate);
		}

		static void conceived(CitizenEntity mother, CitizenEntity father) {
			var m = human(mother);
			var f = human(father);
			if (m.isPresent() && f.isPresent()) {
				com.ajustor.hearthborn.api.HearthbornApi.get().conceive(m.get(), f.get());
			}
		}

		static void born(CitizenEntity child, CitizenEntity mother) {
			var c = human(child);
			var m = human(mother);
			if (c.isPresent() && m.isPresent()) {
				com.ajustor.hearthborn.api.HearthbornApi.get().born(c.get(), m.get());
			}
		}
	}
}
