package io.github.trapnouz.deadwake.client.zombie;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.client.BloodLayer;
import io.github.trapnouz.deadwake.zombie.variant.SburgZombie;
import io.github.trapnouz.deadwake.zombie.variant.ZombieKind;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AbstractZombieRenderer;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.monster.zombie.Zombie;

/** Draws a crawler, runner or sburg with its own model and skin. */
public class KindZombieRenderer extends AbstractZombieRenderer<Zombie, KindRenderState, KindModel> {
	private final ZombieKind kind;
	private final Identifier texture;

	public KindZombieRenderer(EntityRendererProvider.Context context, ZombieKind kind) {
		this(context, kind, new KindModel(context.bakeLayer(layer(kind)), kind));
	}

	private KindZombieRenderer(EntityRendererProvider.Context context, ZombieKind kind, KindModel model) {
		super(context, model, model, new ArmorModelSet<>(model, model, model, model), new ArmorModelSet<>(model, model, model, model));
		this.kind = kind;
		this.texture = texture(kind, "");
		this.addLayer(new BloodLayer<>(this));
		this.addLayer(new io.github.trapnouz.deadwake.client.WoundLayer<>(this, state -> this.texture));
		if (kind == ZombieKind.SBURG) {
			RenderType glow = RenderTypes.eyes(texture(kind, "_glow"));
			this.addLayer(new EyesLayer<>(this) {
				@Override
				public RenderType renderType() {
					return glow;
				}
			});
			this.shadowRadius = 1.0F;
		} else if (kind == ZombieKind.CRAWLER) {
			this.shadowRadius = 0.6F;
		} else if (kind == ZombieKind.BREACHER) {
			this.shadowRadius = 1.4F;
		}
	}

	public static ModelLayerLocation layer(ZombieKind kind) {
		return new ModelLayerLocation(Deadwake.id(name(kind)), "main");
	}

	public static void registerLayers() {
		for (ZombieKind kind : new ZombieKind[] {ZombieKind.CRAWLER, ZombieKind.RUNNER, ZombieKind.SBURG, ZombieKind.BREACHER, ZombieKind.ROTCAP}) {
			ModelLayerRegistry.registerModelLayer(layer(kind), () -> JsonModels.load(name(kind)));
			ModelLayerRegistry.registerModelLayer(partsLayer(kind), () -> JsonModels.bodyParts(name(kind)));
		}
	}

	/** The kind's severed head and arms. */
	public static ModelLayerLocation partsLayer(ZombieKind kind) {
		return new ModelLayerLocation(Deadwake.id(name(kind)), "parts");
	}

	static String name(ZombieKind kind) {
		return kind.name().toLowerCase(java.util.Locale.ROOT);
	}

	/** One of a kind's textures: "" for the skin, "_glow", or e.g. "blood_1" under its folder. */
	public static Identifier texture(ZombieKind kind, String suffix) {
		String name = name(kind);
		return suffix.startsWith("_") || suffix.isEmpty()
			? Deadwake.id("textures/entity/" + name + "/" + name + suffix + ".png")
			: Deadwake.id("textures/entity/" + name + "/" + suffix + ".png");
	}

	@Override
	public KindRenderState createRenderState() {
		return new KindRenderState();
	}

	@Override
	public Identifier getTextureLocation(KindRenderState state) {
		return this.texture;
	}

	@Override
	public void extractRenderState(Zombie zombie, KindRenderState state, float partialTicks) {
		super.extractRenderState(zombie, state, partialTicks);
		state.kind = this.kind;
		state.isBaby = false;
		state.spit = 0.0F;
		state.smash = 0.0F;
		if (zombie instanceof io.github.trapnouz.deadwake.zombie.variant.BreacherZombie breacher && breacher.smashTicks() > 0) {
			float total = io.github.trapnouz.deadwake.zombie.variant.BreacherZombie.SMASH_TICKS;
			state.smash = Math.min(1.0F, 1.0F - (breacher.smashTicks() - partialTicks) / total);
		}
		if (zombie instanceof SburgZombie sburg && sburg.spitWindup() > 0) {
			state.spit = Math.min(1.0F, 1.0F - (sburg.spitWindup() - partialTicks) / SburgZombie.SPIT_WINDUP);
		}
	}

	@Override
	protected void scale(KindRenderState state, PoseStack poseStack) {
		super.scale(state, poseStack);
		if (this.kind == ZombieKind.SBURG) {
			poseStack.scale(1.35F, 1.35F, 1.35F);
		} else if (this.kind == ZombieKind.BREACHER) {
			poseStack.scale(1.6F, 1.6F, 1.6F);
		}
	}
}
