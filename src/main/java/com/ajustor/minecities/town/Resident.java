package com.ajustor.minecities.town;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;

import java.util.Optional;
import java.util.UUID;

/**
 * Ce que la ville sait d'un de ses citoyens, même quand il est loin et que son entité n'est pas
 * chargée : son nom, sa maison (la plaque) et son lit, son emploi, et sa famille : son conjoint, et
 * pour un enfant, le moment où il deviendra adulte ; pour un parent, sa dernière naissance ; son
 * souhait en cours, et jusqu'à quand il est content d'en avoir vu un exaucé ; pour une future mère,
 * sa grossesse ; femme ou homme.
 */
public record Resident(String name, Optional<BlockPos> home, Optional<BlockPos> bed, Optional<Employment> job,
		Optional<UUID> spouse, Optional<Long> grownUpAt, long lastBirth, Optional<Wish> wish, long wishGranted,
		Optional<Pregnancy> pregnancy, Gender gender) {
	public static final Codec<Resident> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("name").forGetter(Resident::name),
			BlockPos.CODEC.optionalFieldOf("home").forGetter(Resident::home),
			BlockPos.CODEC.optionalFieldOf("bed").forGetter(Resident::bed),
			Employment.CODEC.optionalFieldOf("job").forGetter(Resident::job),
			UUIDUtil.CODEC.optionalFieldOf("spouse").forGetter(Resident::spouse),
			Codec.LONG.optionalFieldOf("grown_up_at").forGetter(Resident::grownUpAt),
			Codec.LONG.optionalFieldOf("last_birth", 0L).forGetter(Resident::lastBirth),
			Wish.CODEC.optionalFieldOf("wish").forGetter(Resident::wish),
			Codec.LONG.optionalFieldOf("wish_granted", 0L).forGetter(Resident::wishGranted),
			Pregnancy.CODEC.optionalFieldOf("pregnancy").forGetter(Resident::pregnancy),
			// Un monde d'avant les genres : le prénom le dit (voir Names#genderOf), toujours le même.
			Gender.CODEC.optionalFieldOf("gender").forGetter(r -> Optional.of(r.gender()))
	).apply(i, (name, home, bed, job, spouse, grownUpAt, lastBirth, wish, wishGranted, pregnancy, gender) ->
			new Resident(name, home, bed, job, spouse, grownUpAt, lastBirth, wish, wishGranted, pregnancy,
					gender.orElseGet(() -> Names.genderOf(name)))));

	/**
	 * Une grossesse : le père, et l'heure (horloge du jour de l'Overworld, comme la nuit) de la
	 * conception et de la naissance attendue.
	 */
	public record Pregnancy(UUID father, long since, long due) {
		public static final Codec<Pregnancy> CODEC = RecordCodecBuilder.create(i -> i.group(
				UUIDUtil.CODEC.fieldOf("father").forGetter(Pregnancy::father),
				Codec.LONG.fieldOf("since").forGetter(Pregnancy::since),
				Codec.LONG.fieldOf("due").forGetter(Pregnancy::due)
		).apply(i, Pregnancy::new));
	}

	/**
	 * Un emploi : le métier, l'atelier (sa plaque), le poste de travail, et depuis quand il l'exerce
	 * (MC-83 : l'expérience ; -1 tant que la ville ne l'a pas noté).
	 */
	public record Employment(Job job, BlockPos workshop, BlockPos station, long hiredAt) {
		public static final Codec<Employment> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.xmap(s -> Job.fromSerializedName(s).orElse(Job.FARMER), Job::serializedName)
						.fieldOf("job").forGetter(Employment::job),
				BlockPos.CODEC.fieldOf("workshop").forGetter(Employment::workshop),
				BlockPos.CODEC.fieldOf("station").forGetter(Employment::station),
				Codec.LONG.optionalFieldOf("hired_at", -1L).forGetter(Employment::hiredAt)
		).apply(i, Employment::new));

		public Employment(Job job, BlockPos workshop, BlockPos station) {
			this(job, workshop, station, -1L);
		}

		public Employment hired(long now) {
			return new Employment(job, workshop, station, now);
		}
	}

	public static Resident homeless(String name, Gender gender) {
		return new Resident(name, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
				Optional.empty(), 0L, Optional.empty(), 0L, Optional.empty(), gender);
	}

	/** Un enfant qui vient de naître, adulte à {@code grownUpAt}. */
	public static Resident child(String name, Gender gender, long grownUpAt) {
		return new Resident(name, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
				Optional.of(grownUpAt), 0L, Optional.empty(), 0L, Optional.empty(), gender);
	}

	public Resident housed(BlockPos home, BlockPos bed) {
		return new Resident(name, Optional.of(home), Optional.of(bed), job, spouse, grownUpAt, lastBirth, wish, wishGranted, pregnancy, gender);
	}

	public Resident evicted() {
		return new Resident(name, Optional.empty(), Optional.empty(), job, spouse, grownUpAt, lastBirth, wish, wishGranted, pregnancy, gender);
	}

	public Resident employed(Employment employment) {
		return new Resident(name, home, bed, Optional.of(employment), spouse, grownUpAt, lastBirth, wish, wishGranted, pregnancy, gender);
	}

	public Resident unemployed() {
		return new Resident(name, home, bed, Optional.empty(), spouse, grownUpAt, lastBirth, wish, wishGranted, pregnancy, gender);
	}

	public Resident married(UUID spouse) {
		return new Resident(name, home, bed, job, Optional.of(spouse), grownUpAt, lastBirth, wish, wishGranted, pregnancy, gender);
	}

	public Resident widowed() {
		return new Resident(name, home, bed, job, Optional.empty(), grownUpAt, lastBirth, wish, wishGranted, pregnancy, gender);
	}

	public Resident grownUp() {
		return new Resident(name, home, bed, job, spouse, Optional.empty(), lastBirth, wish, wishGranted, pregnancy, gender);
	}

	/** Elle attend un enfant. */
	public Resident expecting(Pregnancy pregnancy) {
		return new Resident(name, home, bed, job, spouse, grownUpAt, lastBirth, wish, wishGranted, Optional.of(pregnancy), gender);
	}

	/** Une naissance : la dernière du couple, et la fin de la grossesse. */
	public Resident gaveBirth(long now) {
		return new Resident(name, home, bed, job, spouse, grownUpAt, now, wish, wishGranted, Optional.empty(), gender);
	}

	/** Un souhait (ou plus de souhait). */
	public Resident wishing(Optional<Wish> wish) {
		return new Resident(name, home, bed, job, spouse, grownUpAt, lastBirth, wish, wishGranted, pregnancy, gender);
	}

	/** Son souhait est exaucé : il en est content jusqu'à {@code until}. */
	public Resident granted(long until) {
		return new Resident(name, home, bed, job, spouse, grownUpAt, lastBirth, Optional.empty(), until, pregnancy, gender);
	}

	public boolean hasHome() {
		return home.isPresent();
	}

	/** Un enfant : il ne travaille pas, ne se marie pas. */
	public boolean isChild() {
		return grownUpAt.isPresent();
	}

	/** Son nom de famille (le dernier mot de son nom), que prennent ses enfants. */
	public String surname() {
		int space = name.lastIndexOf(' ');
		return space < 0 ? name : name.substring(space + 1);
	}
}
