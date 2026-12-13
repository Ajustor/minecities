package com.ajustor.minecities.compat.hearthborn;

import com.ajustor.hearthborn.api.HearthbornHuman;
import com.ajustor.hearthborn.api.HearthbornPlugin;
import com.ajustor.hearthborn.api.HearthbornRegistrar;
import com.ajustor.hearthborn.api.Humans;
import com.ajustor.hearthborn.api.Sex;
import com.ajustor.minecities.citizen.CitizenEntity;
import com.ajustor.minecities.registry.McEntities;
import com.ajustor.minecities.town.Families;
import com.ajustor.minecities.town.Gender;
import com.ajustor.minecities.town.Resident;
import com.ajustor.minecities.town.Town;
import com.ajustor.minecities.town.Towns;
import net.minecraft.world.entity.EntitySpawnReason;

import java.util.Optional;

/**
 * L'entrée de Hearthborn (entrypoint « hearthborn », appelé seulement s'il est installé) : les citoyens deviennent
 * des humains, et l'enfant d'un joueur et d'un citoyen naît citoyen de sa ville.
 */
public class MineCitiesHearthborn implements HearthbornPlugin {
	@Override
	public void register(HearthbornRegistrar registrar) {
		registrar.human(McEntities.CITIZEN, entity -> new CitizenHuman((CitizenEntity) entity));
		registrar.childSpawner((level, pos, parents, genome, sex, name) -> {
			Optional<CitizenEntity> citizenParent = parents.stream().map(HearthbornHuman::asEntity)
					.filter(e -> e instanceof CitizenEntity c && c.town().isPresent()).map(e -> (CitizenEntity) e).findFirst();
			if (citizenParent.isEmpty()) {
				return Optional.empty();
			}
			CitizenEntity parent = citizenParent.get();
			Town town = parent.town().orElseThrow();
			CitizenEntity child = McEntities.CITIZEN.create(level, EntitySpawnReason.BREEDING);
			if (child == null) {
				return Optional.empty();
			}
			Gender gender = sex == Sex.FEMALE ? Gender.FEMALE : Gender.MALE;
			String surname = town.resident(parent.getUUID()).map(Resident::surname).orElse("");
			String full = name.contains(" ") || surname.isEmpty() ? name : name + " " + surname;
			long now = level.getGameTime();
			child.snapTo(pos.x, pos.y, pos.z, level.getRandom().nextFloat() * 360, 0);
			child.joinTown(town, full, gender);
			child.setChild(true);
			level.addFreshEntity(child);
			HearthbornHuman other = parents.stream().filter(p -> p.asEntity() != parent).findFirst().orElse(null);
			town.born(child.getUUID(), full, gender, parent.getUUID(),
					other == null ? parent.getUUID() : other.asEntity().getUUID(), now, now + Families.childhood(town));
			town.updateTier();
			Towns.get(level.getServer()).changed();
			return Humans.of(child);
		});
	}
}
