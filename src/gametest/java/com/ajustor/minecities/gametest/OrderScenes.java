package com.ajustor.minecities.gametest;

import com.ajustor.minecities.block.TownHallBlockEntity;
import com.ajustor.minecities.network.StationNetwork;
import com.ajustor.minecities.network.StationSnapshot;
import com.ajustor.minecities.registry.McBlocks;
import com.ajustor.minecities.registry.McItems;
import com.ajustor.minecities.town.Families;
import com.ajustor.minecities.town.House;
import com.ajustor.minecities.town.Job;
import com.ajustor.minecities.town.Stock;
import com.ajustor.minecities.town.Town;
import com.ajustor.minecities.town.TownService;
import com.ajustor.minecities.town.TownTier;
import com.ajustor.minecities.town.Towns;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.ajustor.minecities.gametest.CityScenes.check;
import static com.ajustor.minecities.gametest.CityScenes.waitOrExplain;

/**
 * Les commandes : le maire commande au maçon une fournée de pierre taillée, alors que le grenier en a
 * déjà assez ; le poste dit ce qui manque, le maçon la fait dès que la pierre arrive, elle attend le
 * maire (pas au grenier), et il la retire au poste.
 *
 * <p>{@code ./gradlew :26.2:runGameTest -PminecitiesGametest=orders}
 */
public class OrderScenes implements Scene {
	private static final int Y = 100;
	private static final BlockPos HALL = new BlockPos(0, Y, 0);
	private static final BlockPos PLAQUE = new BlockPos(5, Y + 1, 4);

	@Override
	public String name() {
		return "orders";
	}

	@Override
	public void play(Stage stage) {
		Families.setMinimum(0);
		stage.command("time set 1000");
		stage.command("gamerule advance_time false");
		stage.command("gamerule spawn_mobs false");
		stage.command("weather clear");
		stage.waitTicks(20);
		stage.run(CityScenes::build);

		// Une ville, une maison avec le poste du maçon ; le grenier a déjà toute la pierre taillée qu'il lui faut.
		BlockPos station = stage.compute(server -> {
			ServerLevel level = server.overworld();
			ServerPlayer mayor = mayor(server);
			mayor.getInventory().clearContent();
			TownService.found(level, HALL, mayor, new ItemStack(McItems.TOWN_HALL));
			Town town = town(server);
			town.forceTier(Optional.of(TownTier.TOWN));
			TownService.retier(level, town);
			// Une ville minière : le poste du maçon dit qu'il travaille plus vite.
			town.specialize(com.ajustor.minecities.town.Specialty.MINING, level.getGameTime());
			TownService.declareHouse(level, PLAQUE, mayor);
			House house = town.house(PLAQUE).orElseThrow();
			BlockPos spot = null;
			for (BlockPos pos : BlockPos.betweenClosed(house.min().orElseThrow().offset(1, 1, 1),
					house.max().orElseThrow().offset(-1, -1, -1))) {
				if (level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).isSolid()
						&& level.getBlockState(pos.above()).isAir()
						&& house.beds().stream().noneMatch(b -> b.distManhattan(pos) < 2) && !pos.equals(PLAQUE)) {
					spot = pos.immutable();
					break;
				}
			}
			level.setBlockAndUpdate(spot, McBlocks.STATIONS.get(Job.MASON).defaultBlockState());
			TownService.declareHouse(level, PLAQUE, mayor);
			TownService.immigrate(level, town);
			if (level.getBlockEntity(HALL) instanceof TownHallBlockEntity hall) {
				Stock.insert(hall, new ItemStack(Items.STONE_BRICKS, 64));
			}
			return spot;
		});
		waitOrExplain(stage, server -> town(server).workers(Job.MASON) == 1, 600, "pas de maçon");

		// Le maire commande une fournée de pierre taillée (le troisième ouvrage du maçon).
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			ServerPlayer mayor = mayor(server);
			StationSnapshot before = StationNetwork.snapshot(level, station, mayor).orElseThrow();
			if (!before.pace().equals("faster")) {
				return "la spécialité minière ne presse pas le maçon : " + before.specialty() + ", " + before.pace();
			}
			if (before.menu().size() != 3 || !before.menu().get(2).is(Items.STONE_BRICKS)) {
				return "le menu du maçon : " + before.menu();
			}
			StationNetwork.order(level, mayor, station, "order", new UUID(0, 2));
			StationSnapshot after = StationNetwork.snapshot(level, station, mayor).orElseThrow();
			if (after.orders().size() != 1) {
				return "pas de commande : " + after.orders();
			}
			// Pas de pierre aux réserves : le poste dit ce qui manque.
			List<StationSnapshot.Shortage> missing = after.orders().getFirst().missing();
			return missing.size() == 1 && missing.getFirst().item() == Items.COBBLESTONE ? null
					: "ce qui manque à la commande : " + missing;
		}));

		showStation(stage, station, "orders_1_pending");

		// La pierre arrive au grenier : le maçon sert la commande, malgré les 64 du grenier.
		stage.run(server -> {
			if (server.overworld().getBlockEntity(HALL) instanceof TownHallBlockEntity hall) {
				Stock.insert(hall, new ItemStack(Items.COBBLESTONE, 8));
			}
		});
		waitOrExplain(stage, server -> !town(server).orders().ready(mayor(server).getUUID()).isEmpty(), 2400,
				"le maçon n'a pas servi la commande",
				server -> "commandes " + town(server).orders().of(mayor(server).getUUID()));
		check(stage.compute(server -> {
			Town town = town(server);
			UUID mayor = mayor(server).getUUID();
			java.util.Map<net.minecraft.world.item.Item, Integer> ready = town.orders().ready(mayor);
			if (!ready.equals(java.util.Map.of(Items.STONE_BRICKS, 1))) {
				return "ce qui attend le maire : " + ready;
			}
			if (!town.orders().of(mayor).isEmpty()) {
				return "la commande est encore en cours";
			}
			// Le maçon ne refait pas de pierre taillée pour le grenier, qui en a assez.
			return server.overworld().getBlockEntity(HALL) instanceof TownHallBlockEntity hall
					&& Stock.count(hall, s -> s.is(Items.STONE_BRICKS)) == 64 ? null
					: "la pierre taillée est allée au grenier";
		}));

		showStation(stage, station, "orders_2_ready");

		// Le maire la retire au poste.
		check(stage.compute(server -> {
			ServerPlayer mayor = mayor(server);
			StationNetwork.order(server.overworld(), mayor, station, "withdraw", new UUID(0, 0));
			if (!town(server).orders().ready(mayor.getUUID()).isEmpty()) {
				return "rien n'a été retiré";
			}
			return mayor.getInventory().countItem(Items.STONE_BRICKS) == 1 ? null
					: "le maire n'a pas sa pierre taillée";
		}));
	}

	/** L'écran du poste, tel que le maire le voit (capture dans le vrai jeu seulement). */
	private static void showStation(Stage stage, BlockPos station, String shot) {
		StationSnapshot snapshot = stage.compute(server -> StationNetwork.snapshot(server.overworld(), station,
				mayor(server)).orElseThrow());
		stage.client(mc -> {
			CityScenes.hideGui(mc, false);
			mc.gui.setScreen(new com.ajustor.minecities.client.screen.StationScreen(snapshot));
		});
		stage.waitTicks(3);
		stage.shot(shot);
		stage.client(mc -> {
			mc.gui.setScreen(null);
			CityScenes.hideGui(mc, true);
		});
	}

	private static ServerPlayer mayor(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static Town town(MinecraftServer server) {
		return Towns.get(server).byHall(server.overworld().dimension(), HALL).orElse(null);
	}
}
