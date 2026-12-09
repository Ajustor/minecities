package com.ajustor.minecities.compat;

import com.ajustor.minecities.MineCities;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * fmab (« Alchemy of Amestris »), tout à fait facultatif : le mod ne compile pas contre lui, il en
 * reconnaît les blocs et les objets par leur nom, et lit ses tables d'échange équivalent comme des
 * données ({@code data/<ns>/fmab/exchange/*.json}, que les datapacks peuvent compléter). Sans fmab,
 * l'alchimiste, le mécanicien d'automail et leurs ateliers n'existent pas.
 */
public final class FmabCompat {
	public static final String MOD_ID = "fmab";

	/** La valeur d'échange d'une matière : sa famille (minérale, métallique, organique, cristalline) et sa masse. */
	public record Exchange(String family, int mass) {
	}

	/** Une table d'échange : sa famille, et la masse de chaque objet ou tag ({@code #…}). */
	private record Group(String family, Map<String, Integer> values) {
	}

	private static List<Group> groups;

	private FmabCompat() {
	}

	public static void register() {
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> groups = null);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> groups = null);
	}

	/** fmab est-il dans le jeu ? */
	public static boolean loaded() {
		return FabricLoader.getInstance().isModLoaded(MOD_ID);
	}

	/** Un objet de fmab, par son nom ; vide sans fmab (ou s'il n'existe plus). */
	public static Optional<Item> item(String name) {
		if (!loaded()) {
			return Optional.empty();
		}
		Item item = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(MOD_ID, name));
		return item == Items.AIR ? Optional.empty() : Optional.of(item);
	}

	/** Ce bloc est-il ce bloc de fmab ? */
	public static boolean is(BlockState state, String name) {
		Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
		return id.getNamespace().equals(MOD_ID) && id.getPath().equals(name);
	}

	/** Cet objet est-il de fmab ? */
	public static boolean of(Item item) {
		return BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(MOD_ID);
	}

	/**
	 * La valeur d'échange de cet objet, comme fmab la lit : d'abord un objet nommé dans une table, puis un
	 * tag. Vide sans fmab, pour un objet sans table, et pour ce que fmab tient pour composé
	 * ({@code fmab:composed} : sa matière vient de ses recettes).
	 */
	public static Optional<Exchange> exchange(MinecraftServer server, Item item) {
		if (!loaded()) {
			return Optional.empty();
		}
		ItemStack stack = new ItemStack(item);
		if (stack.isEmpty() || stack.is(TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MOD_ID, "composed")))) {
			return Optional.empty();
		}
		List<Group> all = groups(server);
		String id = BuiltInRegistries.ITEM.getKey(item).toString();
		for (Group group : all) {
			Integer mass = group.values().get(id);
			if (mass != null) {
				return Optional.of(new Exchange(group.family(), mass));
			}
		}
		for (Group group : all) {
			for (Map.Entry<String, Integer> e : group.values().entrySet()) {
				if (e.getKey().startsWith("#")) {
					Identifier tag = Identifier.tryParse(e.getKey().substring(1));
					if (tag != null && stack.is(TagKey.create(Registries.ITEM, tag))) {
						return Optional.of(new Exchange(group.family(), e.getValue()));
					}
				}
			}
		}
		return Optional.empty();
	}

	private static synchronized List<Group> groups(MinecraftServer server) {
		if (groups == null) {
			List<Group> loaded = new ArrayList<>();
			Map<Identifier, Resource> found = server.getResourceManager().listResources("fmab/exchange",
					id -> id.getPath().endsWith(".json"));
			for (Map.Entry<Identifier, Resource> e : found.entrySet()) {
				try (Reader reader = e.getValue().openAsReader()) {
					JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
					Map<String, Integer> values = new HashMap<>();
					for (Map.Entry<String, JsonElement> v : json.getAsJsonObject("values").entrySet()) {
						values.put(v.getKey(), v.getValue().getAsInt());
					}
					loaded.add(new Group(json.get("family").getAsString(), values));
				} catch (Exception ex) {
					// fmab a changé le format de ses tables : l'alchimiste s'en tient à ses ouvrages.
					MineCities.LOGGER.warn("Table d'échange de fmab illisible : {}", e.getKey(), ex);
				}
			}
			groups = List.copyOf(loaded);
		}
		return groups;
	}
}
