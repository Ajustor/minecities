package com.ajustor.minecities.town;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BelfriesTest {
	@Test
	void ringsOncePerMorning() {
		// L'aube et la première heure du jour suivant : le même matin, une seule volée.
		assertTrue(Belfries.morning(23500));
		assertTrue(Belfries.morning(24000 + 999));
		assertFalse(Belfries.morning(6000));
		assertFalse(Belfries.morning(23499));
		assertEquals(Belfries.morningOf(23500), Belfries.morningOf(24000 + 999));
		assertNotEquals(Belfries.morningOf(23500), Belfries.morningOf(24000 + 23500));
	}
}
