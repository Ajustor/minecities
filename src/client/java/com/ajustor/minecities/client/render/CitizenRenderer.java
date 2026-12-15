package com.ajustor.minecities.client.render;

import com.ajustor.minecities.MineCities;
import com.ajustor.minecities.citizen.Action;
import com.ajustor.minecities.citizen.CitizenEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

/**
 * Les citoyens, sur le squelette du joueur (avec sa surcouche), dans l'une de leurs tenues, avec le
 * geste de ce qu'ils font ({@link CitizenModel}) ; les enfants sont plus petits (attribut d'échelle).
 * Les femmes ont leur modèle (bras fins, cheveux longs, jupe) et leurs tenues.
 *
 * <p>Un {@link MobRenderer} plutôt qu'un {@code HumanoidMobRenderer} : celui-ci remet son unique modèle
 * à chaque image, quand il faut ici choisir entre celui des hommes et celui des femmes.
 */
public class CitizenRenderer extends MobRenderer<CitizenEntity, CitizenRenderer.State, CitizenModel> {
	private static final Identifier[] TEXTURES = new Identifier[CitizenEntity.VARIANTS];
	private static final Identifier[] FEMALE_TEXTURES = new Identifier[CitizenEntity.VARIANTS];

	static {
		for (int i = 0; i < TEXTURES.length; i++) {
			TEXTURES[i] = MineCities.id("textures/entity/citizen/citizen_" + i + ".png");
			FEMALE_TEXTURES[i] = MineCities.id("textures/entity/citizen/citizen_female_" + i + ".png");
		}
	}

	/** La poitrine des femmes de la ville, sans Hearthborn : celle de son apparence par défaut. */
	private static final float FEMALE_CHEST = 0.5f;

	/** La peau de la ville d'une femme de cette tenue (sa jupe, aussi sous Hearthborn). */
	static Identifier femaleTexture(int variant) {
		return FEMALE_TEXTURES[Math.floorMod(variant, FEMALE_TEXTURES.length)];
	}

	private final CitizenModel maleModel;
	private final CitizenModel femaleModel;
	/** Sous le skin génétique de Hearthborn, s'il est installé. */
	private final CitizenModel geneticMale;
	private final CitizenModel geneticFemale;

	public static class State extends HumanoidRenderState {
		public int variant;
		public Action action = Action.NONE;
		/** Son métier (rang dans {@link com.ajustor.minecities.town.Job}), ou -1 : son couvre-chef. */
		public int job = -1;
		/** Enceinte, et où en est sa grossesse (0 à 1) : son ventre s'arrondit. */
		public boolean pregnant;
		public float pregnancy;
		/** Une femme : son modèle et ses tenues. */
		public boolean female;
		/** Le skin génétique de Hearthborn, s'il en a un : il remplace les peaux de la ville. */
		public Identifier genetic;
		/** Le volume de sa poitrine, de 0 (aucune) à 1 : une femme de la ville, ou l'apparence de Hearthborn. */
		public float chest;
	}

	public CitizenRenderer(EntityRendererProvider.Context context) {
		super(context, new CitizenModel(CitizenModel.male().bakeRoot()), 0.5f);
		maleModel = model;
		femaleModel = new CitizenModel(CitizenModel.female().bakeRoot(), true);
		geneticMale = new CitizenModel(CitizenModel.genetic(false).bakeRoot());
		geneticFemale = new CitizenModel(CitizenModel.genetic(true).bakeRoot(), true);
		// Ce que fait HumanoidMobRenderer : ce qu'il porte sur la tête (une citrouille), l'outil en main.
		addLayer(new net.minecraft.client.renderer.entity.layers.CustomHeadLayer<>(this, context.getModelSet(),
				context.getPlayerSkinRenderCache()));
		addLayer(new ItemInHandLayer<>(this));
		// L'armure ou le manteau qu'il porte, puis le couvre-chef de son métier. Un CitizenModel, comme le
		// couvre-chef : ils jouent ses gestes (manger, couper, soigner…) au lieu de rester en marche simple.
		addLayer(new HumanoidArmorLayer<>(this, ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(),
				part -> new CitizenModel(part)), context.getEquipmentRenderer()));
		// Avec Hearthborn, la jupe d'une citoyenne (son skin génétique n'en a pas), sous le couvre-chef.
		addLayer(new CitizenSkirtLayer(this));
		addLayer(new CitizenHatLayer(this));
		// Avec Hearthborn : sa coupe en 3D, sous le couvre-chef.
		com.ajustor.minecities.compat.HearthbornClientCompat.addLayer(this);
	}

	/** La couche de Hearthborn (coupe en 3D, accessoire, oreilles de race), ajoutée par la compatibilité. */
	public void addHearthbornLayer(net.minecraft.client.renderer.entity.layers.RenderLayer<State, CitizenModel> layer) {
		addLayer(layer);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(CitizenEntity entity, State state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		HumanoidMobRenderer.extractHumanoidRenderState(entity, state, partialTicks, itemModelResolver);
		state.female = entity.isFemale();
		state.variant = entity.variant();
		state.action = entity.action();
		state.job = entity.jobIndex();
		state.pregnant = entity.isPregnant();
		state.pregnancy = entity.pregnancy();
		// Avec Hearthborn : son skin génétique, et une grossesse avec un joueur (que la ville ne mène pas).
		state.genetic = com.ajustor.minecities.compat.HearthbornClientCompat.skin(entity).orElse(null);
		// Sa poitrine : celle de son apparence sous Hearthborn (quel que soit le sexe), sinon celle des femmes de la ville.
		state.chest = state.genetic != null ? com.ajustor.minecities.compat.HearthbornClientCompat.chest(entity)
				: state.female ? FEMALE_CHEST : 0;
		// Sa coupe en 3D, sur son skin génétique seulement ; le couvre-chef de son métier cache les cheveux de la tête.
		com.ajustor.minecities.compat.HearthbornClientCompat.extract(entity, state, state.job >= 0);
		float carried = com.ajustor.minecities.compat.HearthbornClientCompat.pregnancy(entity);
		if (carried > 0) {
			state.pregnant = true;
			state.pregnancy = Math.max(state.pregnancy, carried);
		}
	}

	@Override
	public void submit(State state, com.mojang.blaze3d.vertex.PoseStack poseStack,
			net.minecraft.client.renderer.SubmitNodeCollector collector,
			net.minecraft.client.renderer.state.level.CameraRenderState camera) {
		model = state.genetic != null ? state.female ? geneticFemale : geneticMale
				: state.female ? femaleModel : maleModel;
		super.submit(state, poseStack, collector, camera);
	}

	/** À terre (MC-80) : couché sur le flanc, comme un mob qui tombe. */
	@Override
	protected void setupRotations(State state, com.mojang.blaze3d.vertex.PoseStack poseStack, float bodyRot,
			float scale) {
		super.setupRotations(state, poseStack, bodyRot, scale);
		if (state.action == Action.DOWN) {
			poseStack.translate(0, 0.15, 0);
			poseStack.mulPose(new org.joml.Matrix4f().rotationZ((float) Math.toRadians(90)));
		}
	}

	@Override
	protected boolean shouldShowName(CitizenEntity entity, double distanceSqr) {
		return entity.speech().isPresent() && distanceSqr < 32 * 32
				|| entity.trouble() != 0 && distanceSqr < 16 * 16 || super.shouldShowName(entity, distanceSqr);
	}

	/**
	 * Au-dessus de sa tête : ce qu'il dit ; sinon, s'il va mal, de quoi il souffre (faim, sans logis,
	 * malheureux, blessé) ; son nom quand on le regarde.
	 */
	@Override
	protected Component getNameTag(CitizenEntity entity) {
		if (entity.speech().isPresent()) {
			return Component.literal("« ").append(entity.speech().get()).append(" »").withStyle(ChatFormatting.WHITE);
		}
		Component name = super.getNameTag(entity);
		int trouble = entity.trouble();
		if (trouble == 0) {
			return name;
		}
		MutableComponent icons = Component.empty();
		for (int bit : new int[]{CitizenEntity.Trouble.HUNGRY, CitizenEntity.Trouble.HOMELESS,
				CitizenEntity.Trouble.UNHAPPY, CitizenEntity.Trouble.HURT, CitizenEntity.Trouble.SICK}) {
			if ((trouble & bit) != 0) {
				if (!icons.getSiblings().isEmpty()) {
					icons.append(" ");
				}
				icons.append(Component.translatable("hud.minecities.trouble." + bit).withStyle(ChatFormatting.RED));
			}
		}
		boolean looked = Minecraft.getInstance().crosshairPickEntity == entity;
		return looked && name != null ? Component.empty().append(name).append(" ").append(icons) : icons;
	}

	@Override
	public Identifier getTextureLocation(State state) {
		if (state.genetic != null) {
			return state.genetic;
		}
		Identifier[] textures = state.female ? FEMALE_TEXTURES : TEXTURES;
		return textures[Math.floorMod(state.variant, textures.length)];
	}
}
