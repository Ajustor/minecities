package com.ajustor.minecities.citizen;

import com.ajustor.minecities.town.Resident;
import com.ajustor.minecities.town.Town;
import com.ajustor.minecities.town.TownService;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

/**
 * Quand il a faim, le citoyen va se servir : dans un coffre de sa maison s'il y trouve à manger, sinon
 * au restaurant (les plats du cuisinier ; s'il est là pour servir, c'est un bon moment), sinon au grenier
 * de l'hôtel de ville. Il mange jusqu'à être rassasié, une bouchée par seconde. Un garde-manger qu'il
 * n'a pas pu atteindre, il le laisse de côté un moment et va au suivant.
 */
public class EatGoal extends Goal {
	/** S'il n'y a rien à manger nulle part, il ne recompte pas avant une minute. */
	private static final int NOTHING_COOLDOWN = 1200;
	/** S'il n'arrive pas jusqu'au garde-manger, il abandonne au bout de 30 secondes. */
	private static final int GIVE_UP = 600;

	private final CitizenEntity citizen;
	private BlockPos pantry;
	private int cooldown;
	private int elapsed;
	/** Les garde-manger qu'il n'a pas pu atteindre, jusqu'à quand il les laisse de côté. */
	private final java.util.Map<BlockPos, Long> avoided = new java.util.HashMap<>();
	/** Le restaurant où il mange (vide : chez lui ou au grenier). */
	private Optional<com.ajustor.minecities.town.House> restaurant = Optional.empty();
	/** Il y sera servi par le restaurateur (s'il n'est pas lui-même le restaurateur). */
	private boolean served;
	/** Il est arrivé au garde-manger (il peut y manger longtemps : ce n'est pas un échec). */
	private boolean arrived;
	private int bite;

	public EatGoal(CitizenEntity citizen) {
		this.citizen = citizen;
		setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		if (cooldown > 0) {
			cooldown--;
			return false;
		}
		if (citizen.hunger() >= Hunger.HUNGRY || citizen.isSleeping()
				|| !(citizen.level() instanceof ServerLevel level)) {
			return false;
		}
		Optional<Town> town = citizen.town();
		Optional<Resident> resident = citizen.resident();
		if (town.isEmpty() || resident.isEmpty()) {
			return false;
		}
		// Affamé, il mangerait même du gâté.
		List<BlockPos> pantries = TownService.pantries(level, town.get(), resident.get(), citizen.hunger() <= 0);
		if (pantries.isEmpty()) {
			// Rien au garde-manger : il mange ce qu'il porte (le fermier sa récolte, le cuisinier ses plats).
			if (eatFromPockets()) {
				return false;
			}
			cooldown = NOTHING_COOLDOWN;
			citizen.need("hungry", Component.translatable("speech.minecities.hungry"));
			return false;
		}
		long now = level.getGameTime();
		avoided.values().removeIf(until -> until <= now);
		Optional<BlockPos> next = pantries.stream().filter(p -> !avoided.containsKey(p)).findFirst();
		if (next.isEmpty()) {
			cooldown = NOTHING_COOLDOWN / 4;
			return false;
		}
		pantry = next.get();
		// Au restaurant (pas chez lui) : seulement les plats servis.
		restaurant = Restaurant.at(town.get(), pantry)
				.filter(r -> resident.get().home().filter(r.plaque()::equals).isEmpty());
		// Le restaurateur qui mange à son propre fourneau ne se sert pas lui-même un bon moment.
		served = restaurant.isPresent() && resident.get().job()
				.filter(j -> j.job() == com.ajustor.minecities.town.Job.COOK
						&& j.workshop().equals(restaurant.get().plaque())).isEmpty();
		return true;
	}

	/** Mange un aliment de ses poches ; faux s'il n'y en a pas. */
	private boolean eatFromPockets() {
		List<ItemStack> inventory = citizen.inventory();
		net.minecraft.world.SimpleContainer pockets = new net.minecraft.world.SimpleContainer(
				inventory.toArray(ItemStack[]::new));
		ItemStack food = TownService.takeFood(pockets, citizen.diet());
		if (food.isEmpty()) {
			return false;
		}
		for (int i = 0; i < inventory.size(); i++) {
			inventory.set(i, pockets.getItem(i));
		}
		citizen.eat(food);
		return true;
	}

	@Override
	public boolean canContinueToUse() {
		return pantry != null && elapsed < GIVE_UP && citizen.hunger() < sated() && !citizen.isSleeping();
	}

	/** Il mange jusque-là : rassasié, ou à moitié sous le rationnement. */
	private float sated() {
		return citizen.town().filter(t -> t.decreed(com.ajustor.minecities.town.Decree.RATIONING)).isPresent()
				? Hunger.HUNGRY + 2 : Hunger.SATED;
	}

	@Override
	public void start() {
		elapsed = 0;
		bite = 0;
		arrived = false;
		moveToPantry();
	}

	private void moveToPantry() {
		citizen.walkTo(pantry, 0.6);
	}

	@Override
	public void tick() {
		// Le garde-manger a pu se vider (ou disparaître) au tick précédent : le but s'arrête.
		if (pantry == null) {
			return;
		}
		elapsed++;
		citizen.getLookControl().setLookAt(pantry.getX() + 0.5, pantry.getY() + 0.5, pantry.getZ() + 0.5);
		if (!citizen.reached(pantry)) {
			if (elapsed % 40 == 0) {
				moveToPantry();
			}
			return;
		}
		citizen.getNavigation().stop();
		arrived = true;
		if (--bite > 0) {
			return;
		}
		bite = 20;
		java.util.Optional<Container> found = com.ajustor.minecities.town.Storage.container(citizen.level(), pantry);
		if (found.isEmpty()) {
			pantry = null;
			return;
		}
		Container container = found.get();
		// Un manteau au grenier, et il n'en a pas : il le prend en passant.
		if (!citizen.wearsCoat()) {
			ItemStack coat = com.ajustor.minecities.town.Stock.take(container,
					s -> s.is(com.ajustor.minecities.registry.McItems.COAT), 1);
			if (!coat.isEmpty()) {
				citizen.wear(coat);
			}
		}
		ItemStack food = restaurant.isPresent()
				? TownService.takeFood(container, citizen.diet(), Restaurant::served)
				: TownService.takeFood(container, citizen.diet());
		if (!food.isEmpty() && served && citizen.level() instanceof ServerLevel level
				&& citizen.town().filter(t -> Restaurant.onDuty(level, t, restaurant.get())).isPresent()) {
			// Servi par le restaurateur : un bon moment, qui réjouit un jour durant.
			citizen.dined(level.getGameTime());
		}
		if (food.isEmpty() && citizen.hunger() <= 0 && restaurant.isEmpty()) {
			food = TownService.takeTainted(container);
		}
		if (food.isEmpty()) {
			pantry = null;
			return;
		}
		citizen.eat(food);
	}

	@Override
	public void stop() {
		if (pantry != null && elapsed >= GIVE_UP && !arrived) {
			// Il n'y arrive pas : il ira ailleurs la prochaine fois (au grenier plutôt qu'au restaurant).
			avoided.put(pantry, citizen.level().getGameTime() + NOTHING_COOLDOWN * 2L);
			cooldown = 40;
		}
		restaurant = Optional.empty();
		pantry = null;
		citizen.getNavigation().stop();
	}

	@Override
	public boolean requiresUpdateEveryTick() {
		return true;
	}
}
