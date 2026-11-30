package com.ajustor.minecities.town;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les naissances : le tirage de midi, la grossesse de neuf jours, et sa sauvegarde. */
class BirthTest {
	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void conceptionIsRolledAtNoonOncePerDay() {
		long day3 = 3 * 24000L;
		// Le matin et la nuit : pas de tirage.
		assertFalse(Families.noonRoll(day3 + 1000, Long.MIN_VALUE));
		assertFalse(Families.noonRoll(day3 + 13000, Long.MIN_VALUE));
		// À midi, et l'après-midi qui rattrape un relevé manqué.
		assertTrue(Families.noonRoll(day3 + 6000, Long.MIN_VALUE));
		assertTrue(Families.noonRoll(day3 + 9000, 2));
		// Une fois par jour.
		assertFalse(Families.noonRoll(day3 + 6100, 3));
		assertTrue(Families.noonRoll(day3 + 24000 + 6000, 3));
		assertEquals(3, Families.day(day3 + 6000));
	}

	@Test
	void theChildIsDueAtNoonNineDaysLater() {
		long conceived = 3 * 24000L + 6200;
		long due = Families.dueAt(conceived);
		assertEquals(12 * 24000L + 6000, due);
		assertEquals(9, Families.daysLeft(due, conceived));
		assertEquals(1, Families.daysLeft(due, due - 100));
		assertEquals(0, Families.daysLeft(due, due));
		assertEquals(0, Families.daysLeft(due, due + 5000));
		assertTrue(Families.isNoon(due));
	}

	@Test
	void pregnancyIsSavedAndEndsAtBirth() {
		Town town = Town.found("Valombre", Level.OVERWORLD, new BlockPos(0, 64, 0), UUID.randomUUID(), "Maire", 0);
		BlockPos plaque = new BlockPos(10, 64, 10);
		town.putHouse(new House(plaque, List.of(plaque.east(), plaque.west(), plaque.north()), List.of(), 40));
		UUID alice = UUID.randomUUID();
		UUID bob = UUID.randomUUID();
		town.welcome(alice, "Alice Martin", 0);
		town.welcome(bob, "Bob Dubois", 0);
		town.addAffinity(alice, bob, 100);
		town.marry(town.askToMarry(alice, bob, 0).orElseThrow());
		town.expecting(alice, new Resident.Pregnancy(bob, 6000, Families.dueAt(6000)));

		Resident saved = town.resident(alice).orElseThrow();
		Resident read = Resident.CODEC.parse(JsonOps.INSTANCE,
				Resident.CODEC.encodeStart(JsonOps.INSTANCE, saved).getOrThrow()).getOrThrow();
		assertEquals(saved, read);
		// Un monde d'avant les grossesses se charge tel quel.
		JsonObject old = JsonParser.parseString("{\"name\": \"Alice Martin\"}").getAsJsonObject();
		assertTrue(Resident.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow().pregnancy().isEmpty());

		town.born(UUID.randomUUID(), "Léon Martin", alice, bob, 100, 100 + 72000);
		assertTrue(town.resident(alice).orElseThrow().pregnancy().isEmpty());
	}
}
