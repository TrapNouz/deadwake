package io.github.trapnouz.deadwake.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.difficulty.DayTracker;
import io.github.trapnouz.deadwake.infection.InfectionData;
import io.github.trapnouz.deadwake.infection.InfectionManager;
import io.github.trapnouz.deadwake.spawn.HordeEvents;
import io.github.trapnouz.deadwake.zombie.ZombieTweaks;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * /deadwake            - show day, tier and current settings
 * /deadwake horde [n]  - spawn a horde near you (op)
 * /deadwake testdoor [n] [iron] - build a hut with a villager inside and n zombies outside (op)
 * /deadwake reload     - reload the config (op)
 * /deadwake status     - your wound and infection state
 * /deadwake infect <stage> | cure | bleed - testing helpers (op)
 */
public final class DeadwakeCommand {
	private DeadwakeCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("deadwake")
			.executes(DeadwakeCommand::info)
			.then(Commands.literal("horde")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(ctx -> horde(ctx, DayTracker.getTier(ctx.getSource().getServer()).hordeMax))
				.then(Commands.argument("size", IntegerArgumentType.integer(1, 100))
					.executes(ctx -> horde(ctx, IntegerArgumentType.getInteger(ctx, "size")))))
			.then(Commands.literal("wanderinghorde")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(ctx -> {
					ServerPlayer player = ctx.getSource().getPlayerOrException();
					int spawned = io.github.trapnouz.deadwake.spawn.WanderingHordes.spawn(ctx.getSource().getLevel(), player, player.getRandom());
					ctx.getSource().sendSuccess(() -> Component.literal(spawned > 0 ? "A wandering horde of " + spawned + " appeared."
						: "No room for a wandering horde here."), true);
					return spawned;
				}))
			.then(Commands.literal("summon")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("crawler").executes(ctx -> summon(ctx, io.github.trapnouz.deadwake.registry.ModEntities.CRAWLER)))
				.then(Commands.literal("runner").executes(ctx -> summon(ctx, io.github.trapnouz.deadwake.registry.ModEntities.RUNNER)))
				.then(Commands.literal("rotcap").executes(ctx -> summon(ctx, io.github.trapnouz.deadwake.registry.ModEntities.ROTCAP)))
				.then(Commands.literal("sburg").executes(ctx -> summon(ctx, io.github.trapnouz.deadwake.registry.ModEntities.SBURG)))
				.then(Commands.literal("breacher").executes(ctx -> summon(ctx, io.github.trapnouz.deadwake.registry.ModEntities.BREACHER))))
			.then(Commands.literal("testdoor")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(ctx -> testDoor(ctx, 10, false))
				.then(Commands.argument("zombies", IntegerArgumentType.integer(1, 60))
					.executes(ctx -> testDoor(ctx, IntegerArgumentType.getInteger(ctx, "zombies"), false))
					.then(Commands.literal("iron")
						.executes(ctx -> testDoor(ctx, IntegerArgumentType.getInteger(ctx, "zombies"), true)))))
			.then(Commands.literal("status").executes(DeadwakeCommand::status))
			.then(Commands.literal("helicopter")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(ctx -> {
					var heli = io.github.trapnouz.deadwake.spawn.Helicopter.start(ctx.getSource().getLevel(), ctx.getSource().getPlayerOrException());
					ctx.getSource().sendSuccess(() -> Component.literal(heli != null ? "The helicopter is coming." : "Couldn't send the helicopter."), true);
					return heli != null ? 1 : 0;
				}))
			.then(Commands.literal("airdrop")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(ctx -> {
					var at = io.github.trapnouz.deadwake.airdrop.Airdrops.start(ctx.getSource().getLevel(), ctx.getSource().getPlayerOrException());
					ctx.getSource().sendSuccess(() -> Component.literal(at != null ? "A supply drop is coming down at " + at.toShortString() + "."
						: "Couldn't find anywhere for it to land."), true);
					return at != null ? 1 : 0;
				}))
			.then(Commands.literal("bunker")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				// For a world made before 4.5 (or without the bunker): build one here and make it the spawn.
				.executes(ctx -> {
					var level = ctx.getSource().getServer().overworld();
					var site = io.github.trapnouz.deadwake.bunker.Bunker.build(level, net.minecraft.core.BlockPos.containing(ctx.getSource().getPosition()));
					if (site == null) {
						ctx.getSource().sendFailure(Component.literal("No dry ground here for a bunker."));
						return 0;
					}
					level.setRespawnData(net.minecraft.world.level.storage.LevelData.RespawnData.of(net.minecraft.world.level.Level.OVERWORLD, site.spawn(), 180.0F, 0.0F));
					ctx.getSource().sendSuccess(() -> Component.literal("Built a bunker at " + site.center().toShortString() + ", now the world spawn. Its hatch is at "
						+ site.hatch().toShortString() + "."), true);
					return 1;
				}))
			.then(Commands.literal("population")
				.executes(DeadwakeCommand::population))
			.then(Commands.literal("infect")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("incubating").executes(ctx -> infect(ctx, 0)))
				.then(Commands.literal("fever").executes(ctx -> infect(ctx, DeadwakeConfig.get().infectionFeverStartTicks)))
				.then(Commands.literal("sickness").executes(ctx -> infect(ctx, DeadwakeConfig.get().infectionSicknessStartTicks)))
				.then(Commands.literal("terminal").executes(ctx -> infect(ctx, DeadwakeConfig.get().infectionTerminalStartTicks)))
				.then(Commands.literal("dying").executes(ctx -> infect(ctx, DeadwakeConfig.get().infectionDeathTicks - 100))))
			.then(Commands.literal("cure")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(ctx -> {
					ServerPlayer player = ctx.getSource().getPlayerOrException();
					InfectionManager.cure(player);
					InfectionManager.stopBleeding(player);
					ctx.getSource().sendSuccess(() -> Component.literal("Cured."), true);
					return 1;
				}))
			.then(Commands.literal("bleed")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(ctx -> {
					InfectionManager.forceBleed(ctx.getSource().getPlayerOrException(), DeadwakeConfig.get().lacerationBleedTicks);
					ctx.getSource().sendSuccess(() -> Component.literal("You are bleeding."), true);
					return 1;
				}))
			.then(Commands.literal("reload")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(ctx -> {
					DeadwakeConfig.load();
					ZombieTweaks.refreshAll(ctx.getSource().getServer());
					ctx.getSource().sendSuccess(() -> Component.literal("Deadwake config reloaded."), true);
					return 1;
				})));
	}

	private static int info(CommandContext<CommandSourceStack> ctx) {
		MinecraftServer server = ctx.getSource().getServer();
		long day = DayTracker.getDay(server);
		int tierIndex = DayTracker.getTierIndex(day);
		DeadwakeConfig.Tier tier = DeadwakeConfig.get().tiers.get(tierIndex);
		DeadwakeConfig config = DeadwakeConfig.get();
		String text = "Day " + day + " | Tier " + (tierIndex + 1)
			+ "\nZombie speed " + tier.speed + ", health " + tier.health + ", damage " + tier.damage
			+ "\nCap per player " + tier.capPerPlayer + ", groups " + tier.groupMin + "-" + tier.groupMax
			+ "\nHorde chance per night " + Math.round(tier.hordeChance * 100) + "% (" + tier.hordeMin + "-" + tier.hordeMax + ")"
			+ "\nSafe zone around spawn: " + DayTracker.getSafeZoneRadius(server) + " blocks"
			+ "\nDoors: wooden needs " + config.woodenDoorMinZombies + " zombies, iron needs " + config.ironDoorMinZombies;
		ctx.getSource().sendSuccess(() -> Component.literal(text), false);
		return 1;
	}

	private static int status(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		InfectionData data = InfectionManager.get(player);
		String text = "Bleeding: " + (data.bleedTicks() > 0 ? (data.bleedTicks() / 20) + "s left" : "no")
			+ "\nInfection: " + (data.infected()
			? data.stage().name().toLowerCase(java.util.Locale.ROOT) + " (" + (data.ticks() / 1200) + " min since infected)"
			: "none");
		ctx.getSource().sendSuccess(() -> Component.literal(text), false);
		return 1;
	}

	/** The region you're in: how many it started with, how many are left, and the nearest ones. */
	private static int population(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		var level = ctx.getSource().getLevel();
		long key = io.github.trapnouz.deadwake.spawn.Population.regionKey(player.getBlockX(), player.getBlockZ());
		var region = io.github.trapnouz.deadwake.spawn.Population.regions(level).regions.get(key);
		long clock = level.getServer().overworld().getOverworldClockTime();
		String text = (io.github.trapnouz.deadwake.spawn.Population.enabled() ? "Zomboid spawning" : "Spawning around players")
			+ "\nThis region: " + (region == null ? "not populated yet"
			: region.alive + " of " + region.original + " still around" + (region.pending > 0 ? ", " + region.pending + " coming back" : ""))
			+ "\nWithin 48 blocks: " + io.github.trapnouz.deadwake.spawn.Population.nearby(player, 48.0)
			+ "\nPopulation growth today: x" + String.format(java.util.Locale.ROOT, "%.2f",
			io.github.trapnouz.deadwake.spawn.Population.growth(io.github.trapnouz.deadwake.difficulty.Threat.exactDay(clock)));
		ctx.getSource().sendSuccess(() -> Component.literal(text), false);
		return 1;
	}

	private static int infect(CommandContext<CommandSourceStack> ctx, int ticks) throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		InfectionManager.forceInfect(player, ticks);
		ctx.getSource().sendSuccess(() -> Component.literal("Infected: " + InfectionManager.get(player).stage().name().toLowerCase(java.util.Locale.ROOT)), true);
		return 1;
	}

	private static int summon(CommandContext<CommandSourceStack> ctx, net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.monster.zombie.Zombie> type)
		throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		net.minecraft.world.phys.Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize().scale(4);
		var zombie = type.spawn(ctx.getSource().getLevel(), net.minecraft.core.BlockPos.containing(player.position().add(look)),
			net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		ctx.getSource().sendSuccess(() -> Component.literal(zombie != null ? "Summoned a " + type.getDescription().getString() + "." : "Couldn't summon it here."), true);
		return zombie != null ? 1 : 0;
	}

	private static int horde(CommandContext<CommandSourceStack> ctx, int size) throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		int spawned = HordeEvents.spawnHorde(ctx.getSource().getLevel(), player, size, true);
		ctx.getSource().sendSuccess(() -> Component.literal("Spawned a horde of " + spawned + "."), true);
		return spawned;
	}

	/**
	 * Builds a 5x5 stone hut with a door facing south and a villager inside, then spawns zombies
	 * south of the door. Use it to watch the horde threshold: fewer zombies than the limit can't
	 * break in; enough of them crack the door and burst through.
	 */
	private static int testDoor(CommandContext<CommandSourceStack> ctx, int zombies, boolean iron) {
		ServerLevel level = ctx.getSource().getLevel();
		BlockPos origin = BlockPos.containing(ctx.getSource().getPosition()).offset(0, 0, -8);
		BlockState wall = Blocks.STONE_BRICKS.defaultBlockState();

		for (int x = -3; x <= 3; x++) {
			for (int z = -3; z <= 3; z++) {
				for (int y = -1; y <= 3; y++) {
					boolean edge = Math.abs(x) == 3 || Math.abs(z) == 3;
					BlockPos pos = origin.offset(x, y, z);
					if (y == -1 || y == 3) {
						level.setBlockAndUpdate(pos, wall);
					} else {
						level.setBlockAndUpdate(pos, edge ? wall : Blocks.AIR.defaultBlockState());
					}
				}
			}
		}
		// Clear the yard in front of the door.
		for (int x = -4; x <= 4; x++) {
			for (int z = 4; z <= 9; z++) {
				level.setBlockAndUpdate(origin.offset(x, -1, z), wall);
				for (int y = 0; y <= 2; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), Blocks.AIR.defaultBlockState());
				}
			}
		}

		BlockPos doorPos = origin.offset(0, 0, 3);
		BlockState door = (iron ? Blocks.IRON_DOOR : Blocks.OAK_DOOR).defaultBlockState()
			.setValue(DoorBlock.FACING, Direction.NORTH);
		level.setBlock(doorPos, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 3);
		level.setBlock(doorPos.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 3);

		Villager villager = EntityTypes.VILLAGER.spawn(level, origin, EntitySpawnReason.COMMAND);
		if (villager != null) {
			villager.setPersistenceRequired();
			villager.setNoAi(true); // stays put so the zombies keep coming for it
		}
		int spawned = 0;
		for (int i = 0; i < zombies; i++) {
			BlockPos pos = origin.offset(-3 + (i % 7), 0, 6 + (i / 7) % 3);
			Zombie zombie = EntityTypes.ZOMBIE.spawn(level, pos, EntitySpawnReason.COMMAND);
			if (zombie != null) {
				zombie.setPersistenceRequired();
				zombie.setBaby(false);
				if (villager != null) {
					zombie.setTarget(villager);
				}
				spawned++;
			}
		}
		int finalSpawned = spawned;
		ctx.getSource().sendSuccess(() -> Component.literal("Test hut built at " + origin.toShortString() + " with "
			+ finalSpawned + " zombies outside " + (iron ? "an iron" : "a wooden") + " door."), true);
		return spawned;
	}
}
