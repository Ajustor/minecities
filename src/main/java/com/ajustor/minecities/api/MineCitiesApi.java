package com.ajustor.minecities.api;

import com.ajustor.minecities.build.BuildPlan;
import com.ajustor.minecities.build.Builds;
import com.ajustor.minecities.build.Construction;
import com.ajustor.minecities.build.Proposals;
import com.ajustor.minecities.town.Protection;
import com.ajustor.minecities.town.Town;
import com.ajustor.minecities.town.Towns;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Ce que d'autres mods peuvent faire des chantiers de la ville, sans dépendre de ses classes : rien
 * que des types de Minecraft, pour qu'on puisse l'appeler par réflexion quand MineCities est là.
 * Sert à l'alchimie de FMAB, qui bâtit d'un coup ce que les bâtisseurs feraient bloc par bloc.
 *
 * <p>Un chantier se désigne par son identifiant ({@link #site}). On lit ce qui reste à poser
 * ({@link #remaining}), on le pose ({@link #place}), puis on le termine ({@link #finish}) : la maison
 * est déclarée et la ville prévenue, comme quand un bâtisseur finit.
 */
public final class MineCitiesApi {
	/** Le plan de chaque chantier, et l'indice de chaque position : un plan ne change pas sous un même identifiant. */
	private static final Map<UUID, Plan> PLANS = new HashMap<>();

	/** Le plan, et pour chaque position ses indices (de l'air à dégager, puis le bloc à poser). */
	private record Plan(List<BuildPlan.Placement> placements, Map<BlockPos, List<Integer>> index) {
		/** Le dernier indice de cette position : ce qui doit y être à la fin. */
		int last(BlockPos pos) {
			List<Integer> at = index.get(pos);
			return at.get(at.size() - 1);
		}
	}

	private record Site(Town town, Construction construction) {
	}

	private MineCitiesApi() {
	}

	/**
	 * Le chantier que ce joueur veut bâtir : sa proposition en cours (le fantôme posé avec un plan),
	 * qu'on commande alors comme le bouton « valider », sinon le chantier pas fini de la ville où il se
	 * tient (celui qui l'entoure, ou à défaut le chantier en cours). Un refus est dit au joueur.
	 *
	 * @return l'identifiant du chantier, ou rien
	 */
	public static Optional<UUID> site(ServerPlayer player) {
		ServerLevel level = player.level();
		Optional<Proposals.Proposal> proposal = Proposals.of(player.getUUID());
		if (proposal.isPresent()) {
			BlockPos origin = proposal.get().origin();
			Optional<Component> refusal = Proposals.confirm(level, player);
			if (refusal.isPresent()) {
				player.sendSystemMessage(refusal.get().copy().withStyle(ChatFormatting.RED));
				return Optional.empty();
			}
			return Towns.get(level.getServer()).all().stream()
					.flatMap(t -> t.constructions().stream())
					.filter(c -> !c.done() && c.origin().equals(origin))
					.map(Construction::id)
					.reduce((a, b) -> b);
		}
		Optional<Town> town = Towns.get(level.getServer()).at(level.dimension(), player.blockPosition());
		if (town.isEmpty()) {
			return Optional.empty();
		}
		List<Construction> open = town.get().constructions().stream().filter(c -> !c.done() && !c.paused()).toList();
		return open.stream().filter(c -> c.contains(player.blockPosition())).findFirst()
				.or(() -> open.stream().findFirst())
				.map(Construction::id);
	}

	/**
	 * Ce qui reste à poser sur ce chantier, dans l'ordre des bâtisseurs (de l'air d'abord, quand un
	 * bâtiment en remplace un autre : c'est ce qu'il faut dégager). Ce qui est déjà en place est
	 * compté fait au passage.
	 */
	public static List<StructureBlockInfo> remaining(ServerLevel level, UUID id) {
		Optional<Site> site = find(level.getServer(), id);
		if (site.isEmpty()) {
			return List.of();
		}
		Construction construction = site.get().construction();
		Plan plan = plan(level.getServer(), construction);
		List<BuildPlan.Placement> placements = plan.placements();
		List<StructureBlockInfo> out = new ArrayList<>();
		for (int i = construction.step(); i < placements.size(); i++) {
			if (construction.isPlaced(i)) {
				continue;
			}
			BuildPlan.Placement p = placements.get(i);
			if (BuildPlan.satisfied(level.getBlockState(p.pos()), p.state())) {
				construction.markPlaced(i);
				continue;
			}
			// Une position dégagée puis rebâtie ne se donne qu'une fois, à sa place dans le bâti.
			if (plan.last(p.pos()) == i) {
				out.add(new StructureBlockInfo(p.pos(), p.state(), null));
			}
		}
		Towns.get(level.getServer()).changed();
		return out;
	}

	/**
	 * Pose ce bloc du plan : ce qui est là se casse d'abord (si la protection de la ville le permet),
	 * puis le bloc se pose comme un bâtisseur le poserait (la moitié haute d'une porte, la tête d'un
	 * lit viennent avec), et compte fait.
	 *
	 * @param by qui pose : le joueur, pour les blocs qui retiennent leur poseur ; peut être nul
	 * @return faux si ce n'est pas un bloc du plan, ou si la protection l'interdit
	 */
	public static boolean place(ServerLevel level, UUID id, BlockPos pos, ServerPlayer by) {
		Optional<Site> site = find(level.getServer(), id);
		if (site.isEmpty()) {
			return false;
		}
		Construction construction = site.get().construction();
		Plan plan = plan(level.getServer(), construction);
		if (!plan.index().containsKey(pos)) {
			return false;
		}
		BlockState target = plan.placements().get(plan.last(pos)).state();
		BlockState here = level.getBlockState(pos);
		if (!BuildPlan.satisfied(here, target)) {
			if (!here.isAir() && !here.canBeReplaced()) {
				if (!Protection.mayBreak(level, site.get().town(), pos)) {
					return false;
				}
				level.destroyBlock(pos, true);
			}
			if (!target.isAir()) {
				level.setBlock(pos, target, Block.UPDATE_ALL);
				target.getBlock().setPlacedBy(level, pos, target, by, new ItemStack(target.getBlock().asItem()));
			}
		}
		plan.index().get(pos).forEach(construction::markPlaced);
		Towns.get(level.getServer()).changed();
		return true;
	}

	/**
	 * Termine le chantier si tout est posé : les échafaudages d'avant tombent, la maison est déclarée
	 * et la ville apprend que {@code by} l'a bâtie.
	 *
	 * @return vrai si le chantier est fini
	 */
	public static boolean finish(ServerLevel level, UUID id, ServerPlayer by) {
		Optional<Site> site = find(level.getServer(), id);
		if (site.isEmpty()) {
			return false;
		}
		Construction construction = site.get().construction();
		List<BuildPlan.Placement> placements = plan(level.getServer(), construction).placements();
		if (construction.step() < placements.size()) {
			return false;
		}
		for (BlockPos scaffold : List.copyOf(construction.scaffolding())) {
			if (level.getBlockState(scaffold).is(Blocks.SCAFFOLDING)) {
				level.destroyBlock(scaffold, true);
			}
			construction.scaffolding().remove(scaffold);
		}
		Builds.complete(level, site.get().town(), construction, placements, by.getName());
		PLANS.remove(id);
		return true;
	}

	private static Optional<Site> find(MinecraftServer server, UUID id) {
		for (Town town : Towns.get(server).all()) {
			for (Construction c : town.constructions()) {
				if (c.id().equals(id)) {
					return Optional.of(new Site(town, c));
				}
			}
		}
		return Optional.empty();
	}

	private static Plan plan(MinecraftServer server, Construction construction) {
		return PLANS.computeIfAbsent(construction.id(), id -> {
			List<BuildPlan.Placement> placements = Builds.plan(server, construction);
			Map<BlockPos, List<Integer>> index = new HashMap<>();
			for (int i = 0; i < placements.size(); i++) {
				index.computeIfAbsent(placements.get(i).pos(), pos -> new ArrayList<>()).add(i);
			}
			return new Plan(placements, index);
		});
	}
}
