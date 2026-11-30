package io.github.trapnouz.deadwake.zombie;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.config.DeadwakeConfig;
import io.github.trapnouz.deadwake.zombie.variant.ZombieKind;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Marks a weapon leaves where it lands, shaped like the weapon: an axe cuts a deep wedge, a sword a
 * long shallow gash, a blunt weapon caves the surface in, a pick or spear punches a narrow hole and
 * an arrow a small one. Stored per zombie (saved and synced); the client carves them into the model.
 */
public final class WoundMarks {
	public enum Type { CHOP, SLASH, CRUSH, PIERCE, HOLE }

	public static final byte HEAD = 0;
	public static final byte BODY = 1;

	/** Faces of a box, in the order the client builds them: -X, +X, -Y, +Y, -Z, +Z (model space, y down). */
	public static final int FACES = 6;

	/**
	 * One mark: which part, which face of it, where on that face (0..1 along the face's two axes,
	 * see {@link #faceAxes}), which way a cut runs (degrees) and the kind of weapon.
	 */
	public record Mark(byte part, byte face, float s, float t, float angle, byte type) {
		public static final Codec<Mark> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.BYTE.fieldOf("part").forGetter(Mark::part),
			Codec.BYTE.fieldOf("face").forGetter(Mark::face),
			Codec.FLOAT.fieldOf("s").forGetter(Mark::s),
			Codec.FLOAT.fieldOf("t").forGetter(Mark::t),
			Codec.FLOAT.fieldOf("angle").forGetter(Mark::angle),
			Codec.BYTE.fieldOf("type").forGetter(Mark::type)
		).apply(i, Mark::new));

		public static final StreamCodec<RegistryFriendlyByteBuf, Mark> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.BYTE, Mark::part,
			ByteBufCodecs.BYTE, Mark::face,
			ByteBufCodecs.FLOAT, Mark::s,
			ByteBufCodecs.FLOAT, Mark::t,
			ByteBufCodecs.FLOAT, Mark::angle,
			ByteBufCodecs.BYTE, Mark::type,
			Mark::new);

		public Type kind() {
			return Type.values()[Mth.clamp(this.type, 0, Type.values().length - 1)];
		}
	}

	public static final int MAX_MARKS = 8;

	public static final AttachmentType<List<Mark>> MARKS = AttachmentRegistry.<List<Mark>>builder()
		.persistent(Mark.CODEC.listOf())
		.syncWith(Mark.STREAM_CODEC.apply(ByteBufCodecs.list()), AttachmentSyncPredicate.all())
		.buildAndRegister(Deadwake.id("wound_marks"));

	private WoundMarks() {
	}

	public static void init() {
		// Loads the attachment type.
	}

	public static List<Mark> get(Entity zombie) {
		List<Mark> marks = zombie.getAttached(MARKS);
		return marks != null ? marks : List.of();
	}

	/** The two in-face axes (model x=0, y=1, z=2) for a face; s runs along the first, t along the second. */
	public static int[] faceAxes(int face) {
		return switch (face / 2) {
			case 0 -> new int[] {2, 1};
			case 1 -> new int[] {0, 2};
			default -> new int[] {0, 1};
		};
	}

	/** The box a part is drawn with, in model units: {minX, minY, minZ, sizeX, sizeY, sizeZ}. */
	public static float[] box(ZombieKind kind, byte part) {
		if (part == HEAD) {
			return kind == ZombieKind.BREACHER ? new float[] {-4, -8, -5, 8, 8, 8} : new float[] {-4, -8, -4, 8, 8, 8};
		}
		return switch (kind) {
			case SBURG -> new float[] {-7, -1, -4.5F, 14, 13, 9};
			case BREACHER -> new float[] {-8, -2, -5, 16, 14, 10};
			default -> new float[] {-4, 0, -2, 8, 12, 4};
		};
	}

	/** How big the model is drawn relative to a vanilla zombie. */
	public static float modelScale(ZombieKind kind) {
		return kind == ZombieKind.SBURG ? 1.35F : kind == ZombieKind.BREACHER ? 1.6F : 1.0F;
	}

	/** What mark, if any, the weapon behind this damage leaves. */
	public static Type typeOf(DamageSource source) {
		Entity direct = source.getDirectEntity();
		if (direct instanceof ThrownTrident) {
			return Type.PIERCE;
		}
		if (direct instanceof AbstractArrow || isBulletHit(source)) {
			// An arrow or a bullet from a gun mod: a small round hole.
			return Type.HOLE;
		}
		if (direct instanceof Projectile || !(direct instanceof LivingEntity attacker) || direct != source.getEntity()) {
			return null;
		}
		ItemStack weapon = attacker.getMainHandItem();
		if (weapon.is(ItemTags.AXES)) {
			return Type.CHOP;
		}
		if (weapon.is(ItemTags.SWORDS)) {
			return Type.SLASH;
		}
		if (weapon.is(ItemTags.PICKAXES) || weapon.is(ItemTags.SPEARS) || weapon.is(Items.TRIDENT)) {
			return Type.PIERCE;
		}
		if (weapon.is(ItemTags.HOES)) {
			return Type.CHOP;
		}
		if (weapon.isEmpty()) {
			return null;
		}
		// Maces, shovels, clubs, anything else swung hard enough: a blunt blow.
		return Type.CRUSH;
	}

	/**
	 * A shot from a gun mod: its bullet entity (TaCZ and others), or a damage type named for bullets
	 * (some guns deal their damage as if the shooter struck directly).
	 */
	public static boolean isBulletHit(DamageSource source) {
		if (source.getDirectEntity() instanceof Projectile projectile && !(projectile instanceof AbstractArrow)
			&& io.github.trapnouz.deadwake.noise.Gunfire.isBullet(projectile)) {
			return true;
		}
		return source.typeHolder().unwrapKey()
			.map(key -> key.identifier().getPath().contains("bullet"))
			.orElse(false);
	}

	/** Whether a blow cuts deep enough to take a head off: an axe, a sword or a hoe. Bullets, arrows and clubs don't. */
	public static boolean severs(DamageSource source) {
		Type type = typeOf(source);
		return type == Type.CHOP || type == Type.SLASH;
	}

	/** Records the mark a blow leaves, if it lands on the head or torso. */
	public static void onHit(Zombie zombie, DamageSource source, ZombieInjuries.Zone zone, Vec3 hit) {
		if (!DeadwakeConfig.get().weaponWounds || (zone != ZombieInjuries.Zone.HEAD && zone != ZombieInjuries.Zone.BODY)) {
			return;
		}
		Type type = typeOf(source);
		if (type == null) {
			return;
		}
		ZombieKind kind = ZombieKind.of(zombie);
		byte part = zone == ZombieInjuries.Zone.HEAD ? HEAD : BODY;
		if (kind == ZombieKind.CRAWLER && part == BODY) {
			return;
		}
		Vec3 direction = attackDirection(source, zombie, hit);
		Optional<Mark> mark = locate(zombie, kind, part, hit, direction, type);
		if (mark.isEmpty()) {
			return;
		}
		List<Mark> marks = new ArrayList<>(get(zombie));
		marks.add(mark.get());
		while (marks.size() > MAX_MARKS) {
			marks.removeFirst();
		}
		zombie.setAttached(MARKS, List.copyOf(marks));
	}

	private static Vec3 attackDirection(DamageSource source, Zombie zombie, Vec3 hit) {
		Entity direct = source.getDirectEntity();
		if (direct instanceof Projectile projectile && projectile.getDeltaMovement().lengthSqr() > 1.0E-4) {
			return projectile.getDeltaMovement().normalize();
		}
		if (direct instanceof LivingEntity attacker) {
			return attacker.getLookAngle();
		}
		return hit.subtract(zombie.position().add(0, zombie.getBbHeight() * 0.5, 0)).scale(-1).normalize();
	}

	/**
	 * Works out where on the part's box the blow went in: the hit point and the blow's direction are
	 * taken into the part's own model space (as the renderer draws it), then traced into the box.
	 */
	static Optional<Mark> locate(Zombie zombie, ZombieKind kind, byte part, Vec3 hit, Vec3 direction, Type type) {
		float scale = modelScale(kind) * zombie.getScale();
		float bodyYaw = zombie.yBodyRot;
		// World -> model space (16 units a block, y down, the model faces -Z).
		double[] p = toModel(hit.subtract(zombie.position()), bodyYaw, scale, true);
		double[] d = toModel(direction, bodyYaw, 1.0F, false);
		float[] box = box(kind, part);
		if (part == HEAD) {
			// The head turns on the neck: into the head's own frame.
			float pivotY = kind == ZombieKind.CRAWLER ? 21.0F : 0.0F;
			float pivotZ = kind == ZombieKind.CRAWLER ? -3.5F : 0.0F;
			p[1] -= pivotY;
			p[2] -= pivotZ;
			double yaw = Mth.wrapDegrees(zombie.getYHeadRot() - bodyYaw) * Mth.DEG_TO_RAD;
			rotateY(p, -yaw);
			rotateY(d, -yaw);
			if (kind == ZombieKind.CRAWLER) {
				// Its raised head sits low; the hit box is the whole low body, so aim at the head's middle height.
				p[1] = Mth.clamp(p[1], box[1] + 1, box[1] + box[4] - 1);
			}
		}
		// Trace from outside the box along the blow until it enters.
		double[] start = {p[0] - d[0] * 24, p[1] - d[1] * 24, p[2] - d[2] * 24};
		double tEnter = -1e9;
		double tExit = 1e9;
		int face = -1;
		for (int axis = 0; axis < 3; axis++) {
			double min = box[axis];
			double max = box[axis] + box[axis + 3];
			if (Math.abs(d[axis]) < 1e-6) {
				if (start[axis] < min || start[axis] > max) {
					tEnter = 1e9;
				}
				continue;
			}
			double t1 = (min - start[axis]) / d[axis];
			double t2 = (max - start[axis]) / d[axis];
			int f1 = axis * 2;
			int f2 = axis * 2 + 1;
			if (t1 > t2) {
				double tmp = t1;
				t1 = t2;
				t2 = tmp;
				int ft = f1;
				f1 = f2;
				f2 = ft;
			}
			if (t1 > tEnter) {
				tEnter = t1;
				face = f1;
			}
			tExit = Math.min(tExit, t2);
		}
		double[] at;
		if (face >= 0 && tEnter <= tExit && tEnter < 1e8) {
			at = new double[] {start[0] + d[0] * tEnter, start[1] + d[1] * tEnter, start[2] + d[2] * tEnter};
		} else {
			// The hit box is bigger than the model: use the nearest face to the hit point.
			at = new double[] {Mth.clamp(p[0], box[0], box[0] + box[3]), Mth.clamp(p[1], box[1], box[1] + box[4]),
				Mth.clamp(p[2], box[2], box[2] + box[5])};
			double best = 1e9;
			for (int axis = 0; axis < 3; axis++) {
				double toMin = Math.abs(p[axis] - box[axis]);
				double toMax = Math.abs(p[axis] - (box[axis] + box[axis + 3]));
				if (toMin < best) {
					best = toMin;
					face = axis * 2;
				}
				if (toMax < best) {
					best = toMax;
					face = axis * 2 + 1;
				}
			}
		}
		int[] axes = faceAxes(face);
		float s = (float) Mth.clamp((at[axes[0]] - box[axes[0]]) / box[axes[0] + 3], 0.18, 0.82);
		float t = (float) Mth.clamp((at[axes[1]] - box[axes[1]]) / box[axes[1] + 3], 0.18, 0.82);
		// Which way a cut runs across the face: the blade's sweep across it.
		double sweepA = d[axes[0]];
		double sweepB = d[axes[1]];
		float angle;
		var random = zombie.getRandom();
		if (type == Type.CHOP) {
			// An axe comes down through the face: mostly along the face's vertical, or the look direction on top.
			angle = face / 2 == 1 ? (float) Math.toDegrees(Math.atan2(sweepB, sweepA)) : 90.0F + (random.nextFloat() - 0.5F) * 40.0F;
		} else if (type == Type.SLASH) {
			angle = (random.nextBoolean() ? 35.0F : -35.0F) + (random.nextFloat() - 0.5F) * 30.0F;
		} else {
			angle = random.nextFloat() * 180.0F;
		}
		return Optional.of(new Mark(part, (byte) face, s, t, angle, (byte) type.ordinal()));
	}

	/**
	 * A world-space offset (from the entity's feet) or direction into model space, undoing the
	 * renderer's turn to face its body yaw, its flip (scale -1, -1, 1), its scale and its drop of 1.501.
	 */
	private static double[] toModel(Vec3 v, float bodyYaw, float scale, boolean point) {
		double angle = -(180.0F - bodyYaw) * Mth.DEG_TO_RAD;
		double cos = Math.cos(angle);
		double sin = Math.sin(angle);
		double x = v.x * cos + v.z * sin;
		double z = -v.x * sin + v.z * cos;
		double y = v.y;
		if (point) {
			return new double[] {-x / scale * 16.0, (1.501 - y / scale) * 16.0, z / scale * 16.0};
		}
		double len = Math.sqrt(x * x + y * y + z * z);
		return new double[] {-x / len, -y / len, z / len};
	}

	private static void rotateY(double[] v, double angle) {
		double cos = Math.cos(angle);
		double sin = Math.sin(angle);
		double x = v[0] * cos + v[2] * sin;
		double z = -v[0] * sin + v[2] * cos;
		v[0] = x;
		v[2] = z;
	}
}
