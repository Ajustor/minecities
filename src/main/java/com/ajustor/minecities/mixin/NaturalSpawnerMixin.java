package com.ajustor.minecities.mixin;

import com.ajustor.minecities.McConfig;
import com.ajustor.minecities.town.Towns;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Sur le territoire d'une ville, les monstres n'apparaissent pas d'eux-mêmes (dans les maisons, les
 * ateliers, les rues mal éclairées) : ils viennent de dehors. Les raids, les géniteurs et les commandes
 * ne passent pas par là. Réglable : {@code no_monster_spawns_in_towns}.
 */
@Mixin(NaturalSpawner.class)
public abstract class NaturalSpawnerMixin {
	@Inject(method = "isValidSpawnPostitionForType", at = @At("HEAD"), cancellable = true)
	private static void minecities$noMonstersInTowns(ServerLevel level, MobCategory category, StructureManager structures,
			ChunkGenerator generator, MobSpawnSettings.SpawnerData data, BlockPos.MutableBlockPos pos, double distance,
			CallbackInfoReturnable<Boolean> cir) {
		if (category == MobCategory.MONSTER && McConfig.get().noMonsterSpawnsInTowns
				&& Towns.get(level.getServer()).at(level.dimension(), pos).isPresent()) {
			cir.setReturnValue(false);
		}
	}
}
