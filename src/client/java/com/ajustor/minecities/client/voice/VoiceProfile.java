package com.ajustor.minecities.client.voice;

import java.util.UUID;

/**
 * La voix d'un citoyen : toujours la même pour lui, tirée de son identifiant. Hauteur et débit sont des
 * écarts en pour cent autour de la voix du système ; un enfant parle plus haut et un peu plus vite.
 * N'utilise pas Minecraft : se teste seul.
 *
 * @param seed   de quoi choisir, toujours de la même façon, une voix parmi celles qui conviennent
 * @param pitch  hauteur, en pour cent (+30 : bien plus aigu)
 * @param rate   débit, en pour cent (+10 : un peu plus vite)
 * @param gender la voix qu'on préfère, quand le système en a une de chaque
 */
public record VoiceProfile(long seed, int pitch, int rate, Gender gender) {
	/** La voix préférée : de femme, d'homme, ou n'importe laquelle. */
	public enum Gender {
		ANY, FEMALE, MALE
	}

	public static VoiceProfile of(UUID id, boolean child, Gender gender) {
		long seed = id.getMostSignificantBits() ^ id.getLeastSignificantBits();
		// Deux tirages indépendants, pris dans des bits différents de l'identifiant.
		int pitch = (int) Math.floorMod(seed, 25L) - 12;
		int rate = (int) Math.floorMod(seed >>> 17, 21L) - 8;
		if (child) {
			pitch = 30 + Math.floorMod(pitch, 16);
			rate += 6;
		}
		return new VoiceProfile(seed, pitch, rate, gender);
	}
}
