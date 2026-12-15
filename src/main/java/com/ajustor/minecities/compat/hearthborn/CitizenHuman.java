package com.ajustor.minecities.compat.hearthborn;

import com.ajustor.hearthborn.api.Appearance;
import com.ajustor.hearthborn.api.HearthbornHuman;
import com.ajustor.hearthborn.api.Sex;
import com.ajustor.hearthborn.api.family.Consent;
import com.ajustor.hearthborn.api.family.Request;
import com.ajustor.minecities.citizen.CitizenEntity;
import com.ajustor.minecities.town.Resident;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Un citoyen, vu par Hearthborn. Entre citoyens, c'est la ville qui décide (affinité, maire) : il refuse toute
 * demande venue d'un autre PNJ. Un joueur, lui, doit avoir gagné son affinité (souhaits exaucés, repas offerts).
 */
public record CitizenHuman(CitizenEntity citizen) implements HearthbornHuman {
	/** L'affinité qu'il faut avec un joueur pour chaque étape. */
	public static int needed(Request request) {
		return switch (request) {
			case COURT -> 40;
			case ENGAGE -> 60;
			case MARRY, CHILD -> 80;
		};
	}

	@Override
	public LivingEntity asEntity() {
		return citizen;
	}

	@Override
	public boolean adult() {
		return !citizen.isChild();
	}

	@Override
	public Consent consent(Request request, HearthbornHuman from) {
		if (!(from.asEntity() instanceof Player player)) {
			return Consent.REFUSE;
		}
		var resident = citizen.town().flatMap(t -> t.resident(citizen.getUUID()));
		if (resident.flatMap(Resident::spouse).isPresent()) {
			citizen.say("hearthborn", Component.translatable("speech.minecities.hearthborn.married"));
			return Consent.REFUSE;
		}
		int affinity = citizen.town().map(t -> t.affinity(citizen.getUUID(), player.getUUID())).orElse(0);
		if (affinity < needed(request)) {
			citizen.say("hearthborn", Component.translatable("speech.minecities.hearthborn.not_yet"));
			return Consent.REFUSE;
		}
		return Consent.ACCEPT;
	}

	/** Les coupes des citoyennes et des citoyens, tirées de leur identifiant (toujours la même pour chacun). */
	private static final String[] FEMALE_HAIR = {"hearthborn:long", "hearthborn:ponytail", "hearthborn:braids",
			"hearthborn:bun", "hearthborn:bob", "hearthborn:curly"};
	private static final String[] MALE_HAIR = {"hearthborn:short", "hearthborn:short", "hearthborn:curly",
			"hearthborn:buzz", "hearthborn:ponytail"};

	@Override
	public Appearance startAppearance() {
		boolean female = citizen.isFemale();
		String[] cuts = female ? FEMALE_HAIR : MALE_HAIR;
		String hair = cuts[Math.floorMod(citizen.getUUID().hashCode(), cuts.length)];
		return new Appearance(female ? Sex.FEMALE : Sex.MALE, 0.5, 0.5, female ? 0.5 : 0, hair, "", outfit(citizen),
				false, true);
	}

	/**
	 * La tenue de la ville de ce citoyen (selon sa variante et son sexe), en calque de Hearthborn :
	 * textures/hearthborn/outfit/citizen_[female_]<variante>.png, générées par tools/textures/generate.py.
	 */
	public static String outfit(CitizenEntity citizen) {
		return "minecities:citizen_" + (citizen.isFemale() ? "female_" : "")
				+ Math.floorMod(citizen.variant(), CitizenEntity.VARIANTS);
	}

	/** Une tenue que la ville a donnée (la tunique par défaut des premières versions, ou l'une des siennes). */
	public static boolean cityOutfit(String outfit) {
		return outfit.equals("hearthborn:tunic") || outfit.startsWith("minecities:citizen_");
	}

	@Override
	public String familyName() {
		return citizen.getName().getString();
	}
}
