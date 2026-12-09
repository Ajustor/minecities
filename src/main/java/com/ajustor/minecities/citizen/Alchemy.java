package com.ajustor.minecities.citizen;

import com.ajustor.minecities.build.Builds;
import com.ajustor.minecities.citizen.CraftGoal.Craft;
import com.ajustor.minecities.citizen.CraftGoal.Input;
import com.ajustor.minecities.compat.FmabCompat;
import com.ajustor.minecities.compat.FmabCompat.Exchange;
import com.ajustor.minecities.town.Storage;
import com.ajustor.minecities.town.Town;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.ajustor.minecities.citizen.CraftGoal.of;

/**
 * Les ouvrages de l'alchimiste et du mécanicien d'automail, avec fmab (Alchemy of Amestris). Les objets
 * de fmab se cherchent à l'appel, par leur nom : sans fmab, les listes sont vides.
 *
 * <p>L'alchimiste fait les fournitures de l'alchimie (craie, encre, fil, peinture, traités, gants), et
 * surtout il transmute, selon les tables d'échange équivalent de fmab, le surplus des réserves en ce qui
 * manque aux chantiers : jamais hors de sa famille de matière (une pierre ne devient pas du fer), avec une
 * perte (cinq pour quatre), jamais d'or (interdit en Amestris) ni d'émeraudes (le trésor de la ville).
 */
final class Alchemy {
	/** Ce que donne une transmutation, et ce qu'elle coûte en plus : cinq masses pour quatre. */
	static final int OUT = 4;
	private static final int LOSS_NUM = 5;
	private static final int LOSS_DEN = 4;
	/** Ce qu'il laisse au moins d'une matière dans les réserves : il ne transmute que le surplus. */
	static final int SURPLUS = 64;
	/**
	 * Les transmutations d'une tournée, au plus : chaque alchimiste juge du manque sans voir ce que les
	 * autres transmutent déjà, il n'en fait donc qu'un peu à la fois.
	 */
	static final int TRIP = 2;

	private static List<Craft> alchemist;
	private static List<Craft> automail;

	private Alchemy() {
	}

	/** Les ouvrages courants de l'alchimiste ; vide sans fmab. */
	static synchronized List<Craft> alchemist() {
		if (alchemist == null) {
			if (!FmabCompat.loaded()) {
				return List.of();
			}
			List<Craft> list = new ArrayList<>();
			add(list, "chalk", 1, 16, of(Items.CALCITE, 1), of(Items.BONE_MEAL, 1));
			add(list, "alchemical_thread", 2, 16, of(Items.STRING, 1), of(Items.REDSTONE, 1));
			add(list, "alchemical_ink", 2, 8, of(Items.INK_SAC, 1), of(Items.REDSTONE, 1), of(Items.GLASS_BOTTLE, 1),
					of(Items.BONE_MEAL, 1));
			add(list, "alchemical_paint", 1, 8, of(Items.GLASS_BOTTLE, 1), of(Items.DYE.red(), 1), of(Items.REDSTONE, 1));
			add(list, "alchemy_treatise", 1, 4, of(Items.BOOK, 1), of(Items.REDSTONE, 1), of(Items.GLOWSTONE_DUST, 1));
			add(list, "cloth_gloves", 1, 2, new Input(s -> s.is(ItemTags.WOOL), 4), of(Items.STRING, 1));
			alchemist = List.copyOf(list);
		}
		return alchemist;
	}

	/**
	 * Les ouvrages du mécanicien d'automail : bras et jambes de fer, de Rush Valley (cuivre) et de Briggs
	 * (fer fourré de laine), et le fauteuil roulant. Un ou deux d'avance, que le marchand vend cher ;
	 * vide sans fmab.
	 */
	static synchronized List<Craft> automail() {
		if (automail == null) {
			if (!FmabCompat.loaded()) {
				return List.of();
			}
			List<Craft> list = new ArrayList<>();
			Input wool = new Input(s -> s.is(ItemTags.WOOL), 1);
			add(list, "iron_automail_arm", 1, 1, of(Items.IRON_INGOT, 6), of(Items.REDSTONE, 1));
			add(list, "iron_automail_leg", 1, 1, of(Items.IRON_INGOT, 6), of(Items.REDSTONE, 1));
			add(list, "rush_valley_automail_arm", 1, 1, of(Items.COPPER_INGOT, 6), of(Items.REDSTONE, 1));
			add(list, "rush_valley_automail_leg", 1, 1, of(Items.COPPER_INGOT, 6), of(Items.REDSTONE, 1));
			add(list, "briggs_automail_arm", 1, 1, of(Items.IRON_INGOT, 6), wool);
			add(list, "briggs_automail_leg", 1, 1, of(Items.IRON_INGOT, 6), wool);
			add(list, "wheelchair", 1, 1, of(Items.IRON_INGOT, 5), new Input(s -> s.is(ItemTags.PLANKS), 2));
			automail = List.copyOf(list);
		}
		return automail;
	}

	private static void add(List<Craft> list, String name, int count, int enough, Input... inputs) {
		FmabCompat.item(name).ifPresent(item -> list.add(new Craft(List.of(inputs), new ItemStack(item, count), enough)));
	}

	/**
	 * Les transmutations qui comblent ce que réclament les bâtisseurs : pour chaque matériau qui manque et
	 * qui a une valeur d'échange, la matière la plus légère de sa famille dont les réserves ont du surplus
	 * et dont aucun chantier n'a besoin. Chacune ne fait que ce qui manque.
	 */
	static List<Craft> transmutations(ServerLevel level, Town town, List<Item> wanted) {
		if (wanted.isEmpty() || !FmabCompat.loaded()) {
			return List.of();
		}
		MinecraftServer server = level.getServer();
		Map<Item, Integer> shortages = Builds.shortages(level, town);
		if (shortages.isEmpty()) {
			return List.of();
		}
		Map<Item, Integer> needs = Builds.needs(level, town);
		Map<Item, Integer> stock = stock(level, town);
		List<Craft> crafts = new ArrayList<>();
		for (Item target : wanted) {
			Integer missing = shortages.get(target);
			Optional<Exchange> want = forbidden(target) ? Optional.empty() : FmabCompat.exchange(server, target);
			if (missing == null || want.isEmpty()) {
				continue;
			}
			source(server, want.get(), target, stock, needs).ifPresent(s -> {
				int cost = cost(want.get().mass(), FmabCompat.exchange(server, s).orElseThrow().mass());
				// Pas plus qu'il n'en manque, ni que le surplus ne permet (la réserve reste).
				int allowed = Math.min(TRIP, (stock.get(s) - SURPLUS) / cost) * OUT;
				crafts.add(new Craft(List.of(of(s, cost)), new ItemStack(target, OUT),
						stock.getOrDefault(target, 0) + Math.min(missing, allowed)));
			});
		}
		return crafts;
	}

	/** Ce que coûtent {@link #OUT} pièces de cette masse, payées en pièces de celle-là, la perte comprise. */
	static int cost(int wanted, int paid) {
		return Math.max(1, (wanted * OUT * LOSS_NUM + paid * LOSS_DEN - 1) / (paid * LOSS_DEN));
	}

	/** La matière à transmuter en celle-ci : de sa famille, en surplus, la plus légère (le moins de perte). */
	private static Optional<Item> source(MinecraftServer server, Exchange want, Item target, Map<Item, Integer> stock,
			Map<Item, Integer> needs) {
		return stock.entrySet().stream()
				.filter(e -> e.getKey() != target && !needs.containsKey(e.getKey()) && !forbidden(e.getKey())
						&& !Storage.granaryGoods(new ItemStack(e.getKey())) && !FmabCompat.of(e.getKey()))
				.flatMap(e -> FmabCompat.exchange(server, e.getKey())
						// Une pièce qui vaut plus que toute la transmutation serait gâchée.
						.filter(x -> x.family().equals(want.family()) && x.mass() <= want.mass() * LOSS_NUM)
						.filter(x -> e.getValue() - cost(want.mass(), x.mass()) >= SURPLUS)
						.map(x -> Map.entry(e.getKey(), x.mass())).stream())
				.min(Comparator.<Map.Entry<Item, Integer>>comparingInt(Map.Entry::getValue)
						.thenComparing(e -> -stock.get(e.getKey())))
				.map(Map.Entry::getKey);
	}

	/** Jamais d'or (la transmutation de l'or est interdite en Amestris), ni d'émeraudes (le trésor de la ville). */
	private static boolean forbidden(Item item) {
		return item == Items.EMERALD || item == Items.EMERALD_BLOCK
				|| BuiltInRegistries.ITEM.getKey(item).getPath().contains("gold");
	}

	/** Ce que les réserves de la ville (entrepôt, grenier) ont de chaque objet. */
	private static Map<Item, Integer> stock(ServerLevel level, Town town) {
		Map<Item, Integer> stock = new LinkedHashMap<>();
		for (BlockPos pos : Storage.stores(town)) {
			Storage.container(level, pos).ifPresent(c -> add(stock, c));
		}
		return stock;
	}

	private static void add(Map<Item, Integer> stock, Container c) {
		for (int i = 0; i < c.getContainerSize(); i++) {
			ItemStack s = c.getItem(i);
			if (!s.isEmpty() && !s.isDamageableItem()) {
				stock.merge(s.getItem(), s.getCount(), Integer::sum);
			}
		}
	}
}
