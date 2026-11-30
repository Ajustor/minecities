package com.ajustor.minecities.town;

import com.mojang.serialization.Codec;

/**
 * Femme ou homme. Deux adultes peuvent se marier quoi qu'il en soit, mais seul un couple d'une femme
 * et d'un homme a des enfants, et c'est la femme qui les porte.
 */
public enum Gender {
	FEMALE("female", "♀"),
	MALE("male", "♂");

	public static final Codec<Gender> CODEC = Codec.STRING.xmap(Gender::fromSerializedName, Gender::serializedName);

	private final String serializedName;
	private final String symbol;

	Gender(String serializedName, String symbol) {
		this.serializedName = serializedName;
		this.symbol = symbol;
	}

	public String serializedName() {
		return serializedName;
	}

	/** ♀ ou ♂, pour l'écran et la description. */
	public String symbol() {
		return symbol;
	}

	public boolean isFemale() {
		return this == FEMALE;
	}

	public static Gender fromSerializedName(String name) {
		return "female".equals(name) ? FEMALE : MALE;
	}

	/** Au hasard (un tirage dans [0, 2)). */
	public static Gender random(java.util.function.IntUnaryOperator random) {
		return random.applyAsInt(2) == 0 ? FEMALE : MALE;
	}
}
