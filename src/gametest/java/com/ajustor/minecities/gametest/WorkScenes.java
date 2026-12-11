package com.ajustor.minecities.gametest;

import com.ajustor.minecities.block.TownHallBlockEntity;
import com.ajustor.minecities.citizen.CitizenEntity;
import com.ajustor.minecities.registry.McItems;
import com.ajustor.minecities.town.Job;
import com.ajustor.minecities.town.Resident;
import com.ajustor.minecities.town.Stock;
import com.ajustor.minecities.town.Town;
import com.ajustor.minecities.town.TownService;
import com.ajustor.minecities.town.Towns;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;

import static com.ajustor.minecities.gametest.CityScenes.check;
import static com.ajustor.minecities.gametest.CityScenes.citizens;
import static com.ajustor.minecities.gametest.CityScenes.command;
import static com.ajustor.minecities.gametest.CityScenes.hideGui;
import static com.ajustor.minecities.gametest.CityScenes.waitOrExplain;

/**
 * Les métiers, dans le vrai jeu : une maison de deux lits, un atelier avec un composteur, un fumoir
 * et un coffre, et un champ mûr à côté. Les deux citoyens sont embauchés ; le fermier attend sa
 * houe, puis récolte et replante le champ et porte la récolte au grenier ; il coupe la canne à sucre
 * en laissant le pied, cueille citrouilles et pastèques sans toucher aux tiges ni semer là où pousse
 * le fruit ; il cueille les baies des buissons et d'une liane des cavernes sans les arracher ; le cuisinier cuit la viande crue du grenier, fait du pain avec le blé, et une tarte à la
 * citrouille avec le sucre de la canne.
 *
 * <p>{@code ./gradlew runClientGameTest -Dminecities.gametest=work}
 */
public class WorkScenes implements Scene {
	private static final int Y = 100;
	private static final BlockPos HALL = new BlockPos(0, Y, 0);
	private static final BlockPos HOUSE_PLAQUE = new BlockPos(-8, Y + 1, 4);
	private static final BlockPos WORKSHOP_PLAQUE = new BlockPos(5, Y + 1, 4);
	private static final BlockPos WORKSHOP_CHEST = new BlockPos(8, Y, 8);
	private static final BlockPos HOME_CHEST = new BlockPos(-6, Y, 4);
	private static final BlockPos SMOKER = new BlockPos(4, Y, 8);
	/** Le champ : [10, 14] x [-6, -2], l'eau au centre. */
	private static final int FIELD_X0 = 10, FIELD_X1 = 14, FIELD_Z0 = -6, FIELD_Z1 = -2;
	/** La canne à sucre : trois tiges de trois blocs, au bord de l'eau, en x = 16. */
	private static final int CANE_X = 16, CANE_Z0 = -6, CANE_Z1 = -4;
	/** Les tiges, en z = -1 : citrouilles en x = 10 et 12, pastèque en x = 14 ; le fruit en z = 0. */
	private static final int STEM_Z = -1;
	/** Les buissons de baies, en z = -8 (x = 10, 12, 14) ; la liane des cavernes en x = 16, sous un bloc. */
	private static final int BERRY_Z = -8;
	private static final BlockPos VINE = new BlockPos(16, Y + 1, BERRY_Z);

	@Override
	public String name() {
		return "work";
	}

	@Override
	public void play(Stage stage) {
		// Cette scène compte ses citoyens : pas de nouveaux venus pour atteindre le minimum.
		com.ajustor.minecities.town.Families.setMinimum(0);
		stage.command("time set 1000");
		stage.command("gamerule advance_time false");
		stage.command("gamerule spawn_mobs false");
		stage.command("weather clear");
		stage.waitTicks(20);
		stage.run(WorkScenes::build);
		stage.client(mc -> {
			hideGui(mc, true);
			mc.options.setCameraType(CameraType.FIRST_PERSON);
		});

		// Fondation, maison, deux citoyens, puis l'atelier : chacun y trouve un emploi.
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			TownService.found(level, HALL, player, new ItemStack(McItems.TOWN_HALL));
			TownService.declareHouse(level, HOUSE_PLAQUE, player);
			Town town = town(server);
			TownService.immigrate(level, town);
			TownService.immigrate(level, town);
			TownService.declareHouse(level, WORKSHOP_PLAQUE, player);
			long farmers = town.residents().values().stream().filter(r -> hasJob(r, Job.FARMER)).count();
			long cooks = town.residents().values().stream().filter(r -> hasJob(r, Job.COOK)).count();
			if (farmers != 1 || cooks != 1) {
				return "emplois mal attribués : " + town.residents() + " ; bâtiments : " + town.houses();
			}
			// Dans le coffre de la cuisine, de quoi rien cuire seul (des bols, du sucre) : le cuisinier va
			// quand même chercher la viande au grenier.
			Optional<BlockPos> chest = town.house(WORKSHOP_PLAQUE).flatMap(h -> h.containers().stream().findFirst());
			if (chest.isEmpty() || !(level.getBlockEntity(chest.get()) instanceof Container c)) {
				return "pas de coffre dans la cuisine";
			}
			Stock.insert(c, new ItemStack(Items.BOWL, 4));
			Stock.insert(c, new ItemStack(Items.SUGAR, 2));
			return null;
		}));
		stage.look(6, Y + 9, -14, 9, Y, -1);
		stage.waitTicks(40);
		stage.shot("work_0_field_ripe");

		// Sans houe, le fermier ne travaille pas.
		stage.waitTicks(200);
		check(stage.compute(server -> {
			Optional<CitizenEntity> farmer = farmer(server);
			if (farmer.isEmpty()) {
				return "pas de fermier : " + CityScenes.census(server);
			}
			return farmer.get().getMainHandItem().isEmpty() ? null : "le fermier a trouvé une houe qui n'existe pas";
		}));

		// Une houe dans le coffre de l'atelier : il la prend, récolte, replante et livre.
		stage.run(server -> {
			if (server.overworld().getBlockEntity(WORKSHOP_CHEST) instanceof Container chest) {
				chest.setItem(0, new ItemStack(Items.IRON_HOE));
			}
		});
		waitOrExplain(stage, server -> farmer(server).map(f -> f.getMainHandItem().is(Items.IRON_HOE)).orElse(false),
				1200, "le fermier n'a pas pris la houe");
		stage.waitTicks(200);
		stage.shot("work_1_farmer_at_work");
		waitOrExplain(stage, server -> ripeCrops(server) == 0, 2400, "le champ n'a pas été récolté",
				server -> "porte de l'atelier " + server.overworld().getBlockState(new BlockPos(6, Y, 3)) + " ;");
		check(stage.compute(server -> youngCrops(server) >= 20 ? null
				: "le champ n'a pas été replanté : " + youngCrops(server) + " jeunes pousses"));
		// La canne coupée au pied, les fruits cueillis ; les tiges restent, et rien n'est semé à côté.
		waitOrExplain(stage, server -> cane(server) == 3 && fruits(server) == 0, 2400,
				"la canne ou les fruits n'ont pas été récoltés", server -> "canne " + cane(server) + " blocs, fruits "
						+ fruits(server));
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			for (int x = 10; x <= 14; x++) {
				BlockState state = level.getBlockState(new BlockPos(x, Y, STEM_Z));
				boolean stem = state.getBlock() instanceof StemBlock || state.getBlock() instanceof AttachedStemBlock;
				// Entre deux tiges : rien de semé ; une tige peut y refaire un fruit depuis la cueillette.
				boolean fruit = state.is(Blocks.PUMPKIN) || state.is(Blocks.MELON);
				if (x % 2 == 0 ? !stem : !state.isAir() && !fruit) {
					return "en x = " + x + ", z = " + STEM_Z + " : " + state;
				}
			}
			return null;
		}));
		// Les baies cueillies : les buissons et la liane restent, sans baies.
		waitOrExplain(stage, server -> berries(server) == 0, 2400, "les baies n'ont pas été cueillies",
				server -> "baies restantes " + berries(server) + " ;");
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			for (int x = 10; x <= 14; x += 2) {
				if (!level.getBlockState(new BlockPos(x, Y, BERRY_Z)).is(Blocks.SWEET_BERRY_BUSH)) {
					return "le buisson en x = " + x + " a été arraché";
				}
			}
			return level.getBlockState(VINE).is(Blocks.CAVE_VINES) ? null : "la liane a été arrachée";
		}));
		// Le blé, les carottes et la canne se cassent d'un coup : ils n'usent pas la houe, comme pour un
		// joueur ; seuls la citrouille et le melon (et un éventuel labour) l'ont entamée.
		check(stage.compute(server -> farmer(server).map(f -> f.getMainHandItem().getDamageValue())
				.filter(d -> d > 5).map(d -> "la houe s'use à chaque récolte : " + d + " points").orElse(null)));
		waitOrExplain(stage, server -> granary(server, Items.SWEET_BERRIES) > 0 && granary(server, Items.GLOW_BERRIES) > 0,
				2400, "les baies ne sont pas arrivées au grenier", server -> "baies sucrées "
						+ granary(server, Items.SWEET_BERRIES) + ", lumineuses " + granary(server, Items.GLOW_BERRIES) + " ;");
		waitOrExplain(stage, server -> granary(server, Items.CARROT) > 0 || granary(server, Items.WHEAT) > 0
				|| granary(server, Items.BREAD) > 16, 2400, "la récolte n'est pas arrivée au grenier");
		stage.look(6, Y + 9, -14, 9, Y, -1);
		stage.waitTicks(20);
		stage.shot("work_2_field_replanted");

		// Le cuisinier : la viande crue du grenier revient cuite, le blé en pain ; il en garde une petite
		// carte au restaurant (son atelier), le reste va au grenier.
		waitOrExplain(stage, server -> cooked(server, Items.COOKED_BEEF) > 0, 2400,
				"le cuisinier n'a pas cuit la viande");
		waitOrExplain(stage, server -> cooked(server, Items.BREAD) > 16, 3600, "le cuisinier n'a pas fait de pain");
		waitOrExplain(stage, server -> cooked(server, Items.PUMPKIN_PIE) > 0, 3600,
				"le cuisinier n'a pas fait de tarte à la citrouille", server -> "citrouilles "
						+ granary(server, Items.PUMPKIN) + ", canne " + granary(server, Items.SUGAR_CANE) + ", œufs "
						+ granary(server, Items.EGG));
		stage.look(6, Y + 2, 5.2, 4.5, Y + 0.5, 8);
		stage.waitTicks(10);
		stage.shot("work_3_kitchen");
		restaurant(stage);
	}

	/**
	 * Le restaurant : le cuisinier a gardé ses plats dans le coffre de son atelier (pas plus de {@link
	 * com.ajustor.minecities.citizen.Restaurant#PER_DISH} de chacun) ; un fermier affamé y mange, servi par
	 * le restaurateur, plutôt qu'au grenier. Puis un livreur arrive et la maison a un coffre vide : il y
	 * porte des plats du restaurant.
	 */
	private static void restaurant(Stage stage) {
		check(stage.compute(server -> {
			int beef = chest(server, Items.COOKED_BEEF);
			int bread = chest(server, Items.BREAD);
			return beef > 0 && beef <= com.ajustor.minecities.citizen.Restaurant.PER_DISH
					&& bread <= com.ajustor.minecities.citizen.Restaurant.PER_DISH ? null
					: "la carte du restaurant : " + beef + " bœufs cuits, " + bread + " pains";
		}));
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			CitizenEntity farmer = farmer(server).orElseThrow();
			Town town = town(server);
			java.util.List<BlockPos> pantries = TownService.pantries(level, town, farmer.resident().orElseThrow(), false);
			farmer.setHunger(2);
			return !pantries.isEmpty() && pantries.getFirst().equals(WORKSHOP_CHEST) ? null
					: "le fermier ne va pas manger au restaurant : " + pantries;
		}));
		waitOrExplain(stage, server -> farmer(server).map(f -> f.dinedAt() > 0).orElse(false), 1200,
				"le fermier n'a pas mangé au restaurant, servi par le cuisinier");
		// Un livreur (une table de cartographie dans l'atelier), et un coffre vide dans la maison.
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			command(server, "setblock 4 %d 4 minecraft:cartography_table".formatted(Y));
			command(server, "setblock -6 %d 4 minecraft:chest[facing=west]".formatted(Y));
			Town town = town(server);
			TownService.resurvey(level, town, WORKSHOP_PLAQUE);
			TownService.resurvey(level, town, HOUSE_PLAQUE);
			if (level.getBlockEntity(WORKSHOP_CHEST) instanceof Container c) {
				Stock.insert(c, new ItemStack(Items.COOKED_BEEF, 6));
				Stock.insert(c, new ItemStack(Items.BAKED_POTATO, 6));
			}
			TownService.immigrate(level, town);
			TownService.retier(level, town);
			return null;
		}));
		waitOrExplain(stage, server -> town(server).residents().values().stream().anyMatch(r -> hasJob(r, Job.COURIER)),
				400, "pas de livreur", server -> town(server).residents() + " ;");
		waitOrExplain(stage, server -> server.overworld().getBlockEntity(HOME_CHEST) instanceof Container c
						&& Stock.count(c, com.ajustor.minecities.citizen.Restaurant::served) > 0, 2400,
				"le livreur n'a pas livré de repas à la maison");
		// Il laisse la carte au restaurant (seul le surplus de chaque plat part au grenier) : il reste de
		// quoi servir sur place.
		stage.waitTicks(400);
		check(stage.compute(server -> {
			int menu = server.overworld().getBlockEntity(WORKSHOP_CHEST) instanceof Container c
					? Stock.count(c, com.ajustor.minecities.citizen.Restaurant::served) : 0;
			return menu > 0 ? null : "le livreur a vidé la carte du restaurant";
		}));
	}

	/** Ce plat, au grenier et à la carte du restaurant. */
	private static int cooked(MinecraftServer server, Item item) {
		return granary(server, item) + chest(server, item);
	}

	private static int chest(MinecraftServer server, Item item) {
		return server.overworld().getBlockEntity(WORKSHOP_CHEST) instanceof Container c ? Stock.count(c, s -> s.is(item)) : 0;
	}

	private static boolean hasJob(Resident resident, Job job) {
		return resident.job().filter(j -> j.job() == job).isPresent();
	}

	private static Town town(MinecraftServer server) {
		return Towns.get(server).byHall(server.overworld().dimension(), HALL).orElseThrow();
	}

	private static Optional<CitizenEntity> farmer(MinecraftServer server) {
		return citizens(server).stream().filter(c -> c.job().filter(j -> j.job() == Job.FARMER).isPresent()).findFirst();
	}

	private static int granary(MinecraftServer server, Item item) {
		return server.overworld().getBlockEntity(HALL) instanceof TownHallBlockEntity hall
				? Stock.count(hall, s -> s.is(item)) : 0;
	}

	private static int ripeCrops(MinecraftServer server) {
		return crops(server, true);
	}

	private static int youngCrops(MinecraftServer server) {
		return crops(server, false);
	}

	/** Les blocs de canne à sucre. */
	private static int cane(MinecraftServer server) {
		int count = 0;
		for (int z = CANE_Z0; z <= CANE_Z1; z++) {
			for (int y = Y; y < Y + 3; y++) {
				if (server.overworld().getBlockState(new BlockPos(CANE_X, y, z)).is(Blocks.SUGAR_CANE)) {
					count++;
				}
			}
		}
		return count;
	}

	/** Les buissons mûrs et la liane qui porte encore des baies. */
	private static int berries(MinecraftServer server) {
		ServerLevel level = server.overworld();
		int count = 0;
		for (int x = 10; x <= 14; x += 2) {
			BlockState bush = level.getBlockState(new BlockPos(x, Y, BERRY_Z));
			if (bush.is(Blocks.SWEET_BERRY_BUSH) && bush.getValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE) == 3) {
				count++;
			}
		}
		BlockState vine = level.getBlockState(VINE);
		return count + (vine.getBlock() instanceof net.minecraft.world.level.block.CaveVines
				&& net.minecraft.world.level.block.CaveVines.hasGlowBerries(vine) ? 1 : 0);
	}

	/** Les citrouilles et pastèques au bout des tiges. */
	private static int fruits(MinecraftServer server) {
		int count = 0;
		for (int x = 10; x <= 14; x += 2) {
			BlockState state = server.overworld().getBlockState(new BlockPos(x, Y, STEM_Z + 1));
			if (state.is(Blocks.PUMPKIN) || state.is(Blocks.MELON)) {
				count++;
			}
		}
		return count;
	}

	private static int crops(MinecraftServer server, boolean ripe) {
		int count = 0;
		for (int x = FIELD_X0; x <= FIELD_X1; x++) {
			for (int z = FIELD_Z0; z <= FIELD_Z1; z++) {
				BlockState state = server.overworld().getBlockState(new BlockPos(x, Y, z));
				if (state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state) == ripe) {
					count++;
				}
			}
		}
		return count;
	}

	/** Une pièce close de planches, porte au nord, intérieur [x0, x1] x [Y, Y + 2] x [z0, z1]. */
	static void room(ServerLevel level, int x0, int z0, int x1, int z1, int doorX) {
		for (int x = x0 - 1; x <= x1 + 1; x++) {
			for (int z = z0 - 1; z <= z1 + 1; z++) {
				for (int y = Y - 1; y <= Y + 3; y++) {
					boolean inside = x >= x0 && x <= x1 && z >= z0 && z <= z1 && y >= Y && y <= Y + 2;
					if (!inside) {
						level.setBlockAndUpdate(new BlockPos(x, y, z), y == Y + 3 ? Blocks.SPRUCE_PLANKS.defaultBlockState()
								: Blocks.OAK_PLANKS.defaultBlockState());
					}
				}
			}
		}
		command(level.getServer(), "setblock %d %d %d minecraft:oak_door[facing=south,half=lower]".formatted(doorX, Y, z0 - 1));
		command(level.getServer(), "setblock %d %d %d minecraft:oak_door[facing=south,half=upper]".formatted(doorX, Y + 1, z0 - 1));
	}

	private static void build(MinecraftServer server) {
		ServerLevel level = server.overworld();
		for (int x = -20; x <= 20; x++) {
			for (int z = -20; z <= 20; z++) {
				level.setBlockAndUpdate(new BlockPos(x, Y - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());
				for (int y = Y; y < Y + 8; y++) {
					level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
				}
			}
		}
		// La maison : deux lits.
		room(level, -9, 4, -6, 8, -7);
		for (int x : new int[]{-9, -6}) {
			command(server, "setblock %d %d 7 minecraft:white_bed[facing=south,part=foot]".formatted(x, Y));
			command(server, "setblock %d %d 8 minecraft:white_bed[facing=south,part=head]".formatted(x, Y));
		}
		command(server, "setblock -8 %d 4 minecities:house_plaque[facing=south]".formatted(Y + 1));
		// L'atelier : un composteur, un fumoir, un coffre.
		room(level, 4, 4, 8, 8, 6);
		command(server, "setblock 8 %d 4 minecraft:composter".formatted(Y));
		command(server, "setblock 4 %d 8 minecraft:smoker[facing=north]".formatted(Y));
		command(server, "setblock 8 %d 8 minecraft:chest[facing=west]".formatted(Y));
		command(server, "setblock 5 %d 4 minecities:house_plaque[facing=south]".formatted(Y + 1));
		// Le champ : blé et carottes mûrs autour d'un point d'eau.
		for (int x = FIELD_X0; x <= FIELD_X1; x++) {
			for (int z = FIELD_Z0; z <= FIELD_Z1; z++) {
				BlockPos ground = new BlockPos(x, Y - 1, z);
				if (x == 12 && z == -4) {
					level.setBlockAndUpdate(ground, Blocks.WATER.defaultBlockState());
					continue;
				}
				level.setBlockAndUpdate(ground, Blocks.FARMLAND.defaultBlockState());
				CropBlock crop = (CropBlock) (x < 12 ? Blocks.WHEAT : Blocks.CARROTS);
				level.setBlockAndUpdate(ground.above(), crop.getStateForAge(crop.getMaxAge()));
			}
		}
		// La canne à sucre : de la terre au bord de l'eau (le sable tomberait), trois blocs de haut.
		for (int z = CANE_Z0; z <= CANE_Z1; z++) {
			level.setBlockAndUpdate(new BlockPos(CANE_X + 1, Y - 1, z), Blocks.WATER.defaultBlockState());
			level.setBlockAndUpdate(new BlockPos(CANE_X, Y - 1, z), Blocks.DIRT.defaultBlockState());
			for (int y = Y; y < Y + 3; y++) {
				level.setBlockAndUpdate(new BlockPos(CANE_X, y, z), Blocks.SUGAR_CANE.defaultBlockState());
			}
		}
		// Les tiges, sur une rangée labourée au bord du champ ; entre elles, la terre reste nue.
		for (int x = 10; x <= 14; x++) {
			level.setBlockAndUpdate(new BlockPos(x, Y - 1, STEM_Z), Blocks.FARMLAND.defaultBlockState());
			if (x % 2 == 0) {
				boolean melon = x == 14;
				level.setBlockAndUpdate(new BlockPos(x, Y, STEM_Z), (melon ? Blocks.ATTACHED_MELON_STEM
						: Blocks.ATTACHED_PUMPKIN_STEM).defaultBlockState().setValue(AttachedStemBlock.FACING,
						net.minecraft.core.Direction.SOUTH));
				level.setBlockAndUpdate(new BlockPos(x, Y, STEM_Z + 1), (melon ? Blocks.MELON : Blocks.PUMPKIN)
						.defaultBlockState());
			}
		}
		// Les baies : trois buissons mûrs sur l'herbe ; une liane chargée, pendue sous un bloc de pierre.
		for (int x = 10; x <= 14; x += 2) {
			level.setBlockAndUpdate(new BlockPos(x, Y - 1, BERRY_Z), Blocks.GRASS_BLOCK.defaultBlockState());
			level.setBlockAndUpdate(new BlockPos(x, Y, BERRY_Z), Blocks.SWEET_BERRY_BUSH.defaultBlockState()
					.setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE, 3));
		}
		level.setBlockAndUpdate(VINE.above(), Blocks.STONE.defaultBlockState());
		level.setBlockAndUpdate(VINE, Blocks.CAVE_VINES.defaultBlockState()
				.setValue(net.minecraft.world.level.block.CaveVines.BERRIES, true));
		command(server, "setblock 0 %d 0 minecities:town_hall[facing=north]".formatted(Y));
		if (level.getBlockEntity(HALL) instanceof TownHallBlockEntity hall) {
			hall.setItem(0, new ItemStack(Items.BREAD, 16));
			hall.setItem(1, new ItemStack(Items.BEEF, 6));
			hall.setItem(2, new ItemStack(Items.EGG, 4));
		}
		command(server, "gamemode spectator @p");
	}
}
