package io.github.trapnouz.deadwake.client.heli;

import io.github.trapnouz.deadwake.Deadwake;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;

/** The helicopter (tools/generate_helicopter.py): the main rotor spins fast, the tail rotor faster. */
public class HelicopterModel extends EntityModel<HelicopterRenderState> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(Deadwake.id("helicopter"), "main");

	private final ModelPart rotor;
	private final ModelPart tailRotor;

	public HelicopterModel(ModelPart root) {
		super(root);
		ModelPart body = root.getChild("body");
		this.rotor = body.getChild("mast").getChild("rotor");
		this.tailRotor = body.getChild("boom").getChild("tail_rotor");
	}

	@Override
	public void setupAnim(HelicopterRenderState state) {
		super.setupAnim(state);
		// About 5 turns a second: not a multiple of the frame rate, so the blades don't look still.
		this.rotor.yRot = state.ageInTicks * 1.47F;
		this.tailRotor.xRot = state.ageInTicks * 2.9F;
	}
}
