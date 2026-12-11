package com.ajustor.minecities.town;

import com.ajustor.minecities.build.Construction;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Une ville : son hôtel de ville, son maire et ses adjoints, ses maisons et ses citoyens. Elle
 * grandit de palier en palier ({@link TownTier}) avec sa population.
 *
 * <p>Les citoyens sont tenus ici par leur UUID, chargés ou non ; leur entité garde le reste (faim,
 * apparence).
 */
public final class Town {
	/** L'état civil de la ville (à part : un codec ne prend que 16 champs à la fois). */
	private record Head(UUID id, String name, ResourceKey<Level> dimension, BlockPos hall, UUID mayor,
			String mayorName, List<UUID> deputies, long founded, Membership membership, Election election,
			Map<UUID, BlockPos> whereabouts, List<BlockPos> yards, List<Field> fields, String specialty,
			long specialtyChanged, Orders orders) {
		static final MapCodec<Head> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
				UUIDUtil.CODEC.fieldOf("id").forGetter(Head::id),
				Codec.STRING.fieldOf("name").forGetter(Head::name),
				Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(Head::dimension),
				BlockPos.CODEC.fieldOf("hall").forGetter(Head::hall),
				UUIDUtil.CODEC.fieldOf("mayor").forGetter(Head::mayor),
				Codec.STRING.optionalFieldOf("mayor_name", "").forGetter(Head::mayorName),
				UUIDUtil.CODEC.listOf().optionalFieldOf("deputies", List.of()).forGetter(Head::deputies),
				Codec.LONG.optionalFieldOf("founded", 0L).forGetter(Head::founded),
				Membership.CODEC.forGetter(Head::membership),
				Election.CODEC.forGetter(Head::election),
				Codec.unboundedMap(UUIDUtil.STRING_CODEC, BlockPos.CODEC).optionalFieldOf("whereabouts", Map.of())
						.forGetter(Head::whereabouts),
				BlockPos.CODEC.listOf().optionalFieldOf("yards", List.of()).forGetter(Head::yards),
				Field.CODEC.listOf().optionalFieldOf("fields", List.of()).forGetter(Head::fields),
				Codec.STRING.optionalFieldOf("specialty", Specialty.NONE.serializedName()).forGetter(Head::specialty),
				Codec.LONG.optionalFieldOf("specialty_changed", -1L).forGetter(Head::specialtyChanged),
				Orders.CODEC.forGetter(Head::orders)
		).apply(i, Head::new));
	}

	public static final Codec<Town> CODEC = RecordCodecBuilder.create(i -> i.group(
			Head.CODEC.forGetter(t -> new Head(t.id, t.name, t.dimension, t.hall, t.mayor, t.mayorName,
					List.copyOf(t.deputies), t.founded, t.membership, t.election, Map.copyOf(t.whereabouts),
					List.copyOf(t.yards), List.copyOf(t.fields), t.specialty.serializedName(), t.specialtyChanged,
					t.orders)),
			House.CODEC.listOf().optionalFieldOf("houses", List.of()).forGetter(t -> List.copyOf(t.houses.values())),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Resident.CODEC).optionalFieldOf("residents", Map.of())
					.forGetter(t -> t.residents),
			Codec.STRING.optionalFieldOf("tier", TownTier.VILLAGE.serializedName())
					.forGetter(t -> t.tier.serializedName()),
			Codec.LONG.optionalFieldOf("last_arrival", 0L).forGetter(t -> t.lastArrival),
			Codec.INT.optionalFieldOf("villagers", 0).forGetter(t -> t.villagers),
			Construction.CODEC.listOf().optionalFieldOf("constructions", List.of())
					.forGetter(t -> List.copyOf(t.constructions)),
			Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("affinities", Map.of())
					.forGetter(t -> t.affinities),
			MarriageRequest.CODEC.listOf().optionalFieldOf("marriage_requests", List.of())
					.forGetter(t -> List.copyOf(t.marriageRequests)),
			Chronicle.CODEC.forGetter(t -> t.chronicle),
			BlockPos.CODEC.listOf().optionalFieldOf("annexes", List.of()).forGetter(t -> List.copyOf(t.annexes)),
			Codec.STRING.optionalFieldOf("forced_tier").forGetter(t -> t.forcedTier.map(TownTier::serializedName)),
			Codec.LONG.optionalFieldOf("orphaned_at").forGetter(t -> t.orphanedAt),
			Mine.CODEC.listOf().optionalFieldOf("mines", List.of()).forGetter(t -> List.copyOf(t.mines.values())),
			Codec.STRING.listOf().optionalFieldOf("decrees", List.of())
					.forGetter(t -> t.decrees.stream().map(Decree::serializedName).toList()),
			UUIDUtil.CODEC.listOf().optionalFieldOf("partners", List.of()).forGetter(t -> List.copyOf(t.partners))
	).apply(i, (head, houses, residents, tier, lastArrival, villagers, constructions, affinities, requests,
			chronicle, annexes, forced, orphaned, mines, decrees, partners) -> {
		Town town = new Town(head.id(), head.name(), head.dimension(), head.hall(), head.mayor(),
				head.mayorName(), head.deputies(), head.founded(), houses, residents, tier, lastArrival, villagers,
				constructions, affinities, requests, chronicle);
		town.annexes.addAll(annexes);
		town.forcedTier = forced.map(TownTier::fromSerializedName);
		town.orphanedAt = orphaned;
		mines.forEach(m -> town.mines.put(m.station(), m));
		decrees.forEach(d -> Decree.fromSerializedName(d).ifPresent(town.decrees::add));
		town.partners.addAll(partners);
		town.membership = head.membership();
		town.election = head.election();
		town.whereabouts.putAll(head.whereabouts());
		town.yards.addAll(head.yards());
		town.fields.addAll(head.fields());
		town.specialty = Specialty.fromSerializedName(head.specialty()).orElse(Specialty.NONE);
		town.specialtyChanged = head.specialtyChanged();
		town.orders = head.orders();
		return town;
	}));

	/** Une mairie annexe étend le territoire de tant de blocs autour d'elle. */
	public static final int ANNEX_RADIUS = 48;
	/** Une annexe se pose à tant de blocs au moins de l'hôtel de ville (et des autres annexes). */
	public static final int ANNEX_SPACING = 40;

	/** Au-delà de cette affinité, deux citoyens s'entendent. */
	public static final int FRIENDS = 70;

	private final UUID id;
	private String name;
	private final ResourceKey<Level> dimension;
	private final BlockPos hall;
	private UUID mayor;
	private String mayorName;
	private final Set<UUID> deputies;
	private final long founded;
	private final Map<BlockPos, House> houses = new LinkedHashMap<>();
	private final Map<UUID, Resident> residents;
	private TownTier tier;
	private long lastArrival;
	/** Les autres villes de la même dimension ; pas sauvegardé, {@link Towns} le tient à jour. */
	private List<Town> neighbours = List.of();
	/** Les villageois vanilla qui vivent sur le territoire : ils comptent dans la population. */
	private int villagers;
	/** Les lits où dorment ces villageois : on n'y loge pas de citoyen (non sauvegardé). */
	private Set<BlockPos> reservedBeds = Set.of();
	/** L'affinité de chaque paire de citoyens (clé : les deux UUID, dans l'ordre), de 0 à 100. */
	private final Map<String, Integer> affinities;
	/** Les demandes de mariage en attente de la décision du maire. */
	private final List<MarriageRequest> marriageRequests;
	/** Les chantiers commandés par le maire, en cours puis finis, dans l'ordre de commande. */
	private final List<Construction> constructions;
	/** Les décrets en vigueur. */
	private final Set<Decree> decrees = java.util.EnumSet.noneOf(Decree.class);
	/** La spécialité choisie par le maire, et quand (-1 : jamais). */
	private Specialty specialty = Specialty.NONE;
	private long specialtyChanged = -1;
	/** Les villes avec lesquelles elle commerce (brief 07). */
	private final Set<UUID> partners = new java.util.LinkedHashSet<>();
	/** Les galeries des mineurs, par treuil. */
	private final Map<BlockPos, Mine> mines = new LinkedHashMap<>();
	/**
	 * Les postes de bâtisseur posés hors de tout bâtiment déclaré : un bâtisseur s'y fait embaucher
	 * quand même (il faut bien quelqu'un pour bâtir sa première cabane). Un tel poste est son propre
	 * atelier, de niveau 1.
	 */
	private final Set<BlockPos> yards = new java.util.LinkedHashSet<>();
	/** Les champs tracés au piquet de champ : où les fermiers labourent et quoi y semer. */
	private final List<Field> fields = new java.util.ArrayList<>();
	/** Depuis quand la ville a perdu son hôtel de ville (détruit), s'il faut en reposer un. */
	private Optional<Long> orphanedAt = Optional.empty();
	/** Quand chaque citoyen a été vu pour la dernière fois (non sauvegardé). */
	private final Map<UUID, Long> seen = new HashMap<>();
	/** Où chaque citoyen a été vu pour la dernière fois : on ne le cherche que là où il peut être. */
	private final Map<UUID, BlockPos> whereabouts = new HashMap<>();
	/** Le palier imposé par un opérateur (serveurs, essais), au lieu de celui de la population. */
	private Optional<TownTier> forcedTier = Optional.empty();
	/** Les mairies annexes : elles étendent le territoire et servent de greniers secondaires. */
	private final List<BlockPos> annexes = new ArrayList<>();
	/** Ce qui s'est passé dans la ville : morts, fêtes, alerte. */
	private final Chronicle chronicle;
	/** Les joueurs de la ville : habitants, demandes, droits de chaque rang. */
	private Membership membership = Membership.founded();
	/** Le mandat du maire et l'élection en cours. */
	private Election election = Election.none();
	/** Les commandes des joueurs aux artisans, et ce qui les attend. */
	private Orders orders = new Orders();
	/** L'humeur de chaque citoyen, à son dernier calcul (non sauvegardé : l'entité la recalcule). */
	private final Map<UUID, Integer> moods = new HashMap<>();

	private Town(UUID id, String name, ResourceKey<Level> dimension, BlockPos hall, UUID mayor, String mayorName,
			List<UUID> deputies, long founded, List<House> houses, Map<UUID, Resident> residents, String tier,
			long lastArrival, int villagers, List<Construction> constructions, Map<String, Integer> affinities,
			List<MarriageRequest> marriageRequests, Chronicle chronicle) {
		this.id = id;
		this.name = name;
		this.dimension = dimension;
		this.hall = hall;
		this.mayor = mayor;
		this.mayorName = mayorName;
		this.deputies = new HashSet<>(deputies);
		this.founded = founded;
		houses.forEach(h -> this.houses.put(h.plaque(), h));
		this.residents = new LinkedHashMap<>(residents);
		this.tier = TownTier.fromSerializedName(tier);
		this.lastArrival = lastArrival;
		this.villagers = villagers;
		this.constructions = new ArrayList<>(constructions);
		this.affinities = new HashMap<>(affinities);
		this.marriageRequests = new ArrayList<>(marriageRequests);
		this.chronicle = chronicle;
	}

	public static Town found(String name, ResourceKey<Level> dimension, BlockPos hall, UUID mayor, String mayorName,
			long now) {
		return new Town(UUID.randomUUID(), name, dimension, hall, mayor, mayorName, List.of(), now, List.of(),
				Map.of(), TownTier.VILLAGE.serializedName(), now, 0, List.of(), Map.of(), List.of(), Chronicle.empty());
	}

	public UUID id() {
		return id;
	}

	public String name() {
		return name;
	}

	public void rename(String name) {
		this.name = name;
	}

	public ResourceKey<Level> dimension() {
		return dimension;
	}

	public BlockPos hall() {
		return hall;
	}

	public UUID mayor() {
		return mayor;
	}

	public String mayorName() {
		return mayorName;
	}

	public void setMayor(UUID mayor, String mayorName) {
		this.mayor = mayor;
		this.mayorName = mayorName;
		deputies.remove(mayor);
	}

	public Set<UUID> deputies() {
		return Set.copyOf(deputies);
	}

	public boolean addDeputy(UUID player) {
		return !player.equals(mayor) && deputies.add(player);
	}

	public boolean removeDeputy(UUID player) {
		return deputies.remove(player);
	}

	/** Le maire et ses adjoints gèrent la ville. */
	public boolean canManage(UUID player) {
		return mayor.equals(player) || deputies.contains(player);
	}

	// Joueurs

	public Membership membership() {
		return membership;
	}

	public Orders orders() {
		return orders;
	}

	/** Le rang de ce joueur dans la ville. */
	public Membership.Rank rank(UUID player) {
		if (mayor.equals(player)) {
			return Membership.Rank.MAYOR;
		}
		if (deputies.contains(player)) {
			return Membership.Rank.DEPUTY;
		}
		return membership.isResident(player) ? Membership.Rank.RESIDENT : Membership.Rank.VISITOR;
	}

	public Election election() {
		return election;
	}

	// Monuments

	/** Les monuments bâtis (les chantiers finis de leurs schémas). */
	public java.util.Set<Monument> monuments() {
		java.util.Set<Monument> built = java.util.EnumSet.noneOf(Monument.class);
		for (com.ajustor.minecities.build.Construction construction : constructions) {
			if (construction.built()) {
				Monument.of(construction.blueprint()).ifPresent(built::add);
			}
		}
		return built;
	}

	/** L'attrait de la ville : ce que ses monuments lui donnent. */
	public int appeal() {
		return monuments().stream().mapToInt(Monument::appeal).sum();
	}

	/** Ce joueur appartient-il à la ville (maire, adjoint ou habitant) ? */
	public boolean isMember(UUID player) {
		return rank(player) != Membership.Rank.VISITOR;
	}

	/** Ce joueur a-t-il ce droit dans la ville ? */
	public boolean may(UUID player, Membership.Permission permission) {
		return membership.permissions(rank(player)).contains(permission);
	}

	public long founded() {
		return founded;
	}

	public TownTier tier() {
		return tier;
	}

	public int radius() {
		return tier.radius();
	}

	public long lastArrival() {
		return lastArrival;
	}

	/**
	 * Dans le territoire de la ville : un disque autour de l'hôtel de ville, et un autre autour de
	 * chacune de ses mairies annexes en service, sur toute la hauteur. Là où il chevauche celui d'une
	 * voisine (elle a grandi depuis), le point revient à la ville dont l'hôtel de ville ou l'annexe est
	 * le plus près : les territoires se partagent, ils ne se recouvrent pas (MC-44).
	 */
	public boolean contains(ResourceKey<Level> dimension, BlockPos pos) {
		if (!claims(dimension, pos)) {
			return false;
		}
		long mine = reach(pos);
		for (Town other : neighbours) {
			if (other.claims(dimension, pos)) {
				long theirs = other.reach(pos);
				if (theirs < mine || theirs == mine && other.id.compareTo(id) < 0) {
					return false;
				}
			}
		}
		return true;
	}

	/** Les disques de la ville, sans tenir compte des voisines. */
	private boolean claims(ResourceKey<Level> dimension, BlockPos pos) {
		if (!this.dimension.equals(dimension)) {
			return false;
		}
		if (within(hall, pos, radius())) {
			return true;
		}
		for (BlockPos annex : annexes.subList(0, Math.min(annexes.size(), tier.annexes()))) {
			if (within(annex, pos, ANNEX_RADIUS)) {
				return true;
			}
		}
		return false;
	}

	/** Le carré de la distance horizontale entre ce point et l'hôtel de ville ou l'annexe la plus proche. */
	long reach(BlockPos pos) {
		long best = squared(hall, pos);
		for (BlockPos annex : annexes.subList(0, Math.min(annexes.size(), tier.annexes()))) {
			best = Math.min(best, squared(annex, pos));
		}
		return best;
	}

	/** Les autres villes de la même dimension, pour partager le territoire (tenu à jour par {@link Towns}). */
	void neighbours(List<Town> towns) {
		neighbours = towns.stream().filter(t -> t != this && t.dimension.equals(dimension)).toList();
	}

	private static long squared(BlockPos center, BlockPos pos) {
		long dx = pos.getX() - center.getX();
		long dz = pos.getZ() - center.getZ();
		return dx * dx + dz * dz;
	}

	private static boolean within(BlockPos center, BlockPos pos, int radius) {
		return squared(center, pos) <= (long) radius * radius;
	}

	// Annexes

	/** Toutes les annexes posées. */
	public List<BlockPos> annexes() {
		return List.copyOf(annexes);
	}

	/** Les annexes en service : autant que le palier en permet (les premières posées). */
	public List<BlockPos> activeAnnexes() {
		return List.copyOf(annexes.subList(0, Math.min(annexes.size(), tier.annexes())));
	}

	/** Pourquoi on ne peut pas poser d'annexe ici ; vide si on peut. */
	public Optional<String> annexRefusal(ResourceKey<Level> dimension, BlockPos pos) {
		if (annexes.size() >= tier.annexes()) {
			return Optional.of(tier.annexes() == 0 ? "tier" : "too_many");
		}
		if (!contains(dimension, pos)) {
			return Optional.of("outside");
		}
		if (within(hall, pos, ANNEX_SPACING - 1) || annexes.stream().anyMatch(a -> within(a, pos, ANNEX_SPACING - 1))) {
			return Optional.of("too_close");
		}
		return Optional.empty();
	}

	public void addAnnex(BlockPos pos) {
		annexes.add(pos.immutable());
	}

	public boolean removeAnnex(BlockPos pos) {
		return annexes.remove(pos);
	}

	/** La distance horizontale entre l'hôtel de ville et ce point. */
	public double distance(BlockPos pos) {
		return Math.sqrt(squared(hall, pos));
	}

	// Maisons

	public List<House> houses() {
		return List.copyOf(houses.values());
	}

	public Optional<House> house(BlockPos plaque) {
		return Optional.ofNullable(houses.get(plaque));
	}

	/** Une maison de la ville (n'importe laquelle) a-t-elle ce lit ? */
	public boolean hasBed(BlockPos bed) {
		return houses.values().stream().anyMatch(h -> h.beds().contains(bed));
	}

	/** Les coffres et tonneaux des entrepôts de la ville (brief 12). */
	public List<BlockPos> warehouseContainers() {
		return houses.values().stream().filter(House::warehouse).flatMap(h -> h.containers().stream()).toList();
	}

	/** Une autre maison de la ville a-t-elle déjà ce lit ? */
	public boolean bedClaimedElsewhere(BlockPos bed, BlockPos plaque) {
		return houses.values().stream().anyMatch(h -> !h.plaque().equals(plaque) && h.beds().contains(bed));
	}

	/** Les bâtiments où l'on dort ; ce sont eux qui comptent pour le palier. */
	public List<House> homes() {
		return houses.values().stream().filter(House::isHome).toList();
	}

	/**
	 * Enregistre (ou relève à nouveau) un bâtiment. Les habitants dont le lit a disparu se retrouvent
	 * sans logis, les travailleurs dont le poste a disparu sans emploi.
	 */
	public void putHouse(House house) {
		houses.put(house.plaque(), house);
		List<BlockPos> stations = house.workstations().stream().map(House.Workstation::pos).toList();
		// Un poste isolé qu'un bâtiment déclaré entoure désormais en devient un poste : son bâtisseur le garde.
		List<BlockPos> absorbed = stations.stream().filter(yards::contains).toList();
		absorbed.forEach(yards::remove);
		residents.replaceAll((uuid, r) -> {
			Optional<Resident.Employment> work = r.job();
			if (work.isPresent() && absorbed.contains(work.get().station()) && work.get().workshop().equals(work.get().station())) {
				Resident.Employment j = work.get();
				r = r.employed(new Resident.Employment(j.job(), house.plaque(), j.station(), j.hiredAt()));
			}
			if (r.home().filter(house.plaque()::equals).isPresent()
					&& r.bed().filter(house.beds()::contains).isEmpty()) {
				r = r.evicted();
			}
			if (r.job().filter(j -> j.workshop().equals(house.plaque()) && !stations.contains(j.station())).isPresent()) {
				r = r.unemployed();
			}
			return r;
		});
	}

	/**
	 * Oublie un bâtiment ; ses habitants se retrouvent sans logis, ses travailleurs sans emploi.
	 * Renvoie les UUID des habitants.
	 */
	public List<UUID> removeHouse(BlockPos plaque) {
		List<UUID> evicted = new ArrayList<>();
		if (houses.remove(plaque) != null) {
			residents.replaceAll((uuid, r) -> {
				if (r.home().filter(plaque::equals).isPresent()) {
					evicted.add(uuid);
					r = r.evicted();
				}
				if (r.job().filter(j -> j.workshop().equals(plaque)).isPresent()) {
					r = r.unemployed();
				}
				return r;
			});
		}
		return evicted;
	}

	/**
	 * Donne les postes de travail libres aux citoyens sans emploi, dans l'ordre d'arrivée. Renvoie
	 * les nouveaux emplois.
	 */
	public Map<UUID, Resident.Employment> assignJobs() {
		return assignJobs(-1L);
	}

	/** De même, en notant quand chacun est embauché (son expérience part de là). */
	public Map<UUID, Resident.Employment> assignJobs(long now) {
		Set<BlockPos> taken = new HashSet<>();
		residents.values().forEach(r -> r.job().ifPresent(j -> taken.add(j.station())));
		// Les postes ouverts, dans l'ordre : ceux des bâtiments, puis les postes isolés. Un poste dont le
		// métier n'est pas encore ouvert à ce palier attend.
		List<Resident.Employment> open = new ArrayList<>();
		for (House house : houses.values()) {
			for (House.Workstation station : house.workstations()) {
				if (station.job().unlockedAt(tier)) {
					open.add(new Resident.Employment(station.job(), house.plaque(), station.pos(), now));
				}
			}
		}
		if (Job.BUILDER.unlockedAt(tier)) {
			yards.forEach(yard -> open.add(new Resident.Employment(Job.BUILDER, yard, yard, now)));
		}
		Map<UUID, Resident.Employment> hired = new LinkedHashMap<>();
		for (Resident.Employment employment : open) {
			if (taken.contains(employment.station())) {
				continue;
			}
			Optional<UUID> jobless = residents.entrySet().stream()
					.filter(e -> e.getValue().job().isEmpty() && !e.getValue().isChild())
					.map(Map.Entry::getKey).findFirst();
			if (jobless.isEmpty()) {
				return hired;
			}
			residents.put(jobless.get(), residents.get(jobless.get()).employed(employment));
			taken.add(employment.station());
			hired.put(jobless.get(), employment);
		}
		return hired;
	}

	/**
	 * Les postes libres, par métier ouvert à ce palier (ceux des bâtiments, et les postes isolés pour le
	 * bâtisseur).
	 */
	public Map<Job, List<Resident.Employment>> vacancies(long now) {
		Set<BlockPos> taken = new HashSet<>();
		residents.values().forEach(r -> r.job().ifPresent(j -> taken.add(j.station())));
		Map<Job, List<Resident.Employment>> open = new java.util.EnumMap<>(Job.class);
		for (House house : houses.values()) {
			for (House.Workstation station : house.workstations()) {
				if (station.job().unlockedAt(tier) && !taken.contains(station.pos())) {
					open.computeIfAbsent(station.job(), j -> new ArrayList<>())
							.add(new Resident.Employment(station.job(), house.plaque(), station.pos(), now));
				}
			}
		}
		if (Job.BUILDER.unlockedAt(tier)) {
			yards.stream().filter(y -> !taken.contains(y)).forEach(yard -> open
					.computeIfAbsent(Job.BUILDER, j -> new ArrayList<>())
					.add(new Resident.Employment(Job.BUILDER, yard, yard, now)));
		}
		return open;
	}

	/**
	 * Le maire change le métier d'un citoyen adulte : il quitte son poste (qu'un sans-emploi prendra) pour
	 * un poste libre de ce métier. Vide s'il n'y en a pas, ou si ce n'est pas un adulte de la ville.
	 */
	public Optional<Resident.Employment> reassign(UUID citizen, Job job, long now) {
		Resident resident = residents.get(citizen);
		if (resident == null || resident.isChild()
				|| resident.job().filter(j -> j.job() == job).isPresent()) {
			return Optional.empty();
		}
		Optional<Resident.Employment> post = vacancies(now).getOrDefault(job, List.of()).stream().findFirst();
		post.ifPresent(p -> residents.put(citizen, resident.employed(p)));
		return post;
	}

	/** Les emplois dont on ne sait pas depuis quand ils durent (une ancienne sauvegarde) partent d'aujourd'hui. */
	public void stampHires(long now) {
		residents.replaceAll((id, r) -> r.job().filter(j -> j.hiredAt() < 0).map(j -> r.employed(j.hired(now)))
				.orElse(r));
	}

	/** Les champs tracés au piquet de champ. */
	public List<Field> fields() {
		return java.util.Collections.unmodifiableList(fields);
	}

	public Optional<Field> field(UUID id) {
		return fields.stream().filter(f -> f.id().equals(id)).findFirst();
	}

	/** Le champ où se trouve ce bloc. */
	public Optional<Field> fieldAt(BlockPos pos) {
		return fields.stream().filter(f -> f.contains(pos)).findFirst();
	}

	public void addField(Field field) {
		fields.add(field);
	}

	/** Remplace le champ de même identifiant (une autre culture). */
	public void updateField(Field field) {
		fields.replaceAll(f -> f.id().equals(field.id()) ? field : f);
	}

	public boolean removeField(UUID id) {
		return fields.removeIf(f -> f.id().equals(id));
	}

	/** Les postes de bâtisseur isolés (hors de tout bâtiment déclaré). */
	public Set<BlockPos> yards() {
		return java.util.Collections.unmodifiableSet(yards);
	}

	/** Ce poste est-il un poste de bâtisseur isolé ? */
	public boolean isYard(BlockPos pos) {
		return yards.contains(pos);
	}

	/**
	 * Retient un poste de bâtisseur posé hors de tout bâtiment ; faux s'il l'est déjà, ou si un bâtiment
	 * déclaré l'a déjà pour poste.
	 */
	public boolean addYard(BlockPos pos) {
		if (houses.values().stream().anyMatch(h -> h.workstations().stream().anyMatch(w -> w.pos().equals(pos)))) {
			return false;
		}
		return yards.add(pos.immutable());
	}

	/** Oublie un poste isolé (il a disparu) ; son bâtisseur se retrouve sans emploi. */
	public boolean removeYard(BlockPos pos) {
		if (!yards.remove(pos)) {
			return false;
		}
		residents.replaceAll((uuid, r) -> r.job().filter(j -> j.station().equals(pos) && j.workshop().equals(pos))
				.isPresent() ? r.unemployed() : r);
		return true;
	}

	/** Combien de citoyens exercent ce métier. */
	public int workers(Job job) {
		return (int) residents.values().stream().filter(r -> r.job().filter(j -> j.job() == job).isPresent()).count();
	}

	/** Les postes de travail de la ville, et combien sont occupés. */
	public int workstations() {
		return houses.values().stream().mapToInt(h -> h.workstations().size()).sum() + yards.size();
	}

	public int capacity() {
		return houses.values().stream().mapToInt(House::capacity).sum();
	}

	/** Les lits libres qu'un nouveau venu peut prendre (pas ceux gardés pour l'enfant d'un couple). */
	public int freeBeds() {
		Set<BlockPos> taken = new HashSet<>(reservedBeds);
		residents.values().forEach(r -> r.bed().ifPresent(taken::add));
		Set<BlockPos> families = familyHomes(null);
		return (int) houses.values().stream().filter(h -> !families.contains(h.plaque()))
				.flatMap(h -> h.beds().stream()).filter(b -> !taken.contains(b)).count();
	}

	/**
	 * Les maisons d'une famille : un couple d'une femme et d'un homme y vit ensemble. Personne d'autre n'y
	 * emménage, ses lits libres sont pour leurs enfants ; sauf pour {@code spouse}, l'un des époux.
	 */
	public Set<BlockPos> familyHomes(UUID spouse) {
		Set<BlockPos> homes = new HashSet<>();
		residents.forEach((id, r) -> r.spouse().ifPresent(s -> {
			Resident other = residents.get(s);
			if (other != null && r.home().isPresent() && r.home().equals(other.home()) && r.gender() != other.gender()
					&& !id.equals(spouse) && !s.equals(spouse)) {
				homes.add(r.home().get());
			}
		}));
		return homes;
	}

	/** Les lits des villageois vanilla du territoire, qu'aucun citoyen ne prendra. */
	public void reserveBeds(Set<BlockPos> beds) {
		reservedBeds = Set.copyOf(beds);
	}

	/** Un lit libre pour ce citoyen, et la maison où il se trouve (pas chez une famille qui n'est pas la sienne). */
	public Optional<Map.Entry<House, BlockPos>> findFreeBed(UUID citizen) {
		Set<BlockPos> taken = new HashSet<>(reservedBeds);
		residents.values().forEach(r -> r.bed().ifPresent(taken::add));
		Set<BlockPos> families = familyHomes(citizen);
		for (House house : houses.values()) {
			if (families.contains(house.plaque())) {
				continue;
			}
			for (BlockPos bed : house.beds()) {
				if (!taken.contains(bed)) {
					return Optional.of(Map.entry(house, bed));
				}
			}
		}
		return Optional.empty();
	}

	// Citoyens

	public Map<UUID, Resident> residents() {
		return Map.copyOf(residents);
	}

	public Optional<Resident> resident(UUID citizen) {
		return Optional.ofNullable(residents.get(citizen));
	}

	/** Change ce que la ville sait d'un citoyen (son souhait…). */
	public void updateResident(UUID citizen, java.util.function.UnaryOperator<Resident> change) {
		residents.computeIfPresent(citizen, (id, r) -> change.apply(r));
	}

	/** Les villageois vanilla du territoire, au dernier recensement. */
	public int villagers() {
		return villagers;
	}

	/** Recense les villageois du territoire ; renvoie vrai si leur nombre a changé. */
	public boolean setVillagers(int villagers) {
		if (this.villagers == villagers) {
			return false;
		}
		this.villagers = villagers;
		return true;
	}

	/** Les citoyens du mod, sans les villageois. */
	public int citizens() {
		return residents.size();
	}

	/** Toute la population : les citoyens et les villageois vanilla du territoire. */
	public int population() {
		return residents.size() + villagers;
	}

	/** Accueille un nouveau citoyen, et lui donne un lit s'il en reste un. */
	public Resident welcome(UUID citizen, String name, long now) {
		return welcome(citizen, name, Names.genderOf(name), now);
	}

	/** Accueille une nouvelle citoyenne ou un nouveau citoyen. */
	public Resident welcome(UUID citizen, String name, Gender gender, long now) {
		Resident resident = Resident.homeless(name, gender);
		residents.put(citizen, resident);
		lastArrival = now;
		return house(citizen).orElse(resident);
	}

	/** Donne un lit libre à un citoyen sans logis. */
	public Optional<Resident> house(UUID citizen) {
		Resident resident = residents.get(citizen);
		if (resident == null || resident.hasHome()) {
			return Optional.ofNullable(resident);
		}
		return findFreeBed(citizen).map(e -> {
			Resident housed = resident.housed(e.getKey().plaque(), e.getValue());
			residents.put(citizen, housed);
			return housed;
		});
	}

	public void farewell(UUID citizen) {
		moods.remove(citizen);
		seen.remove(citizen);
		whereabouts.remove(citizen);
		Resident gone = residents.remove(citizen);
		if (gone != null) {
			gone.spouse().ifPresent(s -> residents.computeIfPresent(s, (id, r) -> r.widowed()));
		}
		marriageRequests.removeIf(r -> r.concerns(citizen));
		affinities.keySet().removeIf(k -> k.contains(citizen.toString()));
	}

	// Humeur

	public Chronicle chronicle() {
		return chronicle;
	}

	/** Note l'humeur d'un citoyen (son entité la recalcule régulièrement). */
	public void setMood(UUID citizen, int mood) {
		if (residents.containsKey(citizen)) {
			moods.put(citizen, mood);
		}
	}

	public Optional<Integer> mood(UUID citizen) {
		return Optional.ofNullable(moods.get(citizen));
	}

	/** Combien de métiers différents la ville exerce. */
	public int distinctJobs() {
		return (int) residents.values().stream().flatMap(r -> r.job().stream()).map(Resident.Employment::job)
				.distinct().count();
	}

	/** La ville a-t-elle ce bâtiment public (MC-68) : une taverne, un monument, une bibliothèque ? */
	public boolean hasPublicBuilding(String building) {
		return switch (building) {
			case "tavern" -> hasWorkstation(Job.TAVERNER);
			case "library" -> hasWorkstation(Job.LIBRARIAN);
			case "monument" -> !monuments().isEmpty();
			default -> true;
		};
	}

	private boolean hasWorkstation(Job job) {
		return houses.values().stream().anyMatch(h -> h.workstations().stream().anyMatch(w -> w.job() == job));
	}

	/** Le bonheur moyen de la ville, sur les citoyens dont on connaît l'humeur ; vide si aucun. */
	public Optional<Double> averageMood() {
		return moods.isEmpty() ? Optional.empty()
				: Optional.of(moods.values().stream().mapToInt(Integer::intValue).average().orElse(0));
	}

	// Familles

	private static String pair(UUID a, UUID b) {
		return a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a;
	}

	public int affinity(UUID a, UUID b) {
		return affinities.getOrDefault(pair(a, b), 0);
	}

	/** Fait varier l'affinité de deux citoyens ; renvoie la nouvelle valeur. */
	public int addAffinity(UUID a, UUID b, int delta) {
		int value = Math.clamp(affinity(a, b) + delta, 0, 100);
		affinities.put(pair(a, b), value);
		return value;
	}

	public List<MarriageRequest> marriageRequests() {
		return List.copyOf(marriageRequests);
	}

	/** Peuvent-ils demander à se marier : adultes, célibataires, qui s'entendent, sans demande en cours ? */
	public boolean canAskToMarry(UUID a, UUID b) {
		Resident ra = residents.get(a);
		Resident rb = residents.get(b);
		return ra != null && rb != null && !a.equals(b) && !ra.isChild() && !rb.isChild()
				&& ra.spouse().isEmpty() && rb.spouse().isEmpty() && affinity(a, b) >= FRIENDS
				&& marriageRequests.stream().noneMatch(r -> r.concerns(a) || r.concerns(b));
	}

	public Optional<MarriageRequest> askToMarry(UUID a, UUID b, long now) {
		if (!canAskToMarry(a, b)) {
			return Optional.empty();
		}
		MarriageRequest request = new MarriageRequest(UUID.randomUUID(), a, b, now);
		marriageRequests.add(request);
		return Optional.of(request);
	}

	public Optional<MarriageRequest> marriageRequest(UUID id) {
		return marriageRequests.stream().filter(r -> r.id().equals(id)).findFirst();
	}

	/** Deux époux se séparent (MC-67) : chacun redevient célibataire. */
	public void divorce(UUID a, UUID b) {
		residents.computeIfPresent(a, (id, r) -> r.widowed());
		residents.computeIfPresent(b, (id, r) -> r.widowed());
	}

	/** Le maire refuse : la demande tombe, et leur affinité baisse un peu. */
	public void refuse(MarriageRequest request) {
		marriageRequests.remove(request);
		addAffinity(request.first(), request.second(), -20);
	}

	/**
	 * Le maire accepte : ils sont mariés, et emménagent ensemble si une maison a deux lits pour eux.
	 * Renvoie faux si l'un d'eux n'est plus là.
	 */
	public boolean marry(MarriageRequest request) {
		marriageRequests.remove(request);
		Resident a = residents.get(request.first());
		Resident b = residents.get(request.second());
		if (a == null || b == null) {
			return false;
		}
		residents.put(request.first(), a.married(request.second()));
		residents.put(request.second(), b.married(request.first()));
		moveInTogether(request.first(), request.second());
		return true;
	}

	/**
	 * Les deux conjoints dans une même maison : de préférence une où il reste un lit pour un enfant et où
	 * ils sont seuls, sinon n'importe laquelle avec deux lits pour eux (pas chez une autre famille). Dans
	 * une ville pleine, l'un échange son lit avec un voisin de l'autre, célibataire et adulte. Faux s'ils
	 * restent séparés.
	 */
	public boolean moveInTogether(UUID a, UUID b) {
		Resident ra = residents.get(a);
		Resident rb = residents.get(b);
		if (ra == null || rb == null) {
			return false;
		}
		if (ra.home().isPresent() && ra.home().equals(rb.home())) {
			return true;
		}
		Set<BlockPos> taken = new HashSet<>(reservedBeds);
		Map<BlockPos, Integer> others = new HashMap<>();
		residents.forEach((id, r) -> {
			if (!id.equals(a) && !id.equals(b)) {
				r.bed().ifPresent(taken::add);
				r.home().ifPresent(h -> others.merge(h, 1, Integer::sum));
			}
		});
		Set<BlockPos> families = familyHomes(a);
		House best = null;
		int bestScore = -1;
		List<BlockPos> bestFree = List.of();
		for (House house : houses.values()) {
			if (families.contains(house.plaque())) {
				continue;
			}
			List<BlockPos> free = house.beds().stream().filter(bed -> !taken.contains(bed)).toList();
			if (free.size() < 2) {
				continue;
			}
			int score = (free.size() >= 3 ? 2 : 0) + (others.getOrDefault(house.plaque(), 0) == 0 ? 1 : 0);
			if (score > bestScore) {
				best = house;
				bestScore = score;
				bestFree = free;
			}
		}
		if (best != null) {
			residents.put(a, ra.housed(best.plaque(), bestFree.get(0)));
			residents.put(b, rb.housed(best.plaque(), bestFree.get(1)));
			return true;
		}
		return swapIn(a, b) || swapIn(b, a);
	}

	/**
	 * {@code mover} rejoint {@code spouse} : un voisin de {@code spouse}, adulte et célibataire, prend son
	 * lit à sa place. Faux s'il n'y en a pas, ou si {@code mover} n'a pas de lit à lui céder.
	 */
	private boolean swapIn(UUID mover, UUID spouse) {
		Resident m = residents.get(mover);
		Resident s = residents.get(spouse);
		if (m.home().isEmpty() || m.bed().isEmpty() || s.home().isEmpty()) {
			return false;
		}
		for (Map.Entry<UUID, Resident> e : residents.entrySet()) {
			Resident neighbour = e.getValue();
			if (e.getKey().equals(mover) || e.getKey().equals(spouse) || !neighbour.home().equals(s.home())
					|| neighbour.bed().isEmpty() || neighbour.isChild() || neighbour.spouse().isPresent()) {
				continue;
			}
			residents.put(e.getKey(), neighbour.housed(m.home().get(), m.bed().get()));
			residents.put(mover, m.housed(s.home().get(), neighbour.bed().get()));
			return true;
		}
		return false;
	}

	/** Les couples qui vivent encore séparés emménagent ensemble, si la ville le permet. Renvoie qui a emménagé. */
	public List<UUID[]> reunite() {
		List<UUID[]> moved = new ArrayList<>();
		for (UUID[] couple : couples()) {
			Resident a = residents.get(couple[0]);
			Resident b = residents.get(couple[1]);
			if ((a.home().isEmpty() || !a.home().equals(b.home())) ? moveInTogether(couple[0], couple[1])
					: moveToRoomierHome(couple[0], couple[1])) {
				moved.add(couple);
			}
		}
		return moved;
	}

	/**
	 * Une femme et un homme logés ensemble, sans lit libre chez eux pour un enfant, déménagent (avec leurs
	 * enfants) dans une maison où il en reste un : de préférence une maison vide, sinon la plus grande.
	 * Pas chez une autre famille. Faux s'ils restent.
	 */
	private boolean moveToRoomierHome(UUID a, UUID b) {
		Resident ra = residents.get(a);
		Resident rb = residents.get(b);
		if (ra.gender() == rb.gender() || ra.home().isEmpty() || freeBedIn(ra.home().get()).isPresent()) {
			return false;
		}
		BlockPos home = ra.home().get();
		List<UUID> children = new ArrayList<>();
		boolean otherCouple = false;
		for (Map.Entry<UUID, Resident> e : residents.entrySet()) {
			Resident r = e.getValue();
			if (e.getKey().equals(a) || e.getKey().equals(b) || !r.home().filter(home::equals).isPresent()) {
				continue;
			}
			if (r.isChild()) {
				children.add(e.getKey());
			} else if (r.spouse().isPresent()) {
				otherCouple = true;
			}
		}
		// Deux couples sous le même toit : on ne sait pas à qui sont les enfants, personne ne part.
		if (otherCouple && !children.isEmpty()) {
			return false;
		}
		Set<BlockPos> taken = new HashSet<>(reservedBeds);
		Map<BlockPos, Integer> lodgers = new HashMap<>();
		residents.values().forEach(r -> {
			r.bed().ifPresent(taken::add);
			r.home().ifPresent(h -> lodgers.merge(h, 1, Integer::sum));
		});
		Set<BlockPos> families = familyHomes(a);
		House best = null;
		List<BlockPos> bestFree = List.of();
		boolean bestEmpty = false;
		for (House house : houses.values()) {
			if (house.plaque().equals(home) || families.contains(house.plaque()) || !house.isHome()) {
				continue;
			}
			List<BlockPos> free = house.beds().stream().filter(bed -> !taken.contains(bed)).toList();
			// Eux deux, leurs enfants, et un lit de plus pour le prochain.
			if (free.size() < 3 + children.size()) {
				continue;
			}
			boolean empty = lodgers.getOrDefault(house.plaque(), 0) == 0;
			if (best == null || empty && !bestEmpty || empty == bestEmpty && free.size() > bestFree.size()) {
				best = house;
				bestFree = free;
				bestEmpty = empty;
			}
		}
		if (best == null) {
			return false;
		}
		residents.put(a, ra.housed(best.plaque(), bestFree.get(0)));
		residents.put(b, rb.housed(best.plaque(), bestFree.get(1)));
		for (int i = 0; i < children.size(); i++) {
			residents.put(children.get(i), residents.get(children.get(i)).housed(best.plaque(), bestFree.get(2 + i)));
		}
		return true;
	}

	/** Les couples mariés, une fois chacun. */
	public List<UUID[]> couples() {
		List<UUID[]> couples = new ArrayList<>();
		residents.forEach((id, r) -> r.spouse().filter(s -> id.compareTo(s) < 0 && residents.containsKey(s))
				.ifPresent(s -> couples.add(new UUID[]{id, s})));
		return couples;
	}

	/** Un lit libre dans cette maison. */
	public Optional<BlockPos> freeBedIn(BlockPos home) {
		Set<BlockPos> taken = new HashSet<>(reservedBeds);
		residents.values().forEach(r -> r.bed().ifPresent(taken::add));
		return house(home).flatMap(h -> h.beds().stream().filter(bed -> !taken.contains(bed)).findFirst());
	}

	/** Elle attend un enfant (voir {@link Families#conceive}). */
	public void expecting(UUID mother, Resident.Pregnancy pregnancy) {
		residents.computeIfPresent(mother, (id, r) -> r.expecting(pregnancy));
	}

	/** Un enfant naît d'un couple : il habite la maison de ses parents, et grandit. */
	public Resident born(UUID child, String name, UUID parentA, UUID parentB, long now, long grownUpAt) {
		return born(child, name, Names.genderOf(name), parentA, parentB, now, grownUpAt);
	}

	/** Un enfant naît d'un couple : une fille ou un garçon. */
	public Resident born(UUID child, String name, Gender gender, UUID parentA, UUID parentB, long now,
			long grownUpAt) {
		Resident a = residents.get(parentA);
		Resident baby = Resident.child(name, gender, grownUpAt);
		if (a != null && a.home().isPresent()) {
			BlockPos home = a.home().get();
			baby = freeBedIn(home).map(bed -> Resident.child(name, gender, grownUpAt).housed(home, bed)).orElse(baby);
		}
		residents.put(child, baby);
		residents.computeIfPresent(parentA, (id, r) -> r.gaveBirth(now));
		residents.computeIfPresent(parentB, (id, r) -> r.gaveBirth(now));
		return baby;
	}

	/** Les enfants arrivés à l'âge adulte le deviennent ; renvoie leurs UUID. */
	public List<UUID> growUp(long now) {
		List<UUID> grown = new ArrayList<>();
		residents.replaceAll((id, r) -> {
			if (r.grownUpAt().filter(t -> t <= now).isPresent()) {
				grown.add(id);
				return r.grownUp();
			}
			return r;
		});
		return grown;
	}

	// Chantiers

	public List<Construction> constructions() {
		return List.copyOf(constructions);
	}

	/** Le chantier en cours : le premier commandé qui n'est ni fini ni suspendu. */
	public Optional<Construction> activeConstruction() {
		return constructions.stream().filter(c -> !c.done() && !c.paused()).findFirst();
	}

	public void order(Construction construction) {
		constructions.add(construction);
	}

	public boolean cancel(Construction construction) {
		if (construction.repairing()) {
			// Une réparation annulée laisse le bâtiment tel quel : il reste à la ville.
			construction.finish();
			return true;
		}
		return constructions.remove(construction);
	}

	/** Le bâtiment bâti par la ville à cet endroit, s'il y en a un. */
	public Optional<Construction> builtAt(BlockPos pos) {
		return constructions.stream().filter(c -> c.built() && c.contains(pos)).reduce((a, b) -> b);
	}

	// Décrets et commerce

	public boolean decreed(Decree decree) {
		return decrees.contains(decree);
	}

	public Set<Decree> decrees() {
		return java.util.Collections.unmodifiableSet(decrees);
	}

	/** Prend ou lève un décret ; renvoie vrai s'il est désormais en vigueur. */
	public boolean toggle(Decree decree) {
		if (!decrees.remove(decree)) {
			decrees.add(decree);
			return true;
		}
		return false;
	}

	/** Ce que les décrets en vigueur font au moral. */
	public int decreeMood() {
		return decrees.stream().mapToInt(Decree::mood).sum();
	}

	public Specialty specialty() {
		return specialty;
	}

	/** Quand la spécialité a été choisie (-1 : jamais). */
	public long specialtyChanged() {
		return specialtyChanged;
	}

	/** Prend cette spécialité, choisie à {@code now} (le délai avant d'en changer part de là). */
	public void specialize(Specialty specialty, long now) {
		this.specialty = specialty;
		this.specialtyChanged = now;
	}

	public Set<UUID> partners() {
		return java.util.Collections.unmodifiableSet(partners);
	}

	public void addPartner(UUID town) {
		partners.add(town);
	}

	public boolean removePartner(UUID town) {
		return partners.remove(town);
	}

	/** La galerie creusée depuis ce treuil, s'il y en a une. */
	public Optional<Mine> mine(BlockPos station) {
		return Optional.ofNullable(mines.get(station));
	}

	public void putMine(Mine mine) {
		mines.put(mine.station(), mine);
	}

	public Optional<Long> orphanedAt() {
		return orphanedAt;
	}

	/** L'hôtel de ville a été détruit (ou reposé : vide). */
	public void orphan(Optional<Long> since) {
		orphanedAt = since;
	}

	/** Ce citoyen a été vu à l'instant, à cet endroit. */
	public void seen(UUID citizen, long now, BlockPos at) {
		seen.put(citizen, now);
		whereabouts.put(citizen, at.immutable());
	}

	/** Là où ce citoyen a été vu pour la dernière fois, si on le sait. */
	public Optional<BlockPos> whereabouts(UUID citizen) {
		return Optional.ofNullable(whereabouts.get(citizen));
	}

	/** Quand ce citoyen a été vu pour la dernière fois (à défaut : maintenant, et l'on s'en souvient). */
	public long lastSeen(UUID citizen, long now) {
		return seen.computeIfAbsent(citizen, id -> now);
	}

	/** Impose un palier (vide : le palier suit à nouveau la population). */
	public void forceTier(Optional<TownTier> tier) {
		forcedTier = tier;
	}

	public Optional<TownTier> forcedTier() {
		return forcedTier;
	}

	/**
	 * Le niveau du bâtiment de cette plaque (brief 11) : celui du schéma d'après lequel la ville l'a
	 * bâti ; un bâtiment bâti à la main vaut le niveau 1.
	 */
	public int buildingLevel(BlockPos plaque) {
		return builtAt(plaque).map(c -> com.ajustor.minecities.build.Blueprint.level(c.blueprint())).orElse(1);
	}

	/** Recalcule le palier ; renvoie l'ancien s'il a changé. */
	public Optional<TownTier> updateTier() {
		TownTier now = forcedTier.orElseGet(() -> TownTier.reached(this));
		if (now == tier) {
			return Optional.empty();
		}
		TownTier before = tier;
		tier = now;
		return Optional.of(before);
	}
}
