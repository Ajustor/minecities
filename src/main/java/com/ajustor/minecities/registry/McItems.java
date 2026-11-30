package com.ajustor.minecities.registry;

import com.ajustor.minecities.MineCities;
import com.ajustor.minecities.build.PlanItem;
import com.ajustor.minecities.guide.GuideItem;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;

import java.util.function.Function;

public final class McItems {
	public static final Item TOWN_HALL = blockItem("town_hall", McBlocks.TOWN_HALL, new Item.Properties().stacksTo(1));
	public static final Item HOUSE_PLAQUE = blockItem("house_plaque", McBlocks.HOUSE_PLAQUE);
	public static final Item TOWN_ANNEX = blockItem("town_annex", McBlocks.TOWN_ANNEX, new Item.Properties().stacksTo(16));
	public static final Item TAX_BOX = blockItem("tax_box", McBlocks.TAX_BOX, new Item.Properties().stacksTo(1));
	public static final Item MINE_WINCH = blockItem("mine_winch", McBlocks.MINE_WINCH);
	public static final Item JEWELER_BENCH = blockItem("jeweler_bench", McBlocks.JEWELER_BENCH);
	public static final Item GLASS_KILN = blockItem("glass_kiln", McBlocks.GLASS_KILN);
	public static final Item TANNING_RACK = blockItem("tanning_rack", McBlocks.TANNING_RACK);
	public static final Item WAREHOUSE_LEDGER = blockItem("warehouse_ledger", McBlocks.WAREHOUSE_LEDGER);
	public static final Item CARPENTER_BENCH = blockItem("carpenter_bench", McBlocks.CARPENTER_BENCH);
	/** Les bijoux du joaillier : ils se vendent cher au marché. */
	public static final Item AMETHYST_BROOCH = register("amethyst_brooch", Item::new,
			new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));
	public static final Item GOLD_RING = register("gold_ring", Item::new,
			new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));
	public static final Item DIADEM = register("diadem", Item::new,
			new Item.Properties().stacksTo(16).rarity(Rarity.RARE));
	/**
	 * Le manteau (MC-12) : porté par un citoyen, il le garde de la pluie et des rhumes. Le tisserand en
	 * fait ; un joueur aussi, et peut en donner un à un citoyen.
	 */
	public static final Item COAT = register("coat", Item::new, new Item.Properties().stacksTo(1)
			.component(net.minecraft.core.component.DataComponents.EQUIPPABLE,
					net.minecraft.world.item.equipment.Equippable.builder(net.minecraft.world.entity.EquipmentSlot.CHEST)
							.setEquipSound(net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_LEATHER)
							.setAsset(ResourceKey.create(net.minecraft.world.item.equipment.EquipmentAssets.ROOT_ID,
									MineCities.id("coat"))).build()));
	/** Le guide de la ville, que chaque joueur reçoit à sa première venue. */
	public static final Item GUIDE = register("guide", GuideItem::new, new Item.Properties().stacksTo(1));
	/** Le plan d'un bâtiment, pris à l'hôtel de ville : posé au sol, il montre le fantôme du bâtiment. */
	public static final Item PLAN = register("plan", PlanItem::new, new Item.Properties().stacksTo(1));
	/** Le bâton d'itinéraire (MC-80) : il trace la route des caravanes d'un accord de commerce. */
	public static final Item ROUTE_STAFF = register("route_staff", com.ajustor.minecities.caravan.RouteStaffItem::new,
			new Item.Properties().stacksTo(1));
	/** Le piquet de champ : il trace les champs des fermiers et choisit ce qu'on y sème. */
	public static final Item FIELD_MARKER = register("field_marker", com.ajustor.minecities.field.FieldMarkerItem::new,
			new Item.Properties().stacksTo(1));
	public static final Item CITIZEN_SPAWN_EGG = register("citizen_spawn_egg", SpawnEggItem::new,
			new Item.Properties().spawnEgg(McEntities.CITIZEN));

	/** Les postes de travail du mod, par métier. */
	public static final java.util.Map<com.ajustor.minecities.town.Job, Item> STATIONS = stations();

	private static java.util.Map<com.ajustor.minecities.town.Job, Item> stations() {
		java.util.Map<com.ajustor.minecities.town.Job, Item> stations =
				new java.util.EnumMap<>(com.ajustor.minecities.town.Job.class);
		McBlocks.STATIONS.forEach((job, block) -> stations.put(job, blockItem(job.stationId(), block)));
		return java.util.Collections.unmodifiableMap(stations);
	}

	public static final ResourceKey<CreativeModeTab> TAB =
			ResourceKey.create(Registries.CREATIVE_MODE_TAB, MineCities.id("minecities"));

	private McItems() {
	}

	private static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, MineCities.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}

	/** L'objet qui pose ce bloc, sous le nom du bloc. */
	private static Item blockItem(String name, Block block) {
		return blockItem(name, block, new Item.Properties());
	}

	private static Item blockItem(String name, Block block, Item.Properties properties) {
		return register(name, p -> new BlockItem(block, p), properties.useBlockDescriptionPrefix());
	}

	/** L'objet de ce type que tient le joueur, en main ou dans l'autre main ; vide sinon. */
	public static ItemStack held(Player player, Item item) {
		for (InteractionHand hand : InteractionHand.values()) {
			ItemStack stack = player.getItemInHand(hand);
			if (stack.is(item)) {
				return stack;
			}
		}
		return ItemStack.EMPTY;
	}

	public static void register() {
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, TAB, FabricCreativeModeTab.builder()
				.title(Component.translatable("itemGroup.minecities.minecities"))
				.icon(() -> new ItemStack(TOWN_HALL))
				.displayItems((parameters, output) -> {
					output.accept(GUIDE);
					output.accept(COAT);
					output.accept(ROUTE_STAFF);
					output.accept(FIELD_MARKER);
					output.accept(TOWN_HALL);
					output.accept(HOUSE_PLAQUE);
					output.accept(TOWN_ANNEX);
					output.accept(TAX_BOX);
					output.accept(MINE_WINCH);
					output.accept(JEWELER_BENCH);
					output.accept(GLASS_KILN);
					output.accept(TANNING_RACK);
					output.accept(WAREHOUSE_LEDGER);
					output.accept(CARPENTER_BENCH);
					STATIONS.values().forEach(output::accept);
					output.accept(AMETHYST_BROOCH);
					output.accept(GOLD_RING);
					output.accept(DIADEM);
					output.accept(CITIZEN_SPAWN_EGG);
				})
				.build());
	}
}
