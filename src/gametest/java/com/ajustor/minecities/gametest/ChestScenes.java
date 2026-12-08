package com.ajustor.minecities.gametest;

import com.ajustor.minecities.compat.CreateCompat;
import com.ajustor.minecities.registry.McItems;
import com.ajustor.minecities.town.Families;
import com.ajustor.minecities.town.House;
import com.ajustor.minecities.town.Job;
import com.ajustor.minecities.town.Stock;
import com.ajustor.minecities.town.Storage;
import com.ajustor.minecities.town.Town;
import com.ajustor.minecities.town.TownService;
import com.ajustor.minecities.town.Towns;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.ajustor.minecities.gametest.CityScenes.check;
import static com.ajustor.minecities.gametest.CityScenes.command;
import static com.ajustor.minecities.gametest.CityScenes.waitOrExplain;

/**
 * Les coffres d'un atelier : chaque sorte de coffre, à chaque place (empilé, dans le mur, au plafond,
 * double) est relevée avec le bâtiment, et l'artisan va y chercher sa matière.
 *
 * <p>{@code ./gradlew runGameTest -PminecitiesGametest=chests}
 */
public class ChestScenes implements Scene {
	private static final int Y = 100;
	private static final BlockPos HALL = new BlockPos(0, Y, 0);
	private static final BlockPos PLAQUE = new BlockPos(5, Y + 1, 4);
	/** Les coffres de l'atelier (intérieur [4, 8] x [Y, Y + 2] x [4, 8]), et la commande qui les pose. */
	private static final Map<BlockPos, String> CHESTS = new LinkedHashMap<>();

	static {
		CHESTS.put(new BlockPos(8, Y, 5), "chest[facing=west]");
		CHESTS.put(new BlockPos(8, Y + 1, 5), "chest[facing=west]");
		CHESTS.put(new BlockPos(4, Y, 5), "trapped_chest[facing=east]");
		CHESTS.put(new BlockPos(4, Y, 6), "copper_chest[facing=east]");
		CHESTS.put(new BlockPos(8, Y, 6), "barrel[facing=up]");
		CHESTS.put(new BlockPos(5, Y, 6), "chest[facing=north,type=right]");
		CHESTS.put(new BlockPos(6, Y, 6), "chest[facing=north,type=left]");
		CHESTS.put(new BlockPos(5, Y + 2, 8), "chest[facing=north]");
		// Dans le mur ouest, ouvert vers l'intérieur.
		CHESTS.put(new BlockPos(3, Y + 1, 5), "chest[facing=east]");
	}

	private static final BlockPos WALL_CHEST = new BlockPos(3, Y + 1, 5);
	private static final BlockPos SHULKER = new BlockPos(7, Y, 5);
	private static final BlockPos LATE = new BlockPos(7, Y + 1, 8);
	/** Un entonnoir : il a des cases, mais ce n'est pas une réserve. */
	private static final BlockPos HOPPER = new BlockPos(7, Y, 6);
	/** Le tonneau (8, Y, 6), avec de l'eau dehors à côté : le poste du pêcheur, et une réserve. */
	private static final BlockPos BARREL = new BlockPos(8, Y, 6);
	private static final BlockPos WATER = new BlockPos(11, Y - 1, 6);
	/** Un coffre-fort de Create, avec Create. */
	private static final BlockPos VAULT = new BlockPos(7, Y, 7);

	@Override
	public String name() {
		return "chests";
	}

	@Override
	public void play(Stage stage) {
		Families.setMinimum(0);
		stage.command("time set 1000");
		stage.command("gamerule advance_time false");
		stage.command("gamerule spawn_mobs false");
		stage.command("weather clear");
		stage.waitTicks(20);
		stage.run(server -> {
			CityScenes.build(server);
			command(server, "setblock 4 %d 4 minecraft:stonecutter".formatted(Y));
			command(server, "setblock %d %d %d minecraft:shulker_box".formatted(SHULKER.getX(), SHULKER.getY(),
					SHULKER.getZ()));
			CHESTS.forEach((pos, block) -> command(server, "setblock %d %d %d minecraft:%s".formatted(pos.getX(),
					pos.getY(), pos.getZ(), block)));
			command(server, "setblock %d %d %d minecraft:hopper".formatted(HOPPER.getX(), HOPPER.getY(), HOPPER.getZ()));
			command(server, "setblock %d %d %d minecraft:water".formatted(WATER.getX(), WATER.getY(), WATER.getZ()));
			if (CreateCompat.loaded()) {
				command(server, "setblock %d %d %d create:item_vault".formatted(VAULT.getX(), VAULT.getY(), VAULT.getZ()));
			}
		});

		// Le bâtiment relevé : tous ses coffres en sont, et un maçon y travaille.
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			ServerPlayer mayor = server.getPlayerList().getPlayers().getFirst();
			TownService.found(level, HALL, mayor, new ItemStack(McItems.TOWN_HALL));
			Town town = town(server);
			TownService.declareHouse(level, PLAQUE, mayor);
			TownService.immigrate(level, town);
			TownService.immigrate(level, town);
			Optional<House> house = town.house(PLAQUE);
			if (house.isEmpty()) {
				return "l'atelier n'est pas déclaré : " + town.houses();
			}
			List<String> wrong = new ArrayList<>();
			for (BlockPos chest : CHESTS.keySet()) {
				if (!house.get().containers().contains(chest)) {
					wrong.add(CHESTS.get(chest) + " en " + chest.toShortString());
				}
			}
			if (!house.get().containers().contains(SHULKER)) {
				wrong.add("boîte de shulker");
			}
			if (house.get().containers().contains(HOPPER)) {
				wrong.add("l'entonnoir compte comme une réserve");
			}
			if (house.get().workstations().stream().noneMatch(w -> w.pos().equals(BARREL) && w.job() == Job.FISHERMAN)) {
				wrong.add("le tonneau n'est pas le poste du pêcheur : " + house.get().workstations());
			}
			if (CreateCompat.loaded() && !house.get().containers().contains(VAULT)) {
				wrong.add("coffre-fort de Create");
			}
			return wrong.isEmpty() ? null : "coffres oubliés : " + wrong + " ; relevés : " + house.get().containers();
		}));
		waitOrExplain(stage, server -> town(server).workers(Job.MASON) == 1, 200, "pas de maçon");

		// La matière seulement dans le coffre du mur : il va l'y chercher.
		stage.run(server -> {
			if (server.overworld().getBlockEntity(WALL_CHEST) instanceof Container chest) {
				chest.setItem(0, new ItemStack(Items.ANDESITE, 4));
			}
		});
		waitOrExplain(stage, server -> server.overworld().getBlockEntity(WALL_CHEST) instanceof Container c
				&& Stock.count(c, s -> s.is(Items.ANDESITE)) == 0, 2400, "le maçon n'a pas pris l'andésite du mur");

		// Avec Create : la matière dans le coffre-fort, il va l'y chercher.
		if (CreateCompat.loaded()) {
			check(stage.compute(server -> {
				Optional<Container> vault = Storage.container(server.overworld(), VAULT);
				if (vault.isEmpty()) {
					return "le coffre-fort n'a pas de cases";
				}
				return Stock.insert(vault.get(), new ItemStack(Items.ANDESITE, 4)).isEmpty() ? null
						: "le coffre-fort n'a pas pris l'andésite";
			}));
			waitOrExplain(stage, server -> Storage.container(server.overworld(), VAULT)
					.map(c -> Stock.count(c, s -> s.is(Items.ANDESITE)) == 0).orElse(false), 2400,
					"le maçon n'a pas pris l'andésite du coffre-fort");
		}

		// Un coffre posé après coup (comme par un joueur) : le bâtiment est relevé aussitôt.
		check(stage.compute(server -> {
			command(server, "setblock %d %d %d minecraft:chest[facing=north]".formatted(LATE.getX(), LATE.getY(),
					LATE.getZ()));
			TownService.blockPlaced(server.overworld(), LATE);
			return town(server).house(PLAQUE).map(h -> h.containers().contains(LATE)).orElse(false) ? null
					: "le coffre posé après coup n'est pas relevé : " + town(server).house(PLAQUE).map(House::containers);
		}));
	}

	private static Town town(MinecraftServer server) {
		return Towns.get(server).byHall(server.overworld().dimension(), HALL).orElse(null);
	}
}
