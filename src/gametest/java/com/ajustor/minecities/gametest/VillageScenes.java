package com.ajustor.minecities.gametest;

import com.ajustor.minecities.block.TownHallBlockEntity;
import com.ajustor.minecities.registry.McItems;
import com.ajustor.minecities.town.Families;
import com.ajustor.minecities.town.House;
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

import static com.ajustor.minecities.gametest.CityScenes.command;
import static com.ajustor.minecities.gametest.CityScenes.hideGui;
import static com.ajustor.minecities.gametest.CityScenes.waitOrExplain;

/**
 * Un village vanilla repris par une ville : une maison de deux lits sans plaque, et deux villageois
 * sans métier. La ville les recense, reprend leur maison (sans y loger de citoyen tant qu'ils y
 * dorment), puis l'un d'eux devient citoyen. Cinq villageois à métier arrivent ensuite : ils comptent
 * dans la population, mais les fondateurs viennent quand même jusqu'à cinq citoyens.
 *
 * <p>{@code ./gradlew runClientGameTest -PminecitiesGametest=village}
 */
public class VillageScenes implements Scene {
	private static final int Y = 100;
	private static final BlockPos HALL = new BlockPos(0, Y, 0);

	@Override
	public String name() {
		return "village";
	}

	@Override
	public void play(Stage stage) {
		// Cette scène compte ses citoyens : pas de nouveaux venus pour atteindre le minimum.
		Families.setMinimum(0);
		stage.command("time set 1000");
		stage.command("gamerule advance_time false");
		stage.command("gamerule spawn_mobs false");
		stage.command("weather clear");
		stage.waitTicks(20);
		stage.run(VillageScenes::build);
		stage.client(mc -> {
			hideGui(mc, true);
			mc.options.setCameraType(CameraType.FIRST_PERSON);
		});
		// Les villageois prennent leurs lits (mémoire HOME) avant que la ville ne soit fondée.
		stage.waitTicks(400);
		stage.run(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			TownService.found(server.overworld(), HALL, player, new ItemStack(McItems.TOWN_HALL));
		});
		waitOrExplain(stage, server -> town(server).houses().stream().anyMatch(House::village), 1200,
				"la maison du village n'a pas été reprise", server -> "bâtiments " + town(server).houses()
						+ ", villageois " + town(server).villagers() + ".");
		stage.look(-2, Y + 7, -6, 6, Y, 6);
		stage.waitTicks(20);
		stage.shot("village_0_adopted");
		waitOrExplain(stage, server -> town(server).citizens() >= 1, 3600, "aucun villageois n'est devenu citoyen",
				server -> "villageois " + town(server).villagers() + ", citoyens " + town(server).citizens() + ".");
		stage.waitTicks(40);
		stage.shot("village_1_naturalized");

		// Cinq villageois à métier (qui ne deviennent jamais citoyens) remplissent le village : les
		// fondateurs viennent quand même, jusqu'au minimum de citoyens.
		// Avec eux, le village passe le seuil des raids : pas de pillards pendant la scène.
		boolean raids = com.ajustor.minecities.McConfig.get().raids;
		com.ajustor.minecities.McConfig.get().raids = false;
		for (int i = 0; i < 5; i++) {
			stage.command(("summon minecraft:villager %d %d -8 {NoAI:1b,Xp:10,VillagerData:{profession:"
					+ "\"minecraft:farmer\",level:2,type:\"minecraft:plains\"}}").formatted(-6 + i * 3, Y));
		}
		stage.run(server -> Families.setMinimum(Families.MINIMUM));
		waitOrExplain(stage, server -> town(server).citizens() >= Families.MINIMUM, 4800,
				"les fondateurs ne viennent pas dans un village de villageois à métier",
				server -> "villageois " + town(server).villagers() + ", citoyens " + town(server).citizens() + ".");
		stage.run(server -> Families.setMinimum(0));
		com.ajustor.minecities.McConfig.get().raids = raids;
	}

	private static Town town(MinecraftServer server) {
		return Towns.get(server).byHall(server.overworld().dimension(), HALL).orElseThrow();
	}

	private static void build(MinecraftServer server) {
		ServerLevel level = server.overworld();
		for (int x = -16; x <= 16; x++) {
			for (int z = -16; z <= 16; z++) {
				level.setBlockAndUpdate(new BlockPos(x, Y - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());
				for (int y = Y; y < Y + 8; y++) {
					level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
				}
			}
		}
		// Une maison de village : deux lits, une porte, pas de plaque.
		WorkScenes.room(level, 4, 4, 8, 8, 6);
		for (int x : new int[]{4, 8}) {
			command(server, "setblock %d %d 7 minecraft:white_bed[facing=south,part=foot]".formatted(x, Y));
			command(server, "setblock %d %d 8 minecraft:white_bed[facing=south,part=head]".formatted(x, Y));
		}
		command(server, "setblock 0 %d 0 minecities:town_hall[facing=north]".formatted(Y));
		if (level.getBlockEntity(HALL) instanceof TownHallBlockEntity hall) {
			hall.setItem(0, new ItemStack(Items.BREAD, 16));
		}
		command(server, "summon minecraft:villager 6 %d 6".formatted(Y));
		command(server, "summon minecraft:villager 5 %d 5".formatted(Y));
		command(server, "time set 13000");
		command(server, "gamemode spectator @p");
	}
}
