package io.github.trapnouz.deadwake.spawn;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.difficulty.Threat;
import io.github.trapnouz.deadwake.noise.NoiseSystem;
import io.github.trapnouz.deadwake.registry.ModEntities;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * The helicopter event (Project Zomboid's "the helicopter"): once, on a day between helicopterFirstDay
 * and helicopterLastDay, a helicopter flies in and circles low over one player for a few minutes. It
 * never lands and never helps. The racket draws every zombie within helicopterNoiseRadius to where
 * it is circling, then it flies off and leaves you with them.
 */
public class Helicopter extends Entity {
	/** How far out it circles, how high over the ground, and how fast it flies (blocks per tick). */
	public static final double RADIUS = 26.0;
	public static final double HEIGHT = 30.0;
	public static final double SPEED = 0.7;
	private static final int ARRIVING = 0;
	private static final int CIRCLING = 1;
	private static final int LEAVING = 2;

	/** How far it leans into the turn and pitches its nose down (degrees), for the renderer. */
	private static final EntityDataAccessor<Float> DATA_BANK = SynchedEntityData.defineId(Helicopter.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_PITCH = SynchedEntityData.defineId(Helicopter.class, EntityDataSerializers.FLOAT);

	/** Which day and hour this world's helicopter comes, and whether it has. */
	public record Plan(int day, double hour, boolean done) {
		static final Codec<Plan> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("day").forGetter(Plan::day),
			Codec.DOUBLE.fieldOf("hour").forGetter(Plan::hour),
			Codec.BOOL.fieldOf("done").forGetter(Plan::done)
		).apply(i, Plan::new));
	}

	public static final AttachmentType<Plan> PLAN = AttachmentRegistry.<Plan>builder()
		.persistent(Plan.CODEC)
		.buildAndRegister(Deadwake.id("helicopter"));

	private @Nullable UUID target;
	private Vec3 center = Vec3.ZERO;
	private double angle;
	private int phase = ARRIVING;
	private int circled;
	private int leaving;
	private int duration = 3600;

	public Helicopter(EntityType<? extends Helicopter> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	public static void init() {
		// Loads the attachment type.
	}

	public static void clear() {
		// Nothing kept outside the world.
	}

	// ---------------------------------------------------------------- the event

	public static void onLevelTick(ServerLevel level) {
		DeadwakeConfig config = DeadwakeConfig.get();
		if (level.dimension() != Level.OVERWORLD || level.getGameTime() % 100 != 37 || !config.helicopterEvent) {
			return;
		}
		long clock = level.getServer().overworld().getOverworldClockTime();
		Plan plan = level.getAttached(PLAN);
		if (plan == null) {
			var random = level.getRandom();
			int day = Mth.nextInt(random, config.helicopterFirstDay, config.helicopterLastDay);
			// Some time between 09:00 and 19:00, as in Project Zomboid: while you're out looting.
			double hour = 9.0 + random.nextDouble() * 10.0;
			plan = new Plan(day, hour, Threat.exactDay(clock) > config.helicopterLastDay + 1);
			level.setAttached(PLAN, plan);
		}
		if (plan.done()) {
			return;
		}
		long due = (plan.day() - 1L) * 24000L + Math.round((plan.hour() - 6.0) * 1000.0);
		if (clock < due) {
			return;
		}
		List<ServerPlayer> players = level.players().stream().filter(p -> !p.isSpectator() && p.isAlive()).toList();
		if (players.isEmpty()) {
			return;
		}
		if (start(level, players.get(level.getRandom().nextInt(players.size()))) != null) {
			level.setAttached(PLAN, new Plan(plan.day(), plan.hour(), true));
		}
	}

	/** Sends the helicopter in over a player. */
	public static @Nullable Helicopter start(ServerLevel level, ServerPlayer player) {
		Helicopter heli = new Helicopter(ModEntities.HELICOPTER, level);
		double from = level.getRandom().nextDouble() * Math.PI * 2;
		// It comes in from as far out as the world is running around the player (it can only fly there).
		Vec3 at = player.position();
		for (double out = 150.0; out >= 40.0; out -= 10.0) {
			at = player.position().add(Math.cos(from) * out, 0, Math.sin(from) * out);
			if (level.isPositionEntityTicking(net.minecraft.core.BlockPos.containing(at))) {
				break;
			}
		}
		double y = cruiseHeight(level, player.position());
		heli.setPos(at.x, y, at.z);
		heli.target = player.getUUID();
		heli.center = player.position();
		heli.angle = from;
		heli.duration = DeadwakeConfig.get().helicopterDurationTicks;
		if (!level.addFreshEntity(heli)) {
			return null;
		}
		Component message = Component.literal("A helicopter. It isn't landing. Every one of them heard it.").withStyle(ChatFormatting.RED);
		for (ServerPlayer p : level.players()) {
			p.sendOverlayMessage(message);
		}
		return heli;
	}

	private static double cruiseHeight(ServerLevel level, Vec3 over) {
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(over.x), Mth.floor(over.z));
		return Math.max(ground, over.y) + HEIGHT;
	}

	// ---------------------------------------------------------------- flying

	public float bank() {
		return this.entityData.get(DATA_BANK);
	}

	public float nosePitch() {
		return this.entityData.get(DATA_PITCH);
	}

	public boolean isLeaving() {
		return this.phase == LEAVING;
	}

	public Vec3 circleCenter() {
		return this.center;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_BANK, 0.0F);
		builder.define(DATA_PITCH, 8.0F);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level)) {
			return;
		}
		ServerPlayer player = this.target == null ? null : level.getServer().getPlayerList().getPlayer(this.target);
		if (player != null && (player.level() != level || !player.isAlive())) {
			player = null;
		}
		if (player == null && this.phase != LEAVING) {
			this.leave();
		}
		Vec3 pos = this.position();
		Vec3 next;
		switch (this.phase) {
			case ARRIVING -> {
				Vec3 entry = this.circlePoint(level);
				Vec3 to = entry.subtract(pos);
				next = to.length() <= SPEED * 2 ? entry : pos.add(to.normalize().scale(SPEED * 1.4));
				if (to.length() <= SPEED * 2) {
					this.phase = CIRCLING;
				}
				this.entityData.set(DATA_BANK, 0.0F);
				this.entityData.set(DATA_PITCH, 12.0F);
			}
			case CIRCLING -> {
				// Drifts after you if you run, slower than you can.
				this.center = this.center.add(player.position().subtract(this.center).scale(0.01));
				this.angle += SPEED / RADIUS;
				next = this.circlePoint(level);
				Vec3 to = next.subtract(pos);
				if (to.length() > SPEED * 1.5) {
					next = pos.add(to.normalize().scale(SPEED * 1.5));
				}
				this.entityData.set(DATA_BANK, 16.0F);
				this.entityData.set(DATA_PITCH, 7.0F);
				if (++this.circled % 40 == 0) {
					this.callThemIn(level);
				}
				if (this.circled >= this.duration) {
					this.leave();
				}
			}
			default -> {
				next = pos.add(this.getDeltaMovement());
				this.entityData.set(DATA_BANK, Math.max(0.0F, this.bank() - 0.5F));
				this.entityData.set(DATA_PITCH, 14.0F);
				// Gone over the horizon (before it reaches ground the world isn't running, where it would hang).
				if (++this.leaving > 200 || !level.isPositionEntityTicking(net.minecraft.core.BlockPos.containing(next.add(this.getDeltaMovement().scale(10))))) {
					this.discard();
					return;
				}
			}
		}
		Vec3 motion = next.subtract(pos);
		if (this.phase != LEAVING) {
			this.setDeltaMovement(motion);
		}
		if (motion.horizontalDistanceSqr() > 1.0E-4) {
			this.setYRot((float) (Mth.atan2(motion.z, motion.x) * Mth.RAD_TO_DEG) - 90.0F);
		}
		this.setPos(next);
	}

	private Vec3 circlePoint(ServerLevel level) {
		double x = this.center.x + Math.cos(this.angle) * RADIUS;
		double z = this.center.z + Math.sin(this.angle) * RADIUS;
		return new Vec3(x, cruiseHeight(level, this.center), z);
	}

	/** The racket: every zombie in earshot heads for where it is circling. */
	private void callThemIn(ServerLevel level) {
		DeadwakeConfig config = DeadwakeConfig.get();
		Vec3 ground = new Vec3(this.center.x, this.center.y, this.center.z);
		NoiseSystem.loudNoise(level, ground, config.helicopterNoiseRadius, 0.4);
		// Wandering hordes in earshot come too.
		WanderingHordes.attract(level, ground, config.helicopterNoiseRadius);
	}

	private void leave() {
		this.phase = LEAVING;
		// Off along the way it was going, climbing away.
		double heading = (this.getYRot() + 90.0F) * Mth.DEG_TO_RAD;
		this.setDeltaMovement(new Vec3(Math.cos(heading) * SPEED * 1.6, 0.12, Math.sin(heading) * SPEED * 1.6));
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
		return distance < 320.0 * 320.0;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
