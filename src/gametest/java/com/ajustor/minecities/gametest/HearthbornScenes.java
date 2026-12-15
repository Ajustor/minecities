package com.ajustor.minecities.gametest;

import com.ajustor.minecities.citizen.CitizenEntity;
import com.ajustor.minecities.compat.HearthbornCompat;
import com.ajustor.minecities.registry.McItems;
import com.ajustor.minecities.town.Families;
import com.ajustor.minecities.town.Gender;
import com.ajustor.minecities.town.MarriageRequest;
import com.ajustor.minecities.town.Resident;
import com.ajustor.minecities.town.Town;
import com.ajustor.minecities.town.TownService;
import net.minecraft.client.CameraType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static com.ajustor.minecities.gametest.CityScenes.check;
import static com.ajustor.minecities.gametest.CityScenes.command;
import static com.ajustor.minecities.gametest.CityScenes.hideGui;
import static com.ajustor.minecities.gametest.CityScenes.waitOrExplain;
import static com.ajustor.minecities.gametest.FamilyScenes.BIG_PLAQUE;
import static com.ajustor.minecities.gametest.FamilyScenes.HALL;
import static com.ajustor.minecities.gametest.FamilyScenes.SMALL_PLAQUE;
import static com.ajustor.minecities.gametest.FamilyScenes.Y;
import static com.ajustor.minecities.gametest.FamilyScenes.feed;
import static com.ajustor.minecities.gametest.FamilyScenes.gender;
import static com.ajustor.minecities.gametest.FamilyScenes.pose;
import static com.ajustor.minecities.gametest.FamilyScenes.town;

/**
 * Avec Hearthborn (familles et génétique) : les citoyens sont des humains de Hearthborn, chacun avec son génome et
 * son skin génétique. La ville garde la main sur leurs couples (le maire les marie) et leurs naissances, que
 * Hearthborn inscrit dans son arbre : l'enfant hérite de ses deux parents. Un joueur gagne l'affinité d'une
 * citoyenne, la fréquente, l'épouse, et leur enfant naît citoyen de la ville. Sans Hearthborn, la scène vérifie
 * seulement que rien n'en dépend.
 *
 * <p>{@code ./gradlew :26.3:runClientGameTest -PminecitiesHearthborn -PminecitiesGametest=hearthborn}
 */
public class HearthbornScenes implements Scene {
	@Override
	public String name() {
		return "hearthborn";
	}

	@Override
	public void play(Stage stage) {
		if (!HearthbornCompat.loaded()) {
			check(HearthbornCompat.isHearthbornItem(new ItemStack(Items.POPPY)) ? "un objet vanilla pris pour Hearthborn" : null);
			return;
		}
		Families.setMinimum(Families.MINIMUM);
		stage.command("time set 1000");
		stage.command("gamerule advance_time false");
		stage.command("gamerule spawn_mobs false");
		stage.command("weather clear");
		// L'éditeur de personnage de Hearthborn s'ouvre à la venue du joueur : on le ferme.
		stage.client(mc -> mc.gui.setScreen(null));
		stage.waitTicks(20);
		stage.run(FamilyScenes::build);
		stage.client(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		stage.run(Hb::listen);
		stage.run(server -> {
			ServerLevel level = server.overworld();
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			TownService.found(level, HALL, player, new ItemStack(McItems.TOWN_HALL));
			TownService.declareHouse(level, BIG_PLAQUE, player);
			TownService.declareHouse(level, SMALL_PLAQUE, player);
		});
		waitOrExplain(stage, server -> town(server).citizens() == Families.MINIMUM, 3600,
				"les cinq premiers habitants ne sont pas arrivés", server -> town(server).citizens() + " citoyens.");

		// Chaque citoyen est un humain de Hearthborn : un génome, et le sexe de la ville.
		check(stage.compute(server -> {
			for (UUID id : town(server).residents().keySet()) {
				if (server.overworld().getEntity(id) instanceof CitizenEntity c) {
					String problem = Hb.human(c);
					if (problem != null) {
						return c.getName().getString() + " : " + problem;
					}
				}
			}
			return null;
		}));

		// Le maire marie deux citoyens : Hearthborn les inscrit.
		UUID[] couple = stage.compute(server -> {
			Town town = town(server);
			List<UUID> ids = town.residents().entrySet().stream()
					.filter(e -> e.getValue().home().filter(BIG_PLAQUE::equals).isPresent())
					.map(java.util.Map.Entry::getKey).sorted().toList();
			UUID mother = ids.get(0);
			UUID father = ids.get(1);
			gender(server, town, mother, Gender.FEMALE);
			gender(server, town, father, Gender.MALE);
			town.addAffinity(mother, father, 100);
			town.askToMarry(mother, father, server.overworld().getGameTime()).orElseThrow();
			return new UUID[]{mother, father};
		});
		check(stage.compute(server -> {
			Town town = town(server);
			MarriageRequest request = town.marriageRequests().getFirst();
			return Families.accept(server.overworld(), town, request) ? Hb.married(server, couple[0], couple[1]) : "le mariage a échoué";
		}));

		// Un lit libre, bien nourris, à midi : elle attend un enfant, dont Hearthborn tire déjà le génome.
		Families.setConceptionOdds(1);
		stage.run(server -> {
			command(server, "setblock -15 %d 5 minecraft:yellow_bed[facing=south,part=foot]".formatted(Y));
			command(server, "setblock -15 %d 6 minecraft:yellow_bed[facing=south,part=head]".formatted(Y));
			command(server, "setblock -13 %d 5 minecraft:yellow_bed[facing=south,part=foot]".formatted(Y));
			command(server, "setblock -13 %d 6 minecraft:yellow_bed[facing=south,part=head]".formatted(Y));
			TownService.declareHouse(server.overworld(), BIG_PLAQUE, server.getPlayerList().getPlayers().getFirst());
			feed(server, couple);
			command(server, "time set " + Families.NOON);
		});
		waitOrExplain(stage, server -> town(server).resident(couple[0]).orElseThrow().pregnancy().isPresent(), 600,
				"pas de grossesse à midi", server -> town(server).residents().toString());
		// Neuf jours plus tard, l'enfant naît : il hérite de ses deux parents.
		stage.run(server -> {
			command(server, "time add " + 9 * 24000);
			feed(server, couple);
		});
		waitOrExplain(stage, server -> town(server).residents().values().stream().anyMatch(Resident::isChild), 1200,
				"l'enfant de la ville n'est pas né");
		check(stage.compute(server -> Hb.bornOf(server, couple[0], couple[1])));

		// Ils ne s'entendent plus : la ville les sépare, Hearthborn aussi.
		stage.run(server -> town(server).addAffinity(couple[0], couple[1], -200));
		waitOrExplain(stage, server -> town(server).resident(couple[0]).flatMap(Resident::spouse).isEmpty(), 2400,
				"la ville ne sépare pas le couple");
		check(stage.compute(server -> Hb.single(server, couple[0], couple[1])));

		// Le joueur et une citoyenne célibataire : sans affinité, elle refuse ; après des souhaits exaucés, elle
		// accepte de le fréquenter, puis de l'épouser.
		UUID bride = stage.compute(server -> {
			Town town = town(server);
			UUID id = town.residents().entrySet().stream()
					.filter(e -> !e.getValue().isChild() && e.getValue().spouse().isEmpty()
							&& !e.getKey().equals(couple[0]) && !e.getKey().equals(couple[1]))
					.map(java.util.Map.Entry::getKey).sorted().findFirst().orElseThrow();
			gender(server, town, id, Gender.FEMALE);
			return id;
		});
		// Un repas quand elle a faim : l'affinité monte, et elle se garde.
		check(stage.compute(server -> Hb.fertile(server, bride)));
		check(stage.compute(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			CitizenEntity c = (CitizenEntity) server.overworld().getEntity(bride);
			c.setHunger(5);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 4));
			c.interact(player, InteractionHand.MAIN_HAND, c.position());
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			int affinity = town(server).affinity(bride, player.getUUID());
			// Le pain était peut-être son souhait : exaucé, il compte davantage.
			return affinity == HearthbornCompat.FOOD_AFFINITY || affinity == HearthbornCompat.WISH_AFFINITY ? null : "un repas offert devrait donner "
					+ HearthbornCompat.FOOD_AFFINITY + " d'affinité : " + affinity;
		}));
		stage.waitTicks(400);
		check(stage.compute(server -> town(server).affinity(bride, server.getPlayerList().getPlayers().getFirst().getUUID())
				>= HearthbornCompat.FOOD_AFFINITY ? null : "l'affinité avec le joueur ne se garde pas"));
		check(stage.compute(server -> Hb.romance(server, bride)));
		// La ville ne la marie plus à un autre citoyen.
		check(stage.compute(server -> {
			CitizenEntity c = (CitizenEntity) server.overworld().getEntity(bride);
			CitizenEntity other = (CitizenEntity) server.overworld().getEntity(couple[1]);
			return HearthbornCompat.mayMarry(c, other) ? "la ville pourrait la marier à un autre" : null;
		}));
		// Les objets de Hearthborn agissent sur un citoyen (il ne répond pas à leur place).
		check(stage.compute(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			CitizenEntity c = (CitizenEntity) server.overworld().getEntity(bride);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.AIR));
			player.setItemInHand(InteractionHand.MAIN_HAND, Hb.bouquet());
			InteractionResult result = c.interact(player, InteractionHand.MAIN_HAND, c.position());
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			return result == InteractionResult.PASS ? null : "le citoyen a répondu à un objet de Hearthborn : " + result;
		}));

		// Leur enfant : une grossesse de Hearthborn, et l'enfant naît citoyen de la ville.
		String pregnant = stage.compute(server -> Hb.child(server, bride));
		check(pregnant);
		{
			waitOrExplain(stage, server -> Hb.carrying(server, bride), 200, "la citoyenne n'attend pas l'enfant du joueur");
			for (int day = 0; day < 10 && stage.compute(server -> Hb.carrying(server, bride)); day++) {
				stage.run(server -> {
					command(server, "time add 24000");
					feed(server, new UUID[]{bride});
				});
				stage.waitTicks(40);
				if (day == 6) {
					// De profil (tournée vers la gauche de l'image), son ventre de Hearthborn sur le modèle de la ville.
					stage.run(server -> pose(server, bride, -2, -4.5, 90));
					stage.client(mc -> hideGui(mc, true));
					stage.look(-1.5, Y + 1.1, -2.2, -1.5, Y + 0.9, -4.5);
					stage.waitTicks(20);
					stage.shot("hearthborn_pregnant_citizen");
					stage.client(mc -> hideGui(mc, false));
				}
			}
			waitOrExplain(stage, server -> Hb.childOfPlayer(server).isPresent(), 1200, "l'enfant du joueur n'est pas né");
			check(stage.compute(server -> {
				CitizenEntity child = Hb.childOfPlayer(server).orElseThrow();
				return child.town().isPresent() && child.isChild()
						&& town(server).resident(child.getUUID()).filter(Resident::isChild).isPresent() ? null
						: "l'enfant du joueur n'est pas un enfant de la ville : " + child;
			}));
			// Dix jours plus tard, la ville ne les a pas séparés.
			check(stage.compute(server -> Hb.api().partner(server.getPlayerList().getPlayers().getFirst())
					.filter(bride::equals).isPresent() ? null : "le joueur et la citoyenne ne sont plus ensemble"));
		}

		// Les citoyens côte à côte, sous leur skin génétique.
		stage.run(server -> {
			List<UUID> ids = new ArrayList<>(town(server).residents().keySet());
			for (int i = 0; i < ids.size(); i++) {
				pose(server, ids.get(i), -4 + i * 1.3, -4.5, 180);
			}
		});
		stage.client(mc -> hideGui(mc, true));
		stage.look(0, Y + 1.4, -9.5, 0, Y + 0.9, -4.5);
		stage.waitTicks(30);
		stage.shot("hearthborn_citizens");
		// De dos : leurs coupes en 3D (cheveux longs, queue de cheval, chignon, tresses).
		stage.look(0, Y + 1.4, 0.5, 0, Y + 0.9, -4.5);
		stage.waitTicks(10);
		stage.shot("hearthborn_citizens_back");
		// De profil : la poitrine des citoyennes ; les jupes de la ville par-dessus leur skin génétique.
		stage.run(server -> {
			List<UUID> ids = new ArrayList<>(town(server).residents().keySet());
			for (int i = 0; i < ids.size(); i++) {
				pose(server, ids.get(i), -4 + i * 1.3, -4.5, 90);
			}
		});
		stage.look(0, Y + 1.4, -9.5, 0, Y + 0.9, -4.5);
		stage.waitTicks(10);
		stage.shot("hearthborn_citizens_side");
		// Chacun porte la tenue de la ville de sa variante, pas la tunique de Hearthborn.
		check(stage.compute(server -> {
			List<String> wrong = new ArrayList<>();
			for (UUID id : town(server).residents().keySet()) {
				if (server.overworld().getEntity(id) instanceof CitizenEntity c) {
					String outfit = Hb.api().appearance(c).outfit();
					if (!outfit.equals(com.ajustor.minecities.compat.hearthborn.CitizenHuman.outfit(c))) {
						wrong.add(c.getName().getString() + " : " + outfit);
					}
				}
			}
			return wrong.isEmpty() ? null : "des citoyens n'ont pas la tenue de la ville : " + wrong;
		}));
		stage.client(mc -> hideGui(mc, false));
		Families.setConceptionOdds(0);
	}

	/** Ce qui nomme Hearthborn : chargé seulement s'il est installé. */
	private static final class Hb {
		private static final List<com.ajustor.hearthborn.api.HearthbornHuman> BORN = new CopyOnWriteArrayList<>();
		private static final List<List<UUID>> PARENTS = new CopyOnWriteArrayList<>();
		private static boolean listening;

		static void listen(MinecraftServer server) {
			if (!listening) {
				listening = true;
				com.ajustor.hearthborn.api.event.HearthbornEvents.CHILD_BORN.register((child, parents, adopted) -> {
					BORN.add(child);
					PARENTS.add(parents.stream().map(p -> p.asEntity().getUUID()).toList());
				});
			}
		}

		static com.ajustor.hearthborn.api.HearthbornApi.Services api() {
			return com.ajustor.hearthborn.api.HearthbornApi.get();
		}

		private static com.ajustor.hearthborn.api.HearthbornHuman of(net.minecraft.world.entity.Entity entity) {
			return com.ajustor.hearthborn.api.Humans.of(entity).orElseThrow();
		}

		static String human(CitizenEntity c) {
			var human = com.ajustor.hearthborn.api.Humans.of(c);
			if (human.isEmpty()) {
				return "pas un humain de Hearthborn";
			}
			if (human.get().genome() == null) {
				return "pas de génome";
			}
			boolean female = human.get().sex() == com.ajustor.hearthborn.api.Sex.FEMALE;
			return female == c.isFemale() ? null : "sexe différent de la ville";
		}

		static String married(MinecraftServer server, UUID a, UUID b) {
			var ea = server.overworld().getEntity(a);
			var partner = api().partner((net.minecraft.world.entity.LivingEntity) ea);
			var stage = api().stage((net.minecraft.world.entity.LivingEntity) ea);
			return partner.filter(b::equals).isPresent() && stage.filter(com.ajustor.hearthborn.api.family.Request.MARRY::equals)
					.isPresent() ? null : "Hearthborn ne les voit pas mariés : " + partner + " " + stage;
		}

		static String bornOf(MinecraftServer server, UUID mother, UUID father) {
			for (int i = 0; i < BORN.size(); i++) {
				if (BORN.get(i).asEntity() instanceof CitizenEntity child && PARENTS.get(i).contains(mother)) {
					if (!PARENTS.get(i).contains(father)) {
						return "le père manque à la naissance : " + PARENTS.get(i);
					}
					return BORN.get(i).genome() == null ? "l'enfant n'a pas de génome" : null;
				}
			}
			return "Hearthborn n'a pas vu naître l'enfant de la ville (" + BORN.size() + " naissances)";
		}

		static String single(MinecraftServer server, UUID a, UUID b) {
			var partner = api().partner((net.minecraft.world.entity.LivingEntity) server.overworld().getEntity(a));
			return partner.isEmpty() ? null : "Hearthborn les voit encore ensemble : " + partner;
		}

		/** Sans le gène rare d'infertilité, pour que la scène aille jusqu'au bout. */
		static String fertile(MinecraftServer server, UUID id) {
			for (var entity : List.of(server.overworld().getEntity(id), server.getPlayerList().getPlayers().getFirst())) {
				var human = of(entity);
				human.setGenome(human.genome().with(com.ajustor.hearthborn.genetics.BaseGenes.FERTILITY,
						com.ajustor.hearthborn.genetics.GeneValue.Alleles.DOMINANT));
			}
			return null;
		}

		static String romance(MinecraftServer server, UUID id) {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			CitizenEntity citizen = (CitizenEntity) server.overworld().getEntity(id);
			// Le joueur a un corps d'homme : c'est elle qui portera l'enfant.
			var look = api().appearance(player);
			api().setAppearance(player, new com.ajustor.hearthborn.api.Appearance(com.ajustor.hearthborn.api.Sex.MALE,
					look.shoulders(), look.hips(), 0.1, look.hair(), look.facialHair(), look.outfit(), false, true));
			var request = com.ajustor.hearthborn.api.family.Request.COURT;
			api().propose(of(player), of(citizen), request);
			if (api().partner(player).isPresent()) {
				return "sans affinité, elle n'aurait pas dû accepter";
			}
			citizen.town().orElseThrow().addAffinity(id, player.getUUID(), 100);
			for (var step : List.of(com.ajustor.hearthborn.api.family.Request.COURT,
					com.ajustor.hearthborn.api.family.Request.ENGAGE, com.ajustor.hearthborn.api.family.Request.MARRY)) {
				api().propose(of(player), of(citizen), step);
			}
			return api().partner(player).filter(id::equals).isPresent()
					&& api().stage(player).filter(com.ajustor.hearthborn.api.family.Request.MARRY::equals).isPresent() ? null
					: "le joueur et la citoyenne ne sont pas mariés : " + api().stage(player);
		}

		static ItemStack bouquet() {
			return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(
					net.minecraft.resources.Identifier.fromNamespaceAndPath("hearthborn", "bouquet")));
		}

		/** Demande un enfant : rien si c'est fait, sinon pourquoi Hearthborn refuse. */
		static String child(MinecraftServer server, UUID id) {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			CitizenEntity citizen = (CitizenEntity) server.overworld().getEntity(id);
			Optional<net.minecraft.network.chat.Component> refusal = api().refusal(of(player), of(citizen),
					com.ajustor.hearthborn.api.family.Request.CHILD);
			if (refusal.isPresent()) {
				return refusal.get().getString();
			}
			api().propose(of(player), of(citizen), com.ajustor.hearthborn.api.family.Request.CHILD);
			return null;
		}

		static boolean carrying(MinecraftServer server, UUID id) {
			return server.overworld().getEntity(id) instanceof CitizenEntity c && api().pregnancyDay(c) > 0;
		}

		static Optional<CitizenEntity> childOfPlayer(MinecraftServer server) {
			UUID player = server.getPlayerList().getPlayers().getFirst().getUUID();
			for (int i = 0; i < BORN.size(); i++) {
				if (PARENTS.get(i).contains(player) && BORN.get(i).asEntity() instanceof CitizenEntity child) {
					return Optional.of(child);
				}
			}
			return Optional.empty();
		}
	}
}
