package com.ajustor.minecities.client.voice;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Ce qui évite que les citoyens ne parlent tous à la fois : une seule voix à la fois, au plus
 * {@code capacity} répliques en attente (la plus ancienne cède sa place), et jamais deux fois la même
 * réplique d'un même citoyen en moins de {@code repeatMillis}. N'utilise pas Minecraft : se teste seul.
 *
 * @param <T> ce qu'on met en attente
 */
public final class SpeechGate<T> {
	private final int capacity;
	private final long repeatMillis;
	private final ArrayDeque<T> waiting = new ArrayDeque<>();
	/** Quand chaque citoyen a dit chaque réplique pour la dernière fois. */
	private final Map<String, Long> said = new HashMap<>();

	public SpeechGate(int capacity, long repeatMillis) {
		this.capacity = capacity;
		this.repeatMillis = repeatMillis;
	}

	/**
	 * Vrai si ce citoyen n'a pas dit ce texte depuis assez longtemps ; la réplique est alors retenue
	 * comme dite maintenant.
	 */
	public boolean fresh(UUID citizen, String text, long now) {
		said.values().removeIf(at -> now - at >= repeatMillis);
		String key = citizen + "|" + text;
		if (said.containsKey(key)) {
			return false;
		}
		said.put(key, now);
		return true;
	}

	/** Met une réplique en attente ; rend celle qui a dû céder sa place, ou {@code null}. */
	public T push(T line) {
		waiting.addLast(line);
		return waiting.size() > capacity ? waiting.pollFirst() : null;
	}

	/** La prochaine réplique à dire, laissée en attente. */
	public T peek() {
		return waiting.peekFirst();
	}

	/** La prochaine réplique à dire, retirée de l'attente. */
	public T poll() {
		return waiting.pollFirst();
	}

	public int waiting() {
		return waiting.size();
	}

	/** On oublie tout (changement de monde). */
	public void clear() {
		waiting.clear();
		said.clear();
	}
}
