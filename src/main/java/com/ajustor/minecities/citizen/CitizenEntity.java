package com.ajustor.minecities.citizen;

import com.ajustor.minecities.compat.EntityCompat;
import com.ajustor.minecities.town.Gender;
import com.ajustor.minecities.town.Job;
import com.ajustor.minecities.town.Names;
import com.ajustor.minecities.town.Raids;
import com.ajustor.minecities.town.Resident;
import com.ajustor.minecities.town.Stock;
import com.ajustor.minecities.town.Town;
import com.ajustor.minecities.town.TownService;
import com.ajustor.minecities.town.Towns;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.InteractGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.Optional;
import java.util.UUID;

/**
 * Un citoyen. Il vit dans sa ville : il s'y promène le jour, dort dans son lit la nuit, mange quand
 * il a faim (dans les coffres de sa maison, sinon au grenier de l'hôtel de ville) et s'en va s'il y
 * meurt de faim trop longtemps. La ville tient son nom, sa maison et son lit ({@link Resident}) ;
 * lui garde sa faim et son apparence.
 */
public class CitizenEntity extends PathfinderMob {
	/**
	 * Le nombre de tenues de chaque genre : les peaux textures/entity/citizen/citizen_N.png (les hommes)
	 * et citizen_female_N.png (les femmes).
	 */
	public static final int VARIANTS = 6;
	private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(CitizenEntity.class,
			EntityDataSerializers.INT);
	/** Un enfant : plus petit, il ne travaille pas et mange moins. */
	private static final EntityDataAccessor<Boolean> CHILD = SynchedEntityData.defineId(CitizenEntity.class,
			EntityDataSerializers.BOOLEAN);
	/** Ce qu'il fait (voir {@link Action}) : le client l'anime en conséquence. */
	private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(CitizenEntity.class,
			EntityDataSerializers.INT);
	/** Ce qu'il dit en ce moment : affiché en bulle au-dessus de sa tête. */
	private static final EntityDataAccessor<Optional<Component>> SPEECH = SynchedEntityData.defineId(
			CitizenEntity.class, EntityDataSerializers.OPTIONAL_COMPONENT);
	/** Son métier (rang dans {@link com.ajustor.minecities.town.Job}, -1 sans) : le client lui met son couvre-chef. */
	private static final EntityDataAccessor<Integer> JOB = SynchedEntityData.defineId(CitizenEntity.class,
			EntityDataSerializers.INT);
	/** Son humeur, de 0 à 10 ({@link Happiness}). */
	private static final EntityDataAccessor<Integer> MOOD = SynchedEntityData.defineId(CitizenEntity.class,
			EntityDataSerializers.INT);
	/** Ce qui ne va pas (voir {@link Trouble}) : une petite icône au-dessus de sa tête. */
	private static final EntityDataAccessor<Integer> TROUBLE = SynchedEntityData.defineId(CitizenEntity.class,
			EntityDataSerializers.INT);
	/** Une femme : le client lui donne sa silhouette (bras fins, cheveux longs, robe) et ses tenues. */
	private static final EntityDataAccessor<Boolean> FEMALE = SynchedEntityData.defineId(CitizenEntity.class,
			EntityDataSerializers.BOOLEAN);
	/** Où en est sa grossesse, de 1 à 100 (0 : pas enceinte) : le client lui arrondit le ventre. */
	private static final EntityDataAccessor<Integer> PREGNANCY = SynchedEntityData.defineId(CitizenEntity.class,
			EntityDataSerializers.INT);
	/** Une réplique reste affichée 4 secondes ; on l'entend (dans le chat) à 16 blocs. */
	private static final int SPEECH_TICKS = 80;
	private static final double EARSHOT = 16;
	/** Il ne répète pas la même chose avant 30 secondes. */
	private static final int REPEAT_DELAY = 600;
	/** Le citoyen relit ce que la ville sait de lui toutes les 5 secondes. */
	private static final int SYNC_INTERVAL = 100;
	public static final int INVENTORY_SIZE = 9;

	private UUID townId;
	private float hunger = Hunger.SATED;
	private int starvingTicks;
	/** Ses derniers repas. */
	private Diet diet = new Diet();
	/** Quand il a mangé au restaurant, servi par le restaurateur (jamais : très loin dans le passé). */
	private long dinedAt = -RESTAURANT_MEMORY;
	/** Un repas au restaurant le réjouit tant de ticks. */
	public static final long RESTAURANT_MEMORY = 24000L;
	/** Son humeur au dernier calcul, et ce qui l'explique. */
	private Happiness.Mood mood = new Happiness.Mood(Happiness.BASE, java.util.List.of());
	/** Depuis combien de temps il est au plus mal : au bout d'un jour, il s'en va. */
	private int miserableTicks;
	/** Ce que la ville sait de lui, relu régulièrement (vide s'il n'a pas de ville). */
	private Optional<Resident> resident = Optional.empty();
	private final DoorKeeper doors = new DoorKeeper(this);
	/** Là où un bâtisseur lui a demandé d'aller, pour lui laisser la place. */
	private BlockPos stepAside;
	private int stepAsideUntil;
	/** Ce qu'il porte : récoltes, ingrédients, semences. */
	private final NonNullList<ItemStack> inventory = NonNullList.withSize(INVENTORY_SIZE, ItemStack.EMPTY);
	/** Sa santé : la maladie qu'il couve ou dont il souffre (MC-12). */
	private Health health = new Health();
	/** Quand il s'est plaint pour la dernière fois, par motif : une fois par jour au plus. */
	private final java.util.Map<String, Long> complaints = new java.util.HashMap<>();
	/** Quand il a dit quoi pour la dernière fois, par réplique. */
	private final java.util.Map<String, Long> said = new java.util.HashMap<>();
	/** Ses besoins pas encore satisfaits, par motif. */
	private final java.util.Map<String, Need> needs = new java.util.LinkedHashMap<>();
	/** Un besoin non redit depuis une minute et quart est oublié (il a été satisfait). */
	private static final int NEED_MEMORY = 1500;
	private int speechTicks;
	/** Depuis combien de ticks il a un chemin mais ne bouge plus, et où il était alors. */
	private int jammedTicks;
	private net.minecraft.world.phys.Vec3 jammedAt = net.minecraft.world.phys.Vec3.ZERO;
	private int actionTicks;
	/** Ce qu'il attend d'un livreur (un bâtisseur à court d'un matériau), et combien. */
	private Item wanted;
	private int wantedCount;

	public CitizenEntity(EntityType<? extends PathfinderMob> type, Level level) {
		super(type, level);
		setPersistenceRequired();
		getNavigation().setCanOpenDoors(true);
		// L'outil qu'il a en main lui vient de la ville : il le rend à sa mort.
		setDropChance(EquipmentSlot.MAINHAND, 2.0f);
		// Les buissons de baies ne le blessent pas : il passe au travers (CitizenNavigation garde le reste
		// de ce qui blesse infranchissable).
		setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.DAMAGING, 0.0f);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 20)
				.add(Attributes.MOVEMENT_SPEED, 0.5)
				.add(Attributes.FOLLOW_RANGE, 48)
				.add(Attributes.ATTACK_DAMAGE, 1.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(VARIANT, 0);
		builder.define(SPEECH, Optional.empty());
		builder.define(CHILD, false);
		builder.define(ACTION, 0);
		builder.define(MOOD, Happiness.BASE);
		builder.define(JOB, -1);
		builder.define(TROUBLE, 0);
		builder.define(PREGNANCY, 0);
		builder.define(FEMALE, false);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(0, new StepAsideGoal(this));
		// Les défenseurs se battent ; les autres fuient et, pendant un raid, se mettent à l'abri.
		goalSelector.addGoal(1, new MeleeAttackGoal(this, 0.9, true) {
			@Override
			public boolean canUse() {
				return isGuard() && super.canUse();
			}

			@Override
			public boolean canContinueToUse() {
				return isGuard() && super.canContinueToUse();
			}
		});
		goalSelector.addGoal(1, new PanicGoal(this, 0.75) {
			@Override
			public boolean canUse() {
				return !isDefender() && super.canUse();
			}
		});
		goalSelector.addGoal(1, new AvoidEntityGoal<>(this, Monster.class, 8.0f, 0.6, 0.75) {
			@Override
			public boolean canUse() {
				return !isDefender() && super.canUse();
			}
		});
		goalSelector.addGoal(2, new ShelterGoal(this));
		goalSelector.addGoal(2, new FirefightGoal(this));
		goalSelector.addGoal(2, new SleepInBedGoal(this));
		// Le repas passe avant la fête : affamé, on ne danse pas jusqu'à défaillir.
		goalSelector.addGoal(2, new EatGoal(this));
		goalSelector.addGoal(3, new FestivalGoal(this));
		// La cérémonie de mariage, puis les enfants qui suivent leurs parents (MC-81).
		goalSelector.addGoal(3, new WeddingGoal(this));
		goalSelector.addGoal(5, new ChildGoal(this));
		goalSelector.addGoal(4, new FarmerGoal(this));
		goalSelector.addGoal(4, new CookGoal(this, Job.COOK));
		goalSelector.addGoal(4, new CookGoal(this, Job.BAKER));
		goalSelector.addGoal(4, new SmithGoal(this));
		goalSelector.addGoal(4, new MinerGoal(this));
		goalSelector.addGoal(4, new BeekeeperGoal(this));
		goalSelector.addGoal(4, new CraftGoal(this, Job.CARPENTER, this::carpentry, 25, Action.BUILD,
				net.minecraft.sounds.SoundEvents.WOOD_HIT, net.minecraft.core.particles.ParticleTypes.CRIT));
		goalSelector.addGoal(4, new CraftGoal(this, Job.TANNER, Crafts.TANNER, 40, Action.COOK,
				net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_LEATHER.value()));
		goalSelector.addGoal(4, new CraftGoal(this, Job.JEWELER, Crafts.JEWELER, 60, Action.BUILD,
				net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME));
		goalSelector.addGoal(4, new CraftGoal(this, Job.MASON, this::masonry, 25, Action.BUILD,
				net.minecraft.sounds.SoundEvents.UI_STONECUTTER_TAKE_RESULT, net.minecraft.core.particles.ParticleTypes.CRIT));
		goalSelector.addGoal(4, new CraftGoal(this, Job.GLASSBLOWER, Crafts.GLASSBLOWER, 30, Action.COOK,
				net.minecraft.sounds.SoundEvents.FURNACE_FIRE_CRACKLE, net.minecraft.core.particles.ParticleTypes.FLAME));
		goalSelector.addGoal(4, new CraftGoal(this, Job.WEAVER, this::weaving, 40, Action.COOK,
				net.minecraft.sounds.SoundEvents.UI_LOOM_TAKE_RESULT, net.minecraft.core.particles.ParticleTypes.CRIT));
		goalSelector.addGoal(4, new CraftGoal(this, Job.LIBRARIAN, Crafts.LIBRARIAN, 50, Action.TALK,
				net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN, net.minecraft.core.particles.ParticleTypes.ENCHANT));
		goalSelector.addGoal(4, new CraftGoal(this, Job.ENGINEER, Engineering::recipes, 40, Action.BUILD,
				net.minecraft.sounds.SoundEvents.GRINDSTONE_USE, net.minecraft.core.particles.ParticleTypes.CRIT));
		goalSelector.addGoal(4, new CraftGoal(this, Job.ALCHEMIST, this::alchemy, 40, Action.BUILD,
				net.minecraft.sounds.SoundEvents.ENCHANTMENT_TABLE_USE, net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK));
		goalSelector.addGoal(4, new CraftGoal(this, Job.AUTOMAIL_MECHANIC, Alchemy::automail, 60, Action.BUILD,
				net.minecraft.sounds.SoundEvents.ANVIL_USE, net.minecraft.core.particles.ParticleTypes.CRIT));
		goalSelector.addGoal(4, new TavernerGoal(this));
		goalSelector.addGoal(4, new LumberjackGoal(this));
		goalSelector.addGoal(4, new BreederGoal(this));
		goalSelector.addGoal(4, new FishermanGoal(this));
		goalSelector.addGoal(4, new BuilderGoal(this));
		goalSelector.addGoal(4, new CourierGoal(this));
		goalSelector.addGoal(4, new GuardGoal(this));
		goalSelector.addGoal(4, new ArcherGoal(this));
		goalSelector.addGoal(4, new InventorGoal(this));
		goalSelector.addGoal(4, new DoctorGoal(this));
		goalSelector.addGoal(4, new MerchantGoal(this));
		// Les défenseurs prennent pour cible tout ce qui est hostile sur le territoire, et qui les frappe.
		targetSelector.addGoal(1, new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				return isDefender() && super.canUse();
			}
		});
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Mob.class, 10, true, false,
				(target, level) -> isDefender() && target instanceof Enemy && !(isGuard() && target instanceof Creeper)
						&& town().filter(t -> t.contains(level.dimension(), target.blockPosition())).isPresent()));
		// Et les hors-la-loi de leur ville (ceux qui ont pillé une de ses caravanes, MC-80), sur son territoire.
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
				(target, level) -> isDefender() && town().filter(t -> t.contains(level.dimension(), target.blockPosition())
						&& com.ajustor.minecities.caravan.Caravans.outlaw(level.getServer(), target.getUUID(), t.id()))
						.isPresent()));
		goalSelector.addGoal(5, new MoveTowardsRestrictionGoal(this, 0.6));
		goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.5));
		goalSelector.addGoal(7, new InteractGoal(this, CitizenEntity.class, 6.0f, 0.03f));
		goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0f));
		goalSelector.addGoal(9, new RandomLookAroundGoal(this));
	}

	/** Prépare un nouveau venu, avant son entrée dans le monde (femme ou homme d'après son prénom). */
	public void joinTown(Town town, String name) {
		joinTown(town, name, Names.genderOf(name));
	}

	/** Prépare une nouvelle venue ou un nouveau venu, avant son entrée dans le monde. */
	public void joinTown(Town town, String name, Gender gender) {
		townId = town.id();
		setCustomName(Component.literal(name));
		setGender(gender);
		setVariant(getRandom().nextInt(VARIANTS));
		setHomeTo(town.hall(), town.radius());
	}

	public int variant() {
		return entityData.get(VARIANT);
	}

	public Gender gender() {
		return entityData.get(FEMALE) ? Gender.FEMALE : Gender.MALE;
	}

	public boolean isFemale() {
		return entityData.get(FEMALE);
	}

	/** Femme ou homme : la ville le dit (relu toutes les 5 secondes), les scènes aussi. */
	public void setGender(Gender gender) {
		boolean changed = entityData.get(FEMALE) != gender.isFemale();
		entityData.set(FEMALE, gender.isFemale());
		if (changed && !level().isClientSide()) {
			com.ajustor.minecities.compat.HearthbornCompat.genderChanged(this);
		}
	}

	/** Où en est sa grossesse, de 0 (pas enceinte, ou tout juste) à 1 (la naissance). */
	public float pregnancy() {
		return entityData.get(PREGNANCY) / 100f;
	}

	/** Enceinte ou non (le client en voit le ventre). */
	public boolean isPregnant() {
		return entityData.get(PREGNANCY) > 0;
	}

	/** Relit sa grossesse : de 1 à 100 selon l'heure de l'Overworld, 0 sans. */
	private void syncPregnancy(Resident r) {
		long clock = level().getOverworldClockTime();
		entityData.set(PREGNANCY, r.pregnancy().map(p -> Math.clamp(
				100 * (clock - p.since()) / Math.max(1, p.due() - p.since()), 1, 100)).orElse(0));
	}

	public void setVariant(int variant) {
		entityData.set(VARIANT, Math.floorMod(variant, VARIANTS));
	}

	public Optional<UUID> townId() {
		return Optional.ofNullable(townId);
	}

	/** Il mène une caravane (MC-80) : la caravane le place, il n'appartient à aucune ville en route. */
	private boolean traveler;

	/** Mis à terre (par des bandits, une bête) : il ne se bat plus jusqu'à la fin de l'escarmouche. */
	private boolean downed;

	/** En fait le marchand d'une caravane, sous ce nom. */
	public void travel(String name) {
		travel(name.isEmpty() ? null : Component.literal(name), Job.MERCHANT);
	}

	/** En fait un membre d'une caravane (le marchand, un garde d'escorte), sous ce nom ({@code job} : null sans métier). */
	public void travel(Component name, Job job) {
		traveler = true;
		setNoAi(true);
		entityData.set(JOB, job == null ? -1 : job.ordinal());
		if (name != null) {
			setCustomName(name);
		}
	}

	public boolean traveler() {
		return traveler;
	}

	public boolean downed() {
		return downed;
	}

	/** Il se relève, une fois l'escarmouche passée. */
	public void recover() {
		downed = false;
		setHealth(getMaxHealth());
		act(Action.NONE, 0);
	}

	/**
	 * Un membre de caravane (MC-80) : les bandits et les bêtes le mettent à terre sans le tuer ; un
	 * joueur, lui, peut le tuer. La caravane apprend qui l'a frappé.
	 */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.is(net.minecraft.world.damagesource.DamageTypes.SWEET_BERRY_BUSH)) {
			// Il sait passer entre les buissons de baies, comme un renard (le fermier les cueille).
			return false;
		}
		if (!traveler) {
			return super.hurtServer(level, source, amount);
		}
		boolean player = source.getEntity() instanceof Player;
		if (player) {
			com.ajustor.minecities.caravan.Caravans.attacked(this, (Player) source.getEntity());
		} else if (downed) {
			return false;
		} else if (amount >= getHealth()) {
			super.hurtServer(level, source, Math.max(0, getHealth() - 1));
			setHealth(1);
			downed = true;
			act(Action.DOWN, Integer.MAX_VALUE);
			return true;
		}
		return super.hurtServer(level, source, amount);
	}

	/** Où il se tient pour son mariage, et jusqu'à quand (MC-81) ; pas sauvegardé : la cérémonie est brève. */
	private BlockPos weddingSpot;
	private long weddingUntil;

	/** Sa place à la cérémonie de mariage, tant qu'elle dure. */
	public Optional<BlockPos> wedding() {
		return weddingSpot != null && level().getGameTime() < weddingUntil ? Optional.of(weddingSpot) : Optional.empty();
	}

	public void wed(BlockPos spot, long until) {
		weddingSpot = spot.immutable();
		weddingUntil = until;
	}

	public void endWedding() {
		weddingSpot = null;
	}

	/** Son conjoint, s'il est là. */
	public Optional<CitizenEntity> spouseEntity() {
		return resident.flatMap(Resident::spouse).flatMap(id -> level().getEntity(id) instanceof CitizenEntity c
				? Optional.of(c) : Optional.empty());
	}

	public Optional<Town> town() {
		return level() instanceof ServerLevel serverLevel ? Towns.get(serverLevel.getServer()).byId(townId)
				: Optional.empty();
	}

	public Optional<Resident> resident() {
		return resident;
	}

	/** Un bâtisseur lui demande de laisser la place : il va là, au plus pendant 10 secondes. */
	public void stepAside(BlockPos target) {
		stepAside = target;
		stepAsideUntil = tickCount + 200;
	}

	public Optional<BlockPos> stepAsideTarget() {
		if (stepAside != null && tickCount > stepAsideUntil) {
			stepAside = null;
		}
		return Optional.ofNullable(stepAside);
	}

	public void clearStepAside() {
		stepAside = null;
	}

	/** Il attend qu'un livreur lui apporte ce matériau. */
	public void request(Item item, int count) {
		wanted = item;
		wantedCount = count;
	}

	public Optional<Item> wanted() {
		return Optional.ofNullable(wanted);
	}

	public int wantedCount() {
		return wantedCount;
	}

	public void clearRequest() {
		wanted = null;
		wantedCount = 0;
	}

	/** Un garde ou un archer : il se bat, veille la nuit, ne fuit pas. */
	public boolean isDefender() {
		return job().filter(j -> j.job().defends()).isPresent();
	}

	public boolean isGuard() {
		return job().filter(j -> j.job() == com.ajustor.minecities.town.Job.GUARD).isPresent();
	}

	/** Son emploi, s'il en a un. */
	public Optional<Resident.Employment> job() {
		return resident.flatMap(Resident::job);
	}

	/** Les buts qu'il poursuit en ce moment, par leur nom (pour les diagnostics des scènes). */
	public java.util.List<String> runningGoals() {
		return goalSelector.getAvailableGoals().stream()
				.filter(net.minecraft.world.entity.ai.goal.WrappedGoal::isRunning)
				.map(g -> g.getGoal().getClass().getSimpleName()).toList();
	}

	public NonNullList<ItemStack> inventory() {
		return inventory;
	}

	/** Met un objet dans son inventaire ; ce qui ne rentre pas tombe à ses pieds. */
	public void carry(ItemStack stack) {
		ItemStack rest = Stock.insert(inventory, stack);
		if (!rest.isEmpty() && level() instanceof ServerLevel serverLevel) {
			// Les poches pleines : il le pose à ses pieds, et le reprend dès qu'il a de la place.
			net.minecraft.world.entity.item.ItemEntity item = spawnAtLocation(serverLevel, rest);
			if (item != null) {
				// Dix minutes, et pas pour toujours : sa liste n'est pas sauvegardée, et ce qu'il n'a pas repris
				// après un rechargement resterait au sol à jamais.
				item.setExtendedLifetime();
				dropped.add(item.getUUID());
			}
		}
	}

	/** Prend ce qu'on lui tend, autant que ses poches en tiennent ; renvoie le reste (rien n'est posé par terre). */
	public ItemStack accept(ItemStack stack) {
		return Stock.insert(inventory, stack);
	}

	/** Ce qu'il a posé à ses pieds, les poches pleines (pas sauvegardé : au pire, cela reste par terre). */
	private final java.util.List<UUID> dropped = new java.util.ArrayList<>();

	/** Reprend ce qu'il a posé par terre, s'il en est assez près et qu'il a de la place. */
	private void pickUpDropped(ServerLevel level) {
		java.util.Iterator<UUID> it = dropped.iterator();
		while (it.hasNext()) {
			if (!(level.getEntity(it.next()) instanceof net.minecraft.world.entity.item.ItemEntity item) || !item.isAlive()) {
				it.remove();
				continue;
			}
			if (distanceToSqr(item) > PICK_UP * PICK_UP) {
				continue;
			}
			ItemStack rest = Stock.insert(inventory, item.getItem().copy());
			if (rest.isEmpty()) {
				take(item, item.getItem().getCount());
				item.discard();
				it.remove();
			} else {
				item.setItem(rest);
			}
		}
	}

	/** D'où il reprend ce qu'il a posé par terre. */
	private static final double PICK_UP = 16.0;

	public boolean inventoryFull() {
		return inventory.stream().noneMatch(ItemStack::isEmpty);
	}

	/**
	 * Se dirige vers un bloc. S'il est plein (un coffre, un fumoir), vers la case libre la plus proche
	 * à côté : un chemin qui vise un bloc plein n'aboutit pas.
	 */
	public void walkTo(BlockPos target, double speed) {
		BlockPos spot = target;
		if (level().getBlockState(target).is(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH)) {
			// Un buisson de baies : une case libre à portée de bras s'il y en a (on ne piétine pas le champ),
			// sinon le buisson même (celui du milieu d'un champ plein).
			spot = besideBushes(target).orElse(target);
		} else if (!level().getBlockState(target).getCollisionShape(level(), target).isEmpty()) {
			double best = Double.MAX_VALUE;
			for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
				BlockPos side = target.relative(d);
				if (level().getBlockState(side).getCollisionShape(level(), side).isEmpty()) {
					double distance = distanceToSqr(side.getX() + 0.5, side.getY(), side.getZ() + 0.5);
					if (distance < best) {
						best = distance;
						spot = side;
					}
				}
			}
		}
		getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1, speed);
	}

	@Override
	protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(Level level) {
		return new CitizenNavigation(this, level);
	}

	/** Les buissons de baies ne l'engluent pas : le fermier va cueillir ceux du milieu d'un champ. */
	@Override
	public void makeStuckInBlock(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.phys.Vec3 speed) {
		if (!state.is(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH)) {
			super.makeStuckInBlock(state, speed);
		}
	}

	/**
	 * La case où se tenir pour atteindre ce buisson sans entrer dans aucun : libre, sur un sol, voisine du
	 * buisson (en diagonale aussi), la plus proche du buisson puis de lui. Pas plus loin : le chemin s'arrête
	 * jusqu'à un bloc avant la case visée, il doit rester à portée de bras ({@link #reached}).
	 */
	private Optional<BlockPos> besideBushes(BlockPos bush) {
		BlockPos best = null;
		double bestReach = Double.MAX_VALUE;
		double bestWalk = Double.MAX_VALUE;
		for (BlockPos pos : BlockPos.betweenClosed(bush.offset(-1, -1, -1), bush.offset(1, 1, 1))) {
			net.minecraft.world.level.block.state.BlockState here = level().getBlockState(pos);
			double reach = pos.distSqr(bush);
			if (reach > 2 || here.is(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH)
					|| !here.getCollisionShape(level(), pos).isEmpty()
					|| !level().getBlockState(pos.above()).getCollisionShape(level(), pos.above()).isEmpty()
					|| level().getBlockState(pos.below()).getCollisionShape(level(), pos.below()).isEmpty()) {
				continue;
			}
			double walk = distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
			if (reach < bestReach || reach == bestReach && walk < bestWalk) {
				best = pos.immutable();
				bestReach = reach;
				bestWalk = walk;
			}
		}
		return Optional.ofNullable(best);
	}

	/**
	 * Coincé : il a un chemin, mais ne bouge plus depuis trois secondes (deux citoyens qui se gênent à
	 * une porte, un coin de mur). Il fait un pas de côté et recalcule son chemin.
	 */
	private void unjam() {
		// Pas sur un échafaudage ni en l'air : un pas de côté l'y ferait tomber.
		if (getNavigation().isDone() || isSleeping() || isPassenger() || !onGround()) {
			jammedTicks = 0;
			return;
		}
		if (position().distanceToSqr(jammedAt) > 0.04) {
			jammedAt = position();
			jammedTicks = 0;
			return;
		}
		if (++jammedTicks < 60) {
			return;
		}
		jammedTicks = 0;
		double angle = getRandom().nextDouble() * Math.PI * 2;
		setDeltaMovement(getDeltaMovement().add(Math.cos(angle) * 0.25, 0, Math.sin(angle) * 0.25));
		getNavigation().recomputePath();
	}

	/** À portée de bras de ce bloc (3 blocs, comme un joueur). */
	public boolean reached(BlockPos target) {
		return distanceToSqr(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5) <= 3.0 * 3.0;
	}

	public boolean isChild() {
		return entityData.get(CHILD);
	}

	@Override
	public boolean isBaby() {
		return isChild();
	}

	/** Enfant (à moitié de la taille d'un adulte) ou adulte. */
	public void setChild(boolean child) {
		entityData.set(CHILD, child);
		var scale = getAttribute(Attributes.SCALE);
		if (scale != null) {
			scale.setBaseValue(child ? 0.55 : 1.0);
		}
	}

	/** Ce qu'il fait en ce moment, pour l'animation. */
	public Action action() {
		return Action.values()[Math.floorMod(entityData.get(ACTION), Action.values().length)];
	}

	/** Annonce ce qu'il fait ; l'animation dure tant qu'on ne l'arrête pas (ou le temps donné). */
	public void act(Action action, int ticks) {
		entityData.set(ACTION, action.ordinal());
		actionTicks = ticks;
	}

	/** Ce qu'il dit en ce moment, pour la bulle. */
	public Optional<Component> speech() {
		return entityData.get(SPEECH);
	}

	/**
	 * Il le dit tout haut : une bulle au-dessus de sa tête, et une ligne dans le chat des joueurs à
	 * portée de voix. Une même réplique (même clé) n'est pas répétée avant 30 secondes.
	 */
	public void say(String key, Component line) {
		if (!(level() instanceof ServerLevel serverLevel)) {
			return;
		}
		Long last = said.get(key);
		if (last != null && serverLevel.getGameTime() - last < REPEAT_DELAY) {
			return;
		}
		said.put(key, serverLevel.getGameTime());
		entityData.set(SPEECH, Optional.of(line));
		speechTicks = SPEECH_TICKS;
		if (action() == Action.NONE) {
			act(Action.TALK, 40);
		}
		Component chat = Component.translatable("chat.minecities.say", getName(), line).withStyle(ChatFormatting.GRAY);
		for (ServerPlayer player : serverLevel.players()) {
			if (player.distanceToSqr(this) <= EARSHOT * EARSHOT) {
				player.sendSystemMessage(chat);
			}
		}
	}

	/**
	 * Un souci (un outil, un matériau qui manque) : il le dit à qui est là, et le maire en est
	 * prévenu une fois par jour et par motif.
	 */
	public void complain(String key, Component message, Component line) {
		need(key, line);
		complain(key, message);
	}

	/** Prévient le maire d'un souci (un outil manquant…), une fois par jour et par motif. */
	public void complain(String key, Component message) {
		if (!(level() instanceof ServerLevel serverLevel) || townId == null) {
			return;
		}
		long now = serverLevel.getGameTime();
		Long last = complaints.get(key);
		if (last != null && now - last < 24000) {
			return;
		}
		complaints.put(key, now);
		town().ifPresent(t -> TownService.notify(serverLevel.getServer(), t, message));
	}

	public float hunger() {
		return hunger;
	}

	public void setHunger(float hunger) {
		this.hunger = Math.clamp(hunger, 0, Hunger.MAX);
	}

	/** Mange un aliment : la faim se comble, et ça se voit et s'entend. */
	/** Il vient de manger au restaurant, servi par le restaurateur. */
	public void dined(long now) {
		dinedAt = now;
	}

	/** Quand il a mangé au restaurant pour la dernière fois. */
	public long dinedAt() {
		return dinedAt;
	}

	public void eat(ItemStack food) {
		FoodProperties properties = food.get(DataComponents.FOOD);
		if (properties == null) {
			return;
		}
		String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(food.getItem()).toString();
		// Toujours la même chose nourrit moins.
		setHunger(Hunger.eat(hunger, diet.nutrition(id, properties.nutrition())));
		diet.eaten(id);
		if (level() instanceof ServerLevel served) {
			health.ate(TownService.isTainted(food), served.getGameTime(), new java.util.Random(getRandom().nextLong()));
		}
		act(Action.EAT, 20);
		satisfied("hungry");
		starvingTicks = 0;
		EntityCompat.swing(this, InteractionHand.MAIN_HAND);
		playSound(SoundEvents.GENERIC_EAT.value(), 0.6f, 0.9f + getRandom().nextFloat() * 0.2f);
		if (level() instanceof ServerLevel serverLevel) {
			serverLevel.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, food.getItem()), getX(), getEyeY() - 0.2,
					getZ(), 6, 0.15, 0.1, 0.15, 0.05);
		}
	}

	@Override
	public void aiStep() {
		super.aiStep();
		// Un marchand de caravane (MC-80) : la caravane le place ; il n'a ni ville ni besoins en route.
		if (traveler || !(level() instanceof ServerLevel serverLevel)) {
			return;
		}
		// Endormi hors de l'heure (rechargé au matin dans son lit) ou qu'un autre but fait marcher : il
		// se lève, au lieu d'avancer allongé.
		if (isSleeping() && (!getNavigation().isDone() || !SleepInBedGoal.bedtime(this) && !bedridden())) {
			stopSleeping();
		}
		doors.tick();
		unjam();
		if (speechTicks > 0 && --speechTicks == 0) {
			entityData.set(SPEECH, Optional.empty());
		}
		if (actionTicks > 0 && --actionTicks == 0) {
			entityData.set(ACTION, Action.NONE.ordinal());
		}
		if (tickCount % 20 != 0) {
			return;
		}
		if (!dropped.isEmpty()) {
			pickUpDropped(serverLevel);
		}
		if (tickCount % SYNC_INTERVAL == 0 && !syncWithTown(serverLevel)) {
			return;
		}
		if (resident.isEmpty()) {
			// Un vagabond (venu d'un œuf, ou d'une ville disparue) : il n'a pas faim de nos règles.
			return;
		}
		drill();
		if (tickCount % 100 == 0) {
			sickness(serverLevel);
			updateMood(serverLevel);
		}
		// Un enfant mange deux fois moins.
		setHunger(Hunger.decay(hunger, isChild() ? 10 : 20));
		if (hunger <= 0) {
			starve(serverLevel);
		} else {
			starvingTicks = 0;
			if (hunger >= Hunger.WELL_FED && tickCount % 100 == 0 && getHealth() < getMaxHealth()) {
				heal(1);
			}
		}
	}

	/** Ce qui ne va pas chez lui, en bits, pour l'icône au-dessus de sa tête. */
	public static final class Trouble {
		public static final int HUNGRY = 1;
		public static final int HOMELESS = 2;
		public static final int UNHAPPY = 4;
		public static final int HURT = 8;
		public static final int SICK = 16;

		private Trouble() {
		}
	}

	/** Ce que fait le charpentier : d'abord les ouvrages de bois que réclament les bâtisseurs. */
	private java.util.List<CraftGoal.Craft> carpentry() {
		java.util.List<CraftGoal.Craft> crafts = new java.util.ArrayList<>();
		if (level() instanceof ServerLevel serverLevel) {
			town().ifPresent(t -> t.residents().keySet().forEach(id -> {
				if (serverLevel.getEntity(id) instanceof CitizenEntity other) {
					other.wanted().flatMap(Crafts::woodwork).ifPresent(crafts::add);
				}
			}));
			// Le mobilier qui manque aux chantiers (coffres, tonneaux, bibliothèques…).
			town().ifPresent(t -> missingMaterials(serverLevel, t).forEach(m -> Crafts.furniture(m).ifPresent(crafts::add)));
		}
		crafts.addAll(Crafts.CARPENTER);
		return crafts;
	}

	/**
	 * Ce que fait l'alchimiste (avec fmab) : d'abord transmuter le surplus des réserves en ce qui manque
	 * aux chantiers, puis ses ouvrages courants.
	 */
	private java.util.List<CraftGoal.Craft> alchemy() {
		java.util.List<CraftGoal.Craft> crafts = new java.util.ArrayList<>();
		if (level() instanceof ServerLevel serverLevel) {
			town().ifPresent(t -> crafts.addAll(Alchemy.transmutations(serverLevel, t, missingMaterials(serverLevel, t))));
		}
		crafts.addAll(Alchemy.alchemist());
		return crafts;
	}

	/** Ce que fait le maçon : d'abord la pierre ouvragée qui manque aux chantiers, puis ses ouvrages courants. */
	private java.util.List<CraftGoal.Craft> masonry() {
		java.util.List<CraftGoal.Craft> crafts = new java.util.ArrayList<>();
		if (level() instanceof ServerLevel serverLevel) {
			town().ifPresent(t -> missingMaterials(serverLevel, t).forEach(m -> Crafts.stonework(m).ifPresent(crafts::add)));
		}
		crafts.addAll(Crafts.MASON);
		return crafts;
	}

	/** Sa ville est attaquée (un raid) ou a sonné l'alerte (la cloche). */
	public boolean alarmed() {
		return town().filter(t -> Raids.underAttack(t.id()) || t.chronicle().alarmed(level().getGameTime()))
				.isPresent();
	}

	/** Son métier, côté client : son rang, ou -1. */
	public int jobIndex() {
		return entityData.get(JOB);
	}

	/** Son humeur, de 0 à 10. */
	public int mood() {
		return entityData.get(MOOD);
	}

	/** Son humeur et ce qui l'explique, au dernier calcul (côté serveur). */
	public Happiness.Mood moodDetail() {
		return mood;
	}

	public Diet diet() {
		return diet;
	}

	public int trouble() {
		return entityData.get(TROUBLE);
	}

	/** A-t-il un besoin en souffrance dont la clé commence ainsi ? */
	/** Ce que tisse le tisserand : maître (MC-63), il fait aussi des tapis, et les teint. */
	private java.util.List<CraftGoal.Craft> weaving() {
		return masterCraftsman() ? Crafts.MASTER_WEAVER : Crafts.WEAVER;
	}

	/** Est-il un maître : son atelier est de niveau 4, et le bibliothécaire y a prêté un livre (MC-63) ? */
	public boolean masterCraftsman() {
		return resident.flatMap(Resident::job).flatMap(j -> town().filter(t -> com.ajustor.minecities.town.Mastery
				.active(t, j.workshop()))).isPresent();
	}

	/** Les matériaux qui lui manquent pour son chantier (ses plaintes « material:<objet> » récentes). */
	public java.util.List<net.minecraft.world.item.Item> missingMaterials() {
		long now = level().getGameTime();
		java.util.List<net.minecraft.world.item.Item> items = new java.util.ArrayList<>();
		for (java.util.Map.Entry<String, Need> e : needs.entrySet()) {
			if (e.getKey().startsWith("material:") && now - e.getValue().since() <= NEED_MEMORY) {
				net.minecraft.resources.Identifier id = net.minecraft.resources.Identifier.tryParse(
						e.getKey().substring("material:".length()));
				if (id != null) {
					net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).ifPresent(items::add);
				}
			}
		}
		return items;
	}

	/** Les matériaux que réclament les bâtisseurs de la ville. */
	public static java.util.List<net.minecraft.world.item.Item> missingMaterials(ServerLevel level, Town town) {
		java.util.List<net.minecraft.world.item.Item> items = new java.util.ArrayList<>();
		for (UUID id : town.residents().keySet()) {
			if (level.getEntity(id) instanceof CitizenEntity other) {
				other.missingMaterials().stream().filter(i -> !items.contains(i)).forEach(items::add);
			}
		}
		return items;
	}

	public boolean hasNeed(String prefix) {
		long now = level().getGameTime();
		return needs.entrySet().stream().anyMatch(e -> e.getKey().startsWith(prefix)
				&& now - e.getValue().since() <= NEED_MEMORY);
	}

	/** Recalcule son humeur, la dit à la ville, et s'en va s'il est au plus mal depuis un jour. */
	private void updateMood(ServerLevel level) {
		Optional<Town> town = town();
		if (town.isEmpty() || resident.isEmpty()) {
			return;
		}
		long now = level.getGameTime();
		Resident r = resident.get();
		boolean danger = alarmed() || !level.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(12, 4, 12),
				m -> m instanceof Enemy && m.isAlive()).isEmpty();
		Happiness.Factors factors = new Happiness.Factors(hunger, diet.meals().size(), diet.variety(),
				diet.hadDish(), Happiness.expectedVariety(town.get().tier().ordinal()), r.hasHome(), r.isChild(),
				r.job().isPresent(), hasNeed("tool"), r.spouse().isPresent(), getHealth() < getMaxHealth() / 2,
				town.get().chronicle().recentDeaths(now), danger, town.get().chronicle().rejoicing(now),
				town.get().workers(Job.LIBRARIAN) > 0, town.get().decreeMood(), town.get().monuments().size(),
				illness().orElse(null));
		java.util.List<Happiness.Factor> extra = new java.util.ArrayList<>(
				com.ajustor.minecities.town.Budget.mood(town.get(), getUUID(), r.isChild()));
		// La taverne a servi aujourd'hui : la ville est plus gaie (MC-58).
		if (town.get().chronicle().tavernOpen(now)) {
			extra.add(new Happiness.Factor("tavern", 1));
		}
		// Un repas au restaurant, servi par le restaurateur, réjouit un jour durant.
		if (now - dinedAt < RESTAURANT_MEMORY) {
			extra.add(new Happiness.Factor("restaurant", 1));
		}
		// Un souhait exaucé réjouit un jour durant.
		if (r.wishGranted() > now) {
			extra.add(new Happiness.Factor("wish_granted", 2));
		}
		// Un enfant en route réjouit un peu.
		if (r.pregnancy().isPresent()) {
			extra.add(new Happiness.Factor("pregnant", 1));
		}
		// Le logis (MC-64) : une belle maison réjouit ; s'y entasser, ou y dormir dans le noir, pèse.
		r.home().flatMap(town.get()::house).ifPresent(house -> {
			long occupants = town.get().residents().values().stream()
					.filter(o -> o.home().filter(house.plaque()::equals).isPresent()).count();
			BlockPos bed = r.bed().orElse(house.plaque()).above();
			int light = level.isLoaded(bed) ? level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, bed)
					: Happiness.DARK;
			extra.addAll(Happiness.home(town.get().buildingLevel(house.plaque()), occupants, house.beds().size(), light));
		});
		mood = Happiness.of(factors, extra);
		entityData.set(MOOD, mood.score());
		town.get().setMood(getUUID(), mood.score());
		int trouble = 0;
		if (hunger < Hunger.HUNGRY) {
			trouble |= Trouble.HUNGRY;
		}
		if (!r.hasHome()) {
			trouble |= Trouble.HOMELESS;
		}
		if (mood.score() <= Happiness.UNHAPPY) {
			trouble |= Trouble.UNHAPPY;
		}
		if (getHealth() < getMaxHealth() / 2) {
			trouble |= Trouble.HURT;
		}
		if (illness().isPresent()) {
			trouble |= Trouble.SICK;
		}
		entityData.set(TROUBLE, trouble);
		if (mood.score() <= Happiness.MISERABLE) {
			miserableTicks += 100;
			if (miserableTicks == 100) {
				say("miserable", Component.translatable("speech.minecities.miserable"));
			}
			if (miserableTicks >= 24000 && com.ajustor.minecities.McConfig.get().miserableCitizensLeave) {
				leaveTown(level, Component.translatable("message.minecities.citizen.left_unhappy", getName()));
			}
		} else {
			miserableTicks = 0;
		}
	}

	/** L'entraînement des défenseurs : plus de vie, une peau plus dure, des coups plus lourds. */
	private static final Identifier DRILL = Identifier.fromNamespaceAndPath("minecities", "drill");

	private void drill() {
		boolean defender = isDefender();
		AttributeInstance health = getAttribute(Attributes.MAX_HEALTH);
		boolean recruit = defender && health != null && !health.hasModifier(DRILL);
		drill(Attributes.MAX_HEALTH, defender, 20);
		if (recruit) {
			// Une recrue prend son poste en pleine forme.
			setHealth(getMaxHealth());
		}
		drill(Attributes.ARMOR, defender, 6);
		drill(Attributes.ATTACK_DAMAGE, defender, 2);
		if (getHealth() > getMaxHealth()) {
			setHealth(getMaxHealth());
		}
	}

	private void drill(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
			boolean on, double amount) {
		AttributeInstance instance = getAttribute(attribute);
		if (instance == null || instance.hasModifier(DRILL) == on) {
			return;
		}
		if (on) {
			instance.addPermanentModifier(new AttributeModifier(DRILL, amount, AttributeModifier.Operation.ADD_VALUE));
		} else {
			instance.removeModifier(DRILL);
		}
	}

	private void starve(ServerLevel level) {
		starvingTicks += 20;
		addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 0, false, false));
		// Comme un joueur, il dépérit : un cœur toutes les {@link Hunger#STARVATION_DAMAGE_INTERVAL} ticks,
		// jusqu'à en mourir si personne ne le nourrit.
		if (starvingTicks % Hunger.STARVATION_DAMAGE_INTERVAL == 0) {
			hurtServer(level, damageSources().starve(), 2);
		}
	}

	/**
	 * Relit ce que la ville sait de lui. Sans ville (un œuf), il rejoint celle où il se trouve. Si sa
	 * ville a disparu ou l'a oublié, il s'en va. Renvoie faux s'il est parti.
	 */
	private boolean syncWithTown(ServerLevel level) {
		Towns towns = Towns.get(level.getServer());
		if (townId == null) {
			Optional<Town> here = towns.at(level.dimension(), blockPosition());
			if (here.isEmpty()) {
				return true;
			}
			Town town = here.get();
			Gender gender = hasCustomName() ? Names.genderOf(getCustomName().getString())
					: Gender.random(getRandom()::nextInt);
			String name = hasCustomName() ? getCustomName().getString()
					: Names.citizen(gender, getRandom()::nextInt);
			joinTown(town, name, gender);
			town.welcome(getUUID(), name, gender, level.getGameTime());
			towns.changed();
			TownService.notify(level.getServer(), town,
					Component.translatable("message.minecities.citizen.arrived", name, town.name()));
		}
		Optional<Town> town = towns.byId(townId);
		if (town.isEmpty() && towns.unreadable(townId)) {
			// Sa ville est dans la sauvegarde, mais illisible : il attend qu'on la répare, sans partir.
			resident = Optional.empty();
			return true;
		}
		Optional<Resident> record = town.flatMap(t -> t.resident(getUUID()));
		if (record.isEmpty()) {
			leaveTown(level, null);
			return false;
		}
		resident = record;
		entityData.set(JOB, record.get().job().map(j -> j.job().ordinal()).orElse(-1));
		syncPregnancy(record.get());
		setGender(record.get().gender());
		setHomeTo(town.get().hall(), town.get().radius());
		return true;
	}

	/** Quitte la ville pour de bon (et le monde avec elle), en prévenant le maire si on le lui dit. */
	public void leaveTown(ServerLevel level, Component message) {
		if (townId != null && message != null) {
			TownService.farewell(level, townId, getUUID(), message);
		}
		level.sendParticles(ParticleTypes.POOF, getX(), getY() + 1, getZ(), 12, 0.3, 0.6, 0.3, 0.02);
		doors.closeAll();
		handOver(level);
		discard();
	}

	/**
	 * Ce qu'il porte (ses poches, l'outil et l'armure de la ville) n'en part pas avec lui : il le rend au
	 * grenier, ou le laisse là où il était si la ville n'est plus (ou que le grenier est plein).
	 */
	private void handOver(ServerLevel level) {
		java.util.List<ItemStack> all = new java.util.ArrayList<>();
		for (ItemStack stack : inventory) {
			if (!stack.isEmpty()) {
				all.add(stack.copy());
			}
		}
		inventory.clear();
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			ItemStack worn = getItemBySlot(slot);
			if (!worn.isEmpty()) {
				all.add(worn.copy());
				setItemSlot(slot, ItemStack.EMPTY);
			}
		}
		Optional<com.ajustor.minecities.block.TownHallBlockEntity> granary = town()
				.flatMap(t -> TownService.granary(level, t));
		for (ItemStack stack : all) {
			ItemStack rest = granary.map(g -> com.ajustor.minecities.town.Stock.insert(g, stack)).orElse(stack);
			if (!rest.isEmpty()) {
				spawnAtLocation(level, rest);
			}
		}
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (level() instanceof ServerLevel serverLevel) {
			inventory.forEach(stack -> spawnAtLocation(serverLevel, stack));
			inventory.clear();
			if (townId != null) {
				// Une mort pèse sur toute la ville pendant un jour.
				town().ifPresent(t -> t.chronicle().death(serverLevel.getGameTime()));
				TownService.farewell(serverLevel, townId, getUUID(),
						Component.translatable("message.minecities.citizen.died", getName()));
			}
		}
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		// Un objet de Hearthborn (bouquet, bague…) : c'est à lui d'agir.
		if (com.ajustor.minecities.compat.HearthbornCompat.isHearthbornItem(stack)) {
			return InteractionResult.PASS;
		}
		if (stack.is(com.ajustor.minecities.registry.McItems.COAT) && !wearsCoat()) {
			if (!level().isClientSide()) {
				wear(stack.split(1));
				say("coat", Component.translatable("speech.minecities.coat"));
			}
			return InteractionResult.SUCCESS;
		}
		// Ce qu'il souhaitait passe avant le repas (un gâteau souhaité n'est pas mangé sur-le-champ).
		if (level() instanceof ServerLevel serverLevel
				&& com.ajustor.minecities.town.Wishes.grant(serverLevel, this, player, stack)) {
			befriend(player, com.ajustor.minecities.compat.HearthbornCompat.WISH_AFFINITY);
			return InteractionResult.SUCCESS;
		}
		if ((TownService.isFood(stack) || TownService.isTainted(stack)) && hunger < Hunger.MAX) {
			if (!level().isClientSide()) {
				if (TownService.isFood(stack) && hunger < Hunger.HUNGRY) {
					befriend(player, com.ajustor.minecities.compat.HearthbornCompat.FOOD_AFFINITY);
				}
				eat(stack.copyWithCount(1));
				stack.consume(1, player);
			}
			return InteractionResult.SUCCESS;
		}
		if (player instanceof ServerPlayer serverPlayer && hand == InteractionHand.MAIN_HAND) {
			describe(serverPlayer);
		}
		return InteractionResult.SUCCESS;
	}

	/**
	 * Un joueur lui fait du bien : avec Hearthborn, leur affinité monte (elle ouvre la fréquentation, puis le mariage).
	 * Sans Hearthborn, elle ne sert à rien : on ne la tient pas.
	 */
	private void befriend(Player player, int amount) {
		if (com.ajustor.minecities.compat.HearthbornCompat.loaded() && !level().isClientSide()) {
			town().ifPresent(t -> {
				t.addAffinity(getUUID(), player.getUUID(), amount);
				com.ajustor.minecities.town.Towns.get(((ServerLevel) level()).getServer()).changed();
			});
		}
	}

	private void describe(ServerPlayer player) {
		Component home = resident.flatMap(Resident::home)
				.<Component>map(p -> Component.translatable("citizen.minecities.home", p.toShortString()))
				.orElse(Component.translatable("citizen.minecities.homeless"));
		Component town = town().<Component>map(t -> Component.literal(t.name()))
				.orElse(Component.translatable("citizen.minecities.no_town"));
		Component job = job().<Component>map(j -> Component.translatable(j.job().translationKey()))
				.orElse(Component.translatable("citizen.minecities.jobless"));
		Component who = Component.empty().append(getName()).append(" " + gender().symbol());
		player.sendSystemMessage(Component.translatable("citizen.minecities.status", who, town, job,
				Component.translatable(Hunger.state(hunger).translationKey()), home).withStyle(ChatFormatting.AQUA));
		// Son humeur, et ce qui la fait.
		MutableComponent why = Component.empty();
		for (Happiness.Factor factor : mood.factors()) {
			if (!why.getSiblings().isEmpty()) {
				why.append(", ");
			}
			why.append(Component.translatable(factor.translationKey()).withStyle(factor.delta() > 0
					? ChatFormatting.GREEN : ChatFormatting.RED));
		}
		player.sendSystemMessage(Component.translatable("citizen.minecities.mood", mood(), why)
				.withStyle(ChatFormatting.AQUA));
		// Avec Hearthborn : où en est son affinité avec ce joueur.
		if (com.ajustor.minecities.compat.HearthbornCompat.loaded() && !isChild()) {
			town().ifPresent(t -> player.sendSystemMessage(Component.translatable("citizen.minecities.affinity",
					t.affinity(getUUID(), player.getUUID())).withStyle(ChatFormatting.LIGHT_PURPLE)));
		}
		// Son souhait du moment.
		town().flatMap(t -> t.resident(getUUID())).flatMap(Resident::wish)
				.flatMap(com.ajustor.minecities.town.Wishes::item).ifPresent(item ->
				player.sendSystemMessage(Component.translatable("citizen.minecities.wish",
						new ItemStack(item).getHoverName()).withStyle(ChatFormatting.GOLD)));
		// Un enfant en route : dans combien de jours il naît.
		town().flatMap(t -> t.resident(getUUID())).flatMap(Resident::pregnancy).ifPresent(p -> {
			int days = com.ajustor.minecities.town.Families.daysLeft(p.due(), level().getOverworldClockTime());
			player.sendSystemMessage((days > 0 ? Component.translatable("citizen.minecities.pregnant", days)
					: Component.translatable("citizen.minecities.pregnant.soon")).withStyle(ChatFormatting.LIGHT_PURPLE));
		});
		illness().ifPresent(d -> player.sendSystemMessage(Component.translatable(health.treated()
						? "citizen.minecities.ill.treated" : "citizen.minecities.ill",
				Component.translatable(d.translationKey()),
				Math.max(1, (health.until() - level().getGameTime()) / 1200)).withStyle(ChatFormatting.LIGHT_PURPLE)));
		// Ce qui lui manque encore, il le redit à qui vient le voir.
		long now = level().getGameTime();
		needs.values().removeIf(n -> now - n.since() > NEED_MEMORY);
		Component last = null;
		for (Need need : needs.values()) {
			player.sendSystemMessage(Component.translatable("chat.minecities.say", getName(), need.line())
					.withStyle(ChatFormatting.YELLOW));
			last = need.line();
		}
		if (last != null) {
			entityData.set(SPEECH, Optional.of(last));
			speechTicks = SPEECH_TICKS;
		}
	}

	/** Un besoin qu'il a exprimé, et quand il l'a redit pour la dernière fois. */
	private record Need(Component line, long since) {
	}

	/**
	 * Un besoin pas encore satisfait (un outil, un matériau, à manger) : il le dit, et il s'en
	 * souvient pour le redire à qui viendra le voir. Un besoin qu'il ne redit plus depuis plus d'une
	 * minute est tenu pour satisfait.
	 */
	public void need(String key, Component line) {
		if (level() instanceof ServerLevel serverLevel) {
			needs.put(key, new Need(line, serverLevel.getGameTime()));
		}
		say(key, line);
	}

	/** Le dernier besoin qu'il a exprimé et qui n'est pas encore satisfait. */
	public Optional<Component> lastNeed() {
		long now = level().getGameTime();
		return needs.values().stream().filter(n -> now - n.since() <= NEED_MEMORY)
				.max(java.util.Comparator.comparingLong(Need::since)).map(Need::line);
	}

	/** Ce besoin-là est satisfait. */
	public void satisfied(String key) {
		needs.remove(key);
	}

	public Optional<BlockPos> bed() {
		return resident.flatMap(Resident::bed);
	}

	@Override
	public boolean removeWhenFarAway(double distSqr) {
		return false;
	}

	/** Un citoyen ne prend pas les portails : sa ville ne le retrouverait plus dans l'autre dimension. */
	@Override
	public boolean canUsePortal(boolean allowPassengers) {
		return false;
	}

	// Santé (MC-12)

	public Health health() {
		return health;
	}

	/** La maladie dont il a les symptômes. */
	public Optional<Disease> illness() {
		return health.symptoms(level().getGameTime());
	}

	/** Gardé au lit par sa maladie. */
	public boolean bedridden() {
		return illness().filter(Disease::bedridden).isPresent();
	}

	/** Porte-t-il un manteau ? */
	public boolean wearsCoat() {
		return getItemBySlot(EquipmentSlot.CHEST).is(com.ajustor.minecities.registry.McItems.COAT);
	}

	/** Il enfile ce manteau. */
	public void wear(ItemStack coat) {
		setItemSlot(EquipmentSlot.CHEST, coat);
		setDropChance(EquipmentSlot.CHEST, 2.0f);
	}

	/** Il attrape cette maladie (s'il n'en a pas déjà une, et n'en est pas protégé). */
	public boolean infect(Disease disease) {
		return health.contract(disease, level().getGameTime());
	}

	/** Le médecin le soigne. */
	public boolean treat() {
		boolean treated = health.treat(level().getGameTime());
		if (treated) {
			updateSickness();
		}
		return treated;
	}

	private static final Identifier SICK = Identifier.fromNamespaceAndPath("minecities", "sick");

	/**
	 * Toutes les cinq secondes : il guérit à l'échéance ; sous la pluie sans manteau, il peut prendre
	 * froid ; malade, il peut le passer à ses voisins ; il traîne le pas.
	 */
	private void sickness(ServerLevel level) {
		long now = level.getGameTime();
		java.util.random.RandomGenerator random = new java.util.Random(getRandom().nextLong());
		health.tick(now).ifPresent(cured -> say("recovered", Component.translatable("speech.minecities.recovered",
				Component.translatable(cured.translationKey()))));
		health.exposed(level.isRainingAt(blockPosition().above()), wearsCoat(), now, random);
		Optional<Disease> symptoms = health.symptoms(now);
		if (symptoms.isPresent()) {
			for (CitizenEntity other : level.getEntitiesOfClass(CitizenEntity.class, getBoundingBox().inflate(4),
					c -> c != this && c.isAlive())) {
				other.health.caught(symptoms.get(), now, random);
			}
			if (symptoms.get().bedridden() && !isSleeping()) {
				say("sick", Component.translatable("speech.minecities.sick." + symptoms.get().serializedName()));
			}
		}
		updateSickness();
	}

	/** Malade, il marche plus lentement (un quart de moins). */
	private void updateSickness() {
		AttributeInstance speed = getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed == null) {
			return;
		}
		boolean slowed = health.symptoms(level().getGameTime()).isPresent() && !health.treated();
		if (speed.hasModifier(SICK) != slowed) {
			if (slowed) {
				speed.addPermanentModifier(new AttributeModifier(SICK, -0.25,
						AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
			} else {
				speed.removeModifier(SICK);
			}
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		if (townId != null) {
			output.store("town", UUIDUtil.CODEC, townId);
		}
		output.putFloat("hunger", hunger);
		output.putInt("starving", starvingTicks);
		output.putInt("variant", variant());
		output.putBoolean("child", isChild());
		output.putBoolean("female", isFemale());
		output.store("diet", com.mojang.serialization.Codec.STRING.listOf(), diet.meals());
		output.putLong("dined", dinedAt);
		output.putInt("miserable", miserableTicks);
		output.putInt("mood", mood());
		output.store("health", Health.CODEC, health);
		ContainerHelper.saveAllItems(output.child("inventory"), inventory);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		townId = input.read("town", UUIDUtil.CODEC).orElse(null);
		hunger = input.getFloatOr("hunger", Hunger.SATED);
		starvingTicks = input.getIntOr("starving", 0);
		setVariant(input.getIntOr("variant", 0));
		setChild(input.getBooleanOr("child", false));
		// D'avant les genres : la ville le dira au prochain relevé ; d'ici là, le prénom.
		entityData.set(FEMALE, input.getBooleanOr("female",
				hasCustomName() && Names.genderOf(getCustomName().getString()).isFemale()));
		diet = new Diet(input.read("diet", com.mojang.serialization.Codec.STRING.listOf()).orElse(java.util.List.of()));
		dinedAt = input.getLongOr("dined", -RESTAURANT_MEMORY);
		miserableTicks = input.getIntOr("miserable", 0);
		entityData.set(MOOD, input.getIntOr("mood", Happiness.BASE));
		health = input.read("health", Health.CODEC).orElseGet(Health::new);
		inventory.clear();
		ContainerHelper.loadAllItems(input.childOrEmpty("inventory"), inventory);
	}
}
