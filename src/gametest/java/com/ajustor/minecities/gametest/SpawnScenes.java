package com.ajustor.minecities.gametest;

import com.ajustor.minecities.registry.McItems;
import com.ajustor.minecities.town.TownService;
import com.ajustor.minecities.town.Towns;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import static com.ajustor.minecities.gametest.CityScenes.check;
import static com.ajustor.minecities.gametest.CityScenes.command;

/**
 * Les monstres n'apparaissent pas d'eux-mêmes sur le territoire d'une ville : deux caves noires, l'une
 * dans la ville, l'autre au-dehors ; le générateur du jeu, appelé autant de fois dans chacune, peuple la
 * seconde et laisse la première vide.
 *
 * <p>{@code ./gradlew runGameTest -PminecitiesGametest=spawns}
 */
public class SpawnScenes implements Scene {
	private static final int Y = 100;
	/** Loin du point d'apparition du monde (le jeu n'y fait rien apparaître à moins de 24 blocs). */
	private static final BlockPos HALL = new BlockPos(300, Y, 300);
	private static final BlockPos INSIDE = HALL.offset(20, 0, 0);
	private static final BlockPos OUTSIDE = HALL.offset(150, 0, 0);
	/** Le joueur, à plus de 24 blocs et moins de 128 de chacune (sinon rien n'apparaît, ou disparaît aussitôt). */
	private static final BlockPos WATCH = HALL.offset(85, 30, 0);

	@Override
	public String name() {
		return "spawns";
	}

	@Override
	public void play(Stage stage) {
		stage.command("forceload add %d %d %d %d".formatted(HALL.getX() - 16, HALL.getZ() - 16, OUTSIDE.getX() + 16,
				HALL.getZ() + 16));
		stage.command("difficulty normal");
		// Le monde des scènes est un vide où rien n'apparaît : des plaines autour des deux caves.
		for (BlockPos cave : new BlockPos[]{INSIDE, OUTSIDE}) {
			stage.command("fillbiome %d %d %d %d %d %d minecraft:plains".formatted(cave.getX() - 16, Y - 8,
					cave.getZ() - 16, cave.getX() + 16, Y + 16, cave.getZ() + 16));
		}
		stage.command("tp @p %d %d %d".formatted(WATCH.getX(), WATCH.getY(), WATCH.getZ()));
		stage.waitTicks(20);
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			for (BlockPos cave : new BlockPos[]{INSIDE, OUTSIDE}) {
				cave(level, cave);
			}
			level.setBlockAndUpdate(HALL.below(), Blocks.STONE.defaultBlockState());
			command(server, "setblock %d %d %d minecities:town_hall[facing=north]".formatted(HALL.getX(), Y, HALL.getZ()));
			TownService.found(level, HALL, server.getPlayerList().getPlayers().getFirst(), new ItemStack(McItems.TOWN_HALL));
			Towns towns = Towns.get(server);
			if (towns.at(level.dimension(), INSIDE).isEmpty() || towns.at(level.dimension(), OUTSIDE).isPresent()) {
				return "les caves ne sont pas où il faut : dedans " + towns.at(level.dimension(), INSIDE).isPresent()
						+ ", dehors " + towns.at(level.dimension(), OUTSIDE).isPresent();
			}
			return null;
		}));
		// Le temps que la lumière s'éteigne dans les caves.
		stage.waitTicks(60);
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			for (int i = 0; i < 400; i++) {
				NaturalSpawner.spawnCategoryForPosition(MobCategory.MONSTER, level, INSIDE);
				NaturalSpawner.spawnCategoryForPosition(MobCategory.MONSTER, level, OUTSIDE);
			}
			int inside = monsters(server, INSIDE);
			int outside = monsters(server, OUTSIDE);
			if (outside == 0) {
				net.minecraft.server.level.ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				return "rien n'est apparu au-dehors non plus : l'essai ne prouve rien (joueur " + p.blockPosition() + " "
						+ p.gameMode() + " dans " + level.players().size() + " ; lumière " + level.getMaxLocalRawBrightness(OUTSIDE)
						+ " ; biome " + level.getBiome(OUTSIDE).getRegisteredName() + " ; sol " + level.getBlockState(OUTSIDE.below()) + ")";
			}
			return inside > 0 ? inside + " monstres sont apparus dans la ville (" + outside + " au-dehors)" : null;
		}));
		stage.run(server -> {
			server.overworld().getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
					new AABB(OUTSIDE).inflate(16), m -> m instanceof Enemy).forEach(net.minecraft.world.entity.Entity::discard);
			command(server, "forceload remove all");
		});
	}

	private static int monsters(MinecraftServer server, BlockPos cave) {
		return server.overworld().getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
				new AABB(cave).inflate(12, 6, 12), m -> m instanceof Enemy).size();
	}

	/** Une cave de pierre 9 x 9, haute de 3, fermée et noire, sur un sol de pierre. */
	private static void cave(ServerLevel level, BlockPos center) {
		for (int x = -5; x <= 5; x++) {
			for (int z = -5; z <= 5; z++) {
				for (int y = -1; y <= 4; y++) {
					boolean shell = y == -1 || y == 4 || Math.abs(x) == 5 || Math.abs(z) == 5;
					level.setBlockAndUpdate(center.offset(x, y, z),
							(shell ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
			}
		}
	}
}
