package com.ajustor.minecities.town;

import com.ajustor.minecities.build.Construction;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Le beffroi (MC-11) n'est pas qu'un monument : sa cloche sonne le matin, au lever des citoyens, et elle
 * fait le guet. Du haut de la tour on voit loin : dès que des monstres s'approchent du cœur de la ville,
 * ou que les pillards arrivent, la cloche sonne l'alerte d'elle-même, comme si un joueur l'avait
 * sonnée ({@link Alarms}) ; les menaces repérées luisent.
 */
public final class Belfries {
	/** Le guet regarde toutes les deux secondes. */
	private static final int INTERVAL = 40;
	/** Ce que le guet voit, autour de la cloche (une cloche sonnée à la main : 48 blocs). */
	static final double WATCH = 64;
	/** Tant de monstres sur le territoire, à portée du guet, et la cloche sonne. */
	static final int THREAT = 3;
	/** Après une alerte, le guet attend cinq minutes avant de sonner à nouveau. */
	private static final long COOLDOWN = 6000L;
	/** Le matin : de l'aube (le lever des citoyens) à la première heure. */
	private static final long DAWN = 23500, MORNING_END = 1000;

	private static final Map<UUID, BlockPos> BELLS = new HashMap<>();
	/** Le dernier matin sonné, par ville. */
	private static final Map<UUID, Long> RUNG = new HashMap<>();
	/** Les villes dont le raid en cours a déjà été sonné. */
	private static final Set<UUID> RAIDS = new HashSet<>();
	/** Quand le guet pourra sonner à nouveau, par ville. */
	private static final Map<UUID, Long> QUIET = new HashMap<>();
	private static int ticks;

	private Belfries() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(Belfries::tick);
	}

	private static void tick(MinecraftServer server) {
		if (++ticks % INTERVAL != 0) {
			return;
		}
		for (Town town : Towns.get(server).all()) {
			ServerLevel level = server.getLevel(town.dimension());
			if (level == null || !level.isPositionEntityTicking(town.hall())) {
				continue;
			}
			Optional<BlockPos> bell = bell(level, town);
			if (bell.isEmpty()) {
				continue;
			}
			long clock = level.getOverworldClockTime();
			if (morning(clock) && !Long.valueOf(morningOf(clock)).equals(RUNG.get(town.id()))) {
				RUNG.put(town.id(), morningOf(clock));
				ring(level, bell.get());
			}
			watch(level, town, bell.get());
		}
	}

	/** Le guet : les pillards, ou assez de monstres près du cœur de la ville, et l'alerte est donnée. */
	private static void watch(ServerLevel level, Town town, BlockPos bell) {
		long now = level.getGameTime();
		if (!Raids.underAttack(town.id())) {
			RAIDS.remove(town.id());
		} else if (RAIDS.add(town.id())) {
			ring(level, bell);
			Alarms.spot(level, bell, WATCH);
			return;
		}
		if (town.chronicle().alarmed(now)) {
			QUIET.put(town.id(), now + COOLDOWN);
			return;
		}
		if (now < QUIET.getOrDefault(town.id(), 0L)) {
			return;
		}
		List<Mob> threats = level.getEntitiesOfClass(Mob.class, new AABB(bell).inflate(WATCH),
				m -> m instanceof Enemy && m.isAlive() && town.contains(level.dimension(), m.blockPosition()));
		if (threats.size() < THREAT) {
			return;
		}
		ring(level, bell);
		town.chronicle().alarm(now + Alarms.DURATION);
		Alarms.spot(level, bell, WATCH);
		Alarms.tell(level, town, Component.translatable("message.minecities.alarm.belfry", town.name(), threats.size())
				.withStyle(ChatFormatting.RED));
		Towns.get(level.getServer()).changed();
	}

	static boolean morning(long clock) {
		long time = Math.floorMod(clock, 24000L);
		return time >= DAWN || time < MORNING_END;
	}

	/** Le jour de ce matin : l'aube compte déjà pour le jour qui se lève. */
	static long morningOf(long clock) {
		return Math.floorDiv(clock - DAWN, 24000L);
	}

	/** La cloche du beffroi bâti de cette ville, s'il en a un. */
	private static Optional<BlockPos> bell(ServerLevel level, Town town) {
		BlockPos known = BELLS.get(town.id());
		if (known != null && level.getBlockState(known).is(Blocks.BELL)) {
			return Optional.of(known);
		}
		BELLS.remove(town.id());
		for (Construction c : town.constructions()) {
			if (c.built() && Monument.of(c.blueprint()).filter(m -> m == Monument.BELFRY).isPresent()) {
				for (BlockPos pos : BlockPos.betweenClosed(c.min(), c.max())) {
					if (level.getBlockState(pos).is(Blocks.BELL)) {
						BELLS.put(town.id(), pos.immutable());
						return Optional.of(pos.immutable());
					}
				}
			}
		}
		return Optional.empty();
	}

	private static void ring(ServerLevel level, BlockPos bell) {
		if (level.getBlockState(bell).getBlock() instanceof BellBlock block) {
			block.attemptToRing(level, bell, Direction.NORTH);
		}
	}
}
