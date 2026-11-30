package com.ajustor.minecities.town;

import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les commandes des joueurs : la limite par joueur, l'ordre de service, ce qui attend d'être retiré. */
class OrdersTest {
	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void aPlayerHasAtMostThreeOrders() {
		Orders orders = new Orders();
		UUID alice = UUID.randomUUID();
		UUID bob = UUID.randomUUID();
		for (int i = 0; i < Orders.MAX_PER_PLAYER; i++) {
			assertTrue(orders.place(alice, Items.BRICKS, 1, Job.MASON).isPresent());
		}
		assertTrue(orders.place(alice, Items.BOOK, 1, Job.LIBRARIAN).isEmpty());
		// Un autre joueur a ses propres commandes.
		assertTrue(orders.place(bob, Items.BOOK, 1, Job.LIBRARIAN).isPresent());
		// Une commande annulée (par son seul auteur) libère une place.
		UUID first = orders.of(alice).getFirst().id();
		assertFalse(orders.cancel(bob, first));
		assertTrue(orders.cancel(alice, first));
		assertTrue(orders.place(alice, Items.BOOK, 1, Job.LIBRARIAN).isPresent());
	}

	@Test
	void ordersAreServedInTheOrderTheyWerePlacedForTheirJob() {
		Orders orders = new Orders();
		UUID alice = UUID.randomUUID();
		UUID bob = UUID.randomUUID();
		orders.place(alice, Items.BRICKS, 1, Job.MASON);
		orders.place(bob, Items.BOOK, 1, Job.LIBRARIAN);
		orders.place(bob, Items.STONE_BRICKS, 1, Job.MASON);
		List<Orders.Order> mason = orders.pending(Job.MASON);
		assertEquals(List.of(alice, bob), mason.stream().map(Orders.Order::player).toList());
		assertEquals(Items.BRICKS, mason.getFirst().item());
		assertEquals(1, orders.pending(Job.LIBRARIAN).size());
		assertTrue(orders.pending(Job.JEWELER).isEmpty());
	}

	@Test
	void aFulfilledOrderWaitsForItsPlayer() {
		Orders orders = new Orders();
		UUID alice = UUID.randomUUID();
		Orders.Order panes = orders.place(alice, Items.GLASS_PANE, 16, Job.GLASSBLOWER).orElseThrow();
		Orders.Order more = orders.place(alice, Items.GLASS_PANE, 16, Job.GLASSBLOWER).orElseThrow();
		assertTrue(orders.fulfil(panes.id()).isPresent());
		// Déjà faite (ou annulée) : un second artisan n'en fait rien.
		assertTrue(orders.fulfil(panes.id()).isEmpty());
		orders.fulfil(more.id());
		assertTrue(orders.of(alice).isEmpty());
		// Les deux fournées s'additionnent.
		assertEquals(java.util.Map.of(Items.GLASS_PANE, 32), orders.ready(alice));
		assertEquals(java.util.Map.of(Items.GLASS_PANE, 32), orders.withdraw(alice));
		assertTrue(orders.ready(alice).isEmpty());
	}

	@Test
	void ordersSurviveSavingAndOldTownsHaveNone() {
		Town town = Town.found("Valombre", Level.OVERWORLD, new BlockPos(0, 64, 0), UUID.randomUUID(), "Maire", 0);
		assertTrue(town.orders().pending(Job.MASON).isEmpty());
		UUID alice = UUID.randomUUID();
		town.orders().place(alice, Items.BRICKS, 1, Job.MASON);
		Orders.Order done = town.orders().place(alice, Items.BOOK, 1, Job.LIBRARIAN).orElseThrow();
		town.orders().fulfil(done.id());
		com.google.gson.JsonElement saved = Town.CODEC.encodeStart(JsonOps.INSTANCE, town).getOrThrow();
		Town read = Town.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
		assertEquals(1, read.orders().pending(Job.MASON).size());
		assertEquals(java.util.Map.of(Items.BOOK, 1), read.orders().ready(alice));
		// Une ville d'avant les commandes se relit sans.
		saved.getAsJsonObject().remove("orders");
		saved.getAsJsonObject().remove("pickups");
		assertTrue(Town.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow().orders().of(alice).isEmpty());
	}
}
