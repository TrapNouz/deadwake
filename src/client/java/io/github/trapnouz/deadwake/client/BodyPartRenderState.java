package io.github.trapnouz.deadwake.client;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.resources.Identifier;

public class BodyPartRenderState extends EntityRenderState {
	public byte variant;
	public byte part;
	public Identifier texture;
	public float rotX;
	public float rotZ;
	public float yaw;
	public float scale = 1.0F;
	public float sink;
	/** True while drawing the raw-flesh overlay, which skips the hat layer. */
	public boolean stumpPass;
}
