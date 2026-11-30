package com.ajustor.minecities.gametest;

import com.ajustor.minecities.block.TownHallBlockEntity;
import com.ajustor.minecities.citizen.Action;
import com.ajustor.minecities.citizen.CitizenEntity;
import com.ajustor.minecities.client.screen.TownHallScreen;
import com.ajustor.minecities.network.TownNetwork;
import com.ajustor.minecities.network.TownSnapshot;
import com.ajustor.minecities.registry.McItems;
import com.ajustor.minecities.town.Families;
import com.ajustor.minecities.town.Gender;
import com.ajustor.minecities.town.Job;
import com.ajustor.minecities.town.Names;
import com.ajustor.minecities.town.MarriageRequest;
import com.ajustor.minecities.town.Resident;
import com.ajustor.minecities.town.Town;
import com.ajustor.minecities.town.TownService;
import com.ajustor.minecities.town.Towns;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.UUID;

import static com.ajustor.minecities.gametest.CityScenes.check;
import static com.ajustor.minecities.gametest.CityScenes.citizens;
import static com.ajustor.minecities.gametest.CityScenes.command;
import static com.ajustor.minecities.gametest.CityScenes.hideGui;
import static com.ajustor.minecities.gametest.CityScenes.waitOrExplain;

/**
 * Les familles, dans le vrai jeu : la ville fondée reçoit ses cinq premiers habitants ; deux d'entre
 * eux, qui s'entendent, demandent à se marier ; le maire les marie depuis l'écran de l'hôtel de ville
 * (photographié, onglet par onglet) ; ils emménagent ensemble, ont un enfant, qui grandit.
 *
 * <p>{@code ./gradlew runClientGameTest -PminecitiesGametest=family}
 */
public class FamilyScenes implements Scene {
	private static final int Y = 100;
	private static final BlockPos HALL = new BlockPos(0, Y, 0);
	private static final BlockPos BIG_PLAQUE = new BlockPos(-13, Y + 1, 4);
	private static final BlockPos SMALL_PLAQUE = new BlockPos(5, Y + 1, 4);

	@Override
	public String name() {
		return "family";
	}

	@Override
	public void play(Stage stage) {
		Families.setMinimum(Families.MINIMUM);
		stage.command("time set 1000");
		stage.command("gamerule advance_time false");
		stage.command("gamerule spawn_mobs false");
		stage.command("weather clear");
		stage.waitTicks(20);
		stage.run(FamilyScenes::build);
		stage.client(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

		// La fondation : les cinq premiers habitants arrivent d'eux-mêmes.
		stage.run(server -> {
			ServerLevel level = server.overworld();
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			TownService.found(level, HALL, player, new ItemStack(McItems.TOWN_HALL));
			TownService.declareHouse(level, BIG_PLAQUE, player);
			TownService.declareHouse(level, SMALL_PLAQUE, player);
		});
		waitOrExplain(stage, server -> town(server).citizens() == Families.MINIMUM, 3600,
				"les cinq premiers habitants ne sont pas arrivés", server -> town(server).citizens() + " citoyens.");
		stage.waitTicks(200);
		check(stage.compute(server -> town(server).citizens() == Families.MINIMUM ? null
				: "au-delà du minimum, personne ne doit plus arriver : " + town(server).citizens()));

		// Deux d'entre eux s'entendent, et demandent à se marier.
		UUID[] couple = stage.compute(server -> {
			Town town = town(server);
			// Deux habitants de la grande maison, où le joueur ajoutera un lit pour l'enfant.
			List<UUID> ids = town.residents().entrySet().stream()
					.filter(e -> e.getValue().home().filter(BIG_PLAQUE::equals).isPresent())
					.map(java.util.Map.Entry::getKey).sorted().toList();
			// Une femme et un homme (seuls ils ont des enfants) : la première est la future mère. Le
			// tirage n'en a pas forcément logé un de chaque ici : la scène le décide alors.
			UUID mother = ids.stream().filter(id -> town.resident(id).orElseThrow().gender().isFemale())
					.findFirst().orElse(ids.get(0));
			UUID father = ids.stream().filter(id -> !id.equals(mother)
					&& !town.resident(id).orElseThrow().gender().isFemale()).findFirst()
					.orElse(ids.stream().filter(id -> !id.equals(mother)).findFirst().orElseThrow());
			gender(server, town, mother, Gender.FEMALE);
			gender(server, town, father, Gender.MALE);
			town.addAffinity(mother, father, 100);
			town.askToMarry(mother, father, server.overworld().getGameTime()).orElseThrow();
			return new UUID[]{mother, father};
		});

		// L'écran de l'hôtel de ville, onglet par onglet.
		TownSnapshot snapshot = stage.compute(server -> TownNetwork.snapshot(server.overworld(),
				town(server), server.getPlayerList().getPlayers().getFirst()));
		stage.client(mc -> {
			hideGui(mc, false);
			mc.gui.setScreen(new TownHallScreen(snapshot));
		});
		stage.waitTicks(5);
		stage.shot("family_0_summary");
		stage.client(mc -> ((TownHallScreen) mc.gui.screen()).select(TownHallScreen.Tab.CITIZENS));
		stage.waitTicks(3);
		stage.shot("family_1_citizens");
		stage.client(mc -> ((TownHallScreen) mc.gui.screen()).select(TownHallScreen.Tab.REGISTRY));
		stage.waitTicks(3);
		stage.shot("family_2_registry");
		stage.client(mc -> {
			mc.gui.setScreen(null);
			hideGui(mc, true);
		});

		// Le maire les marie : ils emménagent ensemble.
		check(stage.compute(server -> {
			Town town = town(server);
			MarriageRequest request = town.marriageRequests().getFirst();
			if (!Families.accept(server.overworld(), town, request)) {
				return "le mariage a échoué";
			}
			Resident a = town.resident(couple[0]).orElseThrow();
			Resident b = town.resident(couple[1]).orElseThrow();
			return a.spouse().filter(couple[1]::equals).isPresent() && a.home().isPresent()
					&& a.home().equals(b.home()) ? null : "les mariés ne vivent pas ensemble : " + a + " / " + b;
		}));
		// La cérémonie (MC-81) : les deux mariés viennent devant l'hôtel de ville, puis la cérémonie s'achève.
		waitOrExplain(stage, server -> java.util.Arrays.stream(couple).allMatch(id -> server.overworld().getEntity(id)
				instanceof CitizenEntity c && c.distanceToSqr(town(server).hall().getX() + 0.5, c.getY(),
				town(server).hall().getZ() + 3.5) < 4 * 4), 1200, "les mariés ne viennent pas à l'hôtel de ville");
		waitOrExplain(stage, server -> java.util.Arrays.stream(couple).allMatch(id -> server.overworld().getEntity(id)
				instanceof CitizenEntity c && c.wedding().isEmpty()), 1200, "la cérémonie ne finit pas");

		// Bien nourris, à midi (la conception à coup sûr, pour la scène).
		Families.setConceptionOdds(1);
		stage.run(server -> {
			feed(server, couple);
			command(server, "time set " + Families.NOON);
		});
		// Sans lit libre chez eux, ils en réclament un, et la prochaine étape le dit.
		boolean full = stage.compute(server -> town(server).resident(couple[0]).flatMap(Resident::home)
				.flatMap(town(server)::freeBedIn).isEmpty());
		if (full) {
			waitOrExplain(stage, server -> server.overworld().getEntity(couple[0]) instanceof CitizenEntity c
					&& c.hasNeed("child_bed"), 400, "le couple ne réclame pas de lit pour un enfant");
			check(stage.compute(server -> Families.waitingForBed(town(server), server.overworld().getGameTime())
					&& town(server).resident(couple[0]).orElseThrow().pregnancy().isEmpty() ? null
					: "sans lit libre, pas de grossesse, et la prochaine étape doit le dire"));
		}

		// Le joueur ajoute un lit dans leur maison, pour l'enfant à venir : à midi, elle attend un enfant.
		stage.run(server -> {
			command(server, "setblock -15 %d 5 minecraft:yellow_bed[facing=south,part=foot]".formatted(Y));
			command(server, "setblock -15 %d 6 minecraft:yellow_bed[facing=south,part=head]".formatted(Y));
			TownService.declareHouse(server.overworld(), BIG_PLAQUE, server.getPlayerList().getPlayers().getFirst());
			feed(server, couple);
		});
		waitOrExplain(stage, server -> town(server).resident(couple[0]).orElseThrow().pregnancy().isPresent(), 600,
				"pas de grossesse à midi", server -> town(server).residents().toString() + " humeurs "
						+ town(server).mood(couple[0]) + "/" + town(server).mood(couple[1]));
		check(stage.compute(server -> {
			Resident.Pregnancy p = town(server).resident(couple[0]).orElseThrow().pregnancy().orElseThrow();
			int days = Families.daysLeft(p.due(), server.overworld().getOverworldClockTime());
			return days == Families.PREGNANCY_DAYS && p.father().equals(couple[1]) ? null
					: "la naissance devrait être dans 9 jours : " + days + " (" + p + ")";
		}));

		// Huit jours plus tard, à midi : pas encore.
		stage.run(server -> {
			command(server, "time add " + 8 * 24000);
			feed(server, couple);
		});
		stage.waitTicks(250);
		check(stage.compute(server -> town(server).resident(couple[0]).orElseThrow().pregnancy().isPresent()
				&& town(server).residents().values().stream().noneMatch(Resident::isChild) ? null
				: "l'enfant est né avant neuf jours"));
		check(stage.compute(server -> server.overworld().getEntity(couple[0]) instanceof CitizenEntity c
				&& c.isPregnant() && c.pregnancy() > 0.8f ? null : "le ventre de la future mère ne se voit pas"));

		// La future mère (à gauche) et son époux (à droite, pour comparer), figés, de près : de profil
		// (tournés vers la gauche de l'image), puis de trois quarts face.
		// En grand, pour juger la silhouette et le ventre.
		stage.resize(1600, 900);
		for (float yaw : new float[]{90, 45}) {
			stage.run(server -> {
				pose(server, couple[0], 0, -4.5, yaw);
				pose(server, couple[1], 1.4, -4.5, yaw);
			});
			stage.look(0.7, Y + 1.1, -2.2, 0.7, Y + 0.9, -4.5);
			stage.waitTicks(30);
			stage.shot(yaw == 90 ? "family_3_pregnant_side" : "family_3_pregnant_front");
		}
		lineup(stage, couple);
		stage.resize(854, 480);
		stage.run(server -> {
			for (UUID id : couple) {
				if (server.overworld().getEntity(id) instanceof CitizenEntity c) {
					c.setNoAi(false);
				}
			}
		});

		// Le neuvième jour, à midi : l'enfant naît.
		stage.command("time add 24000");
		waitOrExplain(stage, server -> town(server).residents().values().stream().anyMatch(Resident::isChild), 400,
				"l'enfant n'est pas né au bout de neuf jours");
		UUID child = stage.compute(server -> town(server).residents().entrySet().stream()
				.filter(e -> e.getValue().isChild()).map(java.util.Map.Entry::getKey).findFirst().orElseThrow());
		Families.setConceptionOdds(0);
		check(stage.compute(server -> town(server).resident(couple[0]).orElseThrow().pregnancy().isEmpty() ? null
				: "la grossesse ne s'est pas achevée"));
		check(stage.compute(server -> {
			Resident baby = town(server).resident(child).orElseThrow();
			boolean small = server.overworld().getEntity(child) instanceof CitizenEntity c && c.isChild();
			return baby.isChild() && small && baby.home().equals(town(server).resident(couple[0]).orElseThrow().home())
					? null : "l'enfant n'est pas chez ses parents, ou pas petit : " + baby;
		}));

		// La famille réunie devant l'objectif, les parents en liesse.
		stage.run(server -> {
			ServerLevel level = server.overworld();
			int i = 0;
			for (UUID id : new UUID[]{couple[0], child, couple[1]}) {
				if (level.getEntity(id) instanceof CitizenEntity c) {
					c.snapTo(-1 + i, Y, -4, 180, 0);
					c.getNavigation().stop();
					if (!c.isChild()) {
						c.act(Action.CHEER, 200);
					}
				}
				i++;
			}
		});
		stage.look(0, Y + 1.8, -8, 0, Y + 1, -4);
		stage.waitTicks(10);
		stage.shot("family_4_newborn");

		// Trois jours plus tard, l'enfant est grand.
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			Families.growUp(level, town(server), level.getGameTime() + Families.CHILDHOOD);
			boolean grown = level.getEntity(child) instanceof CitizenEntity c && !c.isChild();
			return grown && !town(server).resident(child).orElseThrow().isChild() ? null : "l'enfant n'a pas grandi";
		}));
		Families.setMinimum(0);
	}

	/**
	 * Fait de ce citoyen une femme ou un homme, si le tirage en a décidé autrement, avec un prénom qui va
	 * avec (la ville et son entité).
	 */
	private static void gender(MinecraftServer server, Town town, UUID id, Gender gender) {
		Resident r = town.resident(id).orElseThrow();
		if (r.gender() == gender) {
			return;
		}
		String name = Names.firstName(gender, new java.util.Random(id.hashCode())::nextInt) + " " + r.surname();
		town.updateResident(id, x -> new Resident(name, x.home(), x.bed(), x.job(), x.spouse(), x.grownUpAt(),
				x.lastBirth(), x.wish(), x.wishGranted(), x.pregnancy(), gender));
		if (server.overworld().getEntity(id) instanceof CitizenEntity c) {
			c.setGender(gender);
			c.setCustomName(net.minecraft.network.chat.Component.literal(name));
		}
	}

	/**
	 * Trois femmes et trois hommes, figés côte à côte devant l'objectif (les femmes à gauche), un par
	 * tenue, de face puis de trois quarts ; et la future mère, de profil, à côté. Pour vérifier que les
	 * femmes se reconnaissent (bras fins, cheveux longs, robe) et que rien ne dépasse (chapeaux, ventre).
	 */
	private static void lineup(Stage stage, UUID[] couple) {
		List<UUID> people = stage.compute(server -> {
			ServerLevel level = server.overworld();
			List<UUID> ids = new java.util.ArrayList<>();
			// Des métiers à chapeau, pour voir le couvre-chef sur les deux silhouettes.
			Job[] jobs = {Job.FARMER, null, Job.BAKER, Job.FARMER, null, Job.SMITH};
			for (int i = 0; i < 6; i++) {
				CitizenEntity c = com.ajustor.minecities.registry.McEntities.CITIZEN.create(level,
						net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				Gender gender = i < 3 ? Gender.FEMALE : Gender.MALE;
				// Comme une caravane : sans ville, ni besoins, ni IA ; le métier ne sert qu'au chapeau.
				c.travel(net.minecraft.network.chat.Component.literal(
						Names.firstName(gender, new java.util.Random(i)::nextInt)), jobs[i]);
				c.setGender(gender);
				// Une tenue sur deux de chaque genre (assez pour en voir trois différentes).
				c.setVariant(i < 3 ? i * 2 : (i - 3) * 2 + 1);
				c.snapTo(-2.5 + i * 1.2, Y, -5.5, 180, 0);
				level.addFreshEntity(c);
				ids.add(c.getUUID());
			}
			return ids;
		});
		for (float yaw : new float[]{0, 35}) {
			stage.run(server -> {
				for (int i = 0; i < people.size(); i++) {
					pose(server, people.get(i), -3 + i * 1.2, -5.5, yaw);
				}
				pose(server, couple[0], 4.6, -5.5, 90);
				// Le futur père, hors du cadre.
				pose(server, couple[1], 9, -9, 0);
			});
			stage.look(1.1, Y + 1.3, -0.6, 1.1, Y + 0.95, -5.5);
			stage.waitTicks(30);
			stage.shot(yaw == 0 ? "family_5_genders_front" : "family_5_genders_three_quarter");
		}
		stage.run(server -> people.forEach(id -> {
			if (server.overworld().getEntity(id) instanceof CitizenEntity c) {
				c.discard();
			}
		}));
	}

	/** Le place, figé (sans IA), tourné vers {@code yaw}, pour la photo. */
	private static void pose(MinecraftServer server, UUID id, double x, double z, float yaw) {
		if (server.overworld().getEntity(id) instanceof CitizenEntity c) {
			c.setNoAi(true);
			c.getNavigation().stop();
			c.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
			c.snapTo(x + 0.5, Y, z, yaw, 0);
			c.setYHeadRot(yaw);
			c.setYBodyRot(yaw);
			c.yBodyRotO = yaw;
			c.yHeadRotO = yaw;
		}
	}

	/** Les deux époux mangent à leur faim. */
	private static void feed(MinecraftServer server, UUID[] couple) {
		for (UUID id : couple) {
			if (server.overworld().getEntity(id) instanceof CitizenEntity parent) {
				parent.setHunger(20);
			}
		}
	}

	private static Town town(MinecraftServer server) {
		return Towns.get(server).byHall(server.overworld().dimension(), HALL).orElseThrow();
	}

	private static void build(MinecraftServer server) {
		ServerLevel level = server.overworld();
		for (int x = -20; x <= 16; x++) {
			for (int z = -16; z <= 16; z++) {
				level.setBlockAndUpdate(new BlockPos(x, Y - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());
				for (int y = Y; y < Y + 8; y++) {
					level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
				}
			}
		}
		// Une maison de quatre lits (de quoi loger un couple, son enfant et un voisin), et une de deux.
		WorkScenes.room(level, -15, 4, -9, 8, -12);
		for (int x : new int[]{-15, -13, -11, -9}) {
			command(server, "setblock %d %d 7 minecraft:white_bed[facing=south,part=foot]".formatted(x, Y));
			command(server, "setblock %d %d 8 minecraft:white_bed[facing=south,part=head]".formatted(x, Y));
		}
		command(server, "setblock -13 %d 4 minecities:house_plaque[facing=south]".formatted(Y + 1));
		WorkScenes.room(level, 4, 4, 8, 8, 6);
		for (int x : new int[]{4, 8}) {
			command(server, "setblock %d %d 7 minecraft:white_bed[facing=south,part=foot]".formatted(x, Y));
			command(server, "setblock %d %d 8 minecraft:white_bed[facing=south,part=head]".formatted(x, Y));
		}
		command(server, "setblock 5 %d 4 minecities:house_plaque[facing=south]".formatted(Y + 1));
		command(server, "setblock 0 %d 0 minecities:town_hall[facing=north]".formatted(Y));
		if (level.getBlockEntity(HALL) instanceof TownHallBlockEntity hall) {
			hall.setItem(0, new ItemStack(Items.COOKED_BEEF, 64));
			hall.setItem(1, new ItemStack(Items.BREAD, 64));
		}
		command(server, "gamemode spectator @p");
	}
}
