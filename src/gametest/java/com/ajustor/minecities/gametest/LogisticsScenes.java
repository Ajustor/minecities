package com.ajustor.minecities.gametest;

import com.ajustor.minecities.block.TownHallBlockEntity;
import com.ajustor.minecities.registry.McItems;
import com.ajustor.minecities.town.Families;
import com.ajustor.minecities.town.House;
import com.ajustor.minecities.town.Job;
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
import net.minecraft.world.level.block.Blocks;

import static com.ajustor.minecities.gametest.CityScenes.check;
import static com.ajustor.minecities.gametest.CityScenes.command;
import static com.ajustor.minecities.gametest.CityScenes.hideGui;
import static com.ajustor.minecities.gametest.CityScenes.waitOrExplain;

/**
 * L'entrepôt et la logistique (v1.4), dans le vrai jeu. Sans livreur, le charpentier va lui-même
 * chercher ses bûches à l'entrepôt et y rapporte ses planches. Avec un livreur, le maçon laisse ses
 * briques dans le coffre de son atelier, et le livreur les porte à l'entrepôt. Puis il garnit d'argile
 * une seconde taillerie, et range les réserves : les pavés du grenier à l'entrepôt, le pain et les
 * émeraudes de l'entrepôt au grenier.
 *
 * <p>{@code ./gradlew runClientGameTest -PminecitiesGametest=logistics}
 */
public class LogisticsScenes implements Scene {
	private static final int Y = 100;
	private static final BlockPos HALL = new BlockPos(0, Y, 0);
	private static final BlockPos WAREHOUSE = new BlockPos(-22, Y, -18);
	private static final BlockPos CARPENTRY = new BlockPos(-8, Y, -18);
	private static final BlockPos MASONRY = new BlockPos(4, Y, -18);
	private static final BlockPos COURIER_HUT = new BlockPos(16, Y, -18);
	private static final BlockPos HOUSE = new BlockPos(-6, Y, 10);
	private static final BlockPos MASONRY_2 = new BlockPos(10, Y, 8);

	@Override
	public String name() {
		return "logistics";
	}

	@Override
	public void play(Stage stage) {
		Families.setMinimum(0);
		stage.command("time set 1000");
		stage.command("gamerule advance_time false");
		stage.command("gamerule spawn_mobs false");
		stage.command("weather clear");
		stage.waitTicks(20);
		stage.run(LogisticsScenes::build);
		stage.client(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

		// Sans livreur : un entrepôt (avec des bûches), un charpentier.
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			TownService.found(level, HALL, player, new ItemStack(McItems.TOWN_HALL));
			Town town = town(server);
			for (int i = 0; i < 2; i++) {
				TownService.immigrate(level, town);
			}
			for (BlockPos origin : new BlockPos[]{HOUSE, WAREHOUSE, CARPENTRY}) {
				RaidScenes.plaque(level, origin).ifPresent(p -> TownService.declareHouse(level, p, player));
			}
			if (town.warehouseContainers().isEmpty()) {
				return "pas d'entrepôt : " + town.houses();
			}
			if (level.getBlockEntity(town.warehouseContainers().getFirst()) instanceof Container chest) {
				chest.setItem(0, new ItemStack(Items.OAK_LOG, 16));
			}
			return town.workers(Job.CARPENTER) == 1 ? null : "pas de charpentier : " + town.residents();
		}));
		waitOrExplain(stage, server -> warehouse(server, Items.OAK_PLANKS) >= 32, 3600,
				"le charpentier n'a pas rapporté de planches à l'entrepôt",
				server -> "planches à l'entrepôt " + warehouse(server, Items.OAK_PLANKS) + ", au grenier "
						+ granary(server, Items.OAK_PLANKS) + ".");
		check(stage.compute(server -> granary(server, Items.OAK_PLANKS) == 0 ? null
				: "les planches sont allées au grenier, pas à l'entrepôt"));
		// La plaque de la maison dit qui y vit.
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			BlockPos plaque = RaidScenes.plaque(level, HOUSE).orElseThrow();
			java.util.List<String> living = town(server).residents().values().stream()
					.filter(r -> r.home().filter(plaque::equals).isPresent())
					.map(com.ajustor.minecities.town.Resident::name).sorted().toList();
			java.util.List<String> shown = com.ajustor.minecities.network.BuildingNetwork.snapshot(level, plaque,
					server.getPlayerList().getPlayers().getFirst()).orElseThrow().dwellers();
			return !living.isEmpty() && living.equals(shown) ? null
					: "la plaque montre " + shown + ", y vivent " + living;
		}));
		stage.look(WAREHOUSE.getX() + 5.5, Y + 2.6, WAREHOUSE.getZ() + 2.5, WAREHOUSE.getX() + 5, Y + 1, WAREHOUSE.getZ() + 7);
		stage.client(mc -> hideGui(mc, true));
		stage.waitTicks(20);
		stage.shot("logistics_0_warehouse");

		// Avec un livreur : le maçon laisse ses briques à l'atelier, le livreur les porte à l'entrepôt.
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			Town town = town(server);
			for (int i = 0; i < 2; i++) {
				TownService.immigrate(level, town);
			}
			for (BlockPos origin : new BlockPos[]{MASONRY, COURIER_HUT}) {
				RaidScenes.plaque(level, origin).ifPresent(p -> TownService.declareHouse(level, p, player));
			}
			if (level.getBlockEntity(town.warehouseContainers().getFirst()) instanceof Container chest) {
				chest.setItem(1, new ItemStack(Items.CLAY_BALL, 16));
			}
			return town.workers(Job.MASON) == 1 && town.workers(Job.COURIER) == 1 ? null
					: "maçon " + town.workers(Job.MASON) + ", livreur " + town.workers(Job.COURIER) + " ; "
							+ town.houses();
		}));
		stage.look(4, Y + 14, -2, -6, Y, -14);
		stage.waitTicks(10);
		stage.film("logistics", 40, 20, server -> warehouse(server, Items.BRICKS) >= 2);
		waitOrExplain(stage, server -> warehouse(server, Items.BRICKS) >= 2, 4800,
				"le livreur n'a pas porté les briques à l'entrepôt",
				server -> "briques à l'entrepôt " + warehouse(server, Items.BRICKS) + ", à la taillerie "
						+ masonry(server, Items.BRICKS) + ", argile à la taillerie " + masonry(server, Items.CLAY_BALL)
						+ ".");

		// Le livreur garnit d'argile les tailleries, prise à l'entrepôt : on le voit la porter (les maçons
		// vont aussi en chercher eux-mêmes, et la seconde taillerie a peut-être trouvé son maçon).
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			Town town = town(server);
			RaidScenes.plaque(level, MASONRY_2).ifPresent(p -> TownService.declareHouse(level, p, player));
			if (RaidScenes.plaque(level, MASONRY_2).flatMap(town::house).isEmpty()) {
				return "la seconde taillerie n'est pas déclarée : " + town.houses();
			}
			if (masonry(server, MASONRY_2, Items.CLAY_BALL) != 0) {
				return "la seconde taillerie a déjà de l'argile";
			}
			boolean stored = level.getBlockEntity(town.warehouseContainers().getFirst()) instanceof Container chest;
			for (int i = 0; i < 3 && stored; i++) {
				stored = Stock.insert((Container) level.getBlockEntity(town.warehouseContainers().getFirst()),
						new ItemStack(Items.CLAY_BALL, 64)).isEmpty();
			}
			return stored ? null : "l'entrepôt est plein";
		}));
		waitOrExplain(stage, server -> courierCarries(server, Items.CLAY_BALL), 4800,
				"le livreur n'a pas porté d'argile aux tailleries",
				server -> "argile à l'entrepôt " + warehouse(server, Items.CLAY_BALL) + ", aux tailleries "
						+ masonry(server, Items.CLAY_BALL) + " et " + masonry(server, MASONRY_2, Items.CLAY_BALL) + ".");

		// Il range les réserves : les pavés posés au grenier vont à l'entrepôt ; le pain et les émeraudes
		// laissés à l'entrepôt vont au grenier (ou sont mangés, pour le pain).
		int[] emeralds = new int[1];
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			Town town = town(server);
			emeralds[0] = granary(server, Items.EMERALD);
			if (!(level.getBlockEntity(HALL) instanceof TownHallBlockEntity hall)
					|| !Stock.insert(hall, new ItemStack(Items.COBBLESTONE, 32)).isEmpty()) {
				return "le grenier est plein";
			}
			return level.getBlockEntity(town.warehouseContainers().getFirst()) instanceof Container chest
					&& Stock.insert(chest, new ItemStack(Items.BREAD, 8)).isEmpty()
					&& Stock.insert(chest, new ItemStack(Items.EMERALD, 5)).isEmpty() ? null : "l'entrepôt est plein";
		}));
		waitOrExplain(stage, server -> granary(server, Items.COBBLESTONE) == 0 && warehouse(server, Items.BREAD) == 0
				&& warehouse(server, Items.EMERALD) == 0 && granary(server, Items.EMERALD) >= emeralds[0] + 5, 6000,
				"le livreur n'a pas rangé les réserves",
				server -> "pavés au grenier " + granary(server, Items.COBBLESTONE) + ", à l'entrepôt "
						+ warehouse(server, Items.COBBLESTONE) + " ; pain à l'entrepôt " + warehouse(server, Items.BREAD)
						+ " ; émeraudes à l'entrepôt " + warehouse(server, Items.EMERALD) + ", au grenier "
						+ granary(server, Items.EMERALD) + " (avant : " + emeralds[0] + ").");

		// Ce qui traîne par terre depuis un moment : il le ramasse et le range à l'entrepôt.
		stage.run(server -> {
			ServerLevel level = server.overworld();
			for (int i = 0; i < 2; i++) {
				net.minecraft.world.entity.item.ItemEntity litter = new net.minecraft.world.entity.item.ItemEntity(level,
						HALL.getX() + 3.5 + i, Y + 0.2, HALL.getZ() - 2.5, new ItemStack(Items.PRISMARINE_SHARD, 6));
				litter.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
				level.addFreshEntity(litter);
			}
		});
		waitOrExplain(stage, server -> warehouse(server, Items.PRISMARINE_SHARD) >= 12, 4800,
				"le livreur n'a pas ramassé ce qui traînait par terre",
				server -> "à l'entrepôt " + warehouse(server, Items.PRISMARINE_SHARD) + ", par terre "
						+ server.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
								new net.minecraft.world.phys.AABB(HALL).inflate(48)).stream()
								.map(e -> e.getItem() + "@" + e.blockPosition() + " âge " + e.getAge()).toList() + ".");
	}

	private static Town town(MinecraftServer server) {
		return Towns.get(server).byHall(server.overworld().dimension(), HALL).orElseThrow();
	}

	private static int count(MinecraftServer server, java.util.List<BlockPos> containers, Item item) {
		int total = 0;
		for (BlockPos pos : containers) {
			if (server.overworld().getBlockEntity(pos) instanceof Container c) {
				total += Stock.count(c, s -> s.is(item));
			}
		}
		return total;
	}

	private static int warehouse(MinecraftServer server, Item item) {
		return count(server, town(server).warehouseContainers(), item);
	}

	private static int granary(MinecraftServer server, Item item) {
		return count(server, java.util.List.of(HALL), item);
	}

	/** Un livreur de la ville a-t-il cette marchandise en main ou dans ses poches ? */
	private static boolean courierCarries(MinecraftServer server, Item item) {
		Town town = town(server);
		return server.overworld().getEntitiesOfClass(com.ajustor.minecities.citizen.CitizenEntity.class,
				new net.minecraft.world.phys.AABB(HALL).inflate(48), c -> town.residents().containsKey(c.getUUID())
						&& town.residents().get(c.getUUID()).job().filter(j -> j.job() == Job.COURIER).isPresent())
				.stream().anyMatch(c -> c.getMainHandItem().is(item) || c.inventory().stream().anyMatch(s -> s.is(item)));
	}

	private static int masonry(MinecraftServer server, Item item) {
		return masonry(server, MASONRY, item);
	}

	private static int masonry(MinecraftServer server, BlockPos origin, Item item) {
		return RaidScenes.plaque(server.overworld(), origin).flatMap(p -> town(server).house(p))
				.map(h -> count(server, h.containers(), item)).orElse(-1);
	}

	private static void build(MinecraftServer server) {
		ServerLevel level = server.overworld();
		for (int x = -30; x <= 30; x++) {
			for (int z = -24; z <= 24; z++) {
				level.setBlockAndUpdate(new BlockPos(x, Y - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());
				for (int y = Y; y < Y + 14; y++) {
					if (!level.getBlockState(new BlockPos(x, y, z)).isAir()) {
						level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
					}
				}
			}
		}
		RaidScenes.paste(level, "warehouse_1", WAREHOUSE);
		RaidScenes.paste(level, "carpentry_1", CARPENTRY);
		RaidScenes.paste(level, "masonry_1", MASONRY);
		RaidScenes.paste(level, "masonry_1", MASONRY_2);
		RaidScenes.paste(level, "builder_hut_1", COURIER_HUT);
		RaidScenes.paste(level, "house_2", HOUSE);
		// La hutte du livreur : une table de cartographie à la place de la table d'artisan.
		for (BlockPos pos : BlockPos.betweenClosed(COURIER_HUT, COURIER_HUT.offset(10, 3, 10))) {
			if (level.getBlockState(pos).is(Blocks.CRAFTER)) {
				level.setBlockAndUpdate(pos, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
			}
		}
		command(server, "setblock 0 %d 0 minecities:town_hall[facing=north]".formatted(Y));
		if (level.getBlockEntity(HALL) instanceof TownHallBlockEntity hall) {
			hall.setItem(0, new ItemStack(Items.COOKED_BEEF, 32));
			hall.setItem(1, new ItemStack(Items.BREAD, 32));
		}
		command(server, "gamemode spectator @p");
	}
}
