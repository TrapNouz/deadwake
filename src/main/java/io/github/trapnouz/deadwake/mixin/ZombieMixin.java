package io.github.trapnouz.deadwake.mixin;

import io.github.trapnouz.deadwake.door.HordeBreakDoorGoal;
import io.github.trapnouz.deadwake.noise.InvestigateNoiseGoal;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.util.GoalUtils;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Zombie.class)
public abstract class ZombieMixin extends Monster {
	protected ZombieMixin(EntityType<? extends Monster> type, Level level) {
		super(type, level);
	}

	/** No baby zombies: anything that tries to make (or load) a baby zombie gets an adult. */
	@ModifyVariable(method = "setBaby", at = @At("HEAD"), argsOnly = true)
	private boolean deadwake$noBabies(boolean baby) {
		return baby && !io.github.trapnouz.deadwake.config.DeadwakeConfig.get().noBabyZombies;
	}

	/** Vanilla lets a single zombie break a door; the horde goal replaces that. */
	@ModifyVariable(method = "setCanBreakDoors", at = @At("HEAD"), argsOnly = true)
	private boolean deadwake$disableVanillaDoorBreaking(boolean canBreakDoors) {
		return false;
	}

	/**
	 * Adds the horde door goal to zombies, husks and zombie villagers (drowned and zombified piglins
	 * override this method). Zombies path through doors so they walk up to them and pound.
	 */
	@Inject(method = "addBehaviourGoals", at = @At("TAIL"))
	private void deadwake$addHordeDoorGoal(CallbackInfo ci) {
		Object self = this;
		if (GoalUtils.hasGroundPathNavigation(this) && (self.getClass() == Zombie.class || self instanceof Husk || self instanceof io.github.trapnouz.deadwake.zombie.variant.DeadwakeZombie
			|| self instanceof net.minecraft.world.entity.monster.zombie.ZombieVillager)) {
			this.goalSelector.addGoal(1, new HordeBreakDoorGoal(this));
			this.goalSelector.addGoal(5, new InvestigateNoiseGoal(this));
			this.goalSelector.addGoal(6, new io.github.trapnouz.deadwake.spawn.WanderWithHordeGoal((Zombie) (Object) this));
			this.getNavigation().setCanOpenDoors(true);
		}
	}
}
