package com.ajustor.minecities.town;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Les réserves de la ville (brief 12) : le grenier de l'hôtel de ville pour la nourriture, l'entrepôt
 * (les coffres du bâtiment qui a un registre d'entrepôt) pour tout le reste. Sans entrepôt, tout va au
 * grenier.
 */
public final class Storage {
	private Storage() {
	}

	/**
	 * Ce bloc est-il une réserve, pour un bâtiment qui l'abrite : un coffre (de toute sorte, ceux des
	 * autres mods aussi : l'étiquette commune {@code c:chests}), un tonneau, une boîte de shulker, un
	 * coffre-fort de Create. Pas un fourneau, un entonnoir, un pot : ils ont des cases, mais ne sont pas
	 * des réserves (un entonnoir viderait ce qu'on y dépose).
	 */
	public static boolean reserve(net.minecraft.world.level.Level level, BlockPos pos) {
		net.minecraft.world.level.block.entity.BlockEntity entity = level.getBlockEntity(pos);
		if (entity instanceof net.minecraft.world.level.block.entity.ChestBlockEntity
				|| entity instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity
				|| entity instanceof net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity) {
			return true;
		}
		net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
		if (entity instanceof Container && (state.is(net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags.CHESTS)
				|| state.is(net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags.BARRELS))) {
			return true;
		}
		return com.ajustor.minecities.compat.CreateCompat.vaultController(entity).isPresent();
	}

	/**
	 * Où l'on prend et range dans cette réserve : le bloc lui-même, ou celui qui commande un coffre-fort de
	 * Create (tout le coffre-fort, une seule fois).
	 */
	public static BlockPos reserveAt(net.minecraft.world.level.Level level, BlockPos pos) {
		return com.ajustor.minecities.compat.CreateCompat.vaultController(level.getBlockEntity(pos)).orElse(pos);
	}

	/**
	 * Ce qu'il y a dans ce contenant chargé (un coffre, le grenier, un coffre-fort de Create entier) ;
	 * vide s'il n'est pas chargé ou n'a pas de cases.
	 */
	public static Optional<Container> container(net.minecraft.world.level.Level level, BlockPos pos) {
		if (!level.isLoaded(pos)) {
			return Optional.empty();
		}
		if (level.getBlockEntity(pos) instanceof Container c) {
			return Optional.of(c);
		}
		return com.ajustor.minecities.compat.CreateCompat.vault(level, pos);
	}

	/** Toutes les réserves communes : l'entrepôt d'abord, puis le grenier. */
	public static List<BlockPos> stores(Town town) {
		List<BlockPos> stores = new ArrayList<>(town.warehouseContainers());
		stores.add(town.hall());
		return stores;
	}

	/** Cette marchandise va-t-elle au grenier (la nourriture, et les émeraudes du trésor) plutôt qu'à l'entrepôt ? */
	public static boolean granaryGoods(ItemStack stack) {
		return TownService.isFood(stack) || stack.is(net.minecraft.world.item.Items.EMERALD);
	}

	/**
	 * Où déposer cette marchandise : la nourriture au grenier ; le reste dans un coffre de l'entrepôt
	 * qui a de la place (ou en a déjà), sinon au grenier.
	 */
	public static BlockPos depot(ServerLevel level, Town town, ItemStack stack) {
		if (!granaryGoods(stack)) {
			BlockPos fallback = null;
			for (BlockPos pos : town.warehouseContainers()) {
				Optional<Container> found = container(level, pos);
				if (found.isPresent() && room(found.get(), stack)) {
					Container c = found.get();
					if (Stock.count(c, s -> ItemStack.isSameItemSameComponents(s, stack)) > 0) {
						return pos;
					}
					if (fallback == null) {
						fallback = pos;
					}
				}
			}
			if (fallback != null) {
				return fallback;
			}
		}
		return town.hall();
	}

	/** Ce contenant peut-il recevoir au moins une pièce de cette marchandise ? */
	public static boolean room(Container c, ItemStack stack) {
		for (int i = 0; i < c.getContainerSize(); i++) {
			ItemStack slot = c.getItem(i);
			if (slot.isEmpty() || ItemStack.isSameItemSameComponents(slot, stack) && slot.getCount() < slot.getMaxStackSize()) {
				return true;
			}
		}
		return false;
	}

	/** Combien la ville en a, dans toutes ses réserves chargées. */
	public static int count(ServerLevel level, Town town, Predicate<ItemStack> filter) {
		int total = 0;
		for (BlockPos pos : stores(town)) {
			total += container(level, pos).map(c -> Stock.count(c, filter)).orElse(0);
		}
		return total;
	}

	/** La première réserve qui en a. */
	public static Optional<BlockPos> find(ServerLevel level, Town town, Predicate<ItemStack> filter) {
		return stores(town).stream().filter(pos -> container(level, pos)
				.filter(c -> Stock.count(c, filter) > 0).isPresent()).findFirst();
	}
}
