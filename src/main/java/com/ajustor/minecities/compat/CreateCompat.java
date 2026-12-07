package com.ajustor.minecities.compat;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;

/**
 * Create (le portage Fabric « Create Fly »), tout à fait facultatif : le mod ne compile pas contre lui,
 * il en reconnaît les blocs et les objets par leur nom. Sans Create, l'ingénieur mécanique, son atelier
 * et ses ouvrages n'existent pas.
 */
public final class CreateCompat {
	public static final String MOD_ID = "create";

	private CreateCompat() {
	}

	/** Create est-il dans le jeu ? */
	public static boolean loaded() {
		return FabricLoader.getInstance().isModLoaded(MOD_ID);
	}

	/** Un objet de Create, par son nom ; vide sans Create (ou s'il n'existe plus). */
	public static Optional<Item> item(String name) {
		if (!loaded()) {
			return Optional.empty();
		}
		Item item = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(MOD_ID, name));
		return item == Items.AIR ? Optional.empty() : Optional.of(item);
	}

	/** Ce bloc est-il ce bloc de Create ? */
	public static boolean is(BlockState state, String name) {
		Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
		return id.getNamespace().equals(MOD_ID) && id.getPath().equals(name);
	}
}
