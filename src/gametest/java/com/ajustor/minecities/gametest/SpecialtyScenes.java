package com.ajustor.minecities.gametest;

import com.ajustor.minecities.network.TownNetwork;
import com.ajustor.minecities.network.TownSnapshot;
import com.ajustor.minecities.registry.McItems;
import com.ajustor.minecities.town.Job;
import com.ajustor.minecities.town.Specialty;
import com.ajustor.minecities.town.Town;
import com.ajustor.minecities.town.TownService;
import com.ajustor.minecities.town.TownTier;
import com.ajustor.minecities.town.Towns;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

import static com.ajustor.minecities.gametest.CityScenes.check;

/**
 * Les spécialités : un village n'en choisit pas ; la ville devient agricole (ses fermiers vont plus vite,
 * ses mineurs moins, ses gardes comme avant), ne peut en changer avant une semaine, puis devient minière.
 * L'onglet Mairie le montre.
 *
 * <p>{@code ./gradlew runGameTest -PminecitiesGametest=specialties}
 */
public class SpecialtyScenes implements Scene {
	private static final BlockPos HALL = new BlockPos(0, 100, 0);

	@Override
	public String name() {
		return "specialties";
	}

	@Override
	public void play(Stage stage) {
		stage.command("gamerule spawn_mobs false");
		stage.waitTicks(20);
		check(stage.compute(server -> {
			ServerLevel level = server.overworld();
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			TownService.found(level, HALL, player, new ItemStack(McItems.TOWN_HALL));
			Town town = Towns.get(server).byHall(level.dimension(), HALL).orElseThrow();
			if (town.specialty() != Specialty.NONE) {
				return "une ville neuve a déjà une spécialité : " + town.specialty();
			}
			if (TownService.specialize(level, town, Specialty.FARMING).isEmpty()) {
				return "un village a choisi une spécialité";
			}
			town.forceTier(Optional.of(TownTier.TOWN));
			TownService.retier(level, town);
			Optional<net.minecraft.network.chat.Component> refused = TownService.specialize(level, town, Specialty.FARMING);
			if (refused.isPresent() || town.specialty() != Specialty.FARMING) {
				return "la ville ne devient pas agricole : " + refused.map(c -> c.getString()).orElse("");
			}
			Specialty s = town.specialty();
			if (s.pace(Job.FARMER) != Specialty.BONUS || s.pace(Job.MINER) != Specialty.MALUS
					|| s.pace(Job.GUARD) != 1f) {
				return "allures : fermier " + s.pace(Job.FARMER) + ", mineur " + s.pace(Job.MINER) + ", garde "
						+ s.pace(Job.GUARD);
			}
			// Tout de suite après : refusé, même pour y renoncer.
			if (TownService.specialize(level, town, Specialty.MINING).isEmpty()
					|| TownService.specialize(level, town, Specialty.NONE).isEmpty()
					|| town.specialty() != Specialty.FARMING) {
				return "la spécialité change deux fois dans la semaine";
			}
			TownSnapshot.Council council = TownNetwork.snapshot(level, town, player).council();
			if (!council.specialty().equals("farming") || council.specialtyDays() != 7) {
				return "l'onglet Mairie montre " + council.specialty() + " (" + council.specialtyDays() + " j)";
			}
			// Une semaine plus tard (on recule la date du choix), la ville devient minière.
			town.specialize(Specialty.FARMING, level.getGameTime() - Specialty.COOLDOWN);
			refused = TownService.specialize(level, town, Specialty.MINING);
			if (refused.isPresent() || town.specialty() != Specialty.MINING
					|| town.specialty().pace(Job.MINER) != Specialty.BONUS) {
				return "une semaine après, la ville ne devient pas minière : "
						+ refused.map(c -> c.getString()).orElse("");
			}
			return null;
		}));

		// Le Résumé (spécialité, prochaine étape) et l'onglet Mairie, dans le vrai jeu.
		TownSnapshot snapshot = stage.compute(server -> TownNetwork.snapshot(server.overworld(),
				Towns.get(server).byHall(server.overworld().dimension(), HALL).orElseThrow(),
				server.getPlayerList().getPlayers().getFirst()));
		stage.client(mc -> {
			CityScenes.hideGui(mc, false);
			mc.gui.setScreen(new com.ajustor.minecities.client.screen.TownHallScreen(snapshot));
		});
		stage.waitTicks(3);
		stage.shot("specialties_1_summary");
		stage.client(mc -> ((com.ajustor.minecities.client.screen.TownHallScreen) mc.gui.screen())
				.select(com.ajustor.minecities.client.screen.TownHallScreen.Tab.COUNCIL));
		stage.waitTicks(3);
		stage.shot("specialties_2_council");
		stage.client(mc -> {
			mc.gui.setScreen(null);
			CityScenes.hideGui(mc, true);
		});
	}
}
