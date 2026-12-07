package com.ajustor.minecities.citizen;

import com.ajustor.minecities.citizen.CraftGoal.Craft;
import com.ajustor.minecities.compat.CreateCompat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Les ouvrages de l'ingénieur mécanique, d'après les machines de Create qu'il fait tourner dans son
 * atelier : la meule et le mixeur (la pâte, que le boulanger cuit en pain), la presse (les plaques), le
 * mixeur (l'alliage d'andésite), la meule encore (le gravier, puis le silex des archers). Les objets de
 * Create se cherchent à l'appel : sans Create, la liste est vide.
 */
final class Engineering {
	/** La pâte : deux blés moulus et pétris en font trois (la meule rend un peu plus de farine). */
	static final int WHEAT_PER_BATCH = 2;
	static final int DOUGH_PER_BATCH = 3;

	private static List<Craft> recipes;

	private Engineering() {
	}

	/** Ses ouvrages, du plus utile à la ville au plus simple ; vide sans Create. */
	static synchronized List<Craft> recipes() {
		if (recipes == null) {
			if (!CreateCompat.loaded()) {
				return List.of();
			}
			List<Craft> list = new ArrayList<>();
			dough().ifPresent(dough -> list.add(new Craft(List.of(CraftGoal.of(Items.WHEAT, WHEAT_PER_BATCH)),
					new ItemStack(dough, DOUGH_PER_BATCH), 32)));
			CreateCompat.item("andesite_alloy").ifPresent(alloy -> list.add(new Craft(
					List.of(CraftGoal.of(Items.ANDESITE, 9), CraftGoal.of(Items.IRON_INGOT, 1)),
					new ItemStack(alloy, 9), 64)));
			CreateCompat.item("iron_sheet").ifPresent(sheet -> list.add(new Craft(
					List.of(CraftGoal.of(Items.IRON_INGOT, 1)), new ItemStack(sheet), 16)));
			CreateCompat.item("copper_sheet").ifPresent(sheet -> list.add(new Craft(
					List.of(CraftGoal.of(Items.COPPER_INGOT, 1)), new ItemStack(sheet), 16)));
			list.add(new Craft(List.of(CraftGoal.of(Items.GRAVEL, 1)), new ItemStack(Items.FLINT), 16));
			list.add(new Craft(List.of(CraftGoal.of(Items.COBBLESTONE, 1)), new ItemStack(Items.GRAVEL), 16));
			recipes = List.copyOf(list);
		}
		return recipes;
	}

	/** La pâte de Create, que le boulanger cuit en pain ; vide sans Create. */
	static Optional<Item> dough() {
		return CreateCompat.item("dough");
	}
}
