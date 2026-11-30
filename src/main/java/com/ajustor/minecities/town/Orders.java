package com.ajustor.minecities.town;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Les commandes des joueurs aux artisans de la ville : ce qu'ils ont commandé (une fournée d'un
 * ouvrage), et ce qui les attend, fait, à retirer à un poste d'artisan. Les ingrédients viennent des
 * réserves de la ville, comme pour tout ouvrage ; l'artisan sert les commandes de son métier avant le
 * reste, dans l'ordre où elles ont été passées.
 */
public final class Orders {
	/** Tant de commandes en cours au plus, par joueur et par ville. */
	public static final int MAX_PER_PLAYER = 3;

	/**
	 * Une commande : qui l'a passée, ce qu'il attend et combien (une fournée), et le métier qui la fait
	 * (son nom sérialisé : un métier disparu ne rend pas la ville illisible).
	 */
	public record Order(UUID id, UUID player, Item item, int count, String job) {
		static final Codec<Order> CODEC = RecordCodecBuilder.create(i -> i.group(
				UUIDUtil.CODEC.fieldOf("id").forGetter(Order::id),
				UUIDUtil.CODEC.fieldOf("player").forGetter(Order::player),
				BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(Order::item),
				Codec.INT.fieldOf("count").forGetter(Order::count),
				Codec.STRING.fieldOf("job").forGetter(Order::job)
		).apply(i, Order::new));

		public ItemStack stack() {
			return new ItemStack(item, count);
		}
	}

	public static final MapCodec<Orders> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Order.CODEC.listOf().optionalFieldOf("orders", List.of()).forGetter(o -> List.copyOf(o.pending)),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.unboundedMap(BuiltInRegistries.ITEM.byNameCodec(), Codec.INT))
					.optionalFieldOf("pickups", Map.of()).forGetter(o -> Map.copyOf(o.pickups))
	).apply(i, Orders::new));

	private final List<Order> pending = new ArrayList<>();
	/** Ce qui attend chaque joueur : combien de chaque objet. */
	private final Map<UUID, Map<Item, Integer>> pickups = new LinkedHashMap<>();
	/**
	 * L'artisan qui fait chaque commande en ce moment, pour qu'un autre du même métier ne la fasse pas en
	 * double (non sauvegardé : après un redémarrage, l'artisan la reprend).
	 */
	private final Map<UUID, UUID> makers = new java.util.HashMap<>();

	public Orders() {
	}

	private Orders(List<Order> pending, Map<UUID, Map<Item, Integer>> pickups) {
		this.pending.addAll(pending);
		pickups.forEach((player, items) -> this.pickups.put(player, new LinkedHashMap<>(items)));
	}

	/** Passe une commande ; vide si ce joueur en a déjà autant qu'il se peut. */
	public Optional<Order> place(UUID player, Item item, int count, Job job) {
		if (of(player).size() >= MAX_PER_PLAYER || count <= 0) {
			return Optional.empty();
		}
		Order order = new Order(UUID.randomUUID(), player, item, count, job.serializedName());
		pending.add(order);
		return Optional.of(order);
	}

	/** Le joueur annule sa commande ; faux si elle n'est plus en cours (ou n'est pas à lui). */
	public boolean cancel(UUID player, UUID id) {
		boolean cancelled = pending.removeIf(o -> o.id().equals(id) && o.player().equals(player));
		if (cancelled) {
			makers.remove(id);
		}
		return cancelled;
	}

	/** Qui fait cette commande en ce moment, s'il y a quelqu'un. */
	public Optional<UUID> maker(UUID id) {
		return Optional.ofNullable(makers.get(id));
	}

	/** Cet artisan se met à cette commande (si elle est encore en cours). */
	public void claim(UUID id, UUID maker) {
		if (pending.stream().anyMatch(o -> o.id().equals(id))) {
			makers.put(id, maker);
		}
	}

	/** Cet artisan laisse cette commande (s'il la faisait). */
	public void release(UUID id, UUID maker) {
		makers.remove(id, maker);
	}

	/** Les commandes en cours de ce joueur, de la plus ancienne à la plus récente. */
	public List<Order> of(UUID player) {
		return pending.stream().filter(o -> o.player().equals(player)).toList();
	}

	/** Les commandes en cours pour ce métier, dans l'ordre où elles ont été passées. */
	public List<Order> pending(Job job) {
		return pending.stream().filter(o -> o.job().equals(job.serializedName())).toList();
	}

	/**
	 * La commande est faite : elle quitte la file, et son ouvrage attend son joueur. Vide si elle n'est
	 * plus en cours (annulée, ou faite par un autre artisan).
	 */
	public Optional<Order> fulfil(UUID id) {
		Optional<Order> order = pending.stream().filter(o -> o.id().equals(id)).findFirst();
		order.ifPresent(o -> {
			pending.remove(o);
			makers.remove(id);
			hold(o.player(), o.item(), o.count());
		});
		return order;
	}

	/** Ces objets attendent ce joueur. */
	public void hold(UUID player, Item item, int count) {
		pickups.computeIfAbsent(player, p -> new LinkedHashMap<>()).merge(item, count, Integer::sum);
	}

	/**
	 * Le joueur n'est plus de la ville : ses commandes en cours tombent, et l'on rend ce qui l'attendait
	 * (à verser au grenier).
	 */
	public Map<Item, Integer> forget(UUID player) {
		pending.stream().filter(o -> o.player().equals(player)).forEach(o -> makers.remove(o.id()));
		pending.removeIf(o -> o.player().equals(player));
		return withdraw(player);
	}

	/** Ce qui attend ce joueur : combien de chaque objet. */
	public Map<Item, Integer> ready(UUID player) {
		return new LinkedHashMap<>(pickups.getOrDefault(player, Map.of()));
	}

	/** Le joueur retire ce qui l'attend : on le lui rend, et la liste se vide. */
	public Map<Item, Integer> withdraw(UUID player) {
		Map<Item, Integer> items = pickups.remove(player);
		return items == null ? Map.of() : items;
	}

	/** Ces objets, en piles. */
	public static List<ItemStack> stacks(Map<Item, Integer> items) {
		List<ItemStack> stacks = new ArrayList<>();
		items.forEach((item, count) -> {
			for (int left = count; left > 0; ) {
				int part = Math.min(left, item.getDefaultMaxStackSize());
				stacks.add(new ItemStack(item, part));
				left -= part;
			}
		});
		return stacks;
	}
}
