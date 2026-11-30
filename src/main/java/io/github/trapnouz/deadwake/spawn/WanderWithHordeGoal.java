package io.github.trapnouz.deadwake.spawn;

import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** A member of a wandering horde with nothing to chase walks on with the rest of the horde. */
public class WanderWithHordeGoal extends Goal {
	private final Zombie zombie;
	private int repath;

	public WanderWithHordeGoal(Zombie zombie) {
		this.zombie = zombie;
		this.setFlags(EnumSet.of(Flag.MOVE));
	}

	@Override
	public boolean canUse() {
		return this.zombie.getTarget() == null && WanderingHordes.hordeOf(this.zombie) != null;
	}

	@Override
	public boolean canContinueToUse() {
		return this.canUse();
	}

	@Override
	public void start() {
		this.repath = 0;
	}

	@Override
	public void tick() {
		WanderingHordes.Horde horde = WanderingHordes.hordeOf(this.zombie);
		if (horde == null) {
			return;
		}
		WanderingHordes.update(this.zombie, horde);
		if (--this.repath <= 0) {
			this.repath = 30 + this.zombie.getRandom().nextInt(20);
			Vec3 spot = WanderingHordes.placeIn(this.zombie, horde);
			if (this.zombie.distanceToSqr(spot) > 4) {
				this.zombie.getNavigation().moveTo(spot.x, spot.y, spot.z, 0.85);
			}
		}
	}

	@Override
	public void stop() {
		this.zombie.getNavigation().stop();
	}
}
