package com.ajustor.minecities.client.render;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;

/**
 * Le citoyen, sur le squelette du joueur, avec un geste par action : par-dessus l'animation
 * ordinaire (marche, regard), les bras et la tête jouent ce qu'il fait.
 */
public class CitizenModel extends HumanoidModel<CitizenRenderer.State> {
	/** Le ventre d'une future mère, enfant du corps (il en suit les gestes) ; absent des autres couches. */
	private final ModelPart belly;

	public CitizenModel(ModelPart root) {
		super(root);
		belly = body.hasChild("belly") ? body.getChild("belly") : null;
	}

	/**
	 * Ajoute le ventre au corps : un petit pavé devant le ventre, pris dans la peau du devant du corps,
	 * caché tant qu'elle n'est pas enceinte. Son pivot est contre le corps : il s'arrondit vers l'avant.
	 */
	public static MeshDefinition withBelly(MeshDefinition mesh) {
		mesh.getRoot().getChild("body").addOrReplaceChild("belly", CubeListBuilder.create().texOffs(18, 21)
				.addBox(-3, -2.5f, -3, 6, 5, 3)
				// Un second pavé, plus petit, par-devant : le ventre s'arrondit au lieu d'être une boîte.
				.texOffs(20, 23).addBox(-2, -1.5f, -4, 4, 3, 1), PartPose.offset(0, 7.5f, -2));
		return mesh;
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
			belly.zScale = 0.5f + 0.5f * state.pregnancy;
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
