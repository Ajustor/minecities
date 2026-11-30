package com.ajustor.minecities.town;

import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * Des noms pour les villes et leurs habitants, quand le joueur n'en donne pas. Le tirage se fait
 * par {@code random.applyAsInt(n)}, un entier dans [0, n) : {@code level.getRandom()::nextInt}.
 */
public final class Names {
	private static final List<String> TOWN_PREFIXES = List.of("Haute", "Basse", "Belle", "Vieille", "Neuve", "Clair",
			"Roche", "Val", "Mont", "Pré", "Bois", "Fleur", "Pierre", "Sable", "Ombre", "Rive");
	private static final List<String> TOWN_SUFFIXES = List.of("ville", "bourg", "court", "mont", "val", "pierre",
			"fontaine", "lieu", "brune", "rive", "combe", "lande", "mare", "fort");

	/** Les prénoms, de femme puis d'homme : le prénom d'un citoyen dit s'il est une femme ou un homme. */
	private static final List<String> FEMALE_NAMES = List.of("Alice", "Camille", "Élise", "Gaëlle", "Inès", "Katia",
			"Manon", "Olivia", "Rose", "Théa", "Wendy", "Zoé", "Agathe", "Clémence", "Eva", "Garance", "Iris", "Jeanne",
			"Margot", "Nina", "Pauline", "Valentine", "Louise", "Lina", "Adèle", "Juliette", "Hortense", "Mathilde");
	private static final List<String> MALE_NAMES = List.of("Bastien", "Damien", "Fabien", "Hugo", "Jules", "Léon",
			"Noé", "Paul", "Quentin", "Simon", "Ugo", "Victor", "Yanis", "Basile", "Dorian", "Félix", "Hector", "Lucas",
			"Oscar", "Raphaël", "Sacha", "Tom", "Arthur", "Gabin", "Émile", "Gaspard", "Marius", "Augustin");
	private static final List<String> LAST_NAMES = List.of("Martin", "Bernard", "Dubois", "Moreau", "Laurent",
			"Lefèvre", "Roux", "Fournier", "Girard", "Bonnet", "Dupont", "Lambert", "Fontaine", "Rousseau",
			"Vincent", "Muller", "Faure", "André", "Mercier", "Blanc", "Guérin", "Boyer", "Garnier", "Chevalier",
			"Meunier", "Boulanger", "Charpentier", "Tisserand", "Potier", "Forgeron", "Berger", "Pêcheur");

	private Names() {
	}

	public static String town(IntUnaryOperator random) {
		String prefix = TOWN_PREFIXES.get(random.applyAsInt(TOWN_PREFIXES.size()));
		String suffix = TOWN_SUFFIXES.get(random.applyAsInt(TOWN_SUFFIXES.size()));
		return prefix + suffix;
	}

	/** Un prénom de femme ou d'homme. */
	public static String firstName(Gender gender, IntUnaryOperator random) {
		List<String> names = gender.isFemale() ? FEMALE_NAMES : MALE_NAMES;
		return names.get(random.applyAsInt(names.size()));
	}

	/** Un prénom de femme ou d'homme, et un nom de famille. */
	public static String citizen(Gender gender, IntUnaryOperator random) {
		return firstName(gender, random) + " " + LAST_NAMES.get(random.applyAsInt(LAST_NAMES.size()));
	}

	/**
	 * Femme ou homme, d'après le prénom (le premier mot du nom) : pour les citoyens d'avant les genres.
	 * Un prénom inconnu (un nom donné par le joueur) tranche d'après le nom entier, toujours de la même
	 * façon.
	 */
	public static Gender genderOf(String name) {
		int space = name.indexOf(' ');
		String first = space < 0 ? name : name.substring(0, space);
		if (FEMALE_NAMES.contains(first)) {
			return Gender.FEMALE;
		}
		if (MALE_NAMES.contains(first)) {
			return Gender.MALE;
		}
		return Math.floorMod(name.hashCode(), 2) == 0 ? Gender.FEMALE : Gender.MALE;
	}
}
