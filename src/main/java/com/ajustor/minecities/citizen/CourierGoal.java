package com.ajustor.minecities.citizen;

import com.ajustor.minecities.build.BuildPlan;
import com.ajustor.minecities.compat.BlockCompat;
import com.ajustor.minecities.compat.EntityCompat;
import com.ajustor.minecities.town.Job;
import com.ajustor.minecities.town.Stock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;

/**
 * Le livreur, à la table de cartographie. D'abord, il porte aux bâtisseurs ce qu'ils réclament : il
 * prend le matériau dans les réserves, rejoint le bâtisseur sur son chantier et le lui remet en main
 * propre. Le reste du temps, il fait la navette (brief 12) : il vide les coffres des ateliers de leur
 * production vers l'entrepôt (la nourriture au grenier), et garnit à l'avance les coffres des ateliers
 * de ce que leur métier consomme, pour que personne n'ait à courir aux réserves. Enfin, il range les
 * réserves : ce qui n'est pas nourriture ni émeraude quitte le grenier pour l'entrepôt, et la nourriture
 * et les émeraudes laissées à l'entrepôt vont au grenier, où l'on mange et où l'on paie. Quand il n'y a
 * plus rien à porter, il ramasse ce qui traîne par terre sur le territoire et le range aux réserves.
 */
class CourierGoal extends WorkGoal {
	/** Il porte au plus une pile par livraison. */
	private static final int LOAD = 64;

	/** Ce qu'il porte d'un voyage : le double pour un maître (MC-63). */
	private int load() {
		return master() ? LOAD * 2 : LOAD;
	}
	/** Un atelier qui a moins que ça de ses matières, il le regarnit. */
	private static final int STOCKED = 16;

	private UUID client;
	private Item cargo;
	/** Une course de la navette : d'où, quoi, combien, et où le porter. */
	private record Haul(BlockPos from, java.util.function.Predicate<ItemStack> goods, int count, BlockPos to,
			boolean meal) {
	}

	private Haul haul;
	private boolean loaded;
	/** Un objet resté au sol depuis tant de temps, il le ramasse (pas ce qu'on vient de poser ou de jeter). */
	static final int LITTER_AGE = 600;
	/** Ce qu'il court ramasser ; et depuis quand. */
	private UUID litter;
	private long litterSince;
	/** Ce qu'il n'a pas pu atteindre (dans l'eau, la lave, sur un toit) : il n'y revient pas. */
	private final java.util.Set<UUID> unreachableLitter = new java.util.HashSet<>();
	/** Ce que les livreurs (de toutes les villes) courent déjà ramasser : deux ne visent pas le même. */
	private static final java.util.Set<UUID> CLAIMED = java.util.concurrent.ConcurrentHashMap.newKeySet();
	/** La course qu'il regarde en premier cette fois (à tour de rôle). */
	private int turn;
	/** Les maisons à qui un livreur vient de porter un repas (de toutes les villes), jusqu'à quand. */
	private static final java.util.Map<BlockPos, Long> FED = new java.util.concurrent.ConcurrentHashMap<>();
	/** Une maison livrée ne l'est pas de nouveau avant une minute. */
	private static final long FED_DELAY = 1200;
	private int plan;

	CourierGoal(CitizenEntity citizen) {
		super(citizen, Job.COURIER);
	}

	@Override
	protected double speed() {
		return 0.85;
	}

	@Override
	protected void onStop() {
		client = null;
		haul = null;
		release();
	}

	@Override
	public void tick() {
		if (!stationStands()) {
			rest(IDLE_SHORT);
			return;
		}
		Optional<CitizenEntity> customer = customer();
		if (cargo != null && count(cargo) > 0) {
			if (customer.isEmpty() || customer.get().wanted().filter(cargo::equals).isEmpty()) {
				// Plus personne n'en veut : retour au grenier (ce qu'il tient en main aussi).
				stow();
				if (deliver(s -> false, 0)) {
					cargo = null;
				}
				return;
			}
			hand(customer.get());
			return;
		}
		if (customer.isEmpty()) {
			client = null;
			shuttle();
			return;
		}
		Item item = customer.get().wanted().orElseThrow();
		Optional<BlockPos> source = find(supplies(), BuildPlan.accepts(item));
		if (source.isEmpty()) {
			// Rien au grenier : le bâtisseur s'en plaindra lui-même au maire.
			citizen.say("empty:" + item, Component.translatable("speech.minecities.granary_empty",
					item.getName(new ItemStack(item))));
			customer.get().clearRequest();
			client = null;
			return;
		}
		if (goTo(source.get())) {
			container(source.get()).ifPresent(c -> {
				ItemStack taken = Stock.take(c, BuildPlan.accepts(item), Math.min(load(), customer.get().wantedCount()));
				if (!taken.isEmpty()) {
					cargo = item;
					stow();
					citizen.setItemSlot(EquipmentSlot.MAINHAND, taken.copyWithCount(1));
					citizen.carry(taken.copyWithCount(taken.getCount() - 1));
				}
			});
		}
	}

	/** La navette entre les ateliers et les réserves, quand aucun bâtisseur n'attend. */
	private void shuttle() {
		if (litter != null) {
			glean();
			return;
		}
		if (haul == null) {
			// Quelque chose dans les poches (une course interrompue) : aux réserves.
			if (citizen.inventory().stream().anyMatch(s -> !s.isEmpty())) {
				if (deliver(s -> false, 0) && citizen.inventory().stream().anyMatch(s -> !s.isEmpty())) {
					// Rien n'a trouvé de place : les réserves sont pleines. Il le dit au maire et attend qu'on
					// en fasse, au lieu de rester planté devant le grenier.
					citizen.complain("stores_full", net.minecraft.network.chat.Component.translatable(
							"message.minecities.courier.full", citizen.getName()), net.minecraft.network.chat.Component
							.translatable("speech.minecities.stores_full"));
					rest(IDLE_LONG / 2);
				}
				return;
			}
			if (--plan > 0) {
				return;
			}
			plan = 100;
			haul = nextHaul().orElse(null);
			if (haul == null) {
				// Rien à porter : ce qui traîne par terre.
				Optional<net.minecraft.world.entity.item.ItemEntity> found = litter();
				if (found.isPresent()) {
					litter = found.get().getUUID();
					CLAIMED.add(litter);
					litterSince = level().getGameTime();
					plan = 0;
					return;
				}
				rest(100);
				return;
			}
			loaded = false;
		}
		if (!loaded) {
			if (!goTo(haul.from())) {
				return;
			}
			container(haul.from()).ifPresent(c -> {
				if (!haul.meal()) {
					citizen.carry(Stock.take(c, haul.goods(), haul.count()));
					return;
				}
				// Un repas varié : un peu de chaque plat d'abord, puis de quoi compléter.
				int left = haul.count();
				for (int i = 0; i < 6 && left > 0; i++) {
					ItemStack taken = Stock.take(c, s -> haul.goods().test(s) && !carries(s), Math.max(1, haul.count() / 3));
					if (taken.isEmpty()) {
						taken = Stock.take(c, haul.goods(), left);
					}
					if (taken.isEmpty()) {
						break;
					}
					left -= taken.getCount();
					citizen.carry(taken);
				}
			});
			loaded = true;
			if (citizen.inventory().stream().allMatch(ItemStack::isEmpty)) {
				haul = null;
			}
			return;
		}
		if (!goTo(haul.to())) {
			return;
		}
		container(haul.to()).ifPresent(this::unload);
		EntityCompat.swing(citizen, InteractionHand.MAIN_HAND);
		if (haul.meal()) {
			citizen.say("meal", Component.translatable("speech.minecities.meal_delivered"));
		}
		haul = null;
	}

	/**
	 * L'objet au sol le plus proche sur le territoire de la ville, là depuis {@link #LITTER_AGE} ticks au
	 * moins, qu'il a la place de prendre et qu'aucun autre livreur ne vise.
	 */
	private Optional<net.minecraft.world.entity.item.ItemEntity> litter() {
		com.ajustor.minecities.town.Town town = town();
		int r = town.radius();
		if (unreachableLitter.size() > 256) {
			// Ces objets-là ont disparu depuis longtemps, pour la plupart : il réessaie ceux qui restent.
			unreachableLitter.clear();
		}
		return level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
						new net.minecraft.world.phys.AABB(town.hall()).inflate(r, 32, r),
						e -> e.isAlive() && e.getAge() >= LITTER_AGE && !e.hasPickUpDelay()
								&& !unreachableLitter.contains(e.getUUID()) && !CLAIMED.contains(e.getUUID())
								&& town.contains(level().dimension(), e.blockPosition())
								&& Stock.insert(new java.util.ArrayList<>(citizen.inventory().stream().map(ItemStack::copy)
										.toList()), e.getItem()).getCount() < e.getItem().getCount())
				.stream().min(Comparator.comparingDouble(citizen::distanceToSqr));
	}

	/** Court à l'objet visé et le ramasse, avec ce qui traîne juste à côté ; il le rangera ensuite. */
	private void glean() {
		if (!(level().getEntity(litter) instanceof net.minecraft.world.entity.item.ItemEntity item) || !item.isAlive()) {
			release();
			return;
		}
		if (level().getGameTime() - litterSince > 600) {
			// Hors d'atteinte : il le laisse.
			unreachableLitter.add(litter);
			release();
			return;
		}
		if (!goTo(item.blockPosition())) {
			return;
		}
		for (net.minecraft.world.entity.item.ItemEntity near : level().getEntitiesOfClass(
				net.minecraft.world.entity.item.ItemEntity.class, item.getBoundingBox().inflate(1.5),
				e -> e.isAlive() && !e.hasPickUpDelay() && (e == item || e.getAge() >= LITTER_AGE))) {
			ItemStack rest = citizen.accept(near.getItem().copy());
			if (rest.isEmpty()) {
				near.discard();
			} else {
				near.setItem(rest);
			}
		}
		EntityCompat.swing(citizen, InteractionHand.MAIN_HAND);
		release();
	}

	/** Il ne vise plus rien par terre. */
	private void release() {
		if (litter != null) {
			CLAIMED.remove(litter);
			litter = null;
		}
	}

	/**
	 * La prochaine course : vider un atelier de ce qu'il a produit (vers la réserve qui lui revient) ou
	 * garnir un atelier de ce que son métier consomme (pris dans les réserves), l'un puis l'autre à tour
	 * de rôle : dans une ville qui produit beaucoup, il y a toujours à vider, et les ateliers ne seraient
	 * jamais garnis. Sinon, ranger les réserves (le grenier pour la nourriture et les émeraudes,
	 * l'entrepôt pour le reste).
	 */
	private Optional<Haul> nextHaul() {
		com.ajustor.minecities.town.Town town = town();
		java.util.List<com.ajustor.minecities.town.House> workshops = town.houses().stream()
				.filter(h -> !h.warehouse() && !h.workstations().isEmpty() && !h.containers().isEmpty()).toList();
		// À tour de rôle : un repas à livrer, un atelier à garnir, un atelier à vider ; aucune course ne
		// prend toute sa journée.
		turn = (turn + 1) % 3;
		java.util.List<java.util.function.Supplier<Optional<Haul>>> rounds = java.util.List.of(
				() -> meals(town), () -> stock(town, workshops), () -> empty(town, workshops));
		for (int i = 0; i < rounds.size(); i++) {
			Optional<Haul> next = rounds.get((turn + i) % rounds.size()).get();
			if (next.isPresent()) {
				return next;
			}
		}
		return tidy(town);
	}

	/**
	 * Une livraison de repas : à la maison habitée dont le garde-manger est le plus vide (moins de {@link
	 * Restaurant#HOME_LOW} à manger), des plats du restaurant le plus proche qui en a.
	 */
	private Optional<Haul> meals(com.ajustor.minecities.town.Town town) {
		java.util.List<com.ajustor.minecities.town.House> restaurants = Restaurant.of(town);
		if (restaurants.isEmpty()) {
			return Optional.empty();
		}
		com.ajustor.minecities.town.House hungriest = null;
		int least = Restaurant.HOME_LOW;
		long now = level().getGameTime();
		FED.values().removeIf(until -> until <= now);
		for (com.ajustor.minecities.town.House home : town.houses()) {
			if (!home.isHome() || home.containers().isEmpty() || FED.containsKey(home.plaque())
					|| restaurants.stream().anyMatch(r -> r.plaque().equals(home.plaque()))
					|| town.residents().values().stream().noneMatch(r -> r.home().filter(home.plaque()::equals).isPresent())) {
				continue;
			}
			int food = Restaurant.food(level(), home.containers());
			if (food < least) {
				least = food;
				hungriest = home;
			}
		}
		if (hungriest == null) {
			return Optional.empty();
		}
		Optional<BlockPos> to = hungriest.containers().stream().filter(p -> reachable(p) && container(p)
				.filter(c -> com.ajustor.minecities.town.Storage.room(c, new ItemStack(net.minecraft.world.item.Items.BREAD)))
				.isPresent()).findFirst();
		if (to.isEmpty()) {
			return Optional.empty();
		}
		BlockPos home = hungriest.plaque();
		for (com.ajustor.minecities.town.House restaurant : restaurants.stream()
				.sorted(Comparator.comparingDouble(r -> r.plaque().distSqr(home))).toList()) {
			// Il laisse de quoi servir ceux qui viennent manger sur place.
			int spare = Restaurant.stock(level(), restaurant) - Restaurant.DINE_IN;
			if (spare <= 0) {
				continue;
			}
			for (BlockPos chest : restaurant.containers()) {
				if (reachable(chest) && container(chest).flatMap(c -> first(c, Restaurant::served)).isPresent()) {
					FED.put(home, now + FED_DELAY);
					return Optional.of(new Haul(chest, Restaurant::served, Math.min(Restaurant.DELIVERY, spare), to.get(),
							true));
				}
			}
		}
		return Optional.empty();
	}

	/** Il en porte déjà de cette sorte. */
	private boolean carries(ItemStack stack) {
		return citizen.inventory().stream().anyMatch(c -> ItemStack.isSameItemSameComponents(c, stack));
	}

	/** Une course pour vider un atelier de ce qu'il a produit, vers la réserve qui lui revient. */
	private Optional<Haul> empty(com.ajustor.minecities.town.Town town,
			java.util.List<com.ajustor.minecities.town.House> workshops) {
		for (com.ajustor.minecities.town.House house : workshops) {
			java.util.Set<Job> jobs = house.workstations().stream().map(com.ajustor.minecities.town.House.Workstation::job)
					.collect(java.util.stream.Collectors.toSet());
			for (BlockPos chest : house.containers()) {
				Optional<net.minecraft.world.Container> c = container(chest);
				if (c.isEmpty()) {
					continue;
				}
				for (int i = 0; i < c.get().getContainerSize(); i++) {
					ItemStack stack = c.get().getItem(i);
					// Ce que l'atelier consomme reste ; la nourriture d'un atelier où l'on dort aussi (son garde-manger).
					if (stack.isEmpty() || jobs.stream().anyMatch(j -> Needs.keeps(j, town, stack))
							|| house.isHome() && com.ajustor.minecities.town.TownService.isFood(stack)) {
						continue;
					}
					Item item = stack.getItem();
					int count = load();
					if (jobs.contains(Job.COOK) && Restaurant.served(stack)) {
						// La carte du restaurant reste ; seul le surplus de ce plat part au grenier.
						count = Restaurant.count(level(), house, item) - Restaurant.PER_DISH;
						if (count <= 0) {
							continue;
						}
					}
					BlockPos to = com.ajustor.minecities.town.Storage.depot(level(), town, stack);
					return Optional.of(new Haul(chest, s -> s.is(item), count, to, false));
				}
			}
		}
		return Optional.empty();
	}

	/** Une course pour garnir un atelier de ce que son métier consomme, pris dans les réserves. */
	private Optional<Haul> stock(com.ajustor.minecities.town.Town town,
			java.util.List<com.ajustor.minecities.town.House> workshops) {
		for (com.ajustor.minecities.town.House house : workshops) {
			java.util.List<net.minecraft.world.Container> chests = pool(house.containers());
			for (com.ajustor.minecities.town.House.Workstation station : house.workstations()) {
				Optional<java.util.function.Predicate<ItemStack>> inputs = Needs.inputs(station.job(), town);
				if (inputs.isEmpty() || count(chests, inputs.get()) >= STOCKED) {
					continue;
				}
				Optional<BlockPos> source = com.ajustor.minecities.town.Storage.find(level(), town, inputs.get());
				Optional<ItemStack> goods = source.flatMap(this::container).flatMap(c -> first(c, inputs.get()));
				if (goods.isEmpty()) {
					continue;
				}
				// Un coffre de l'atelier qui a de la place pour ce qu'il apporte : sans quoi il ferait l'aller
				// et retour pour rien, encore et encore.
				Item item = goods.get().getItem();
				for (BlockPos chest : house.containers()) {
					if (container(chest).filter(c -> com.ajustor.minecities.town.Storage.room(c, goods.get())).isPresent()) {
						return Optional.of(new Haul(source.get(), s -> s.is(item), load() / 2, chest, false));
					}
				}
			}
		}
		return Optional.empty();
	}

	/**
	 * Une course de rangement des réserves : la nourriture et les émeraudes laissées à l'entrepôt vont
	 * au grenier (s'il a de la place), le reste du grenier va à l'entrepôt (s'il en a).
	 */
	private Optional<Haul> tidy(com.ajustor.minecities.town.Town town) {
		BlockPos hall = town.hall();
		Optional<net.minecraft.world.Container> granary = container(hall);
		if (granary.isEmpty()) {
			return Optional.empty();
		}
		for (BlockPos chest : town.warehouseContainers()) {
			Optional<ItemStack> goods = container(chest).flatMap(c -> first(c, s ->
					com.ajustor.minecities.town.Storage.granaryGoods(s)
							&& com.ajustor.minecities.town.Storage.room(granary.get(), s)));
			if (goods.isPresent()) {
				Item item = goods.get().getItem();
				return Optional.of(new Haul(chest, s -> s.is(item), load(), hall, false));
			}
		}
		for (int i = 0; i < granary.get().getContainerSize(); i++) {
			ItemStack stack = granary.get().getItem(i);
			if (stack.isEmpty() || com.ajustor.minecities.town.Storage.granaryGoods(stack)) {
				continue;
			}
			BlockPos to = com.ajustor.minecities.town.Storage.depot(level(), town, stack);
			if (!to.equals(hall)) {
				Item item = stack.getItem();
				return Optional.of(new Haul(hall, s -> s.is(item), load(), to, false));
			}
		}
		return Optional.empty();
	}

	/** La première pile de ce contenant qui répond à ce filtre. */
	private static Optional<ItemStack> first(net.minecraft.world.Container c, java.util.function.Predicate<ItemStack> filter) {
		for (int i = 0; i < c.getContainerSize(); i++) {
			ItemStack stack = c.getItem(i);
			if (!stack.isEmpty() && filter.test(stack)) {
				return Optional.of(stack);
			}
		}
		return Optional.empty();
	}

	/** Ce qu'il tient en main passe dans ses poches : rien ne se perd quand il prend autre chose. */
	private void stow() {
		ItemStack held = citizen.getMainHandItem();
		if (!held.isEmpty()) {
			citizen.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
			citizen.carry(held);
		}
	}

	/** Le bâtisseur qu'il sert : celui qu'il servait déjà, sinon le plus proche qui attend. */
	private Optional<CitizenEntity> customer() {
		if (client != null && level().getEntity(client) instanceof CitizenEntity known && known.isAlive()
				&& known.wanted().isPresent()) {
			return Optional.of(known);
		}
		Optional<CitizenEntity> next = town().residents().keySet().stream()
				.map(id -> level().getEntity(id))
				.filter(e -> e instanceof CitizenEntity c && c.isAlive() && c.wanted().isPresent())
				.map(e -> (CitizenEntity) e)
				.min(Comparator.comparingDouble(citizen::distanceToSqr));
		client = next.map(CitizenEntity::getUUID).orElse(null);
		return next;
	}

	private int count(Item item) {
		int carried = citizen.inventory().stream().filter(BuildPlan.accepts(item)).mapToInt(ItemStack::getCount).sum();
		return carried + (BuildPlan.accepts(item).test(citizen.getMainHandItem()) ? citizen.getMainHandItem().getCount() : 0);
	}

	/** Le sol sous ce point : la première case libre au-dessus d'un bloc plein, en descendant. */
	private BlockPos groundBelow(BlockPos pos) {
		BlockPos at = pos;
		for (int i = 0; i < 16 && !BlockCompat.blocksMotion(level().getBlockState(at.below())); i++) {
			at = at.below();
		}
		return at;
	}

	/** Rejoint le bâtisseur et lui remet sa livraison. */
	private void hand(CitizenEntity customer) {
		citizen.getLookControl().setLookAt(customer);
		double dx = citizen.getX() - customer.getX();
		double dz = citizen.getZ() - customer.getZ();
		// Au pied du bâtisseur (même s'il est plus haut, sur une butte) : il lui fait passer la
		// livraison, jusqu'à 10 blocs de haut.
		// Arrivé au pied du bâtisseur selon goTo (à trois blocs), il donne : sans quoi il resterait
		// planté là, ni assez près pour donner, ni assez loin pour repartir.
		if ((dx * dx + dz * dz > 3.0 * 3.0 || Math.abs(citizen.getY() - customer.getY()) > 10)
				&& !goTo(groundBelow(customer.blockPosition()))) {
			return;
		}
		citizen.getNavigation().stop();
		// Il ne donne que ce qui tient dans les poches du bâtisseur, et garde le reste.
		int given = 0;
		ItemStack held = citizen.getMainHandItem();
		if (BuildPlan.accepts(cargo).test(held)) {
			ItemStack rest = customer.accept(held.copy());
			given += held.getCount() - rest.getCount();
			citizen.setItemSlot(EquipmentSlot.MAINHAND, rest);
		}
		for (int i = 0; i < citizen.inventory().size(); i++) {
			ItemStack stack = citizen.inventory().get(i);
			if (BuildPlan.accepts(cargo).test(stack)) {
				ItemStack rest = customer.accept(stack.copy());
				given += stack.getCount() - rest.getCount();
				citizen.inventory().set(i, rest);
			}
		}
		if (given == 0) {
			// Ses poches sont pleines : le bâtisseur va faire de la place ; le livreur attend.
			return;
		}
		EntityCompat.swing(citizen, InteractionHand.MAIN_HAND);
		citizen.say("delivered", Component.translatable("speech.minecities.delivered", given,
				cargo.getName(new ItemStack(cargo))));
		customer.clearRequest();
		cargo = null;
		client = null;
	}
}
