package io.github.trapnouz.deadwake.zombie.variant;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import org.jspecify.annotations.Nullable;

/**
 * What Deadwake's own kinds of zombie have in common: they carry nothing, wear nothing, never turn
 * into drowned, and are never babies. Everything else (tier stats, injuries, hordes, noise, doors)
 * works on them as on any zombie.
 */
public abstract class SpecialZombie extends Zombie implements DeadwakeZombie {
	protected SpecialZombie(EntityType<? extends Zombie> type, Level level) {
		super(type, level);
	}

	@Override
	protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
	}

	@Override
	public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason,
		@Nullable SpawnGroupData groupData) {
		SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, groupData);
		this.setBaby(false);
		this.setCanPickUpLoot(false);
		if (this.isPassenger()) {
			this.stopRiding();
		}
		return data;
	}

	@Override
	protected boolean convertsInWater() {
		return false;
	}

	@Override
	public boolean isBaby() {
		return false;
	}

	@Override
	public boolean wantsToPickUp(ServerLevel level, net.minecraft.world.item.ItemStack stack) {
		return false;
	}
}
