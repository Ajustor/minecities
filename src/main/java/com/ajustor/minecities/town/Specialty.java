package com.ajustor.minecities.town;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * La spécialité de la ville : ce en quoi le maire la veut bonne. Ses métiers travaillent plus vite, les
 * autres plus lentement ; ce qu'elle ne fait plus assez, elle l'achète à ses partenaires. Dès le palier
 * Ville, comme les décrets, et pas plus d'un changement par semaine.
 */
public enum Specialty {
	/** Pas de spécialité : tout le monde à son rythme. */
	NONE("none", EnumSet.noneOf(Job.class)),
	/** Agricole : les champs, les bêtes, la pêche et les fourneaux. */
	FARMING("farming", EnumSet.of(Job.FARMER, Job.BREEDER, Job.FISHERMAN, Job.COOK, Job.BAKER, Job.BEEKEEPER)),
	/** Minière : la mine, la forge, la pierre, les bijoux, le verre et l'automail. */
	MINING("mining", EnumSet.of(Job.MINER, Job.SMITH, Job.MASON, Job.JEWELER, Job.GLASSBLOWER,
			Job.AUTOMAIL_MECHANIC)),
	/** Artisanale : le bois, la laine, le cuir, les livres, les chantiers, les machines et l'alchimie. */
	CRAFTS("crafts", EnumSet.of(Job.LUMBERJACK, Job.CARPENTER, Job.WEAVER, Job.TANNER, Job.LIBRARIAN, Job.BUILDER,
			Job.ENGINEER, Job.ALCHEMIST)),
	/**
	 * Marchande : le marchand gagne deux fois plus par jour et les caravanes partent deux fois plus
	 * souvent ; pas de métier plus rapide, mais la production ralentit quand même.
	 */
	TRADE("trade", EnumSet.noneOf(Job.class));

	/** Les spécialités se choisissent à partir de ce palier (comme les décrets). */
	public static final TownTier TIER = Decree.TIER;
	/** On ne change de spécialité qu'une fois tous les 7 jours de jeu. */
	public static final long COOLDOWN = 7 * 24000L;
	/** Les pauses des métiers de la spécialité. */
	public static final float BONUS = 0.75f;
	/** Les pauses des autres métiers. */
	public static final float MALUS = 1.15f;
	/** Les métiers qu'aucune spécialité ne touche : la défense, les soins, la logistique, la taverne. */
	private static final Set<Job> EXEMPT = EnumSet.of(Job.GUARD, Job.ARCHER, Job.INVENTOR, Job.DOCTOR, Job.COURIER,
			Job.TAVERNER);

	private final String serializedName;
	private final Set<Job> jobs;

	Specialty(String serializedName, Set<Job> jobs) {
		this.serializedName = serializedName;
		this.jobs = jobs;
	}

	public String serializedName() {
		return serializedName;
	}

	public String translationKey() {
		return "specialty.minecities." + serializedName;
	}

	/** Ce que la spécialité fait aux pauses de ce métier (moins de 1 : plus vite). */
	public float pace(Job job) {
		if (this == NONE || EXEMPT.contains(job) || this == TRADE && job == Job.MERCHANT) {
			return 1f;
		}
		return jobs.contains(job) ? BONUS : MALUS;
	}

	/** Le plafond des gains du marchand est multiplié d'autant. */
	public int earnings() {
		return this == TRADE ? 2 : 1;
	}

	/** Les caravanes partent d'autant plus souvent. */
	public int caravans() {
		return this == TRADE ? 2 : 1;
	}

	/** Peut-on changer de spécialité, la dernière ayant été choisie à {@code changed} (-1 : jamais) ? */
	public static boolean ready(long changed, long now) {
		return changed < 0 || now - changed >= COOLDOWN;
	}

	/** Dans combien de jours (entamés) on pourra en changer ; 0 si l'on peut déjà. */
	public static int daysLeft(long changed, long now) {
		return ready(changed, now) ? 0 : (int) ((COOLDOWN - (now - changed) + 23999) / 24000);
	}

	public static Optional<Specialty> fromSerializedName(String name) {
		return Arrays.stream(values()).filter(s -> s.serializedName.equals(name)).findFirst();
	}
}
