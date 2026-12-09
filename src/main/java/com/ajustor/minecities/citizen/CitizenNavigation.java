package com.ajustor.minecities.citizen;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/**
 * Le chemin d'un citoyen : celui d'un villageois, sauf qu'un buisson de baies se traverse (les buissons ne
 * l'engluent ni ne le griffent, voir {@link CitizenEntity#makeStuckInBlock}) ; le fermier va ainsi cueillir
 * ceux du milieu d'un champ. Les cactus et les autres dangers restent à éviter.
 */
class CitizenNavigation extends GroundPathNavigation {
	CitizenNavigation(Mob mob, Level level) {
		super(mob, level);
	}

	@Override
	protected PathFinder createPathFinder(int maxVisitedNodes) {
		nodeEvaluator = new Walker();
		return new PathFinder(nodeEvaluator, maxVisitedNodes);
	}

	/**
	 * Un buisson de baies reste « blessant » (le citoyen, qui n'y craint rien, y a un malus nul, voir
	 * {@link CitizenEntity}) ; tout le reste de blessant (cactus, rose de Wither…) devient infranchissable,
	 * comme pour tout un chacun.
	 */
	private static final class Walker extends WalkNodeEvaluator {
		@Override
		public PathType getPathType(PathfindingContext context, int x, int y, int z) {
			PathType type = super.getPathType(context, x, y, z);
			// La case du buisson, et celle du dessus (qui « repose » sur lui) : le reste de blessant est fermé.
			if (type == PathType.DAMAGING && !context.getBlockState(new BlockPos(x, y, z)).is(Blocks.SWEET_BERRY_BUSH)
					&& !context.getBlockState(new BlockPos(x, y - 1, z)).is(Blocks.SWEET_BERRY_BUSH)) {
				return PathType.BLOCKED;
			}
			return type;
		}
	}
}
