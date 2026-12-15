package com.ajustor.minecities.town;

import com.ajustor.minecities.citizen.CitizenEntity;
import com.ajustor.minecities.citizen.Happiness;
import com.ajustor.minecities.citizen.Hunger;
import com.ajustor.minecities.citizen.SleepInBedGoal;
import com.ajustor.minecities.registry.McEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * La vie des familles (brief 10) : une ville ne descend pas sous {@link #MINIMUM} habitants (des
 * nouveaux venus arrivent) mais ne grandit, au-delà, que par les naissances. Les citoyens qui
 * vivent et travaillent côte à côte s'apprécient ; ceux qui s'entendent demandent au maire de les
 * marier (deux femmes ou deux hommes aussi) ; un couple marié d'une femme et d'un homme, logé
 * ensemble, bien nourri, content de son sort, avec un lit libre chez lui, peut concevoir un enfant (à midi, une chance sur trois par jour), qui naît neuf jours plus
 * tard et grandit en trois jours.
 */
public final class Families {
	/** Le minimum d'habitants : en dessous, des nouveaux venus arrivent. */
	public static final int MINIMUM = 5;
	/** Un nouveau venu toutes les 20 secondes au plus, tant qu'on est sous le minimum (réglable). */
	public static int newcomerDelay() {
		return com.ajustor.minecities.McConfig.get().newcomerDelay;
	}
	/** À moins de 5 blocs l'un de l'autre, deux citoyens s'apprécient un peu plus à chaque relevé. */
	private static final double CLOSE = 5;
	private static final int AFFINITY_GAIN = 3;
	/** Un enfant devient adulte en trois jours de jeu. */
	public static final long CHILDHOOD = 3 * 24000L;
	/** L'enfance : trois jours, deux si la ville a une bibliothèque (l'école du bibliothécaire). */
	public static long childhood(Town town) {
		return town.workers(Job.LIBRARIAN) > 0 ? CHILDHOOD * 2 / 3 : CHILDHOOD;
	}

	/** Un couple n'a pas plus d'un enfant par jour. */
	private static final long BIRTH_SPACING = 24000L;
	/** Midi (heure de l'Overworld) : l'heure où les couples conçoivent, et où naissent les enfants attendus. */
	public static final long NOON = 6000;
	/** Un relevé qui a manqué midi rattrape le tirage jusqu'au coucher du soleil. */
	private static final long NOON_END = 12500;
	/** Une chance sur trois par jour, pour un couple qui en a les moyens. */
	private static final int CONCEPTION_ODDS = 3;
	/** Neuf jours de grossesse : l'enfant naît à midi, neuf jours après la conception. */
	public static final int PREGNANCY_DAYS = 9;
	/** Les chances de conception appliquées (les scènes de test la rendent sûre). */
	private static int conceptionOdds = CONCEPTION_ODDS;
	/** Le dernier jour où chaque couple (par la future mère) a tenté sa chance. */
	private static final java.util.Map<UUID, Long> rolled = new java.util.HashMap<>();

	/** Le minimum d'habitants appliqué (les scènes de test le baissent pour compter les leurs). */
	private static int minimum = -1;

	private Families() {
	}

	/** Une chance sur {@code odds} par jour (1 : à coup sûr) ; 0 remet la valeur normale. */
	public static void setConceptionOdds(int odds) {
		conceptionOdds = odds > 0 ? odds : CONCEPTION_ODDS;
	}

	public static void setMinimum(int value) {
		minimum = value;
	}

	/** Jusqu'à combien d'habitants les nouveaux venus arrivent d'eux-mêmes. */
	public static int minimum() {
		return minimum >= 0 ? minimum : com.ajustor.minecities.McConfig.get().newcomerMinimum;
	}

	/** Toutes les 5 secondes, pour une ville chargée. */
	static void tick(ServerLevel level, Town town) {
		long now = level.getGameTime();
		int min = minimum();
		// Les citoyens seulement : les villageois à métier d'un village repris ne deviennent jamais citoyens.
		if (town.citizens() < min && now - town.lastArrival() >= newcomerDelay()) {
			TownService.immigrate(level, town);
		} else {
			attract(level, town, now);
		}
		List<CitizenEntity> here = new ArrayList<>();
		for (UUID id : town.residents().keySet()) {
			if (level.getEntity(id) instanceof CitizenEntity citizen && citizen.isAlive()) {
				here.add(citizen);
			}
		}
		befriend(level, town, here);
		com.ajustor.minecities.compat.HearthbornCompat.mirrorCouples(level, town);
		com.ajustor.minecities.compat.HearthbornCompat.dress(here);
		divorces(level, town);
		births(level, town, now);
		growUp(level, town, now);
	}

	/** Au-delà de ce bonheur moyen, la taverne attire du monde (MC-58). */
	public static final double TAVERN_MOOD = 5;
	/** Ce qu'il faut de bonheur en plus, frontières ouvertes. */
	public static final double OPEN_MOOD = 2;

	/**
	 * Où en est la croissance de la ville, pour le Résumé : {@code key} dit ce qui se passe (des nouveaux
	 * venus sous le minimum, la taverne, ou ce qui l'empêche), {@code days} dans combien de jours arrive
	 * le prochain (ou le minimum d'habitants), {@code level} le niveau de la taverne.
	 */
	public record Growth(String key, int days, int level) {
	}

	/** Sans l'heure du jour (le matin pris au temps de jeu) : pour ce qui ne lit que la clé. */
	public static Growth growth(Town town, long now) {
		return growth(town, now, now);
	}

	/** Le délai de base entre deux arrivants de la taverne, en jours, avant son niveau et l'attrait. */
	public static final int TAVERN_SPACING = 4;

	/**
	 * Les jours entre deux arrivants de la taverne : 4, moins son niveau, moins un par point d'attrait des
	 * monuments, moins deux frontières ouvertes ; au moins un.
	 */
	public static int spacingDays(int tavernLevel, int appeal, boolean open) {
		return Math.max(1, TAVERN_SPACING - tavernLevel - appeal - (open ? 2 : 0));
	}

	/**
	 * @param clock l'heure du monde ({@code getOverworldClockTime}) au même instant que {@code now} : le
	 *              premier arrivant de la taverne vient au matin.
	 */
	public static Growth growth(Town town, long now, long clock) {
		int min = minimum();
		if (town.citizens() < min) {
			return new Growth("newcomers", min, 0);
		}
		// Le plafond du palier (MC-68) : sans monter de palier, plus personne n'arrive.
		TownTier next = town.tier().next();
		if (next != null && town.population() >= next.minCitizens()) {
			return new Growth("capped", next.minCitizens(), 0);
		}
		java.util.Optional<Resident.Employment> taverner = town.residents().values().stream()
				.flatMap(r -> r.job().stream()).filter(j -> j.job() == Job.TAVERNER).findFirst();
		if (taverner.isEmpty()) {
			return new Growth("no_tavern", 0, 0);
		}
		// Un maître tavernier (MC-63) : la taverne compte un niveau de plus.
		int level = town.buildingLevel(taverner.get().workshop())
				+ (Mastery.active(town, taverner.get().workshop()) ? 1 : 0);
		if (town.freeBeds() <= 0) {
			return new Growth("no_bed", 0, level);
		}
		// Frontières ouvertes (MC-66) : deux jours de moins entre deux arrivants, mais une ville plus heureuse.
		boolean open = town.decreed(Decree.OPEN_BORDERS);
		double wanted = open ? TAVERN_MOOD + OPEN_MOOD : TAVERN_MOOD;
		if (town.averageMood().filter(m -> m < wanted).isPresent()) {
			return new Growth("unhappy", 0, level);
		}
		long spacing = spacingDays(level, town.appeal(), open) * 24000L;
		long due = town.lastArrival() + spacing;
		// Le premier arrivant de la taverne (la ville n'a encore que ses premiers habitants) vient le matin
		// qui suit son premier service, sans attendre tout le délai.
		long served = town.chronicle().servedAt();
		if (served >= 0 && town.residents().size() <= min) {
			long morning = now - Math.floorMod(clock, 24000L);
			due = Math.min(due, served < morning ? now : morning + 24000L);
		}
		long left = Math.max(0, due - now);
		return new Growth("tavern", (int) ((left + 23999) / 24000), level);
	}

	/**
	 * La taverne attire un nouveau venu : avec un tavernier, un lit libre et une ville assez heureuse,
	 * un tous les {@code 4 - niveau de la taverne - attrait} jours (au moins un), le premier dès le matin
	 * qui suit son premier service. Vrai s'il en est venu un.
	 */
	public static boolean attract(ServerLevel level, Town town, long now) {
		Growth growth = growth(town, now, level.getOverworldClockTime() + now - level.getGameTime());
		if (!growth.key().equals("tavern") || growth.days() > 0) {
			return false;
		}
		TownService.immigrate(level, town);
		return true;
	}

	/** Les enfants arrivés à l'âge adulte grandissent (et le disent). */
	public static void growUp(ServerLevel level, Town town, long now) {
		for (UUID grown : town.growUp(now)) {
			if (level.getEntity(grown) instanceof CitizenEntity citizen) {
				citizen.setChild(false);
				citizen.say("grown", Component.translatable("speech.minecities.grown"));
			}
		}
	}

	/** Les citoyens proches s'apprécient ; ceux qui s'entendent demandent à se marier. */
	private static void befriend(ServerLevel level, Town town, List<CitizenEntity> here) {
		for (int i = 0; i < here.size(); i++) {
			for (int j = i + 1; j < here.size(); j++) {
				CitizenEntity a = here.get(i);
				CitizenEntity b = here.get(j);
				if (a.isChild() || b.isChild() || a.distanceToSqr(b) > CLOSE * CLOSE) {
					continue;
				}
				int before = town.affinity(a.getUUID(), b.getUUID());
				// La faim et le malheur aigrissent (brief 10, MC-67) : l'affinité baisse au lieu de monter.
				boolean sour = sour(a) || sour(b);
				int after = town.addAffinity(a.getUUID(), b.getUUID(), sour ? -1 : AFFINITY_GAIN);
				if (sour) {
					continue;
				}
				if (before < Town.FRIENDS && after >= Town.FRIENDS) {
					level.sendParticles(ParticleTypes.HEART, (a.getX() + b.getX()) / 2, a.getY() + 2.2,
							(a.getZ() + b.getZ()) / 2, 3, 0.4, 0.2, 0.4, 0);
				}
				// Avec Hearthborn : pas un citoyen déjà en couple avec un joueur, ni des proches parents.
				if (!town.canAskToMarry(a.getUUID(), b.getUUID())
						|| !com.ajustor.minecities.compat.HearthbornCompat.mayMarry(a, b)) {
					continue;
				}
				town.askToMarry(a.getUUID(), b.getUUID(), level.getGameTime()).ifPresent(request -> {
					a.say("marry", Component.translatable("speech.minecities.ask_marry", b.getName()));
					b.say("marry", Component.translatable("speech.minecities.ask_marry", a.getName()));
					TownService.notify(level.getServer(), town, Component.translatable(
							"message.minecities.marriage.request", a.getName(), b.getName()));
				});
			}
		}
	}

	/** Affamé ou malheureux : il n'est pas d'humeur à se faire des amis. */
	private static boolean sour(CitizenEntity c) {
		return c.hunger() < com.ajustor.minecities.citizen.Hunger.HUNGRY
				|| c.mood() >= 0 && c.mood() <= com.ajustor.minecities.citizen.Happiness.UNHAPPY;
	}

	/** Sous cette affinité, deux époux se séparent (MC-67). */
	public static final int DIVORCE = 20;

	/** Les époux qui ne s'entendent plus se séparent ; ils restent dans la ville. */
	private static void divorces(ServerLevel level, Town town) {
		for (java.util.Map.Entry<UUID, Resident> e : java.util.List.copyOf(town.residents().entrySet())) {
			Optional<UUID> spouse = e.getValue().spouse();
			if (spouse.isPresent() && e.getKey().compareTo(spouse.get()) < 0
					&& town.affinity(e.getKey(), spouse.get()) < DIVORCE) {
				String a = e.getValue().name();
				String b = town.resident(spouse.get()).map(Resident::name).orElse("?");
				town.divorce(e.getKey(), spouse.get());
				com.ajustor.minecities.compat.HearthbornCompat.divorced(level, e.getKey());
				TownService.notify(level.getServer(), town, Component.translatable("message.minecities.divorce", a, b));
				Towns.get(level.getServer()).changed();
			}
		}
	}

	/** Le maire marie deux citoyens : cérémonie à l'hôtel de ville, puis ils emménagent ensemble. */
	public static boolean accept(ServerLevel level, Town town, MarriageRequest request) {
		if (!town.marry(request)) {
			return false;
		}
		com.ajustor.minecities.compat.HearthbornCompat.married(level, request.first(), request.second());
		String a = town.resident(request.first()).map(Resident::name).orElse("?");
		String b = town.resident(request.second()).map(Resident::name).orElse("?");
		level.playSound(null, town.hall(), SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2.0f, 1.0f);
		level.sendParticles(ParticleTypes.HEART, town.hall().getX() + 0.5, town.hall().getY() + 1.5,
				town.hall().getZ() + 0.5, 12, 0.8, 0.5, 0.8, 0);
		// La cérémonie (MC-81) : les deux mariés viennent face à face devant l'hôtel de ville.
		UUID[] couple = {request.first(), request.second()};
		for (int i = 0; i < couple.length; i++) {
			if (level.getEntity(couple[i]) instanceof CitizenEntity citizen) {
				citizen.wed(town.hall().south(3).east(i == 0 ? -1 : 1), level.getGameTime() + 2400);
			}
		}
		level.getServer().getPlayerList().broadcastSystemMessage(Component.translatable(
				"message.minecities.marriage.done", a, b, town.name()), false);
		Towns.get(level.getServer()).changed();
		return true;
	}

	public static void refuse(ServerLevel level, Town town, MarriageRequest request) {
		town.refuse(request);
		Towns.get(level.getServer()).changed();
	}

	/** Le jour de jeu de cette heure de l'Overworld. */
	public static long day(long clock) {
		return Math.floorDiv(clock, 24000L);
	}

	/** De midi au coucher du soleil : le moment des conceptions et des naissances. */
	public static boolean isNoon(long clock) {
		long time = Math.floorMod(clock, 24000L);
		return time >= NOON && time < NOON_END;
	}

	/** Le tirage du jour : passé midi, une fois par jour ({@code lastDay} : le jour du dernier tirage). */
	public static boolean noonRoll(long clock, long lastDay) {
		return isNoon(clock) && day(clock) != lastDay;
	}

	/** Conçu à {@code clock}, l'enfant naît à midi, {@link #PREGNANCY_DAYS} jours plus tard. */
	public static long dueAt(long clock) {
		return (day(clock) + PREGNANCY_DAYS) * 24000L + NOON;
	}

	/** Dans combien de jours (arrondi au-dessus) naît l'enfant ; 0 s'il est attendu. */
	public static int daysLeft(long due, long clock) {
		return (int) Math.max(0, Math.ceilDiv(due - clock, 24000L));
	}

	/** Ce qui sépare un couple d'un enfant. */
	private enum Readiness { NOT_READY, NO_BED, READY }

	/**
	 * La mère et le père qu'auraient les enfants de ces deux époux : une femme et un homme. Deux femmes
	 * ou deux hommes peuvent se marier, mais n'ont pas d'enfant (vide).
	 */
	public static Optional<UUID[]> parents(Town town, UUID a, UUID b) {
		Optional<Resident> ra = town.resident(a);
		Optional<Resident> rb = town.resident(b);
		if (ra.isEmpty() || rb.isEmpty() || ra.get().gender() == rb.get().gender()) {
			return Optional.empty();
		}
		return Optional.of(ra.get().gender().isFemale() ? new UUID[]{a, b} : new UUID[]{b, a});
	}

	/**
	 * À midi, chaque couple d'une femme et d'un homme qui en a les moyens tente sa chance ; celui à qui
	 * ne manque qu'un lit le dit (le jour). La femme porte l'enfant. Les enfants attendus naissent à
	 * midi, le jour venu (une grossesse d'avant les genres garde la mère qu'elle avait).
	 */
	private static void births(ServerLevel level, Town town, long now) {
		long clock = level.getOverworldClockTime();
		boolean night = SleepInBedGoal.isNight(level);
		for (UUID[] couple : town.couples()) {
			Optional<UUID[]> parents = parents(town, couple[0], couple[1]);
			if (parents.isEmpty()) {
				continue;
			}
			UUID mother = parents.get()[0];
			UUID father = parents.get()[1];
			Readiness ready = readiness(level, town, mother, father, now);
			if (ready == Readiness.NO_BED && !night) {
				Component line = Component.translatable("speech.minecities.child_bed");
				for (UUID id : couple) {
					if (level.getEntity(id) instanceof CitizenEntity parent) {
						parent.need("child_bed", line);
					}
				}
			} else if (ready == Readiness.READY && noonRoll(clock, rolled.getOrDefault(mother, Long.MIN_VALUE))) {
				rolled.put(mother, day(clock));
				if (level.getRandom().nextInt(conceptionOdds) == 0) {
					conceive(level, town, mother, father, now);
				}
			}
		}
		if (!isNoon(clock)) {
			return;
		}
		for (java.util.Map.Entry<UUID, Resident> e : town.residents().entrySet()) {
			Optional<Resident.Pregnancy> pregnancy = e.getValue().pregnancy();
			if (pregnancy.isPresent() && clock >= pregnancy.get().due()) {
				deliver(level, town, e.getKey(), pregnancy.get(), now);
			}
		}
	}

	/**
	 * Ce couple peut-il concevoir : logés ensemble, bien nourris, contents, pas d'autre naissance depuis
	 * un jour, pas déjà un enfant en route ; et un lit libre chez eux.
	 */
	private static Readiness readiness(ServerLevel level, Town town, UUID first, UUID second, long now) {
		Optional<Resident> a = town.resident(first);
		Optional<Resident> b = town.resident(second);
		if (a.isEmpty() || b.isEmpty() || a.get().home().isEmpty() || !a.get().home().equals(b.get().home())
				|| a.get().pregnancy().isPresent() || b.get().pregnancy().isPresent()
				|| now - a.get().lastBirth() < BIRTH_SPACING && a.get().lastBirth() > 0) {
			return Readiness.NOT_READY;
		}
		if (!(level.getEntity(first) instanceof CitizenEntity mother)
				|| !(level.getEntity(second) instanceof CitizenEntity father)
				|| mother.hunger() < Hunger.WELL_FED || father.hunger() < Hunger.WELL_FED
				|| mother.mood() < Happiness.CONTENT || father.mood() < Happiness.CONTENT) {
			return Readiness.NOT_READY;
		}
		return town.freeBedIn(a.get().home().get()).isEmpty() ? Readiness.NO_BED : Readiness.READY;
	}

	/**
	 * Un couple logé ensemble attend un lit libre chez lui pour avoir un enfant (pour la prochaine étape :
	 * ce que la ville sait, sans la faim des entités).
	 */
	public static boolean waitingForBed(Town town, long now) {
		for (UUID[] couple : town.couples()) {
			Optional<Resident> a = town.resident(couple[0]);
			Optional<Resident> b = town.resident(couple[1]);
			if (parents(town, couple[0], couple[1]).isPresent() && a.get().home().isPresent() && a.get().home().equals(b.get().home())
					&& a.get().pregnancy().isEmpty() && b.get().pregnancy().isEmpty()
					&& (a.get().lastBirth() <= 0 || now - a.get().lastBirth() >= BIRTH_SPACING)
					&& town.mood(couple[0]).orElse(Happiness.CONTENT) >= Happiness.CONTENT
					&& town.mood(couple[1]).orElse(Happiness.CONTENT) >= Happiness.CONTENT
					&& town.freeBedIn(a.get().home().get()).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Ce couple attend un enfant, s'il en a les moyens (voir {@link #readiness}) : la future mère (la
	 * femme du couple, quel que soit l'ordre) est enceinte pour {@link #PREGNANCY_DAYS} jours. Vrai si
	 * c'est fait ; jamais pour deux femmes ou deux hommes.
	 */
	public static boolean conceive(ServerLevel level, Town town, UUID a, UUID b, long now) {
		Optional<UUID[]> parents = parents(town, a, b);
		if (parents.isEmpty()) {
			return false;
		}
		UUID first = parents.get()[0];
		UUID second = parents.get()[1];
		if (readiness(level, town, first, second, now) != Readiness.READY) {
			return false;
		}
		long clock = level.getOverworldClockTime();
		town.expecting(first, new Resident.Pregnancy(second, clock, dueAt(clock)));
		com.ajustor.minecities.compat.HearthbornCompat.conceived(level, first, second);
		Entity mother = level.getEntity(first);
		Entity father = level.getEntity(second);
		if (mother != null && father != null) {
			level.sendParticles(ParticleTypes.HEART, mother.getX(), mother.getY() + 2, mother.getZ(), 5, 0.3, 0.2, 0.3, 0);
			TownService.notify(level.getServer(), town, Component.translatable("message.minecities.pregnant",
					mother.getName(), father.getName(), PREGNANCY_DAYS));
		}
		Towns.get(level.getServer()).changed();
		return true;
	}

	/**
	 * Le jour venu, l'enfant naît près de sa mère (il faut qu'elle soit là) ; s'il n'y a plus de lit
	 * libre chez ses parents, il naît sans logis. Renvoie l'enfant.
	 */
	public static Optional<CitizenEntity> deliver(ServerLevel level, Town town, UUID first,
			Resident.Pregnancy pregnancy, long now) {
		Optional<Resident> a = town.resident(first);
		if (a.isEmpty() || !(level.getEntity(first) instanceof CitizenEntity mother)) {
			return Optional.empty();
		}
		CitizenEntity child = McEntities.CITIZEN.create(level, EntitySpawnReason.BREEDING);
		if (child == null) {
			return Optional.empty();
		}
		UUID second = pregnancy.father();
		Optional<Resident> b = town.resident(second);
		String surname = b.isPresent() && level.getRandom().nextBoolean() ? b.get().surname() : a.get().surname();
		// Une fille ou un garçon, une chance sur deux.
		Gender gender = Gender.random(level.getRandom()::nextInt);
		String name = Names.firstName(gender, level.getRandom()::nextInt) + " " + surname;
		child.snapTo(mother.getX(), mother.getY(), mother.getZ(), mother.getYRot(), 0);
		child.joinTown(town, name, gender);
		child.setChild(true);
		level.addFreshEntity(child);
		town.born(child.getUUID(), name, gender, first, second, now, now + childhood(town));
		com.ajustor.minecities.compat.HearthbornCompat.born(child, mother);
		level.sendParticles(ParticleTypes.HEART, child.getX(), child.getY() + 1, child.getZ(), 8, 0.4, 0.4, 0.4, 0);
		mother.act(com.ajustor.minecities.citizen.Action.CHEER, 60);
		Component fatherName = Component.literal(b.map(Resident::name).orElse("?"));
		if (level.getEntity(second) instanceof CitizenEntity father) {
			father.act(com.ajustor.minecities.citizen.Action.CHEER, 60);
			fatherName = father.getName();
		}
		TownService.notify(level.getServer(), town, Component.translatable("message.minecities.birth", name,
				mother.getName(), fatherName));
		town.updateTier();
		Towns.get(level.getServer()).changed();
		return Optional.of(child);
	}
}
