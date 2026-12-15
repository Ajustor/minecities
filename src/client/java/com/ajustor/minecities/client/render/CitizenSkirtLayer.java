package com.ajustor.minecities.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;

/**
 * La jupe d'une citoyenne sous le skin génétique de Hearthborn : ce skin (64 x 64, format joueur) n'a pas de place pour
 * elle ; elle est peinte avec la peau de la ville de sa tenue, comme sans Hearthborn.
 */
public class CitizenSkirtLayer extends RenderLayer<CitizenRenderer.State, CitizenModel> {
	private final CitizenModel model = new CitizenModel(CitizenModel.skirtOnly().bakeRoot(), true);

	public CitizenSkirtLayer(RenderLayerParent<CitizenRenderer.State, CitizenModel> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, CitizenRenderer.State state,
			float yRot, float xRot) {
		if (state.genetic == null || !state.female || state.isInvisible) {
			return;
		}
		renderColoredCutoutModel(model, CitizenRenderer.femaleTexture(state.variant), poseStack, collector, light, state,
				-1, 1);
	}
}
