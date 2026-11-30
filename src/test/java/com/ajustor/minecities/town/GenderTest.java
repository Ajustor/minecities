package com.ajustor.minecities.town;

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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Femmes et hommes : les prénoms, les mondes d'avant les genres, et qui peut avoir des enfants. */
class GenderTest {
	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static Resident read(String json) {
		return Resident.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
	}

	@Test
	void oldSavesTakeTheGenderOfTheFirstName() {
		assertEquals(Gender.FEMALE, read("{\"name\": \"Alice Martin\"}").gender());
		assertEquals(Gender.FEMALE, read("{\"name\": \"Élise Roux\"}").gender());
		assertEquals(Gender.MALE, read("{\"name\": \"Hugo Dubois\"}").gender());
		assertEquals(Gender.MALE, read("{\"name\": \"Raphaël Blanc\"}").gender());
		// Un nom donné par le joueur : toujours le même genre, à chaque chargement.
		Gender bob = read("{\"name\": \"Bob\"}").gender();
		for (int i = 0; i < 5; i++) {
			assertEquals(bob, read("{\"name\": \"Bob\"}").gender());
		}
		// Une fois enregistré, le genre ne dépend plus du prénom.
		assertEquals(Gender.MALE, read("{\"name\": \"Alice Martin\", \"gender\": \"male\"}").gender());
		Resident alice = read("{\"name\": \"Alice Martin\"}");
		Resident again = Resident.CODEC.parse(JsonOps.INSTANCE,
				Resident.CODEC.encodeStart(JsonOps.INSTANCE, alice).getOrThrow()).getOrThrow();
		assertEquals(alice, again);
	}

	@Test
	void firstNamesMatchTheGender() {
		java.util.Random random = new java.util.Random(7);
		for (int i = 0; i < 200; i++) {
			assertEquals(Gender.FEMALE, Names.genderOf(Names.citizen(Gender.FEMALE, random::nextInt)));
			assertEquals(Gender.MALE, Names.genderOf(Names.citizen(Gender.MALE, random::nextInt)));
			assertEquals(Gender.FEMALE, Names.genderOf(Names.firstName(Gender.FEMALE, random::nextInt) + " Martin"));
		}
		assertEquals(2, Names.citizen(Gender.MALE, random::nextInt).split(" ").length);
	}

	@Test
	void onlyAWomanAndAManHaveChildren() {
		Town town = Town.found("Valombre", Level.OVERWORLD, new BlockPos(0, 64, 0), UUID.randomUUID(), "Maire", 0);
		BlockPos plaque = new BlockPos(10, 64, 10);
		town.putHouse(new House(plaque, List.of(plaque.east(), plaque.west(), plaque.north()), List.of(), 40));
		UUID alice = UUID.randomUUID();
		UUID hugo = UUID.randomUUID();
		UUID zoe = UUID.randomUUID();
		town.welcome(alice, "Alice Martin", Gender.FEMALE, 0);
		town.welcome(hugo, "Hugo Dubois", Gender.MALE, 0);
		town.welcome(zoe, "Zoé Roux", 0);
		assertEquals(Gender.FEMALE, town.resident(zoe).orElseThrow().gender());

		// La mère est la femme, dans un sens comme dans l'autre.
		assertArrayEquals(new UUID[]{alice, hugo}, Families.parents(town, alice, hugo).orElseThrow());
		assertArrayEquals(new UUID[]{alice, hugo}, Families.parents(town, hugo, alice).orElseThrow());
		// Deux femmes peuvent se marier, mais n'ont pas d'enfant.
		assertTrue(Families.parents(town, alice, zoe).isEmpty());

		// Mariées et logées ensemble, sans lit libre : elles ne réclament pas de lit pour un enfant.
		town.addAffinity(alice, zoe, 100);
		assertTrue(town.marry(town.askToMarry(alice, zoe, 0).orElseThrow()));
		assertEquals(town.resident(alice).orElseThrow().home(), town.resident(zoe).orElseThrow().home());
		assertFalse(Families.waitingForBed(town, 100_000));
	}

	@Test
	void childrenAreBornGirlsOrBoys() {
		Town town = Town.found("Valombre", Level.OVERWORLD, new BlockPos(0, 64, 0), UUID.randomUUID(), "Maire", 0);
		UUID alice = UUID.randomUUID();
		UUID hugo = UUID.randomUUID();
		town.welcome(alice, "Alice Martin", 0);
		town.welcome(hugo, "Hugo Dubois", 0);
		Resident girl = town.born(UUID.randomUUID(), "Rose Martin", Gender.FEMALE, alice, hugo, 100, 72100);
		Resident boy = town.born(UUID.randomUUID(), "Léon Martin", Gender.MALE, alice, hugo, 100, 72100);
		assertEquals(Gender.FEMALE, girl.gender());
		assertEquals(Gender.MALE, boy.gender());
		assertTrue(girl.isChild());
	}
}
