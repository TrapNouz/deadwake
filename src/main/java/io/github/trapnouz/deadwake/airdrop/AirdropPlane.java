package io.github.trapnouz.deadwake.airdrop;

import net.minecraft.core.BlockPos;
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
 * The cargo plane: flies over high and straight, heading for where it drops its crate, and is gone.
 * It's only seen and heard; nothing can touch it.
 */
public class AirdropPlane extends Entity {
	public static final double SPEED = 1.4;
	private int age;

	public AirdropPlane(EntityType<? extends AirdropPlane> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	/** Sets it flying along {@code heading} (horizontal). */
	public void fly(Vec3 heading) {
		Vec3 h = new Vec3(heading.x, 0, heading.z).normalize().scale(SPEED);
		this.setDeltaMovement(h);
		this.setYRot((float) (Mth.atan2(h.z, h.x) * Mth.RAD_TO_DEG) - 90.0F);
		this.yRotO = this.getYRot();
	}

	@Override
	protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
	}

	@Override
	public void tick() {
		super.tick();
		Vec3 next = this.position().add(this.getDeltaMovement());
		this.setPos(next);
		if (this.level() instanceof ServerLevel level) {
			this.age++;
			// Gone over the horizon before it reaches ground the world isn't running (where it would hang).
			if (this.age > 600 || !level.isPositionEntityTicking(BlockPos.containing(next.add(this.getDeltaMovement().scale(12))))) {
				this.discard();
			}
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
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 400.0 * 400.0;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
