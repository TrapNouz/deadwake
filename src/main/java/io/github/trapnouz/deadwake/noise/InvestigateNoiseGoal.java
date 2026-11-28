package io.github.trapnouz.deadwake.noise;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;

/** An idle zombie that heard a noise walks to where it came from and looks around. */
public class InvestigateNoiseGoal extends Goal {
	private final PathfinderMob mob;
	private @Nullable BlockPos destination;
	private int repathCooldown;

	public InvestigateNoiseGoal(PathfinderMob mob) {
		this.mob = mob;
		this.setFlags(EnumSet.of(Goal.Flag.MOVE));
	}

	@Override
	public boolean canUse() {
		if (this.mob.getTarget() != null) {
			return false;
		}
		NoiseSystem.Investigation investigation = NoiseSystem.getInvestigation(this.mob);
		if (investigation == null) {
			return false;
		}
		if (investigation.pos().closerToCenterThan(this.mob.position(), 2.5)) {
			NoiseSystem.clearInvestigation(this.mob);
			return false;
		}
		this.destination = investigation.pos();
		return true;
	}

	@Override
	public boolean canContinueToUse() {
		if (this.destination == null || this.mob.getTarget() != null) {
			return false;
		}
		NoiseSystem.Investigation investigation = NoiseSystem.getInvestigation(this.mob);
		if (investigation == null) {
			return false;
		}
		// A newer noise replaces the old destination.
		this.destination = investigation.pos();
		return !this.destination.closerToCenterThan(this.mob.position(), 2.5);
	}

	@Override
	public void start() {
		this.repathCooldown = 0;
	}

	@Override
	public void tick() {
		if (this.destination != null && --this.repathCooldown <= 0) {
			this.repathCooldown = 40;
			this.mob.getNavigation().moveTo(this.destination.getX() + 0.5, this.destination.getY(), this.destination.getZ() + 0.5, 1.0);
		}
	}

	@Override
	public void stop() {
		if (this.destination != null && this.destination.closerToCenterThan(this.mob.position(), 2.5)) {
			NoiseSystem.clearInvestigation(this.mob);
		}
		this.destination = null;
		this.mob.getNavigation().stop();
	}
}
