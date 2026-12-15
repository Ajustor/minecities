package com.ajustor.minecities.compat;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;

import java.util.Optional;

/**
 * Hearthborn côté client, s'il est installé : le skin génétique d'un citoyen, sa coupe en 3D (et son accessoire, ses
 * oreilles de race) et sa grossesse (avec un joueur).
 */
public final class HearthbornClientCompat {
	/**
	 * Une version de Hearthborn sans ce que la ville appelle (trop ancienne, ou une API changée) : la compatibilité côté
	 * client s'éteint, une fois, et les citoyens retrouvent leurs peaux de la ville au lieu de faire planter le jeu.
	 */
	private static volatile boolean broken;

	private HearthbornClientCompat() {
	}

	private static boolean usable() {
		return HearthbornCompat.loaded() && !broken;
	}

	private static <T> T call(java.util.function.Supplier<T> action, T fallback) {
		if (!usable()) {
			return fallback;
		}
		try {
			return action.get();
		} catch (LinkageError e) {
			broken = true;
			org.slf4j.LoggerFactory.getLogger("minecities").warn(
					"Hearthborn : version incompatible, les citoyens gardent leurs peaux de la ville", e);
			return fallback;
		}
	}

	/** Le skin composé de son génome (64 x 64, format joueur), ou rien. */
	public static Optional<Identifier> skin(LivingEntity entity) {
		return call(() -> Api.skin(entity), Optional.empty());
	}

	/** La couche de Hearthborn qui dessine la coupe en 3D d'un citoyen, à ajouter s'il est installé. */
	public static void addLayer(com.ajustor.minecities.client.render.CitizenRenderer renderer) {
		call(() -> {
			Api.addLayer(renderer);
			return null;
		}, null);
	}

	/** Ce que cette couche dessinera du citoyen ; {@code hatted} : son couvre-chef de métier cache ses cheveux. */
	public static void extract(LivingEntity entity, net.minecraft.client.renderer.entity.state.EntityRenderState state,
			boolean hatted) {
		call(() -> {
			Api.extract(entity, state, hatted);
			return null;
		}, null);
	}

	/** Où en est une grossesse de Hearthborn (de 0 à 1), 0 sans. */
	public static float pregnancy(LivingEntity entity) {
		return call(() -> Api.pregnancy(entity), 0f);
	}

	/** Le volume de la poitrine de son apparence (de 0 à 1), 0 sans Hearthborn. */
	public static float chest(LivingEntity entity) {
		return call(() -> Api.chest(entity), 0f);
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

		static float chest(LivingEntity entity) {
			return (float) com.ajustor.hearthborn.api.HearthbornApi.get().appearance(entity).chest();
		}

		static float pregnancy(LivingEntity entity) {
			int day = com.ajustor.hearthborn.api.HearthbornApi.get().pregnancyDay(entity);
			return day <= 0 ? 0 : Math.min(1, day / 9f);
		}
	}
}
