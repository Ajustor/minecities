package com.ajustor.minecities.town;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TownTest {
	private static final BlockPos HALL = new BlockPos(0, 64, 0);
	private static final BlockPos PLAQUE = new BlockPos(10, 64, 10);
	private static final BlockPos BED_A = new BlockPos(11, 64, 11);
	private static final BlockPos BED_B = new BlockPos(12, 64, 11);

	@BeforeAll
	static void bootstrap() {
		// Level et ses codecs veulent les registres de Minecraft.
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static Town town() {
		return Town.found("Valombre", Level.OVERWORLD, HALL, UUID.randomUUID(), "Maire", 0);
	}

	@Test
	void tiersFollowPopulationAndHouses() {
		assertEquals(TownTier.VILLAGE, TownTier.of(0, 0));
		assertEquals(TownTier.VILLAGE, TownTier.of(50, 3));
		assertEquals(TownTier.TOWN, TownTier.of(10, 4));
		assertEquals(TownTier.CITY, TownTier.of(30, 12));
		assertEquals(TownTier.MEGALOPOLIS, TownTier.of(200, 200));
		assertEquals(TownTier.TOWN, TownTier.VILLAGE.next());
		assertEquals(null, TownTier.MEGALOPOLIS.next());
	}

	@Test
	void territoryGrowsWithTheTier() {
		Town town = town();
		assertTrue(town.contains(Level.OVERWORLD, new BlockPos(40, 0, 0)));
		assertFalse(town.contains(Level.OVERWORLD, new BlockPos(60, 0, 0)));
		assertFalse(town.contains(Level.NETHER, new BlockPos(1, 64, 1)));
	}

	@Test
	void townsAreFarApart() {
		com.ajustor.minecities.McConfig.set(new com.ajustor.minecities.McConfig());
		Towns towns = new Towns();
		towns.add(town());
		assertTrue(towns.tooClose(Level.OVERWORLD, new BlockPos(1499, 64, 0)).isPresent());
		assertFalse(towns.tooClose(Level.OVERWORLD, new BlockPos(1500, 64, 0)).isPresent());
		assertFalse(towns.tooClose(Level.NETHER, new BlockPos(100, 64, 0)).isPresent());
	}

	@Test
	void neighboursShareTheirTerritory() {
		com.ajustor.minecities.McConfig config = new com.ajustor.minecities.McConfig();
		config.townSpacing = 0;
		com.ajustor.minecities.McConfig.set(config);
		// Un village fondé à 96 blocs, puis la première ville devient mégalopole : son disque déborde sur
		// le village, mais le terrain du village reste au village (MC-44).
		Town big = town();
		Town small = Town.found("Bourg", Level.OVERWORLD, new BlockPos(96, 64, 0), UUID.randomUUID(), "Maire", 0);
		Towns towns = new Towns();
		towns.add(big);
		towns.add(small);
		big.forceTier(java.util.Optional.of(TownTier.MEGALOPOLIS));
		big.updateTier();
		assertTrue(big.contains(Level.OVERWORLD, new BlockPos(40, 0, 0)));
		assertFalse(big.contains(Level.OVERWORLD, new BlockPos(60, 0, 0)));
		assertTrue(small.contains(Level.OVERWORLD, new BlockPos(60, 0, 0)));
		assertTrue(big.contains(Level.OVERWORLD, new BlockPos(-200, 0, 0)));
		assertEquals(small, towns.at(Level.OVERWORLD, new BlockPos(100, 0, 0)).orElseThrow());
		// Partie, la voisine ne retient plus rien.
		towns.remove(small);
		assertTrue(big.contains(Level.OVERWORLD, new BlockPos(60, 0, 0)));
		// Ni près d'une annexe : une ville fondée là n'aurait presque pas de terrain.
		big.addAnnex(new BlockPos(200, 64, 0));
		assertTrue(towns.tooClose(Level.OVERWORLD, new BlockPos(290, 64, 0)).isPresent());
		assertFalse(towns.tooClose(Level.OVERWORLD, new BlockPos(400, 64, 0)).isPresent());
	}

	@Test
	void experienceGrowsWithTheDaysInTheJob() {
		// Apprenti, compagnon dès 2 jours, confirmé dès 5, expert dès 10 (MC-83) ; sans date : apprenti.
		Resident.Employment job = new Resident.Employment(Job.FARMER, PLAQUE, BED_A, 1000);
		assertEquals(Experience.APPRENTICE, Experience.of(job, 1000 + 24000));
		assertEquals(Experience.JOURNEYMAN, Experience.of(job, 1000 + 2 * 24000));
		assertEquals(Experience.SKILLED, Experience.of(job, 1000 + 7 * 24000));
		assertEquals(Experience.EXPERT, Experience.of(job, 1000 + 30 * 24000));
		assertEquals(Experience.APPRENTICE, Experience.of(new Resident.Employment(Job.FARMER, PLAQUE, BED_A), 1_000_000));
		assertTrue(Experience.EXPERT.pace() < Experience.APPRENTICE.pace());
	}

	@Test
	void newcomersGetAFreeBed() {
		Town town = town();
		town.putHouse(new House(PLAQUE, List.of(BED_A, BED_B), List.of(), 30));
		assertEquals(2, town.freeBeds());
		UUID alice = UUID.randomUUID();
		UUID bob = UUID.randomUUID();
		UUID carol = UUID.randomUUID();
		assertEquals(BED_A, town.welcome(alice, "Alice", 10).bed().orElseThrow());
		assertEquals(BED_B, town.welcome(bob, "Bob", 20).bed().orElseThrow());
		assertFalse(town.welcome(carol, "Carol", 30).hasHome());
		assertEquals(0, town.freeBeds());
		assertEquals(30, town.lastArrival());
		assertEquals(3, town.population());
	}

	@Test
	void losingABedEvictsItsSleeper() {
		Town town = town();
		town.putHouse(new House(PLAQUE, List.of(BED_A, BED_B), List.of(), 30));
		UUID alice = UUID.randomUUID();
		UUID bob = UUID.randomUUID();
		town.welcome(alice, "Alice", 0);
		town.welcome(bob, "Bob", 0);
		town.putHouse(new House(PLAQUE, List.of(BED_A), List.of(), 30));
		assertTrue(town.resident(alice).orElseThrow().hasHome());
		assertFalse(town.resident(bob).orElseThrow().hasHome());
	}

	@Test
	void removingAHouseEvictsEveryone() {
		Town town = town();
		town.putHouse(new House(PLAQUE, List.of(BED_A, BED_B), List.of(), 30));
		UUID alice = UUID.randomUUID();
		town.welcome(alice, "Alice", 0);
		assertEquals(List.of(alice), town.removeHouse(PLAQUE));
		assertFalse(town.resident(alice).orElseThrow().hasHome());
		assertEquals(0, town.capacity());
	}

	@Test
	void homelessMoveInWhenABedFreesUp() {
		Town town = town();
		UUID alice = UUID.randomUUID();
		town.welcome(alice, "Alice", 0);
		assertFalse(town.resident(alice).orElseThrow().hasHome());
		town.putHouse(new House(PLAQUE, List.of(BED_A), List.of(), 30));
		assertTrue(town.house(alice).orElseThrow().hasHome());
	}

	@Test
	void aBedBelongsToOneHouse() {
		Town town = town();
		town.putHouse(new House(PLAQUE, List.of(BED_A), List.of(), 30));
		assertTrue(town.bedClaimedElsewhere(BED_A, new BlockPos(0, 0, 0)));
		assertFalse(town.bedClaimedElsewhere(BED_A, PLAQUE));
	}

	@Test
	void theTierRisesWithThePopulation() {
		Town town = town();
		for (int h = 0; h < 4; h++) {
			BlockPos plaque = new BlockPos(h * 5, 64, 20);
			town.putHouse(new House(plaque, List.of(plaque.east(), plaque.east(2), plaque.south()), List.of(), 30));
		}
		for (int i = 0; i < 9; i++) {
			town.welcome(UUID.randomUUID(), "C" + i, 0);
		}
		assertTrue(town.updateTier().isEmpty());
		town.welcome(UUID.randomUUID(), "Dixième", 0);
		// Dix habitants ne suffisent plus (MC-68) : il faut aussi du bonheur, cinq métiers et une taverne.
		assertTrue(town.updateTier().isEmpty());
		BlockPos workshop = new BlockPos(0, 64, 40);
		List<House.Workstation> stations = new java.util.ArrayList<>();
		Job[] jobs = {Job.TAVERNER, Job.FARMER, Job.COOK, Job.LUMBERJACK, Job.FISHERMAN};
		for (int i = 0; i < jobs.length; i++) {
			stations.add(new House.Workstation(workshop.east(i + 1), jobs[i]));
		}
		town.putHouse(new House(workshop, List.of(), List.of(), stations, 30));
		town.assignJobs();
		town.residents().keySet().forEach(id -> town.setMood(id, 7));
		assertEquals(TownTier.VILLAGE, town.updateTier().orElseThrow());
		assertEquals(TownTier.TOWN, town.tier());
		assertEquals(TownTier.TOWN.radius(), town.radius());
		// Un peu moins heureuse, elle garde son palier ; malheureuse, elle redescend.
		town.residents().keySet().forEach(id -> town.setMood(id, 4));
		assertTrue(town.updateTier().isEmpty());
		town.residents().keySet().forEach(id -> town.setMood(id, 3));
		assertEquals(TownTier.TOWN, town.updateTier().orElseThrow());
		assertEquals(TownTier.VILLAGE, town.tier());
	}

	@Test
	void moodIsComparedInTenthsAsShown() {
		Town town = town();
		List<UUID> ids = new java.util.ArrayList<>();
		for (int i = 0; i < 25; i++) {
			UUID id = UUID.randomUUID();
			town.welcome(id, "C" + i, 0);
			ids.add(id);
		}
		ids.forEach(id -> town.setMood(id, 5));
		town.setMood(ids.getFirst(), 4);
		// 4,96 s'affiche 5,0 : c'est rempli, pas « ✘ 5.0 / 5.0 ».
		assertEquals(new TownTier.Condition("mood", 50, 50, true), TownTier.TOWN.conditions(town).get(2));
	}

	@Test
	void theNextTierListsItsConditions() {
		Town town = town();
		for (int h = 0; h < 3; h++) {
			BlockPos plaque = new BlockPos(h * 5, 64, 20);
			town.putHouse(new House(plaque, List.of(plaque.east(), plaque.east(2), plaque.south()), List.of(), 30));
		}
		for (int i = 0; i < 10; i++) {
			town.welcome(UUID.randomUUID(), "C" + i, 0);
		}
		// Le village ne demande que des habitants et des maisons.
		assertEquals(2, TownTier.VILLAGE.conditions(town).size());
		// Pour la ville : assez d'habitants, mais pas le reste ; le bonheur est en dixièmes.
		assertEquals(List.of(new TownTier.Condition("population", 10, 10, true),
				new TownTier.Condition("houses", 3, 4, false), new TownTier.Condition("mood", 0, 50, false),
				new TownTier.Condition("jobs", 0, 5, false), new TownTier.Condition("building", 0, 1, false)),
				TownTier.TOWN.conditions(town));
		assertFalse(TownTier.TOWN.reachedBy(town));

		BlockPos workshop = new BlockPos(0, 64, 40);
		List<House.Workstation> stations = new java.util.ArrayList<>();
		Job[] jobs = {Job.TAVERNER, Job.FARMER, Job.COOK, Job.LUMBERJACK, Job.FISHERMAN};
		for (int i = 0; i < jobs.length; i++) {
			stations.add(new House.Workstation(workshop.east(i + 1), jobs[i]));
		}
		town.putHouse(new House(workshop, List.of(workshop.south()), List.of(), stations, 30));
		town.assignJobs();
		town.residents().keySet().forEach(id -> town.setMood(id, 5));
		// Tout y est, juste au seuil : les conditions et reachedBy disent la même chose.
		assertTrue(TownTier.TOWN.conditions(town).stream().allMatch(TownTier.Condition::met));
		assertTrue(TownTier.TOWN.reachedBy(town));
		assertEquals(new TownTier.Condition("building", 1, 1, true), TownTier.TOWN.conditions(town).get(4));
		// Une fois ville, elle garde son palier avec un point de bonheur de marge.
		town.updateTier();
		assertEquals(TownTier.TOWN, town.tier());
		assertEquals(new TownTier.Condition("mood", 50, 40, true), TownTier.TOWN.conditions(town).get(2));
	}

	@Test
	void tiersAskForMoreAndMoreHappiness() {
		assertEquals(5, TownTier.TOWN.minMood());
		assertEquals(6, TownTier.CITY.minMood());
		assertEquals(7, TownTier.MEGALOPOLIS.minMood());
	}

	@Test
	void theTavernSpacingShrinksWithLevelAppealAndOpenBorders() {
		assertEquals(3, Families.spacingDays(1, 0, false));
		// Chaque point d'attrait des monuments ôte un jour : la statue (1), puis les trois (4).
		assertEquals(2, Families.spacingDays(1, 1, false));
		assertEquals(1, Families.spacingDays(1, 4, false));
		assertEquals(2, Families.spacingDays(2, 0, false));
		assertEquals(1, Families.spacingDays(5, 0, false));
		assertEquals(1, Families.spacingDays(1, 0, true));
		assertEquals(2, Families.spacingDays(0, 0, true));
	}

	@Test
	void theTavernsFirstNewcomerComesTheNextMorning() {
		Families.setMinimum(2);
		try {
			Town town = town();
			BlockPos home = new BlockPos(0, 64, 20);
			town.putHouse(new House(home, List.of(home.east(), home.east(2), home.east(3), home.east(4)), List.of(),
					30));
			BlockPos tavern = new BlockPos(0, 64, 40);
			town.putHouse(new House(tavern, List.of(), List.of(), List.of(new House.Workstation(tavern.east(),
					Job.TAVERNER)), 30));
			town.welcome(UUID.randomUUID(), "A", 0);
			town.welcome(UUID.randomUUID(), "B", 0);
			town.assignJobs();
			town.residents().keySet().forEach(id -> town.setMood(id, 7));
			// La taverne n'a pas encore servi : le délai ordinaire, 4 jours moins son niveau (1).
			assertEquals(new Families.Growth("tavern", 3, 1), Families.growth(town, 1000, 1000));
			// Elle sert : le premier arrivant vient au matin suivant…
			town.chronicle().served(1000);
			assertEquals(1, Families.growth(town, 2000, 2000).days());
			assertEquals(0, Families.growth(town, 24000, 24000).days());
			// … même si l'heure du monde n'est pas le temps de jeu (une nuit dormie).
			assertEquals(0, Families.growth(town, 13000, 24000).days());
			// Les suivants attendent le délai ordinaire.
			town.welcome(UUID.randomUUID(), "C", 24000);
			town.residents().keySet().forEach(id -> town.setMood(id, 7));
			assertEquals(new Families.Growth("tavern", 3, 1), Families.growth(town, 24000, 24000));
			// Frontières ouvertes : deux jours de moins, au moins un.
			town.toggle(Decree.OPEN_BORDERS);
			town.residents().keySet().forEach(id -> town.setMood(id, 8));
			assertEquals(1, Families.growth(town, 24000, 24000).days());
		} finally {
			Families.setMinimum(-1);
		}
	}

	@Test
	void workstationsHireTheJobless() {
		Town town = town();
		BlockPos workshop = new BlockPos(30, 64, 30);
		BlockPos composter = workshop.east();
		BlockPos smoker = workshop.west();
		UUID alice = UUID.randomUUID();
		UUID bob = UUID.randomUUID();
		UUID carol = UUID.randomUUID();
		town.welcome(alice, "Alice", 0);
		town.welcome(bob, "Bob", 0);
		town.welcome(carol, "Carol", 0);
		town.putHouse(new House(workshop, List.of(), List.of(), List.of(new House.Workstation(composter, Job.FARMER),
				new House.Workstation(smoker, Job.COOK)), 20));
		var hired = town.assignJobs();
		assertEquals(2, hired.size());
		assertEquals(Job.FARMER, town.resident(alice).orElseThrow().job().orElseThrow().job());
		assertEquals(Job.COOK, town.resident(bob).orElseThrow().job().orElseThrow().job());
		assertTrue(town.resident(carol).orElseThrow().job().isEmpty());
		assertTrue(town.assignJobs().isEmpty());
		// Un atelier sans lit ne compte pas comme maison pour le palier.
		assertEquals(0, town.homes().size());

		// Le fumoir disparaît : le cuisinier perd son emploi, et le poste ne revient à personne.
		town.putHouse(new House(workshop, List.of(), List.of(), List.of(new House.Workstation(composter, Job.FARMER)), 20));
		assertTrue(town.resident(bob).orElseThrow().job().isEmpty());
		assertTrue(town.resident(alice).orElseThrow().job().isPresent());
		town.removeHouse(workshop);
		assertTrue(town.resident(alice).orElseThrow().job().isEmpty());
	}

	@Test
	void friendsAskToMarryAndMoveInTogether() {
		Town town = town();
		BlockPos other = new BlockPos(30, 64, 30);
		town.putHouse(new House(PLAQUE, List.of(BED_A), List.of(), 30));
		town.putHouse(new House(other, List.of(other.east(), other.west()), List.of(), 30));
		UUID alice = UUID.randomUUID();
		UUID bob = UUID.randomUUID();
		town.welcome(alice, "Alice Martin", 0);
		town.welcome(bob, "Bob Dubois", 0);
		// Pas encore assez proches.
		assertFalse(town.canAskToMarry(alice, bob));
		town.addAffinity(alice, bob, 50);
		assertEquals(50, town.affinity(bob, alice));
		assertTrue(town.askToMarry(alice, bob, 10).isEmpty());
		town.addAffinity(alice, bob, 30);
		MarriageRequest request = town.askToMarry(alice, bob, 10).orElseThrow();
		// Une seule demande à la fois pour chacun.
		assertTrue(town.askToMarry(bob, alice, 11).isEmpty());
		assertTrue(town.marry(request));
		assertEquals(bob, town.resident(alice).orElseThrow().spouse().orElseThrow());
		assertEquals(alice, town.resident(bob).orElseThrow().spouse().orElseThrow());
		// Mariés, ils vivent dans la maison qui a deux lits pour eux.
		assertEquals(other, town.resident(alice).orElseThrow().home().orElseThrow());
		assertEquals(other, town.resident(bob).orElseThrow().home().orElseThrow());
		assertTrue(town.marriageRequests().isEmpty());
		assertEquals(1, town.couples().size());
		// Séparés (MC-67), chacun redevient célibataire ; la maison reste la leur.
		town.divorce(alice, bob);
		assertTrue(town.resident(alice).orElseThrow().spouse().isEmpty());
		assertTrue(town.resident(bob).orElseThrow().spouse().isEmpty());
		assertEquals(0, town.couples().size());
		town.marry(town.askToMarry(alice, bob, 20).orElseThrow());
	}

	@Test
	void separatedSpousesMoveInTogetherOnceAHouseHasRoom() {
		Town town = town();
		BlockPos second = new BlockPos(30, 64, 30);
		town.putHouse(new House(PLAQUE, List.of(BED_A), List.of(), 30));
		town.putHouse(new House(second, List.of(second.east()), List.of(), 30));
		UUID alice = UUID.randomUUID();
		UUID bob = UUID.randomUUID();
		town.welcome(alice, "Alice Martin", 0);
		town.welcome(bob, "Bob Dubois", 0);
		town.addAffinity(alice, bob, 100);
		town.marry(town.askToMarry(alice, bob, 0).orElseThrow());
		// Deux maisons d'un lit : ils restent séparés.
		assertFalse(town.resident(alice).orElseThrow().home().equals(town.resident(bob).orElseThrow().home()));
		assertTrue(town.reunite().isEmpty());
		// Une maison de trois lits : ils y emménagent, avec un lit pour l'enfant.
		BlockPos family = new BlockPos(50, 64, 50);
		town.putHouse(new House(family, List.of(family.east(), family.west(), family.north()), List.of(), 40));
		assertEquals(1, town.reunite().size());
		assertEquals(family, town.resident(alice).orElseThrow().home().orElseThrow());
		assertEquals(family, town.resident(bob).orElseThrow().home().orElseThrow());
	}

	@Test
	void inAFullTownASpouseSwapsBedsWithASingleNeighbour() {
		Town town = town();
		BlockPos second = new BlockPos(30, 64, 30);
		town.putHouse(new House(PLAQUE, List.of(BED_A, BED_B), List.of(), 30));
		UUID alice = UUID.randomUUID();
		UUID claire = UUID.randomUUID();
		town.welcome(alice, "Alice Martin", 0);
		town.welcome(claire, "Claire Petit", 0);
		town.putHouse(new House(second, List.of(second.east()), List.of(), 30));
		UUID bob = UUID.randomUUID();
		town.welcome(bob, "Bob Dubois", 0);
		assertEquals(second, town.resident(bob).orElseThrow().home().orElseThrow());
		town.addAffinity(alice, bob, 100);
		town.marry(town.askToMarry(alice, bob, 0).orElseThrow());
		// Bob prend le lit de Claire, qui prend le sien.
		assertEquals(PLAQUE, town.resident(bob).orElseThrow().home().orElseThrow());
		assertEquals(PLAQUE, town.resident(alice).orElseThrow().home().orElseThrow());
		assertEquals(second, town.resident(claire).orElseThrow().home().orElseThrow());
	}

	@Test
	void nobodyMovesIntoAFamilysHome() {
		Town town = town();
		town.putHouse(new House(PLAQUE, List.of(BED_A, BED_B, PLAQUE.north()), List.of(), 40));
		UUID alice = UUID.randomUUID();
		UUID bob = UUID.randomUUID();
		town.welcome(alice, "Alice Martin", 0);
		town.welcome(bob, "Bob Dubois", 0);
		town.addAffinity(alice, bob, 100);
		town.marry(town.askToMarry(alice, bob, 0).orElseThrow());
		// Le troisième lit est pour l'enfant : un nouveau venu n'y dort pas, et n'est pas attendu.
		assertEquals(0, town.freeBeds());
		UUID dan = UUID.randomUUID();
		assertTrue(town.welcome(dan, "Daniel Roux", 0).home().isEmpty());
		Resident child = town.born(UUID.randomUUID(), "Léon Martin", alice, bob, 100, 100 + 72000);
		assertEquals(PLAQUE, child.home().orElseThrow());
	}

	@Test
	void aRefusedRequestCoolsThingsDown() {
		Town town = town();
		UUID alice = UUID.randomUUID();
		UUID bob = UUID.randomUUID();
		town.welcome(alice, "Alice", 0);
		town.welcome(bob, "Bob", 0);
		town.addAffinity(alice, bob, 100);
		town.refuse(town.askToMarry(alice, bob, 0).orElseThrow());
		assertEquals(80, town.affinity(alice, bob));
		assertTrue(town.resident(alice).orElseThrow().spouse().isEmpty());
	}

	@Test
	void childrenAreBornHomeAndGrowUp() {
		Town town = town();
		town.putHouse(new House(PLAQUE, List.of(BED_A, BED_B, PLAQUE.north()), List.of(), 40));
		UUID alice = UUID.randomUUID();
		UUID bob = UUID.randomUUID();
		town.welcome(alice, "Alice Martin", 0);
		town.welcome(bob, "Bob Dubois", 0);
		town.addAffinity(alice, bob, 100);
		town.marry(town.askToMarry(alice, bob, 0).orElseThrow());
		UUID baby = UUID.randomUUID();
		Resident child = town.born(baby, "Léon Martin", alice, bob, 100, 100 + 72000);
		assertTrue(child.isChild());
		assertEquals(PLAQUE, child.home().orElseThrow());
		assertEquals("Martin", town.resident(alice).orElseThrow().surname());
		assertEquals(100, town.resident(alice).orElseThrow().lastBirth());
		// Un enfant ne travaille pas.
		BlockPos workshop = new BlockPos(40, 64, 40);
		town.putHouse(new House(workshop, List.of(), List.of(), List.of(new House.Workstation(workshop.east(), Job.FARMER),
				new House.Workstation(workshop.west(), Job.COOK), new House.Workstation(workshop.south(), Job.LUMBERJACK)), 20));
		town.assignJobs();
		assertTrue(town.resident(baby).orElseThrow().job().isEmpty());
		assertTrue(town.growUp(1000).isEmpty());
		assertEquals(List.of(baby), town.growUp(100 + 72000));
		assertFalse(town.resident(baby).orElseThrow().isChild());
	}

	@Test
	void aWidowLosesTheirSpouse() {
		Town town = town();
		UUID alice = UUID.randomUUID();
		UUID bob = UUID.randomUUID();
		town.welcome(alice, "Alice", 0);
		town.welcome(bob, "Bob", 0);
		town.addAffinity(alice, bob, 100);
		town.marry(town.askToMarry(alice, bob, 0).orElseThrow());
		town.farewell(bob);
		assertTrue(town.resident(alice).orElseThrow().spouse().isEmpty());
	}

	@Test
	void biggerTownsDrawMoreRaidWaves() {
		assertEquals(1, Raids.waves(5, 2));
		assertEquals(3, Raids.waves(10, 4));
		assertEquals(Raids.MAX_WAVES, Raids.waves(200, 100));
		assertTrue(Raids.waveSize(3, 40) > Raids.waveSize(1, 8));
		assertEquals(12, Raids.waveSize(7, 500));
	}

	@Test
	void theMayorManagesWithDeputies() {
		UUID mayor = UUID.randomUUID();
		Town town = Town.found("Valombre", Level.OVERWORLD, HALL, mayor, "Maire", 0);
		UUID deputy = UUID.randomUUID();
		assertTrue(town.canManage(mayor));
		assertFalse(town.canManage(deputy));
		assertTrue(town.addDeputy(deputy));
		assertTrue(town.canManage(deputy));
		assertFalse(town.addDeputy(mayor));
		town.setMayor(deputy, "Adjoint");
		assertEquals(deputy, town.mayor());
		assertFalse(town.deputies().contains(deputy));
	}

	@Test
	void namesAreDrawnFromTheLists() {
		java.util.Random random = new java.util.Random(42);
		String town = Names.town(random::nextInt);
		String citizen = Names.citizen(Gender.random(random::nextInt), random::nextInt);
		assertFalse(town.isBlank());
		assertEquals(2, citizen.split(" ").length);
	}

	/** Une maison de quatre lits, à cette place. */
	private static House fourBeds(BlockPos plaque) {
		return new House(plaque, List.of(plaque.east(), plaque.west(), plaque.north(), plaque.south()), List.of(), 40);
	}

	/** Une femme et un homme qui arrivent en ville. */
	private static UUID[] arrive(Town town, int n) {
		UUID[] couple = {UUID.randomUUID(), UUID.randomUUID()};
		town.welcome(couple[0], "Femme " + n, Gender.FEMALE, 0);
		town.welcome(couple[1], "Homme " + n, Gender.MALE, 0);
		return couple;
	}

	/** Le maire les marie, là où ils logent. */
	private static void wed(Town town, UUID[] couple) {
		town.addAffinity(couple[0], couple[1], 100);
		town.marry(town.askToMarry(couple[0], couple[1], 0).orElseThrow());
	}

	@Test
	void couplesInAFullHouseMoveWhereAChildHasABed() {
		Town town = town();
		// Quatre maisons de quatre lits ; les huit premiers arrivants remplissent les deux premières.
		for (int i = 0; i < 4; i++) {
			town.putHouse(fourBeds(new BlockPos(20 * i, 64, 100)));
		}
		List<UUID[]> couples = new java.util.ArrayList<>();
		for (int i = 0; i < 4; i++) {
			couples.add(arrive(town, i));
		}
		couples.forEach(couple -> wed(town, couple));
		town.reunite();
		// Chaque couple a son lit libre pour un enfant, et l'on ne déménage plus.
		for (UUID[] couple : couples) {
			BlockPos home = town.resident(couple[0]).orElseThrow().home().orElseThrow();
			assertEquals(home, town.resident(couple[1]).orElseThrow().home().orElseThrow());
			assertTrue(town.freeBedIn(home).isPresent());
		}
		assertTrue(town.reunite().isEmpty());
	}

	@Test
	void aCoupleWithNoRoomAnywhereStays() {
		Town town = town();
		town.putHouse(fourBeds(PLAQUE));
		UUID[] first = arrive(town, 1);
		UUID[] second = arrive(town, 2);
		wed(town, first);
		wed(town, second);
		assertTrue(town.reunite().isEmpty());
		assertEquals(PLAQUE, town.resident(first[0]).orElseThrow().home().orElseThrow());
		assertEquals(PLAQUE, town.resident(second[1]).orElseThrow().home().orElseThrow());
	}

	@Test
	void theMayorGivesACitizenAFreePostOfAnotherJob() {
		Town town = town();
		BlockPos workshop = new BlockPos(40, 64, 40);
		town.putHouse(new House(workshop, List.of(), List.of(),
				List.of(new House.Workstation(workshop.east(), Job.FARMER)), 30));
		UUID worker = UUID.randomUUID();
		town.welcome(worker, "Alice Martin", 0);
		town.assignJobs();
		// Pas de poste de livreur : rien ne change.
		assertTrue(town.reassign(worker, Job.COURIER, 0).isEmpty());
		BlockPos depot = new BlockPos(60, 64, 60);
		town.putHouse(new House(depot, List.of(), List.of(),
				List.of(new House.Workstation(depot.east(), Job.COURIER)), 30));
		// Tout le monde travaille déjà : la table de cartographie attend.
		assertTrue(town.assignJobs().isEmpty());
		assertEquals(1, town.vacancies(0).get(Job.COURIER).size());
		assertEquals(Job.COURIER, town.reassign(worker, Job.COURIER, 0).orElseThrow().job());
		assertEquals(depot.east(), town.resident(worker).orElseThrow().job().orElseThrow().station());
		// Son ancien poste est libre, pour un sans-emploi.
		assertEquals(1, town.vacancies(0).get(Job.FARMER).size());
		assertTrue(town.reassign(worker, Job.COURIER, 0).isEmpty());
	}
}
