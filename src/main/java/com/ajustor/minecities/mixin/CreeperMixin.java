package com.ajustor.minecities.mixin;

import com.ajustor.minecities.town.Towns;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.monster.Creeper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sur le territoire d'une ville, un creeper siffle mais n'explose pas : il se dégonfle. */
@Mixin(Creeper.class)
public abstract class CreeperMixin {
	@Shadow
	private int swell;

	@Inject(method = "explodeCreeper", at = @At("HEAD"), cancellable = true)
	private void minecities$spareTowns(CallbackInfo ci) {
		Creeper creeper = (Creeper) (Object) this;
		if (creeper.level() instanceof ServerLevel level
				&& Towns.get(level.getServer()).at(level.dimension(), creeper.blockPosition()).isPresent()) {
			swell = 0;
			creeper.setSwellDir(-1);
			ci.cancel();
		}
	}
}
