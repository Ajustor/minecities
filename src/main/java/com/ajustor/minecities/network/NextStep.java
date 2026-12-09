package com.ajustor.minecities.network;

import com.ajustor.minecities.town.Families;
import com.ajustor.minecities.town.Job;
import com.ajustor.minecities.town.Town;
import com.ajustor.minecities.town.TownTier;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * La prochaine étape (onglet Résumé et {@code /ville info}) : les conditions du palier suivant, cochées
 * ou non, et un conseil concret pour la première qui manque. À la mégalopole, pas de palier ni de
 * conditions : la ville est au sommet. Le conseil est une clé de traduction ; ses arguments sont aussi
 * des clés (un nombre, qui n'en est pas une, s'affiche tel quel).
 */
public record NextStep(String tier, List<TownTier.Condition> conditions, String hint, List<String> args) {
	public static final StreamCodec<RegistryFriendlyByteBuf, NextStep> CODEC = StreamCodec.of(NextStep::write,
			NextStep::read);

	public static NextStep of(ServerLevel level, Town town) {
		TownTier next = town.tier().next();
		if (next == null) {
			return new NextStep("", List.of(), "next.minecities.summit", List.of());
		}
		List<TownTier.Condition> conditions = next.conditions(town);
		Optional<TownTier.Condition> missing = conditions.stream().filter(c -> !c.met()).findFirst();
		List<String> hint = missing.map(c -> hint(level, town, next, c)).orElse(List.of("ready"));
		return new NextStep(next.serializedName(), conditions, "next.minecities.hint." + hint.getFirst(),
				hint.subList(1, hint.size()));
	}

	/** Le conseil pour cette condition : la fin de sa clé, puis ses arguments. */
	private static List<String> hint(ServerLevel level, Town town, TownTier next, TownTier.Condition condition) {
		String missing = String.valueOf(condition.required() - condition.current());
		return switch (condition.key()) {
			// D'où viendront les habitants : les mêmes raisons que la ligne de croissance du résumé.
			case "population" -> switch (Families.growth(town, level.getGameTime()).key()) {
				case "no_tavern" -> List.of("population.tavern", String.valueOf(Families.minimum()));
				case "unhappy" -> List.of("population.unhappy");
				// Un couple n'aura d'enfant qu'avec un lit libre chez lui.
				case String key when Families.waitingForBed(town, level.getGameTime()) -> List.of("population.child_bed");
				case "no_bed" -> List.of("population.beds");
				default -> town.freeBeds() <= 0 ? List.of("population.beds") : List.of("population.wait", missing);
			};
			case "houses" -> List.of("houses", missing);
			// Ce qui pèse le plus sur le bonheur, déjà relevé pour le résumé.
			case "mood" -> TownNetwork.worries(level, town).stream().findFirst()
					.map(w -> w.split(":"))
					.map(kv -> List.of("mood", "mood.minecities." + kv[0], kv[1]))
					.orElse(List.of("mood.festival"));
			case "jobs" -> {
				List<Job> exercised = town.residents().values().stream().flatMap(r -> r.job().stream())
						.map(e -> e.job()).toList();
				yield Arrays.stream(Job.values()).filter(j -> j.available() && j.unlockedAt(town.tier()) && !exercised.contains(j))
						.findFirst().map(j -> List.of("jobs", j.translationKey(), workstation(j)))
						.orElse(List.of("jobs.any"));
			}
			default -> List.of("building." + next.building());
		};
	}

	/** Le bloc à poser pour ouvrir ce métier : le bloc vanilla, ou le poste du mod quand il n'y en a pas. */
	private static String workstation(Job job) {
		String block = switch (job) {
			case FARMER -> "composter";
			case COOK -> "smoker";
			case LUMBERJACK -> "stripped_oak_log";
			case BREEDER -> "hay_block";
			case FISHERMAN -> "barrel";
			case BUILDER -> "crafter";
			case COURIER -> "cartography_table";
			case GUARD -> "grindstone";
			case ARCHER -> "fletching_table";
			case INVENTOR -> "smithing_table";
			case DOCTOR -> "brewing_stand";
			case MERCHANT -> "lectern";
			case BAKER -> "furnace";
			case SMITH -> "blast_furnace";
			case MASON -> "stonecutter";
			case WEAVER -> "loom";
			case BEEKEEPER -> "beehive";
			case LIBRARIAN -> "chiseled_bookshelf";
			case MINER -> "minecities:mine_winch";
			case JEWELER -> "minecities:jeweler_bench";
			case GLASSBLOWER -> "minecities:glass_kiln";
			case TANNER -> "minecities:tanning_rack";
			case CARPENTER -> "minecities:carpenter_bench";
			case TAVERNER -> "minecities:taverner_station";
			case ENGINEER -> "create:millstone";
			case ALCHEMIST -> "fmab:alchemist_table";
			case AUTOMAIL_MECHANIC -> "fmab:automail_bench";
		};
		int colon = block.indexOf(':');
		return colon < 0 ? "block.minecraft." + block : "block." + block.substring(0, colon) + "." + block.substring(colon + 1);
	}

	/** Le titre : « Prochaine étape : ville », ou la ville au sommet. */
	public Component title() {
		return tier.isEmpty() ? Component.translatable(hint)
				: Component.translatable("next.minecities.title",
						Component.translatable(TownTier.fromSerializedName(tier).translationKey()));
	}

	/** Une condition, cochée ou non : « ✔ Habitants 12 / 10 ». */
	public MutableComponent condition(TownTier.Condition c) {
		String mark = c.met() ? "✔" : "✘";
		return switch (c.key()) {
			case "building" -> Component.translatable("next.minecities.building", mark, Component.translatable(
					"requirement.minecities." + TownTier.fromSerializedName(tier).building()));
			case "mood" -> Component.translatable("next.minecities.mood", mark,
					String.format(Locale.ROOT, "%.1f", c.current() / 10.0),
					String.format(Locale.ROOT, "%.1f", c.required() / 10.0));
			default -> Component.translatable("next.minecities." + c.key(), mark, c.current(), c.required());
		};
	}

	/** Le conseil, vide au sommet (le titre le dit déjà). */
	public Optional<Component> advice() {
		return tier.isEmpty() ? Optional.empty() : Optional.of(Component.translatable(hint,
				args.stream().map(Component::translatable).toArray()));
	}

	private static void write(RegistryFriendlyByteBuf buf, NextStep step) {
		buf.writeUtf(step.tier);
		buf.writeVarInt(step.conditions.size());
		for (TownTier.Condition c : step.conditions) {
			buf.writeUtf(c.key());
			buf.writeVarInt(c.current());
			buf.writeVarInt(c.required());
			buf.writeBoolean(c.met());
		}
		buf.writeUtf(step.hint);
		buf.writeVarInt(step.args.size());
		step.args.forEach(buf::writeUtf);
	}

	private static NextStep read(RegistryFriendlyByteBuf buf) {
		String tier = buf.readUtf();
		int count = buf.readVarInt();
		List<TownTier.Condition> conditions = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			conditions.add(new TownTier.Condition(buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean()));
		}
		String hint = buf.readUtf();
		int argCount = buf.readVarInt();
		List<String> args = new ArrayList<>(argCount);
		for (int i = 0; i < argCount; i++) {
			args.add(buf.readUtf());
		}
		return new NextStep(tier, conditions, hint, args);
	}
}
