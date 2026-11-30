package com.ajustor.minecities.town;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;

/**
 * Un souhait de citoyen : un objet qu'il aimerait recevoir du joueur, jusqu'à {@code expiresAt}.
 * Exaucé, il est content un jour durant et rend quelques émeraudes du grenier. Pas de Minecraft ici :
 * les objets sont nommés par leur identifiant, pour se tester seuls.
 */
public record Wish(String item, long expiresAt) {
	public static final Codec<Wish> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("item").forGetter(Wish::item),
			Codec.LONG.fieldOf("expires_at").forGetter(Wish::expiresAt)
	).apply(i, Wish::new));

	/** Un souhait dure trois jours. */
	public static final long LIFETIME = 3 * 24000L;
	/** Exaucé, il en est content un jour. */
	public static final long JOY = 24000L;
	/** Pas plus de trois souhaits ouverts par ville. */
	public static final int MAX_OPEN = 3;
	/**
	 * Une chance sur tant, à chaque relevé de jour (toutes les 5 s, une demi-journée de relevés), qu'un
	 * adulte fasse un souhait : environ un tous les deux ou trois jours.
	 */
	public static final int ODDS = 300;

	/** Ce qu'on peut souhaiter, palier par palier (0 : village) ; chaque palier garde ceux d'avant. */
	private static final List<List<String>> POOL = List.of(
			List.of("minecraft:poppy", "minecraft:dandelion", "minecraft:cornflower", "minecraft:apple",
					"minecraft:cookie", "minecraft:cod", "minecraft:salmon", "minecraft:sweet_berries"),
			List.of("minecraft:cake", "minecraft:book", "minecraft:pumpkin_pie", "minecraft:honey_bottle",
					"minecraft:red_dye", "minecraft:light_blue_dye"),
			List.of("minecities:gold_ring", "minecities:amethyst_brooch", "minecraft:music_disc_cat",
					"minecraft:golden_carrot"));

	/** Ce qui va bien à un métier, quand le palier le permet : il le souhaite une fois sur deux. */
	private static final Map<String, String> FAVORITES = Map.of(
			"farmer", "minecraft:cookie",
			"fisherman", "minecraft:apple",
			"cook", "minecraft:cake",
			"baker", "minecraft:honey_bottle",
			"librarian", "minecraft:book",
			"weaver", "minecraft:light_blue_dye",
			"jeweler", "minecraft:music_disc_cat",
			"guard", "minecraft:golden_carrot",
			"archer", "minecraft:golden_carrot");

	/** Les objets qu'on peut souhaiter au palier de rang {@code tier}. */
	public static List<String> pool(int tier) {
		List<String> items = new ArrayList<>();
		for (int t = 0; t <= Math.min(tier, POOL.size() - 1); t++) {
			items.addAll(POOL.get(t));
		}
		return items;
	}

	/** Tire un souhait pour ce métier (son nom, ou vide) au palier {@code tier}, valable dès {@code now}. */
	public static Wish draw(int tier, String job, long now, IntUnaryOperator random) {
		List<String> pool = pool(tier);
		String favorite = FAVORITES.get(job);
		String item = favorite != null && pool.contains(favorite) && random.applyAsInt(2) == 0 ? favorite
				: pool.get(random.applyAsInt(pool.size()));
		return new Wish(item, now + LIFETIME);
	}

	public boolean expired(long now) {
		return now >= expiresAt;
	}
}
