package com.ajustor.minecities.compat;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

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

	/**
	 * Le bloc qui commande ce coffre-fort de Create (un coffre-fort de plusieurs blocs n'en a qu'un) ; vide
	 * si ce n'est pas un coffre-fort, ou si Create a changé.
	 */
	public static Optional<BlockPos> vaultController(BlockEntity entity) {
		if (entity == null || !is(entity.getBlockState(), "item_vault")) {
			return Optional.empty();
		}
		try {
			Object controller = entity.getClass().getMethod("getControllerBE").invoke(entity);
			return controller instanceof BlockEntity be ? Optional.of(be.getBlockPos()) : Optional.empty();
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			return Optional.empty();
		}
	}

	/**
	 * Le contenu de tout le coffre-fort de Create commandé depuis {@code controller} : chacun de ses blocs
	 * garde ses propres cases, on les met bout à bout. Vide si ce n'est pas un coffre-fort.
	 */
	public static Optional<Container> vault(Level level, BlockPos controller) {
		BlockEntity start = level.getBlockEntity(controller);
		if (vaultController(start).filter(controller::equals).isEmpty()) {
			return Optional.empty();
		}
		try {
			List<Container> parts = new ArrayList<>();
			Set<BlockPos> seen = new HashSet<>();
			Deque<BlockPos> next = new ArrayDeque<>(List.of(controller));
			while (!next.isEmpty() && seen.size() < 512) {
				BlockPos pos = next.poll();
				if (!seen.add(pos) || !level.isLoaded(pos)) {
					continue;
				}
				BlockEntity part = level.getBlockEntity(pos);
				if (vaultController(part).filter(controller::equals).isEmpty()) {
					continue;
				}
				Method inventory = part.getClass().getMethod("getInventoryOfBlock");
				if (inventory.invoke(part) instanceof Container c) {
					parts.add(c);
				}
				for (Direction d : Direction.values()) {
					next.add(pos.relative(d));
				}
			}
			return parts.isEmpty() ? Optional.empty() : Optional.of(new Joined(parts));
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			return Optional.empty();
		}
	}

	/** Plusieurs contenants vus comme un seul, case après case. */
	private record Joined(List<Container> parts) implements Container {
		private int[] at(int slot) {
			for (int i = 0; i < parts.size(); i++) {
				int size = parts.get(i).getContainerSize();
				if (slot < size) {
					return new int[]{i, slot};
				}
				slot -= size;
			}
			return null;
		}

		@Override
		public int getContainerSize() {
			return parts.stream().mapToInt(Container::getContainerSize).sum();
		}

		@Override
		public boolean isEmpty() {
			return parts.stream().allMatch(Container::isEmpty);
		}

		@Override
		public ItemStack getItem(int slot) {
			int[] at = at(slot);
			return at == null ? ItemStack.EMPTY : parts.get(at[0]).getItem(at[1]);
		}

		@Override
		public ItemStack removeItem(int slot, int count) {
			int[] at = at(slot);
			return at == null ? ItemStack.EMPTY : parts.get(at[0]).removeItem(at[1], count);
		}

		@Override
		public ItemStack removeItemNoUpdate(int slot) {
			int[] at = at(slot);
			return at == null ? ItemStack.EMPTY : parts.get(at[0]).removeItemNoUpdate(at[1]);
		}

		@Override
		public void setItem(int slot, ItemStack stack) {
			int[] at = at(slot);
			if (at != null) {
				parts.get(at[0]).setItem(at[1], stack);
			}
		}

		@Override
		public int getMaxStackSize() {
			return parts.getFirst().getMaxStackSize();
		}

		@Override
		public void setChanged() {
			parts.forEach(Container::setChanged);
		}

		@Override
		public boolean stillValid(net.minecraft.world.entity.player.Player player) {
			return true;
		}

		@Override
		public void clearContent() {
			parts.forEach(Container::clearContent);
		}
	}

	/** Ce bloc est-il ce bloc de Create ? */
	public static boolean is(BlockState state, String name) {
		Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
		return id.getNamespace().equals(MOD_ID) && id.getPath().equals(name);
	}
}
