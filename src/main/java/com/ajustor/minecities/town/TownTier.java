package com.ajustor.minecities.town;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Les paliers d'une ville, du hameau à la mégalopole. Une ville monte de palier quand elle a assez
 * d'habitants et de maisons, un bonheur moyen et des métiers assez variés, et le bâtiment public de ce
 * palier (MC-68) ; elle redescend si elle ne les a plus. Son territoire grandit avec elle.
 */
public enum TownTier {
	VILLAGE("village", 0, 0, 48, 0, 0, ""),
	TOWN("town", 10, 4, 80, 5, 5, "tavern"),
	CITY("city", 30, 12, 128, 6, 10, "monument"),
	MEGALOPOLIS("megalopolis", 75, 30, 224, 7, 16, "library");

	/** Une ville qui a déjà son palier le garde avec un point de bonheur de moins : pas de va-et-vient. */
	public static final double MOOD_MARGIN = 1;

	private final String serializedName;
	private final int minCitizens;
	private final int minHouses;
	private final int radius;
	private final double minMood;
	private final int minJobs;
	private final String building;

	TownTier(String serializedName, int minCitizens, int minHouses, int radius, double minMood, int minJobs,
			String building) {
		this.serializedName = serializedName;
		this.minCitizens = minCitizens;
		this.minHouses = minHouses;
		this.radius = radius;
		this.minMood = minMood;
		this.minJobs = minJobs;
		this.building = building;
	}

	/** Le bonheur moyen qu'il faut (sur 10). */
	public double minMood() {
		return minMood;
	}

	/** Combien de métiers différents la ville doit exercer. */
	public int minJobs() {
		return minJobs;
	}

	/** Le bâtiment public qu'il faut : {@code tavern}, {@code monument}, {@code library} ; vide pour le village. */
	public String building() {
		return building;
	}

	/**
	 * Une condition du palier : sa clé ({@code population}, {@code houses}, {@code mood}, {@code jobs},
	 * {@code building}), où en est la ville, ce qu'il faut, et si c'est rempli. Le bonheur est en
	 * dixièmes ; le bâtiment public vaut 1 s'il est là, sur 1.
	 */
	public record Condition(String key, int current, int required, boolean met) {
	}

	/**
	 * Les conditions de ce palier pour cette ville, dans l'ordre : habitants, maisons, puis (sauf pour le
	 * village) bonheur, métiers et bâtiment public. Le palier qu'elle a déjà se garde avec un point de
	 * bonheur de marge. {@link #reachedBy} et la « prochaine étape » de l'écran lisent la même liste.
	 */
	public List<Condition> conditions(Town town) {
		List<Condition> list = new ArrayList<>();
		list.add(new Condition("population", town.population(), minCitizens, town.population() >= minCitizens));
		int houses = town.homes().size();
		list.add(new Condition("houses", houses, minHouses, houses >= minHouses));
		if (this == VILLAGE) {
			return list;
		}
		double needed = minMood - (town.tier().ordinal() >= ordinal() ? MOOD_MARGIN : 0);
		double mood = town.averageMood().orElse(0.0);
		// Comparé en dixièmes, comme on l'affiche : pas de « ✘ 6.0 / 6.0 ».
		int moodTenths = (int) Math.round(mood * 10);
		int neededTenths = (int) Math.round(needed * 10);
		list.add(new Condition("mood", moodTenths, neededTenths, moodTenths >= neededTenths));
		int jobs = town.distinctJobs();
		list.add(new Condition("jobs", jobs, minJobs, jobs >= minJobs));
		boolean built = town.hasPublicBuilding(building);
		list.add(new Condition("building", built ? 1 : 0, 1, built));
		return list;
	}

	/** La ville remplit-elle les conditions de ce palier ? Celui qu'elle a déjà se garde avec un peu de marge. */
	public boolean reachedBy(Town town) {
		return conditions(town).stream().allMatch(Condition::met);
	}

	/** Le plus haut palier que la ville atteint, chacun après le précédent. */
	public static TownTier reached(Town town) {
		TownTier tier = VILLAGE;
		for (TownTier t : values()) {
			if (!t.reachedBy(town)) {
				break;
			}
			tier = t;
		}
		return tier;
	}

	public String serializedName() {
		return serializedName;
	}

	public int minCitizens() {
		return minCitizens;
	}

	public int minHouses() {
		return minHouses;
	}

	/** Le rayon du territoire, en blocs, autour de l'hôtel de ville. */
	public int radius() {
		return radius;
	}

	public String translationKey() {
		return "tier.minecities." + serializedName;
	}

	/** Combien de mairies annexes la ville peut poser (brief 03) : dès la grande ville. */
	public int annexes() {
		return switch (this) {
			case VILLAGE, TOWN -> 0;
			case CITY -> 2;
			case MEGALOPOLIS -> 4;
		};
	}

	/** Le palier suivant, ou {@code null} pour la mégalopole. */
	public TownTier next() {
		return ordinal() + 1 < values().length ? values()[ordinal() + 1] : null;
	}

	/** Le plus haut palier qu'atteignent ces habitants et ces maisons. */
	public static TownTier of(int citizens, int houses) {
		TownTier tier = VILLAGE;
		for (TownTier t : values()) {
			if (citizens >= t.minCitizens && houses >= t.minHouses) {
				tier = t;
			}
		}
		return tier;
	}

	public static TownTier fromSerializedName(String name) {
		return Arrays.stream(values()).filter(t -> t.serializedName.equals(name)).findFirst().orElse(VILLAGE);
	}
}
