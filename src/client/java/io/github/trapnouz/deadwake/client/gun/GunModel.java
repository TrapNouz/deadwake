package io.github.trapnouz.deadwake.client.gun;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** A gun's model with its moving parts posed: each named part moved and turned from where it rests. */
public class GunModel extends Model<GunModel.Pose> {
	/** Parts that only show while an animation uses them (a shell in the hand, a speedloader...). */
	public static final Set<String> HIDDEN_AT_REST = Set.of("shell", "speedloader", "round");

	private final Function<String, @Nullable ModelPart> parts;

	public GunModel(ModelPart root) {
		super(root, RenderTypes::entityCutout);
		this.parts = root.createPartLookup();
	}

	public @Nullable ModelPart part(String name) {
		return this.parts.apply(name);
	}

	/** Offsets for parts (model units and radians) and which parts to show or hide. */
	public static final class Pose {
		public final Map<String, float[]> moves = new HashMap<>();
		public final Map<String, Boolean> visible = new HashMap<>();

		public Pose move(String part, float x, float y, float z, float xRot, float yRot, float zRot) {
			float[] m = this.moves.computeIfAbsent(part, k -> new float[6]);
			m[0] += x;
			m[1] += y;
			m[2] += z;
			m[3] += xRot;
			m[4] += yRot;
			m[5] += zRot;
			return this;
		}

		public Pose show(String part, boolean show) {
			this.visible.put(part, show);
			return this;
		}

		public void clear() {
			this.moves.clear();
			this.visible.clear();
		}
	}

	@Override
	public void setupAnim(Pose pose) {
		super.setupAnim(pose);
		for (String name : HIDDEN_AT_REST) {
			ModelPart part = this.part(name);
			if (part != null) {
				part.visible = false;
			}
		}
		for (Map.Entry<String, Boolean> e : pose.visible.entrySet()) {
			ModelPart part = this.part(e.getKey());
			if (part != null) {
				part.visible = e.getValue();
			}
		}
		for (Map.Entry<String, float[]> e : pose.moves.entrySet()) {
			ModelPart part = this.part(e.getKey());
			if (part != null) {
				float[] m = e.getValue();
				part.x += m[0];
				part.y += m[1];
				part.z += m[2];
				part.xRot += m[3];
				part.yRot += m[4];
				part.zRot += m[5];
			}
		}
	}
}
