package com.ajustor.minecities.compat;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;

import java.util.Optional;

/**
 * Hearthborn côté client, s'il est installé : le skin génétique d'un citoyen, sa coupe en 3D (et son accessoire, ses
 * oreilles de race) et sa grossesse (avec un joueur).
 */
public final class HearthbornClientCompat {
	private HearthbornClientCompat() {
	}

	/** Le skin composé de son génome (64 x 64, format joueur), ou rien. */
	public static Optional<Identifier> skin(LivingEntity entity) {
		return HearthbornCompat.loaded() ? Api.skin(entity) : Optional.empty();
	}

	/** La couche de Hearthborn qui dessine la coupe en 3D d'un citoyen, à ajouter s'il est installé. */
	public static void addLayer(com.ajustor.minecities.client.render.CitizenRenderer renderer) {
		if (HearthbornCompat.loaded()) {
			Api.addLayer(renderer);
		}
	}

	/** Ce que cette couche dessinera du citoyen ; {@code hatted} : son couvre-chef de métier cache ses cheveux. */
	public static void extract(LivingEntity entity, net.minecraft.client.renderer.entity.state.EntityRenderState state,
			boolean hatted) {
		if (HearthbornCompat.loaded()) {
			Api.extract(entity, state, hatted);
		}
	}

	/** Où en est une grossesse de Hearthborn (de 0 à 1), 0 sans. */
	public static float pregnancy(LivingEntity entity) {
		return HearthbornCompat.loaded() ? Api.pregnancy(entity) : 0;
	}

	private static final class Api {
		static Optional<Identifier> skin(LivingEntity entity) {
			return com.ajustor.hearthborn.client.api.HearthbornClientApi.skin(entity);
		}

		static void addLayer(com.ajustor.minecities.client.render.CitizenRenderer renderer) {
			renderer.addHearthbornLayer(com.ajustor.hearthborn.client.api.HearthbornClientApi.humanLayer(renderer));
		}

		static void extract(LivingEntity entity, net.minecraft.client.renderer.entity.state.EntityRenderState state,
				boolean hatted) {
			com.ajustor.hearthborn.client.api.HearthbornClientApi.extractHuman(entity, state, hatted);
		}

		static float pregnancy(LivingEntity entity) {
			int day = com.ajustor.hearthborn.api.HearthbornApi.get().pregnancyDay(entity);
			return day <= 0 ? 0 : Math.min(1, day / 9f);
		}
	}
}
