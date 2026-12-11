package com.ajustor.minecities.citizen;

import com.ajustor.minecities.town.House;
import com.ajustor.minecities.town.Job;
import com.ajustor.minecities.town.Resident;
import com.ajustor.minecities.town.Stock;
import com.ajustor.minecities.town.Storage;
import com.ajustor.minecities.town.Town;
import com.ajustor.minecities.town.TownService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Le restaurant : l'atelier où le cuisinier a son fumoir. Le restaurateur garde dans ses coffres une
 * petite carte de ses plats ({@link #PER_DISH} de chaque, le surplus va au grenier) ; les citoyens qui ont
 * faim y viennent manger avant d'aller au grenier, et s'il est là pour les servir, ils en sont contents
 * un jour durant. Les livreurs portent aussi des plats du restaurant aux maisons dont le garde-manger se
 * vide, comme une livraison de repas à domicile.
 */
public final class Restaurant {
	/** Le restaurateur garde tant de chaque plat. */
	public static final int PER_DISH = 8;
	/** Une maison qui a moins que ça à manger, un livreur lui porte des plats. */
	public static final int HOME_LOW = 4;
	/** Ce qu'il porte d'une livraison de repas. */
	public static final int DELIVERY = 8;
	/** Une livraison laisse au restaurant au moins tant de plats, pour ceux qui viennent manger sur place. */
	public static final int DINE_IN = 6;
	/** Le restaurateur sert ceux qui mangent à moins de tant de blocs de son fumoir. */
	private static final double SERVING = 12;

	private Restaurant() {
	}

	/** Un plat de la carte : ce qui sort du fumoir ou de la cuisine, et se mange. */
	public static boolean served(ItemStack stack) {
		return TownService.isFood(stack) && Cooking.cooked(stack.getItem());
	}

	/** Les restaurants de la ville : les bâtiments où un cuisinier a son poste, avec des coffres. */
	public static List<House> of(Town town) {
		return town.houses().stream().filter(h -> !h.warehouse() && !h.containers().isEmpty()
				&& h.workstations().stream().anyMatch(w -> w.job() == Job.COOK)).toList();
	}

	/** Le restaurant dont ce coffre fait partie. */
	public static Optional<House> at(Town town, BlockPos chest) {
		return of(town).stream().filter(h -> h.containers().contains(chest)).findFirst();
	}

	/** Combien il a de ce plat dans ses coffres. */
	public static int count(ServerLevel level, House restaurant, Item dish) {
		return restaurant.containers().stream().flatMap(p -> Storage.container(level, p).stream())
				.mapToInt(c -> Stock.count(c, s -> s.is(dish))).sum();
	}

	/** Les plats qu'il a, tous ensemble. */
	public static int stock(ServerLevel level, House restaurant) {
		return restaurant.containers().stream().flatMap(p -> Storage.container(level, p).stream())
				.mapToInt(c -> Stock.count(c, Restaurant::served)).sum();
	}

	/** Les coffres des restaurants, du plus proche de ce point au plus loin. */
	public static List<BlockPos> tables(Town town, BlockPos from) {
		return of(town).stream().sorted(Comparator.comparingDouble(h -> h.plaque().distSqr(from)))
				.flatMap(h -> h.containers().stream()).toList();
	}

	/** Le restaurateur de ce restaurant est-il à son poste, pour servir ? */
	public static boolean onDuty(ServerLevel level, Town town, House restaurant) {
		for (Map.Entry<UUID, Resident> e : town.residents().entrySet()) {
			Optional<Resident.Employment> job = e.getValue().job()
					.filter(j -> j.job() == Job.COOK && j.workshop().equals(restaurant.plaque()));
			if (job.isPresent() && level.getEntity(e.getKey()) instanceof CitizenEntity cook && cook.isAlive()
					&& !cook.isSleeping() && cook.blockPosition().closerThan(job.get().station(), SERVING)) {
				return true;
			}
		}
		return false;
	}

	/** Ce qu'il y a à manger dans ces coffres. */
	public static int food(ServerLevel level, List<BlockPos> chests) {
		int food = 0;
		for (BlockPos pos : chests) {
			Optional<Container> c = Storage.container(level, pos);
			if (c.isPresent()) {
				food += TownService.countMeals(c.get());
			}
		}
		return food;
	}
}
