package com.ajustor.minecities.town;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BudgetTest {
	@Test
	void everyTaxWeighsOnMood() {
		assertEquals(0, Budget.TaxRate.NONE.emeralds());
		assertEquals(0, Budget.TaxRate.NONE.mood());
		// Plus l'impôt rapporte, plus il pèse : ne rien lever reste un vrai choix.
		Budget.TaxRate[] rates = {Budget.TaxRate.LOW, Budget.TaxRate.NORMAL, Budget.TaxRate.HIGH};
		for (int i = 0; i < rates.length; i++) {
			assertTrue(rates[i].mood() < 0, rates[i].serializedName());
			if (i > 0) {
				assertTrue(rates[i].emeralds() > rates[i - 1].emeralds());
				assertTrue(rates[i].mood() < rates[i - 1].mood());
			}
		}
	}

	@Test
	void worksGetDearerWithTheLevel() {
		assertEquals(0, Budget.cost(1));
		assertEquals(8, Budget.cost(2));
		assertEquals(32, Budget.cost(3));
		assertEquals(96, Budget.cost(4));
	}
}
