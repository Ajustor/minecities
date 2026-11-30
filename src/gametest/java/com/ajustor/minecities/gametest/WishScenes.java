package com.ajustor.minecities.gametest;

import com.ajustor.minecities.block.TownHallBlockEntity;
import com.ajustor.minecities.citizen.CitizenEntity;
import com.ajustor.minecities.citizen.Happiness;
import com.ajustor.minecities.registry.McItems;
import com.ajustor.minecities.town.Families;
import com.ajustor.minecities.town.Resident;
import com.ajustor.minecities.town.Stock;
import com.ajustor.minecities.town.Town;
import com.ajustor.minecities.town.TownService;
import com.ajustor.minecities.town.Towns;
import com.ajustor.minecities.town.Wish;
import com.ajustor.minecities.town.Wishes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.Optional;

import static com.ajustor.minecities.gametest.CityScenes.check;
import static com.ajustor.minecities.gametest.CityScenes.citizens;
import static com.ajustor.minecities.gametest.CityScenes.command;
import static com.ajustor.minecities.gametest.CityScenes.waitOrExplain;

/**
 * Les souhaits : un citoyen souhaite un gâteau ; le joueur le lui tend, le citoyen le prend (sans le
 * manger, même affamé), s'en réjouit un jour et donne des émeraudes du grenier. Un souhait passé de
 * trois jours s'éteint.
 *
 * <p>{@code ./gradlew :26.2:runGameTest -PminecitiesGametest=wishes}
 */
public class WishScenes implements Scene {
	private static final int Y = 100;
	private static final BlockPos HALL = new BlockPos(0, Y, 0);

	@Override
	public String name() {
		return "wishes";
	}

	@Override
	public void play(Stage stage) {
		Families.setMinimum(0);
		stage.command("time set 1000");
		stage.command("gamerule advance_time false");
		stage.command("gamerule spawn_mobs false");
		stage.waitTicks(20);

		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			for (int x = -12; x <= 12; x++) {
				for (int z = -12; z <= 12; z++) {
					level.setBlockAndUpdate(new BlockPos(x, Y - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());
				}
			}
			command(server, "setblock 0 %d 0 minecities:town_hall[facing=north]".formatted(Y));
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			TownService.found(level, HALL, player, new ItemStack(McItems.TOWN_HALL));
			Town town = town(server);
			TownService.immigrate(level, town);
			if (level.getBlockEntity(HALL) instanceof TownHallBlockEntity hall) {
				Stock.insert(hall, new ItemStack(Items.EMERALD, 10));
			}
			return town.citizens() == 1 ? null : "pas de citoyen : " + town.citizens();
		}));
		waitOrExplain(stage, server -> citizens(server).size() == 1, 200, "le citoyen n'est pas là");

		// Il souhaite un gâteau ; le joueur le lui tend, et il a faim : le souhait passe avant le repas.
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			Town town = town(server);
			CitizenEntity citizen = citizens(server).getFirst();
			long now = level.getGameTime();
			Wishes.wish(town, citizen, new Wish("minecraft:cake", now + Wish.LIFETIME));
			if (town.resident(citizen.getUUID()).flatMap(Resident::wish).isEmpty()) {
				return "pas de souhait";
			}
			citizen.setHunger(4);
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			player.getInventory().clearContent();
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CAKE, 2));
			citizen.interact(player, InteractionHand.MAIN_HAND, citizen.position());
			Resident r = town.resident(citizen.getUUID()).orElseThrow();
			int emeralds = player.getInventory().countItem(Items.EMERALD);
			int left = level.getBlockEntity(HALL) instanceof TownHallBlockEntity hall
					? Stock.count(hall, s -> s.is(Items.EMERALD)) : -1;
			if (r.wish().isPresent() || r.wishGranted() <= now) {
				return "souhait non exaucé : " + r;
			}
			if (emeralds < 1 || emeralds > 3 || emeralds + left != 10) {
				return "récompense : " + emeralds + " émeraude(s), " + left + " au grenier";
			}
			if (!player.hasInfiniteMaterials() && player.getMainHandItem().getCount() != 1) {
				return "le gâteau n'a pas été pris : " + player.getMainHandItem();
			}
			return null;
		}));
		waitOrExplain(stage, server -> citizens(server).getFirst().moodDetail().factors()
				.contains(new Happiness.Factor("wish_granted", 2)), 400, "le souhait exaucé ne réjouit pas");

		// Un souhait oublié s'éteint au bout de trois jours.
		check(stage.compute(server -> {
			Town town = town(server);
			CitizenEntity citizen = citizens(server).getFirst();
			town.updateResident(citizen.getUUID(), r -> r.wishing(Optional.of(new Wish("minecraft:apple",
					server.overworld().getGameTime()))));
			return null;
		}));
		waitOrExplain(stage, server -> town(server).residents().values().stream().allMatch(r -> r.wish().isEmpty()),
				200, "le souhait passé ne s'éteint pas");
	}

	private static Town town(MinecraftServer server) {
		return Towns.get(server).byHall(server.overworld().dimension(), HALL).orElseThrow();
	}
}
