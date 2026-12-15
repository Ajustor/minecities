package com.ajustor.minecities.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/**
 * Le citoyen, sur le squelette du joueur, avec un geste par action : par-dessus l'animation
 * ordinaire (marche, regard), les bras et la tête jouent ce qu'il fait.
 */
public class CitizenModel extends HumanoidModel<CitizenRenderer.State> {
	/** Le ventre d'une future mère, enfant du corps (il en suit les gestes) ; absent des autres couches. */
	private final ModelPart belly;
	/** Les cheveux longs et la jupe d'une femme, enfants du corps ; absents chez les hommes. */
	private final ModelPart hair;
	private final ModelPart skirt;
	/** La poitrine, enfant du corps : chez une femme de la ville, ou selon l'apparence de Hearthborn. */
	private final ModelPart chest;
	/** Les bras fins (3 pixels) d'une femme : la main est un demi-pixel plus près du corps. */
	private final boolean slim;

	public CitizenModel(ModelPart root) {
		this(root, false);
	}

	public CitizenModel(ModelPart root, boolean slim) {
		super(root);
		this.slim = slim;
		belly = body.hasChild("belly") ? body.getChild("belly") : null;
		hair = body.hasChild("long_hair") ? body.getChild("long_hair") : null;
		skirt = body.hasChild("skirt") ? body.getChild("skirt") : null;
		chest = body.hasChild("chest") ? body.getChild("chest") : null;
	}

	/** Un homme : le squelette du joueur aux bras larges, peau de 64 x 64. */
	public static LayerDefinition male() {
		return LayerDefinition.create(withBelly(PlayerModel.createMesh(CubeDeformation.NONE, false)), 64, 64);
	}

	/**
	 * Une femme : le squelette du joueur aux bras fins (comme Alex), des cheveux qui tombent dans le dos
	 * et une jupe évasée jusqu'aux genoux. La peau fait 128 x 64 : à gauche, une peau de joueur aux
	 * bras fins ; à droite (u ≥ 64), les cheveux et la jupe (voir tools/textures/generate.py).
	 */
	public static LayerDefinition female() {
		MeshDefinition mesh = withChest(withBelly(PlayerModel.createMesh(CubeDeformation.NONE, true)));
		PartDefinition body = mesh.getRoot().getChild("body");
		// Les cheveux : un pan de 8 x 7, derrière la nuque et le haut du dos (le dos est à z = 2).
		body.addOrReplaceChild("long_hair", CubeListBuilder.create().texOffs(64, 0)
				.addBox(-4, 0, 2, 8, 7, 2), PartPose.offset(0, 0.2f, 0.35f));
		skirt(body);
		return LayerDefinition.create(mesh, 128, 64);
	}

	/** La jupe : un haut ajusté à la taille, puis un bas plus large qui s'arrête aux genoux (peau de 128 x 64, u ≥ 64). */
	private static void skirt(PartDefinition body) {
		body.addOrReplaceChild("skirt", CubeListBuilder.create()
				.texOffs(64, 16).addBox(-4, 10, -2, 8, 5, 4, new CubeDeformation(0.4f))
				.texOffs(64, 32).addBox(-4, 14, -2, 8, 4, 4, new CubeDeformation(1.0f)), PartPose.ZERO);
	}

	/**
	 * Rien que la jupe (le squelette sans cubes, comme le couvre-chef) : par-dessus le skin génétique de Hearthborn,
	 * peinte avec la peau de la ville de sa tenue ({@link CitizenSkirtLayer}).
	 */
	public static LayerDefinition skirtOnly() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.ZERO);
		head.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
		for (String limb : new String[]{"right_arm", "left_arm", "right_leg", "left_leg"}) {
			root.addOrReplaceChild(limb, CubeListBuilder.create(), PartPose.ZERO);
		}
		skirt(root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.ZERO));
		return LayerDefinition.create(mesh, 128, 64);
	}

	/**
	 * La poitrine, comme celle de Hearthborn : un cube devant le haut du torse, peint avec le devant du torse (la
	 * tenue suit). Son volume se règle à chaque image ({@link #setupAnim}).
	 */
	private static MeshDefinition withChest(MeshDefinition mesh) {
		mesh.getRoot().getChild("body").addOrReplaceChild("chest", CubeListBuilder.create().texOffs(18, 20)
				.addBox(-4, 0, -2, 8, 4, 2), PartPose.offsetAndRotation(0, 1.6f, -0.4f, -0.3f, 0, 0));
		return mesh;
	}

	@Override
	public void translateToHand(HumanoidRenderState state, HumanoidArm arm, PoseStack poseStack) {
		if (!slim) {
			super.translateToHand(state, arm, poseStack);
			return;
		}
		// Comme le joueur aux bras fins : l'objet tenu suit la main, un demi-pixel plus près du corps.
		ModelPart part = getArm(arm);
		float shift = 0.5f * (arm == HumanoidArm.RIGHT ? 1 : -1);
		part.x += shift;
		part.translateAndRotate(poseStack);
		part.x -= shift;
	}

	/**
	 * Ajoute le ventre au corps, caché tant qu'elle n'est pas enceinte : un dôme en gradins, des couches
	 * d'un pixel de plus en plus petites vers l'avant (6 x 6, puis 6 x 4 et 4 x 6 en croix, 4 x 4, et
	 * 2 x 2 à la pointe), un peu sous la taille. Son pivot est contre le devant du corps : il s'arrondit
	 * vers l'avant. Toutes les couches prennent la même case de la peau, d'une seule couleur (le devant
	 * de la tenue, peint par tools/textures/generate.py en (24, 0), une place libre des peaux de joueur) :
	 * pas de motif coupé sur les bords.
	 */
	public static MeshDefinition withBelly(MeshDefinition mesh) {
		return withBelly(mesh, 24, 0);
	}

	private static MeshDefinition withBelly(MeshDefinition mesh, int u, int v) {
		mesh.getRoot().getChild("body").addOrReplaceChild("belly", CubeListBuilder.create()
				.texOffs(u, v).addBox(-3, -3, -1, 6, 6, 1)
				.texOffs(u, v).addBox(-3, -2, -2, 6, 4, 1)
				.texOffs(u, v).addBox(-2, -3, -2, 4, 6, 1)
				.texOffs(u, v).addBox(-2, -2, -3, 4, 4, 1)
				.texOffs(u, v).addBox(-1, -1, -4, 2, 2, 1), PartPose.offset(0, 8, -2));
		return mesh;
	}

	/**
	 * Le citoyen sous le skin génétique de Hearthborn (une peau de joueur 64 x 64) : le squelette du joueur, bras
	 * fins pour une femme, sans les cheveux longs ni la jupe des peaux de la ville (la coupe est celle de Hearthborn,
	 * en 3D ; la jupe, une couche à part). Le ventre et la poitrine prennent le devant du torse, comme ceux de
	 * Hearthborn.
	 */
	public static LayerDefinition genetic(boolean slim) {
		return LayerDefinition.create(withChest(withBelly(PlayerModel.createMesh(CubeDeformation.NONE, slim), 18, 24)),
				64, 64);
	}

	@Override
	public void setupAnim(CitizenRenderer.State state) {
		super.setupAnim(state);
		if (belly != null) {
			// Caché sous une cuirasse ou un manteau, qu'il traverserait.
			belly.visible = state.pregnant && state.chestEquipment.isEmpty();
			// Il s'arrondit au fil des jours.
			belly.xScale = 0.85f + 0.15f * state.pregnancy;
			belly.yScale = 0.85f + 0.15f * state.pregnancy;
			belly.zScale = 0.3f + 0.7f * state.pregnancy;
		}
		if (skirt != null) {
			// Des jambières d'armure : la jupe les traverserait.
			skirt.visible = state.legsEquipment.isEmpty();
		}
		if (chest != null) {
			// Cachée sous une cuirasse ou un manteau ; plus de volume : plus profonde, un peu plus haute et plus inclinée.
			chest.visible = state.chest >= 0.05f && state.chestEquipment.isEmpty();
			chest.zScale = 0.3f + 1.3f * state.chest;
			chest.yScale = 0.8f + 0.3f * state.chest;
			chest.xRot = -0.15f - 0.25f * state.chest;
		}
		float t = state.ageInTicks;
		switch (state.action) {
			case EAT -> {
				// La main porte la nourriture à la bouche, la tête s'incline.
				rightArm.xRot = -1.45f + Mth.sin(t * 0.8f) * 0.12f;
				rightArm.yRot = -0.45f;
				head.xRot = 0.2f + Mth.sin(t * 0.8f) * 0.05f;
			}
			case HOE -> {
				// Coups de houe vers le sol, à deux mains.
				float swing = Mth.sin(t * 0.45f);
				rightArm.xRot = -0.9f + swing * 0.8f;
				leftArm.xRot = -0.7f + swing * 0.6f;
				head.xRot = 0.35f;
			}
			case CHOP -> {
				// Grands coups de hache, bras au-dessus de la tête puis en bas.
				float swing = Math.abs(Mth.sin(t * 0.3f));
				rightArm.xRot = -2.5f + swing * 2.0f;
				leftArm.xRot = -2.4f + swing * 1.9f;
				rightArm.yRot = -0.25f;
				leftArm.yRot = 0.25f;
			}
			case FISH -> {
				// La canne tendue vers l'eau, qui frémit.
				rightArm.xRot = -1.1f + Mth.sin(t * 0.12f) * 0.06f;
				rightArm.yRot = -0.1f;
				head.xRot = 0.25f;
			}
			case BUILD -> {
				// Pose de blocs, à petits coups vifs.
				rightArm.xRot = -1.35f + Mth.sin(t * 0.9f) * 0.45f;
				leftArm.xRot = -0.4f;
			}
			case COOK -> {
				// Brasse devant le fumoir.
				rightArm.xRot = -1.0f + Mth.cos(t * 0.3f) * 0.15f;
				rightArm.yRot = Mth.sin(t * 0.3f) * 0.45f;
				leftArm.xRot = -0.8f;
				head.xRot = 0.3f;
			}
			case FEED -> {
				// Tend la nourriture aux bêtes, penché.
				rightArm.xRot = -1.2f + Mth.sin(t * 0.2f) * 0.1f;
				head.xRot = 0.45f;
			}
			case TALK -> {
				// Parle en gesticulant.
				rightArm.xRot = -0.55f + Mth.sin(t * 0.4f) * 0.3f;
				rightArm.zRot = 0.15f + Mth.cos(t * 0.4f) * 0.15f;
				head.xRot += Mth.sin(t * 0.6f) * 0.08f;
			}
			case CHEER -> {
				// Lève les bras de joie.
				rightArm.xRot = -2.9f + Mth.sin(t * 0.6f) * 0.2f;
				leftArm.xRot = -2.9f + Mth.cos(t * 0.6f) * 0.2f;
				rightArm.zRot = 0.35f;
				leftArm.zRot = -0.35f;
			}
			case AIM -> {
				// Bande son arc : les deux bras tendus vers la cible, comme un squelette.
				rightArm.xRot = -1.57f + head.xRot;
				rightArm.yRot = -0.1f + head.yRot;
				leftArm.xRot = -1.57f + head.xRot;
				leftArm.yRot = 0.5f + head.yRot;
			}
			case HEAL -> {
				// Les mains posées sur le patient, qui frottent doucement.
				rightArm.xRot = -1.0f + Mth.sin(t * 0.5f) * 0.1f;
				leftArm.xRot = -1.0f + Mth.cos(t * 0.5f) * 0.1f;
				rightArm.yRot = -0.3f;
				leftArm.yRot = 0.3f;
				head.xRot = 0.35f;
			}
			case DANCE -> {
				// Danse : les bras levés en alternance, la tête qui balance, les jambes qui sautillent.
				float beat = Mth.sin(t * 0.5f);
				rightArm.xRot = -2.6f + beat * 0.5f;
				leftArm.xRot = -2.6f - beat * 0.5f;
				rightArm.zRot = 0.5f;
				leftArm.zRot = -0.5f;
				rightLeg.xRot = Math.max(0, beat) * -0.6f;
				leftLeg.xRot = Math.max(0, -beat) * -0.6f;
				head.zRot = beat * 0.12f;
			}
			case DOWN -> {
				// À terre (le corps est couché par le rendu) : bras ballants, tête renversée.
				rightArm.xRot = -0.3f;
				leftArm.xRot = 0.2f;
				rightArm.zRot = 0.6f;
				leftArm.zRot = -0.5f;
				head.xRot = -0.4f;
			}
			case NONE -> {
			}
		}
	}
}
