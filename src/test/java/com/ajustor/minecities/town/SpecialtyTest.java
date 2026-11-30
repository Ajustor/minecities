package com.ajustor.minecities.town;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpecialtyTest {
	@Test
	void specialtySpeedsItsJobsAndSlowsTheOthers() {
		assertEquals(Specialty.BONUS, Specialty.FARMING.pace(Job.FARMER));
		assertEquals(Specialty.BONUS, Specialty.FARMING.pace(Job.BAKER));
		assertEquals(Specialty.MALUS, Specialty.FARMING.pace(Job.MINER));
		assertEquals(Specialty.MALUS, Specialty.FARMING.pace(Job.MERCHANT));
		assertEquals(Specialty.BONUS, Specialty.MINING.pace(Job.GLASSBLOWER));
		assertEquals(Specialty.MALUS, Specialty.MINING.pace(Job.CARPENTER));
		assertEquals(Specialty.BONUS, Specialty.CRAFTS.pace(Job.BUILDER));
		assertEquals(Specialty.MALUS, Specialty.CRAFTS.pace(Job.COOK));
		// Marchande : pas de bonus, mais la production ralentit.
		assertEquals(1f, Specialty.TRADE.pace(Job.MERCHANT));
		assertEquals(Specialty.MALUS, Specialty.TRADE.pace(Job.FARMER));
		assertEquals(2, Specialty.TRADE.earnings());
		assertEquals(1, Specialty.MINING.earnings());
		// Sans spécialité, et pour les métiers à part, rien ne change.
		for (Job job : Job.values()) {
			assertEquals(1f, Specialty.NONE.pace(job));
		}
		for (Specialty specialty : Specialty.values()) {
			for (Job job : new Job[]{Job.GUARD, Job.ARCHER, Job.DOCTOR, Job.COURIER, Job.TAVERNER, Job.INVENTOR}) {
				assertEquals(1f, specialty.pace(job), specialty + " " + job);
			}
		}
	}

	@Test
	void specialtyChangesOnceAWeek() {
		assertTrue(Specialty.ready(-1, 0));
		assertEquals(0, Specialty.daysLeft(-1, 0));
		long changed = 100_000;
		assertFalse(Specialty.ready(changed, changed));
		assertEquals(7, Specialty.daysLeft(changed, changed));
		assertEquals(1, Specialty.daysLeft(changed, changed + Specialty.COOLDOWN - 1));
		assertTrue(Specialty.ready(changed, changed + Specialty.COOLDOWN));
	}

	@Test
	void specialtyIsSavedAndOldTownsHaveNone() {
		Town town = Town.found("Spé", net.minecraft.world.level.Level.OVERWORLD, net.minecraft.core.BlockPos.ZERO,
				java.util.UUID.randomUUID(), "maire", 0L);
		assertEquals(Specialty.NONE, town.specialty());
		town.specialize(Specialty.MINING, 1234);
		Town loaded = Town.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
				Town.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, town).getOrThrow()).getOrThrow();
		assertEquals(Specialty.MINING, loaded.specialty());
		assertEquals(1234, loaded.specialtyChanged());
	}
}
