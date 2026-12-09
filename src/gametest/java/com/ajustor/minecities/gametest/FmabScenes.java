package com.ajustor.minecities.gametest;

import com.ajustor.minecities.block.TownHallBlockEntity;
import com.ajustor.minecities.build.Blueprints;
import com.ajustor.minecities.build.Builds;
import com.ajustor.minecities.build.BuildStyle;
import com.ajustor.minecities.build.Construction;
import com.ajustor.minecities.citizen.CitizenEntity;
import com.ajustor.minecities.compat.FmabCompat;
import com.ajustor.minecities.registry.McItems;
import com.ajustor.minecities.town.Families;
import com.ajustor.minecities.town.Job;
import com.ajustor.minecities.town.Market;
import com.ajustor.minecities.town.Stock;
import com.ajustor.minecities.town.Town;
import com.ajustor.minecities.town.TownService;
import com.ajustor.minecities.town.TownTier;
import com.ajustor.minecities.town.Towns;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.ajustor.minecities.gametest.CityScenes.check;
import static com.ajustor.minecities.gametest.CityScenes.citizens;
import static com.ajustor.minecities.gametest.CityScenes.command;
import static com.ajustor.minecities.gametest.CityScenes.hideGui;
import static com.ajustor.minecities.gametest.CityScenes.waitOrExplain;

/**
 * L'alchimiste et le mécanicien d'automail (avec fmab). L'alchimiste fait de la craie, puis un chantier
 * réclame un matériau minéral : il transmute le surplus d'une autre matière minérale du grenier, sans
 * en faire plus qu'il n'en manque ni entamer la réserve. Le mécanicien monte un bras d'automail, que le
 * marchand cote comme un bijou. Sans fmab, ni les métiers ni les ateliers n'existent : la scène le
 * vérifie, et s'arrête là.
 *
 * <p>{@code ./gradlew runGameTest -PminecitiesFmab -PminecitiesGametest=fmab}
 */
public class FmabScenes implements Scene {
	private static final int Y = 100;
	private static final BlockPos HALL = new BlockPos(0, Y, 0);
	private static final BlockPos ALCHEMY = new BlockPos(-36, Y, -30);
	private static final BlockPos AUTOMAIL = new BlockPos(-12, Y, -30);
	private static final BlockPos HOUSE = new BlockPos(-6, Y, 12);
	/** Le chantier : commandé, jamais bâti (personne n'est bâtisseur), il ne fait que réclamer. */
	private static final BlockPos SITE = new BlockPos(10, Y, 12);
	private static final BlockPos SHOWCASE = new BlockPos(-36, Y, 2);
	/** Les matières minérales qu'on offre à transmuter, la première dont le chantier n'a pas besoin. */
	private static final List<Item> SOURCES = List.of(Items.GRAVEL, Items.SAND, Items.DIRT, Items.CLAY_BALL, Items.FLINT);
	private static final int OFFERED = 200;

	@Override
	public String name() {
		return "fmab";
	}

	@Override
	public void play(Stage stage) {
		if (!FmabCompat.loaded()) {
			check(stage.compute(server -> Blueprints.get(server, id("alchemy_1")).isPresent()
					|| Blueprints.get(server, id("automail_1")).isPresent() ? "un atelier de fmab existe sans fmab"
					: Job.ALCHEMIST.available() || Job.AUTOMAIL_MECHANIC.available() ? "un métier de fmab existe sans fmab"
					: com.ajustor.minecities.citizen.Crafts.menu(Job.ALCHEMIST).isEmpty()
							&& com.ajustor.minecities.citizen.Crafts.menu(Job.AUTOMAIL_MECHANIC).isEmpty() ? null
					: "des ouvrages de fmab existent sans fmab"));
			return;
		}
		Families.setMinimum(0);
		stage.command("time set 1000");
		stage.command("gamerule advance_time false");
		stage.command("gamerule spawn_mobs false");
		stage.command("weather clear");
		stage.waitTicks(20);
		stage.run(FmabScenes::build);

		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			TownService.found(level, HALL, player, new ItemStack(McItems.TOWN_HALL));
			Town town = town(server);
			town.forceTier(Optional.of(TownTier.TOWN));
			TownService.retier(level, town);
			for (int i = 0; i < 4; i++) {
				TownService.immigrate(level, town);
			}
			for (BlockPos origin : new BlockPos[]{ALCHEMY, AUTOMAIL, HOUSE}) {
				RaidScenes.plaque(level, origin).ifPresent(p -> TownService.declareHouse(level, p, player));
			}
			if (town.workers(Job.ALCHEMIST) != 2 || town.workers(Job.AUTOMAIL_MECHANIC) != 1) {
				return "pas d'alchimistes ou de mécanicien : " + town.residents() + " ; " + town.houses();
			}
			return null;
		}));

		// Les deux ateliers au travail, et l'atelier d'alchimie de niveau 4 (pour voir, non déclaré).
		stage.look(-12, Y + 12, -46, -24, Y + 1, -26);
		stage.client(mc -> hideGui(mc, true));
		stage.waitTicks(60);
		stage.shot("fmab_0_workshops");
		stage.look(-14, Y + 9, 20, -26, Y + 1, 6);
		stage.waitTicks(10);
		stage.shot("fmab_1_alchemy_4");

		// Les ouvrages courants : la craie de l'alchimiste, le bras d'automail du mécanicien (coté au marché).
		Item chalk = FmabCompat.item("chalk").orElseThrow();
		Item arm = FmabCompat.item("iron_automail_arm").orElseThrow();
		waitOrExplain(stage, server -> granary(server, chalk) >= 1 && granary(server, arm) >= 1, 4800,
				"la craie ou le bras d'automail ne sont pas faits",
				server -> "craie " + granary(server, chalk) + ", bras " + granary(server, arm) + ", fer "
						+ granary(server, Items.IRON_INGOT) + ", calcite " + granary(server, Items.CALCITE) + ".");
		check(stage.compute(server -> Market.value(arm).isEmpty() ? "le marchand ne cote pas l'automail" : null));

		// Un chantier réclame un matériau minéral : l'alchimiste le transmute d'une autre matière minérale
		// en surplus au grenier, dont le chantier n'a pas besoin.
		Item[] picked = stage.compute(server -> {
			ServerLevel level = server.overworld();
			Town town = town(server);
			Construction site = Construction.order(Blueprints.get(server, id("house_1")).orElseThrow(),
					BuildStyle.PLAINS, SITE, Rotation.NONE);
			town.order(site);
			Map<Item, Integer> needs = Builds.needs(level, town);
			Item target = needs.keySet().stream().filter(i -> FmabCompat.exchange(server, i)
					.filter(x -> x.family().equals("mineral")).isPresent()).findFirst().orElse(null);
			Item source = SOURCES.stream().filter(s -> !needs.containsKey(s)).findFirst().orElse(null);
			if (target == null || source == null) {
				return new Item[0];
			}
			// Le grenier n'a de place que pour une partie : on compte ce qui y est vraiment.
			if (level.getBlockEntity(HALL) instanceof TownHallBlockEntity hall) {
				Stock.insert(hall, new ItemStack(source, OFFERED));
			}
			CitizenEntity complainer = citizens(server).getFirst();
			complainer.need("material:" + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(target),
					Component.literal("il me faut de quoi bâtir"));
			return new Item[]{target, source};
		});
		check(picked.length == 0 ? "le chantier n'a pas de matériau minéral à transmuter" : null);
		Item target = picked[0];
		Item source = picked[1];
		int wanted = stage.compute(server -> Builds.needs(server.overworld(), town(server)).getOrDefault(target, 0));
		int offered = stage.compute(server -> granary(server, source));
		waitOrExplain(stage, server -> granary(server, target) >= 4, 4800,
				"l'alchimiste n'a pas transmuté " + target,
				server -> target + " " + granary(server, target) + ", " + source + " " + granary(server, source)
						+ ", manque " + Builds.shortages(server.overworld(), town(server)) + ".");
		// Il n'en fait pas plus qu'il n'en manque (une fournée près), et laisse la réserve.
		stage.waitTicks(400);
		check(stage.compute(server -> {
			int made = granary(server, target);
			int left = granary(server, source);
			com.ajustor.minecities.MineCities.LOGGER.info("Transmutation : {} {} du surplus de {} ({} sur {}), {} à poser ; portés : {}",
					made, target, source, left, offered, wanted, citizens(server).stream()
							.filter(c -> c.job().filter(j -> j.job() == Job.ALCHEMIST).isPresent())
							.map(c -> c.inventory().stream().filter(st -> !st.isEmpty()).toList()).toList());
			// Ce qu'ils portent encore compte aussi : deux alchimistes, une tournée d'avance chacun.
			made += citizens(server).stream().flatMap(c -> c.inventory().stream()).filter(st -> st.is(target))
					.mapToInt(ItemStack::getCount).sum();
			if (made > wanted + 4 * 2 * 2) {
				return "trop de " + target + " : " + made + " pour " + wanted + " à poser";
			}
			if (left < 64) {
				return "la réserve de " + source + " est entamée : " + left;
			}
			return left >= offered ? source + " n'a pas servi" : null;
		}));
	}

	private static Identifier id(String name) {
		return Identifier.fromNamespaceAndPath("minecities", name);
	}

	private static Town town(MinecraftServer server) {
		return Towns.get(server).byHall(server.overworld().dimension(), HALL).orElseThrow();
	}

	private static int granary(MinecraftServer server, Item item) {
		return server.overworld().getBlockEntity(HALL) instanceof TownHallBlockEntity hall
				? Stock.count(hall, s -> s.is(item)) : 0;
	}

	private static void build(MinecraftServer server) {
		ServerLevel level = server.overworld();
		for (int x = -38; x <= 30; x++) {
			for (int z = -34; z <= 30; z++) {
				level.setBlockAndUpdate(new BlockPos(x, Y - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());
				for (int y = Y; y < Y + 12; y++) {
					if (!level.getBlockState(new BlockPos(x, y, z)).isAir()) {
						level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
					}
				}
			}
		}
		RaidScenes.paste(level, "alchemy_2", ALCHEMY);
		RaidScenes.paste(level, "automail_1", AUTOMAIL);
		RaidScenes.paste(level, "house_4", HOUSE);
		RaidScenes.paste(level, "alchemy_4", SHOWCASE);
		command(server, "setblock 0 %d 0 minecities:town_hall[facing=north]".formatted(Y));
		if (level.getBlockEntity(HALL) instanceof TownHallBlockEntity hall) {
			Item[] items = {Items.COOKED_BEEF, Items.CALCITE, Items.BONE_MEAL, Items.IRON_INGOT, Items.REDSTONE};
			int[] counts = {32, 2, 2, 6, 2};
			for (int i = 0; i < items.length; i++) {
				hall.setItem(i, new ItemStack(items[i], counts[i]));
			}
		}
		command(server, "gamemode spectator @p");
	}
}
