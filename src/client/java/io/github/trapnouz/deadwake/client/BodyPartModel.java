package io.github.trapnouz.deadwake.client;

import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.zombie.BodyPartEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** A zombie head or arm on its own, centred on its middle so it can tumble. Uses the zombie skin's UVs. */
public class BodyPartModel extends EntityModel<BodyPartRenderState> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(Deadwake.id("body_part"), "main");

	private final ModelPart head;
	private final ModelPart hat;
	private final ModelPart leftArm;
	private final ModelPart rightArm;

	public BodyPartModel(ModelPart root) {
		super(root);
		this.head = root.getChild("head");
		this.hat = root.getChild("hat");
		this.leftArm = root.getChild("left_arm");
		this.rightArm = root.getChild("right_arm");
	}

	public static LayerDefinition createLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -4.0F, -4.0F, 8.0F, 8.0F, 8.0F), PartPose.ZERO);
		root.addOrReplaceChild("hat", CubeListBuilder.create().texOffs(32, 0).addBox(-4.0F, -4.0F, -4.0F, 8.0F, 8.0F, 8.0F,
			new CubeDeformation(0.5F)), PartPose.ZERO);
		root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(40, 16).addBox(-2.0F, -6.0F, -2.0F, 4.0F, 12.0F, 4.0F), PartPose.ZERO);
		root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(40, 16).mirror().addBox(-2.0F, -6.0F, -2.0F, 4.0F, 12.0F, 4.0F),
			PartPose.ZERO);
		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public void setupAnim(BodyPartRenderState state) {
		super.setupAnim(state);
		this.head.visible = state.part == BodyPartEntity.HEAD;
		this.hat.visible = state.part == BodyPartEntity.HEAD && !state.stumpPass;
		this.leftArm.visible = state.part == BodyPartEntity.LEFT_ARM;
		this.rightArm.visible = state.part == BodyPartEntity.RIGHT_ARM;
	}
}
