package io.github.trapnouz.deadwake;

import io.github.trapnouz.deadwake.command.DeadwakeCommand;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.difficulty.DayTracker;
import io.github.trapnouz.deadwake.door.DoorDamageTracker;
import io.github.trapnouz.deadwake.infection.InfectionManager;
import io.github.trapnouz.deadwake.noise.NoiseSystem;
import io.github.trapnouz.deadwake.infection.MedicalLoot;
import io.github.trapnouz.deadwake.registry.ModEffects;
import io.github.trapnouz.deadwake.registry.ModItems;
import io.github.trapnouz.deadwake.spawn.HordeEvents;
import io.github.trapnouz.deadwake.spawn.ZombieSpawner;
import io.github.trapnouz.deadwake.zombie.ZombieTweaks;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Deadwake implements ModInitializer {
	public static final String MOD_ID = "deadwake";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		DeadwakeConfig.load();
		ModEffects.init();
		io.github.trapnouz.deadwake.registry.ModSounds.init();
		ModItems.init();
		io.github.trapnouz.deadwake.backpack.Backpacks.init();
		io.github.trapnouz.deadwake.voice.Voice.init();
		io.github.trapnouz.deadwake.airdrop.Airdrops.init();
		io.github.trapnouz.deadwake.registry.ModEntities.init();
		InfectionManager.init();
		io.github.trapnouz.deadwake.zombie.ZombieInjuries.init();
		io.github.trapnouz.deadwake.zombie.WoundMarks.init();
		io.github.trapnouz.deadwake.spawn.WanderingHordes.init();
		io.github.trapnouz.deadwake.spawn.Population.init();
		io.github.trapnouz.deadwake.spawn.Helicopter.init();
		io.github.trapnouz.deadwake.difficulty.HudState.init();
		io.github.trapnouz.deadwake.zombie.CaveZombies.init();
		MedicalLoot.init();

		if (DeadwakeConfig.get().replaceVanillaZombieSpawns) {
			// Our spawner controls zombie numbers instead of vanilla natural spawning.
			BiomeModifications.create(id("replace_zombie_spawns")).add(ModificationPhase.REMOVALS,
				BiomeSelectors.foundInOverworld(), context -> {
					context.getMobSpawnSettings().removeSpawnsOfEntityType(EntityTypes.ZOMBIE);
					context.getMobSpawnSettings().removeSpawnsOfEntityType(EntityTypes.ZOMBIE_VILLAGER);
					context.getMobSpawnSettings().removeSpawnsOfEntityType(EntityTypes.HUSK);
				});
		}

		ServerEntityEvents.ENTITY_LOAD.register(ZombieTweaks::onEntityLoad);
		ServerEntityEvents.ENTITY_LOAD.register(io.github.trapnouz.deadwake.noise.Gunfire::onEntityLoad);
		ServerTickEvents.END_SERVER_TICK.register(DayTracker::onServerTick);
		ServerTickEvents.END_SERVER_TICK.register(io.github.trapnouz.deadwake.difficulty.HudState::onServerTick);
		ServerTickEvents.END_SERVER_TICK.register(InfectionManager::onServerTick);
		ServerTickEvents.END_SERVER_TICK.register(io.github.trapnouz.deadwake.infection.Reanimation::onServerTickEnd);
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
			InfectionManager.afterDamage(entity, source, damageTaken);
			io.github.trapnouz.deadwake.zombie.ZombieInjuries.afterDamage(entity, source, damageTaken);
		});
		ServerLivingEntityEvents.AFTER_DEATH.register(io.github.trapnouz.deadwake.zombie.ZombieInjuries::afterDeath);
		ServerLivingEntityEvents.AFTER_DEATH.register(io.github.trapnouz.deadwake.zombie.WalkerLoot::afterDeath);
		ServerLivingEntityEvents.AFTER_DEATH.register(io.github.trapnouz.deadwake.spawn.Population::afterDeath);
		io.github.trapnouz.deadwake.start.StarterKit.init();
		io.github.trapnouz.deadwake.bunker.Bunker.init();
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			if (!alive) {
				InfectionManager.onRespawn(newPlayer);
			}
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			ZombieSpawner.onLevelTick(level);
			io.github.trapnouz.deadwake.spawn.Population.onLevelTick(level);
			io.github.trapnouz.deadwake.spawn.Helicopter.onLevelTick(level);
			io.github.trapnouz.deadwake.airdrop.Airdrops.onLevelTick(level);
			io.github.trapnouz.deadwake.bunker.Bunker.onLevelTick(level);
			io.github.trapnouz.deadwake.zombie.CaveZombies.onLevelTick(level);
			HordeEvents.onLevelTick(level);
			io.github.trapnouz.deadwake.spawn.WanderingHordes.onLevelTick(level);
			io.github.trapnouz.deadwake.spawn.MorningThinning.onLevelTick(level);
			io.github.trapnouz.deadwake.spawn.HordeNight.onLevelTick(level);
			io.github.trapnouz.deadwake.spawn.BreacherSpawner.onLevelTick(level);
			DoorDamageTracker.onLevelTick(level);
		});
		ServerTickEvents.END_SERVER_TICK.register(NoiseSystem::onServerTick);
		ServerTickEvents.END_SERVER_TICK.register(io.github.trapnouz.deadwake.noise.BloodScent::onServerTick);
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> NoiseSystem.onBlockBroken(level, player));
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> NoiseSystem.onAttack(player, level));
		UseBlockCallback.EVENT.register((player, level, hand, hit) ->
			NoiseSystem.onUseBlock(player, level, level.getBlockState(hit.getBlockPos())));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			NoiseSystem.clear();
			io.github.trapnouz.deadwake.voice.Voice.clear();
			DayTracker.reset();
			HordeEvents.reset();
			io.github.trapnouz.deadwake.spawn.WanderingHordes.clear();
			io.github.trapnouz.deadwake.noise.Gunfire.clear();
			io.github.trapnouz.deadwake.spawn.HordeNight.reset();
			io.github.trapnouz.deadwake.noise.BloodScent.clear();
			ZombieSpawner.clear();
			io.github.trapnouz.deadwake.spawn.Helicopter.clear();
			DoorDamageTracker.clear();
		});
		net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents.ALLOW_SLEEPING.register((player, pos) ->
			io.github.trapnouz.deadwake.spawn.HordeNight.sleepProblem(player));
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> DeadwakeCommand.register(dispatcher));

		LOGGER.info("Deadwake loaded. The dead are walking.");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
