package com.ajustor.minecities.town;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les souhaits : ce qu'on souhaite selon le palier, et quand le souhait s'éteint. */
class WishTest {
	@Test
	void thePoolGrowsWithTheTier() {
		assertTrue(Wish.pool(0).contains("minecraft:apple"));
		assertFalse(Wish.pool(0).contains("minecraft:cake"));
		assertTrue(Wish.pool(1).containsAll(Wish.pool(0)));
		assertTrue(Wish.pool(1).contains("minecraft:cake"));
		assertFalse(Wish.pool(1).contains("minecities:gold_ring"));
		assertTrue(Wish.pool(2).contains("minecities:gold_ring"));
		// La mégalopole garde la table de la grande ville.
		assertEquals(Wish.pool(2), Wish.pool(3));
	}

	@Test
	void aWishIsDrawnFromThePoolAndExpiresAfterThreeDays() {
		for (int seed = 0; seed < 20; seed++) {
			int s = seed;
			Wish wish = Wish.draw(0, "", 1000, n -> s % n);
			assertTrue(Wish.pool(0).contains(wish.item()));
			assertEquals(1000 + Wish.LIFETIME, wish.expiresAt());
		}
		Wish wish = new Wish("minecraft:apple", 1000 + Wish.LIFETIME);
		assertFalse(wish.expired(1000 + Wish.LIFETIME - 1));
		assertTrue(wish.expired(1000 + Wish.LIFETIME));
	}

	@Test
	void aFavoriteIsWishedOnlyOnceItsTierIsReached() {
		// Le bibliothécaire aime les livres, mais pas de livre au village.
		assertEquals("minecraft:book", Wish.draw(1, "librarian", 0, n -> 0).item());
		assertFalse(Wish.draw(0, "librarian", 0, n -> 0).item().equals("minecraft:book"));
	}

	@Test
	void anOldResidentLoadsWithoutWish() {
		JsonObject old = JsonParser.parseString("{\"name\":\"Jeanne Martin\"}").getAsJsonObject();
		Resident r = Resident.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow();
		assertEquals(Optional.empty(), r.wish());
		assertEquals(0L, r.wishGranted());
		Resident wishing = r.wishing(Optional.of(new Wish("minecraft:cake", 500)));
		Resident read = Resident.CODEC.parse(JsonOps.INSTANCE,
				Resident.CODEC.encodeStart(JsonOps.INSTANCE, wishing).getOrThrow()).getOrThrow();
		assertEquals(wishing, read);
		Resident granted = read.granted(900);
		assertEquals(Optional.empty(), granted.wish());
		assertEquals(900L, granted.wishGranted());
	}
}
