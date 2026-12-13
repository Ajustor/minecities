package com.ajustor.minecities.compat;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;

import java.util.Optional;

/** Hearthborn côté client, s'il est installé : le skin génétique d'un citoyen et sa grossesse (avec un joueur). */
public final class HearthbornClientCompat {
	private HearthbornClientCompat() {
	}

	/** Le skin composé de son génome (64 x 64, format joueur), ou rien. */
	public static Optional<Identifier> skin(LivingEntity entity) {
		return HearthbornCompat.loaded() ? Api.skin(entity) : Optional.empty();
	}

	/** Où en est une grossesse de Hearthborn (de 0 à 1), 0 sans. */
	public static float pregnancy(LivingEntity entity) {
		return HearthbornCompat.loaded() ? Api.pregnancy(entity) : 0;
	}

	private static final class Api {
		static Optional<Identifier> skin(LivingEntity entity) {
			return com.ajustor.hearthborn.client.api.HearthbornClientApi.skin(entity);
		}

		static float pregnancy(LivingEntity entity) {
			int day = com.ajustor.hearthborn.api.HearthbornApi.get().pregnancyDay(entity);
			return day <= 0 ? 0 : Math.min(1, day / 9f);
		}
	}
}
