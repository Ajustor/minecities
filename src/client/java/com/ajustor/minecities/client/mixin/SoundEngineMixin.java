package com.ajustor.minecities.client.mixin;

import com.ajustor.minecities.client.config.ClientConfig;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Les villageois réduits au silence, si le joueur l'a choisi dans les réglages du mod. */
@Mixin(SoundEngine.class)
abstract class SoundEngineMixin {
	@Inject(method = "play", at = @At("HEAD"), cancellable = true)
	private void minecities$muteVillagers(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
		if (ClientConfig.get().muteVillagers() && sound.getIdentifier().getNamespace().equals("minecraft")
				&& sound.getIdentifier().getPath().startsWith("entity.villager.")) {
			cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
		}
	}
}
