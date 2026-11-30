package io.github.trapnouz.deadwake.airdrop;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * A supply crate coming down under its parachute: it drifts down slowly, swinging a little, and
 * when it touches the ground it becomes a crate block (see {@link Airdrops#land}).
 */
public class FallingCrate extends Entity {
	/** Blocks a tick it sinks. */
	public static final double SINK = 0.15;
	private static final EntityDataAccessor<Integer> DATA_AGE = SynchedEntityData.defineId(FallingCrate.class, EntityDataSerializers.INT);
	private BlockPos target = BlockPos.ZERO;

	public FallingCrate(EntityType<? extends FallingCrate> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	public void target(BlockPos target) {
		this.target = target;
	}

	public int age() {
		return this.entityData.get(DATA_AGE);
	}

	/** How far it swings to the side (blocks) at an age: the parachute rocking. */
	public static double sway(float age) {
		return Math.sin(age * 0.09) * 0.35;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_AGE, 0);
	}

	@Override
	public void tick() {
		super.tick();
		int age = this.age() + 1;
		this.entityData.set(DATA_AGE, age);
		Vec3 pos = this.position();
		double y = pos.y - SINK;
		this.setPos(this.target.getX() + 0.5, y, this.target.getZ() + 0.5);
		if (this.level() instanceof ServerLevel level && (y <= this.target.getY() || age > 1200)) {
			Airdrops.land(level, this.target);
			this.discard();
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		return false;
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 400.0 * 400.0;
	}

	@Override
	public boolean shouldBeSaved() {
		// If the world closes mid-fall, the airdrop manager lands it.
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
