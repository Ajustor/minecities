package com.ajustor.minecities.gametest;

import com.ajustor.minecities.api.MineCitiesApi;
import com.ajustor.minecities.build.Blueprints;
import com.ajustor.minecities.build.BuildStyle;
import com.ajustor.minecities.build.Builds;
import com.ajustor.minecities.build.Construction;
import com.ajustor.minecities.registry.McItems;
import com.ajustor.minecities.town.House;
import com.ajustor.minecities.town.Town;
import com.ajustor.minecities.town.TownService;
import com.ajustor.minecities.town.Towns;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

import java.util.List;
import java.util.UUID;

import static com.ajustor.minecities.gametest.CityScenes.check;
import static com.ajustor.minecities.gametest.CityScenes.command;

/**
 * L'API des autres mods ({@link MineCitiesApi}) : une ville sans bâtisseur, une petite maison
 * commandée ; un autre mod (l'alchimie de FMAB) lit ce qui reste à poser, le pose et termine le
 * chantier. La maison est bâtie et déclarée, avec ses deux lits, sans qu'aucun citoyen y touche.
 *
 * <p>{@code ./gradlew runClientGameTest -PminecitiesGametest=api}
 */
public class ApiScenes implements Scene {
	private static final int Y = 100;
	private static final BlockPos HALL = new BlockPos(0, Y, 0);
	private static final BlockPos ORIGIN = new BlockPos(-14, Y, 6);
	private static final Identifier SMALL = Identifier.fromNamespaceAndPath("minecities", "house_1");

	@Override
	public String name() {
		return "api";
	}

	@Override
	public void play(Stage stage) {
		com.ajustor.minecities.town.Families.setMinimum(0);
		stage.command("time set 1000");
		stage.command("gamerule advance_time false");
		stage.command("gamerule spawn_mobs false");
		stage.waitTicks(20);
		stage.run(ApiScenes::ground);
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			TownService.found(level, HALL, player, new ItemStack(McItems.TOWN_HALL));
			Town town = town(server);
			return Builds.order(level, town, Blueprints.get(server, SMALL).orElseThrow(), BuildStyle.PLAINS, ORIGIN,
					Rotation.NONE).map(c -> "commande refusée : " + c.getString()).orElse(null);
		}));
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			player.teleportTo(ORIGIN.getX() + 3, Y, ORIGIN.getZ() + 3);
			UUID site = MineCitiesApi.site(player).orElse(null);
			if (site == null) {
				return "le joueur sur le chantier devrait le trouver";
			}
			List<StructureBlockInfo> left = MineCitiesApi.remaining(level, site);
			if (left.isEmpty()) {
				return "une maison commandée a des blocs à poser";
			}
			if (MineCitiesApi.finish(level, site, player)) {
				return "un chantier pas posé ne se termine pas";
			}
			for (StructureBlockInfo block : left) {
				if (!MineCitiesApi.place(level, site, block.pos(), player)) {
					return "le bloc " + block.state() + " en " + block.pos().toShortString() + " devrait se poser";
				}
			}
			if (!MineCitiesApi.remaining(level, site).isEmpty()) {
				return "tout est posé : il ne reste rien";
			}
			return MineCitiesApi.finish(level, site, player) ? null : "tout posé, le chantier devrait se terminer";
		}));
		check(stage.compute(server -> town(server).constructions().stream().allMatch(Construction::done) ? null
				: "le chantier devrait être fini"));
		check(stage.compute(server -> {
			int beds = town(server).houses().stream().filter(h -> h.plaque().equals(ORIGIN.offset(3, 2, 0)))
					.mapToInt(House::capacity).sum();
			return beds == 2 ? null : "la maison posée par l'API devrait être déclarée avec deux lits : "
					+ town(server).houses();
		}));
		stage.shot("api_house_built");
	}

	private static Town town(MinecraftServer server) {
		return Towns.get(server).byHall(server.overworld().dimension(), HALL).orElseThrow();
	}

	private static void ground(MinecraftServer server) {
		ServerLevel level = server.overworld();
		for (int x = -24; x <= 16; x++) {
			for (int z = -12; z <= 24; z++) {
				level.setBlockAndUpdate(new BlockPos(x, Y - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());
				for (int y = Y; y < Y + 10; y++) {
					level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
				}
			}
		}
		command(server, "setblock 0 %d 0 minecities:town_hall[facing=north]".formatted(Y));
		command(server, "gamemode spectator @p");
	}
}
