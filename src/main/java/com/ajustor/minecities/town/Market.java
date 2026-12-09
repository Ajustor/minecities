package com.ajustor.minecities.town;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Le marché (brief 07) : l'émeraude est la monnaie, et le trésor de la ville est ce que le grenier en
 * contient. Une économie fermée, sans émeraudes tombées du ciel : le marchand vend le surplus de la
 * production au cours des villageois (tant de pièces pour une émeraude), et achète ce qui manque
 * (les outils des métiers, des flèches, du pain) au prix des villageois.
 */
public final class Market {
	/** Le grenier garde toujours tant de chaque marchandise : seul le reste se vend (réglable). */
	public static int reserve() {
		return com.ajustor.minecities.McConfig.get().marketReserve;
	}

	/** Un marchand ne gagne pas plus de tant d'émeraudes par jour (réglable). */
	public static int dailyEarnings() {
		return com.ajustor.minecities.McConfig.get().marketDailyEarnings;
	}

	/** Ce qui se vend, et combien il en faut pour une émeraude (les cours des villageois). */
	private static final Map<Item, Integer> SELL = new LinkedHashMap<>();
	/** Ce qui s'achète : combien d'émeraudes, pour combien de pièces. */
	private static final Map<Item, Offer> BUY = new LinkedHashMap<>();

	/** Une offre d'achat : {@code count} pièces pour {@code price} émeraudes. */
	public record Offer(Item item, int count, int price) {
		public ItemStack stack() {
			return new ItemStack(item, count);
		}
	}

	static {
		SELL.put(Items.WHEAT, 20);
		SELL.put(Items.POTATO, 26);
		SELL.put(Items.CARROT, 22);
		SELL.put(Items.BEETROOT, 15);
		SELL.put(Items.PUMPKIN, 6);
		SELL.put(Items.MELON, 4);
		SELL.put(Items.APPLE, 16);
		SELL.put(Items.COD, 15);
		SELL.put(Items.SALMON, 13);
		SELL.put(Items.BEEF, 14);
		SELL.put(Items.PORKCHOP, 14);
		SELL.put(Items.CHICKEN, 14);
		SELL.put(Items.MUTTON, 14);
		SELL.put(Items.RABBIT, 10);
		SELL.put(Items.LEATHER, 6);
		SELL.put(Items.FEATHER, 24);
		SELL.put(Items.EGG, 16);
		SELL.put(Items.WOOL.white(), 18);
		SELL.put(Items.STRING, 14);
		SELL.put(Items.ROTTEN_FLESH, 32);
		SELL.put(Items.STICK, 32);
		SELL.put(Items.OAK_LOG, 16);
		SELL.put(Items.SPRUCE_LOG, 16);
		SELL.put(Items.BIRCH_LOG, 16);
		SELL.put(Items.JUNGLE_LOG, 16);
		SELL.put(Items.ACACIA_LOG, 16);
		SELL.put(Items.DARK_OAK_LOG, 16);
		SELL.put(Items.CHERRY_LOG, 16);
		SELL.put(Items.MANGROVE_LOG, 16);
		SELL.put(Items.COAL, 15);
		SELL.put(Items.IRON_INGOT, 4);
		// Ce que la ville transforme se vend mieux que ce qu'il a coûté (MC-62).
		SELL.put(Items.BREAD, 6);
		SELL.put(Items.COOKIE, 24);
		SELL.put(Items.PUMPKIN_PIE, 4);
		SELL.put(Items.BAKED_POTATO, 16);
		SELL.put(Items.COOKED_BEEF, 8);
		SELL.put(Items.COOKED_PORKCHOP, 8);
		SELL.put(Items.COOKED_CHICKEN, 8);
		SELL.put(Items.COOKED_MUTTON, 8);
		SELL.put(Items.COOKED_RABBIT, 6);
		SELL.put(Items.COOKED_COD, 8);
		SELL.put(Items.COOKED_SALMON, 8);
		SELL.put(Items.MUSHROOM_STEW, 2);
		SELL.put(Items.BEETROOT_SOUP, 2);
		SELL.put(Items.RABBIT_STEW, 1);
		SELL.put(Items.HONEY_BOTTLE, 3);
		SELL.put(Items.HONEYCOMB, 6);
		SELL.put(Items.CANDLE, 4);
		SELL.put(Items.PAPER, 16);
		SELL.put(Items.BOOK, 2);
		SELL.put(Items.BRICKS, 3);
		SELL.put(Items.STONE_BRICKS, 20);
		SELL.put(Items.POLISHED_ANDESITE, 20);
		SELL.put(Items.GLASS, 8);
		SELL.put(Items.GLASS_PANE, 20);
		SELL.put(Items.GLASS_BOTTLE, 8);
		SELL.put(Items.STAINED_GLASS_PANE.white(), 12);
		SELL.put(Items.LEATHER_CHESTPLATE, 1);

		for (Offer offer : new Offer[]{
				new Offer(Items.STONE_HOE, 1, 1),
				new Offer(Items.STONE_AXE, 1, 1),
				new Offer(Items.STONE_PICKAXE, 1, 1),
				new Offer(Items.STONE_SHOVEL, 1, 1),
				new Offer(Items.STONE_SWORD, 1, 1),
				new Offer(Items.FISHING_ROD, 1, 2),
				new Offer(Items.BOW, 1, 2),
				new Offer(Items.ARROW, 16, 1),
				new Offer(Items.BREAD, 6, 1),
				new Offer(Items.SHEARS, 1, 1),
				new Offer(Items.BUCKET, 1, 1),
				// Les matières premières des artisans et du médecin, quand la ville n'en produit pas (MC-61).
				new Offer(Items.STRING, 8, 1),
				new Offer(Items.SAND, 16, 1),
				new Offer(Items.CLAY_BALL, 16, 1),
				new Offer(Items.DYE.white(), 4, 1),
				new Offer(Items.MILK_BUCKET, 1, 1),
				new Offer(Items.GLISTERING_MELON_SLICE, 1, 2),
				// Ce qui manque aux chantiers des niveaux 3 et 4, quand la ville ne le fait pas elle-même.
				new Offer(Items.LANTERN, 2, 1),
				new Offer(Items.IRON_BARS, 8, 1),
				new Offer(Items.CHEST, 2, 1),
				new Offer(Items.BOOKSHELF, 1, 2),
				new Offer(Items.CANDLE, 4, 1),
				new Offer(Items.CAKE, 1, 2),
				new Offer(Items.DECORATED_POT, 1, 1),
				new Offer(Items.FLOWER_POT, 2, 1),
				new Offer(Items.CAULDRON, 1, 3),
				new Offer(Items.ANVIL, 1, 8),
				new Offer(Items.CAMPFIRE, 1, 1),
				new Offer(Items.QUARTZ_PILLAR, 2, 3),
				new Offer(Items.GOLD_BLOCK, 1, 10),
				new Offer(vanilla("waxed_cut_copper"), 4, 3),
				new Offer(vanilla("waxed_cut_copper_stairs"), 4, 3),
				new Offer(Items.SMOOTH_STONE_SLAB, 8, 1),
				new Offer(Items.POLISHED_ANDESITE, 8, 1),
				new Offer(Items.STAINED_GLASS_PANE.white(), 8, 1)}) {
			BUY.put(offer.item(), offer);
		}
	}

	private Market() {
	}

	/** Un objet vanilla par son nom (le cuivre ciré n'a pas de champ à lui dans {@code Items}). */
	private static Item vanilla(String name) {
		return net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(
				net.minecraft.resources.Identifier.withDefaultNamespace(name));
	}

	/** Ce que rapporte une pièce d'orfèvrerie (les bijoux du joaillier), en émeraudes. */
	public static Optional<Integer> value(Item item) {
		if (item == com.ajustor.minecities.registry.McItems.DIADEM) {
			return Optional.of(12);
		}
		if (item == com.ajustor.minecities.registry.McItems.GOLD_RING) {
			return Optional.of(5);
		}
		if (item == com.ajustor.minecities.registry.McItems.AMETHYST_BROOCH) {
			return Optional.of(2);
		}
		// L'automail du mécanicien, avec fmab : une pièce de fer (ou de cuivre) se vend comme un bijou.
		if (com.ajustor.minecities.compat.FmabCompat.of(item)) {
			String name = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getPath();
			if (name.endsWith("_automail_arm") || name.endsWith("_automail_leg")) {
				return Optional.of(name.startsWith("rush_valley") ? 3 : 4);
			}
			if (name.equals("wheelchair")) {
				return Optional.of(3);
			}
		}
		return Optional.empty();
	}

	/**
	 * L'alliage d'andésite de l'ingénieur mécanique, avec Create : par son nom, Create n'étant pas requis.
	 * (Ses plaques, plafonnées sous la réserve du grenier, restent pour les joueurs.)
	 */
	private static final Map<String, Integer> CREATE_SELL = Map.of("andesite_alloy", 6);

	/** Combien il faut de cette marchandise pour une émeraude ; vide si elle ne se vend pas. */
	public static Optional<Integer> rate(Item item) {
		Integer rate = SELL.get(item);
		if (rate == null) {
			net.minecraft.resources.Identifier id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
			if (id.getNamespace().equals(com.ajustor.minecities.compat.CreateCompat.MOD_ID)) {
				rate = CREATE_SELL.get(id.getPath());
			}
		}
		return Optional.ofNullable(rate);
	}

	/** Ce qu'on peut vendre d'un stock, sans entamer la réserve : un multiple du cours. */
	public static int saleable(int stock, int rate) {
		int surplus = Math.max(0, stock - reserve());
		return surplus / rate * rate;
	}

	/** Les émeraudes que rapportent tant de pièces (au cours, arrondi à l'émeraude inférieure). */
	public static int emeralds(int count, int rate) {
		return count / rate;
	}

	/** L'offre pour acheter cet objet ; vide s'il ne s'achète pas. */
	public static Optional<Offer> offer(Item item) {
		return Optional.ofNullable(BUY.get(item));
	}

	/** Ce qu'on achète pour l'outil d'un métier, s'il en faut un. */
	public static Optional<Offer> toolFor(Job job) {
		return switch (job) {
			case FARMER -> offer(Items.STONE_HOE);
			case LUMBERJACK -> offer(Items.STONE_AXE);
			case FISHERMAN -> offer(Items.FISHING_ROD);
			case GUARD -> offer(Items.STONE_SWORD);
			case ARCHER -> offer(Items.BOW);
			case MINER -> offer(Items.STONE_PICKAXE);
			case BEEKEEPER -> offer(Items.SHEARS);
			default -> Optional.empty();
		};
	}

	/** Ce qu'on achète pour l'outil que réclame un bâtisseur ({@code pickaxe}, {@code shovel}, {@code axe}). */
	public static Optional<Offer> builderTool(String name) {
		return switch (name) {
			case "pickaxe" -> offer(Items.STONE_PICKAXE);
			case "shovel" -> offer(Items.STONE_SHOVEL);
			case "axe" -> offer(Items.STONE_AXE);
			default -> Optional.empty();
		};
	}
}
