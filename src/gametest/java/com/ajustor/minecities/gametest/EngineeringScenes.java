package com.ajustor.minecities.gametest;

import com.ajustor.minecities.block.TownHallBlockEntity;
import com.ajustor.minecities.build.Blueprints;
import com.ajustor.minecities.compat.CreateCompat;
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
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.Optional;

import static com.ajustor.minecities.gametest.CityScenes.check;
import static com.ajustor.minecities.gametest.CityScenes.command;
import static com.ajustor.minecities.gametest.CityScenes.hideGui;
import static com.ajustor.minecities.gametest.CityScenes.waitOrExplain;

/**
 * L'ingénieur mécanique (avec Create) : à la meule de son atelier, il fait de la pâte que le boulanger
 * cuit en pain, de l'alliage d'andésite, des plaques et du silex ; le marchand vend l'alliage ; l'atelier
 * bâti ne paraît pas endommagé. Sans
 * Create, ni le métier ni l'atelier n'existent : la scène le vérifie, et s'arrête là.
 *
 * <p>{@code ./gradlew runGameTest -PminecitiesCreate -PminecitiesGametest=engineering}
 */
public class EngineeringScenes implements Scene {
	private static final int Y = 100;
	private static final BlockPos HALL = new BlockPos(0, Y, 0);
	private static final BlockPos WORKSHOP = new BlockPos(-36, Y, -30);
	private static final BlockPos BAKERY = new BlockPos(-14, Y, -30);
	/** Le marché, où le marchand de CraftScenes l'avait : le même chemin jusqu'à la mairie. */
	private static final BlockPos MARKET = new BlockPos(-6, Y, -16);
	private static final BlockPos HOUSE = new BlockPos(-6, Y, 12);
	private static final BlockPos SHOWCASE = new BlockPos(-36, Y, 2);

	@Override
	public String name() {
		return "engineering";
	}

	@Override
	public void play(Stage stage) {
		if (!CreateCompat.loaded()) {
			check(stage.compute(server -> Blueprints.get(server, id("engineering_1")).isPresent()
					? "l'atelier de l'ingénieur existe sans Create"
					: Job.ENGINEER.available() ? "l'ingénieur existe sans Create" : null));
			return;
		}
		Families.setMinimum(0);
		stage.command("time set 1000");
		stage.command("gamerule advance_time false");
		stage.command("gamerule spawn_mobs false");
		stage.command("weather clear");
		stage.waitTicks(20);
		stage.run(EngineeringScenes::build);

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
			for (BlockPos origin : new BlockPos[]{WORKSHOP, BAKERY, MARKET, HOUSE}) {
				RaidScenes.plaque(level, origin).ifPresent(p -> TownService.declareHouse(level, p, player));
			}
			if (town.workers(Job.ENGINEER) != 2 || town.workers(Job.BAKER) != 1 || town.workers(Job.MERCHANT) != 1) {
				return "pas d'ingénieurs, de boulanger ou de marchand : " + town.residents() + " ; " + town.houses();
			}
			return null;
		}));
		// L'atelier tenu pour bâti par la ville : les machines de Create, une fois posées, gardent l'état du
		// plan (sinon le bâtiment paraîtrait endommagé, à réparer sans fin).
		com.ajustor.minecities.build.Construction built = stage.compute(server -> {
			com.ajustor.minecities.build.Construction c = com.ajustor.minecities.build.Construction.order(
					Blueprints.get(server, id("engineering_2")).orElseThrow(),
					com.ajustor.minecities.build.BuildStyle.PLAINS, WORKSHOP, net.minecraft.world.level.block.Rotation.NONE);
			c.finish();
			town(server).order(c);
			return c;
		});
		stage.waitTicks(100);
		check(stage.compute(server -> {
			int damage = com.ajustor.minecities.build.Builds.damage(server.overworld(), built);
			return damage > 0 ? "l'atelier paraît endommagé : " + damage + " blocs" : null;
		}));

		// L'atelier de niveau 2 au travail, et celui de niveau 4 (pour voir, non déclaré).
		stage.look(-12, Y + 10, -44, -26, Y + 1, -26);
		stage.client(mc -> hideGui(mc, true));
		stage.waitTicks(60);
		stage.shot("engineering_0_workshop");
		stage.look(-10, Y + 9, 20, -22, Y + 1, 4);
		stage.waitTicks(10);
		stage.shot("engineering_1_workshop_4");

		Item alloy = CreateCompat.item("andesite_alloy").orElseThrow();
		Item iron = CreateCompat.item("iron_sheet").orElseThrow();
		Item copper = CreateCompat.item("copper_sheet").orElseThrow();
		Item dough = CreateCompat.item("dough").orElseThrow();
		// Chaque ouvrage, et le pain de la pâte : les deux blés d'avance ne suffiraient pas au boulanger seul
		// (il lui en faut trois par pain), il ne cuit que la pâte de l'ingénieur.
		waitOrExplain(stage, server -> granary(server, alloy) >= 9 && granary(server, iron) >= 1
						&& granary(server, copper) >= 1 && granary(server, Items.FLINT) >= 1
						&& granary(server, Items.BREAD) >= 1, 4800, "l'ingénieur n'a pas tout fait",
				server -> "alliage " + granary(server, alloy) + ", plaques " + granary(server, iron) + "/"
						+ granary(server, copper) + ", silex " + granary(server, Items.FLINT) + ", gravier "
						+ granary(server, Items.GRAVEL) + ", pâte " + granary(server, dough) + ", pain "
						+ granary(server, Items.BREAD) + ", blé " + granary(server, Items.WHEAT) + ".");
		// Le marchand vend l'alliage au-delà de la réserve du grenier (ramenée à rien pour l'essai).
		int reserve = com.ajustor.minecities.McConfig.get().marketReserve;
		stage.run(server -> com.ajustor.minecities.McConfig.get().marketReserve = 0);
		waitOrExplain(stage, server -> granary(server, alloy) < 9, 2400, "le marchand n'a pas vendu d'alliage",
				server -> "alliage " + granary(server, alloy) + ", cours " + Market.rate(alloy) + ".");
		stage.run(server -> com.ajustor.minecities.McConfig.get().marketReserve = reserve);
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
		for (int x = -36; x <= 24; x++) {
			for (int z = -34; z <= 30; z++) {
				level.setBlockAndUpdate(new BlockPos(x, Y - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());
				for (int y = Y; y < Y + 12; y++) {
					if (!level.getBlockState(new BlockPos(x, y, z)).isAir()) {
						level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
					}
				}
			}
		}
		RaidScenes.paste(level, "engineering_2", WORKSHOP);
		RaidScenes.paste(level, "bakery_1", BAKERY);
		RaidScenes.paste(level, "market_1", MARKET);
		RaidScenes.paste(level, "house_4", HOUSE);
		RaidScenes.paste(level, "engineering_4", SHOWCASE);
		command(server, "setblock 0 %d 0 minecities:town_hall[facing=north]".formatted(Y));
		if (level.getBlockEntity(HALL) instanceof TownHallBlockEntity hall) {
			Item[] items = {Items.COOKED_BEEF, Items.WHEAT, Items.ANDESITE, Items.IRON_INGOT, Items.COPPER_INGOT,
					Items.COBBLESTONE};
			int[] counts = {32, 2, 9, 2, 1, 1};
			for (int i = 0; i < items.length; i++) {
				hall.setItem(i, new ItemStack(items[i], counts[i]));
			}
		}
		command(server, "gamemode spectator @p");
	}
}
