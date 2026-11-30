package io.github.trapnouz.deadwake.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.trapnouz.deadwake.zombie.WoundMarks;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3fc;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A head or torso with weapon marks carved into it. The box is rebuilt from half-unit voxels; the
 * voxels a blow removed leave a hole shaped like the weapon, and its walls show the layers it cut
 * through: raw flesh at the skin, then bone (the skull, on a head), then darker tissue deeper in.
 * The outside keeps the model's own skin, sampled from the same texture coordinates as the box.
 */
public final class WoundMesh {
	/** Voxels per model unit. */
	private static final int RES = 2;
	private static final Map<Key, WoundMesh> CACHE = new LinkedHashMap<>(64, 0.75F, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Key, WoundMesh> eldest) {
			return this.size() > 96;
		}
	};

	private record Key(List<WoundMarks.Mark> marks, byte part, ModelPart.Cube cube) {
		@Override
		public boolean equals(Object o) {
			return o instanceof Key k && k.part == this.part && k.cube == this.cube && k.marks.equals(this.marks);
		}

		@Override
		public int hashCode() {
			return (this.marks.hashCode() * 31 + this.part) * 31 + System.identityHashCode(this.cube);
		}
	}

	/** Quads: per vertex x, y, z (model units), u, v, the face normal and a tint; four vertices a quad. */
	private final float[] skin;
	private final float[] flesh;

	private WoundMesh(float[] skin, float[] flesh) {
		this.skin = skin;
		this.flesh = flesh;
	}

	public static WoundMesh get(List<WoundMarks.Mark> marks, byte part, ModelPart.Cube cube) {
		return CACHE.computeIfAbsent(new Key(marks, part, cube), k -> build(marks, part, cube));
	}

	public void emitSkin(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, int color) {
		emit(this.skin, pose, buffer, light, overlay, color);
	}

	public void emitFlesh(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay) {
		emit(this.flesh, pose, buffer, light, overlay, -1);
	}

	private static void emit(float[] q, PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, int color) {
		for (int i = 0; i < q.length; i += 9) {
			int tint = color == -1 ? Float.floatToRawIntBits(q[i + 8]) : color;
			buffer.addVertex(pose, q[i] / 16.0F, q[i + 1] / 16.0F, q[i + 2] / 16.0F).setColor(tint).setUv(q[i + 3], q[i + 4])
				.setOverlay(overlay).setLight(light).setNormal(pose, q[i + 5], q[i + 6], q[i + 7]);
		}
	}

	// ------------------------------------------------------------------ building

	private static WoundMesh build(List<WoundMarks.Mark> marks, byte part, ModelPart.Cube cube) {
		float[] min = {cube.minX, cube.minY, cube.minZ};
		float[] max = {cube.maxX, cube.maxY, cube.maxZ};
		int[] n = new int[3];
		for (int a = 0; a < 3; a++) {
			n[a] = Math.max(1, Math.round((max[a] - min[a]) * RES));
		}
		boolean[][][] solid = new boolean[n[0]][n[1]][n[2]];
		for (boolean[][] plane : solid) {
			for (boolean[] row : plane) {
				java.util.Arrays.fill(row, true);
			}
		}
		for (WoundMarks.Mark mark : marks) {
			if (mark.part() == part) {
				carve(solid, n, mark);
			}
		}

		FaceMap[] faces = new FaceMap[6];
		for (ModelPart.Polygon polygon : cube.polygons) {
			Vector3fc normal = polygon.normal();
			int face = normal.x() < -0.5F ? 0 : normal.x() > 0.5F ? 1 : normal.y() < -0.5F ? 2 : normal.y() > 0.5F ? 3 : normal.z() < -0.5F ? 4 : 5;
			faces[face] = new FaceMap(polygon.vertices());
		}

		FloatList skin = new FloatList();
		FloatList flesh = new FloatList();
		float step = 1.0F / RES;
		int[] d = new int[3];
		for (int x = 0; x < n[0]; x++) {
			for (int y = 0; y < n[1]; y++) {
				for (int z = 0; z < n[2]; z++) {
					if (!solid[x][y][z]) {
						continue;
					}
					for (int face = 0; face < 6; face++) {
						int axis = face / 2;
						int dir = (face % 2) * 2 - 1;
						d[0] = x;
						d[1] = y;
						d[2] = z;
						d[axis] += dir;
						boolean outside = d[axis] < 0 || d[axis] >= n[axis];
						if (!outside && solid[d[0]][d[1]][d[2]]) {
							continue;
						}
						// The four corners of this voxel's face.
						float[][] corners = corners(min, step, x, y, z, face);
						float nx = axis == 0 ? dir : 0;
						float ny = axis == 1 ? dir : 0;
						float nz = axis == 2 ? dir : 0;
						if (outside) {
							FaceMap map = faces[face];
							if (map == null) {
								continue;
							}
							// Blood stains the skin round the edge of a wound.
							float tint = Float.intBitsToFloat(stain(solid, n, x, y, z, axis));
							for (float[] c : corners) {
								float[] uv = map.uv(c);
								skin.add(c[0], c[1], c[2], uv[0], uv[1], nx, ny, nz, tint);
							}
						} else {
							// A wall of the wound: which layer it cut through depends on how deep this is.
							int depth = Math.min(Math.min(Math.min(x, n[0] - 1 - x), Math.min(y, n[1] - 1 - y)), Math.min(z, n[2] - 1 - z));
							int band = depth == 0 ? 0 : part == WoundMarks.HEAD ? (depth == 1 ? 1 : 3) : (depth == 1 ? 0 : ((x + y * 3) % 5 == 0 ? 1 : 2));
							int tile = Math.floorMod(x * 73 + y * 31 + z * 17 + face, 4);
							float u0 = tile * 0.25F;
							float v0 = band * 0.25F;
							float[][] uvs = {{u0, v0}, {u0 + 0.25F, v0}, {u0 + 0.25F, v0 + 0.25F}, {u0, v0 + 0.25F}};
							float tint = Float.intBitsToFloat(0xFFFFFFFF);
							for (int i = 0; i < 4; i++) {
								flesh.add(corners[i][0], corners[i][1], corners[i][2], uvs[i][0], uvs[i][1], nx, ny, nz, tint);
							}
						}
					}
				}
			}
		}
		return new WoundMesh(skin.toArray(), flesh.toArray());
	}

	/** A dark red tint for skin next to a wound, fading out over a couple of voxels; white elsewhere. */
	private static int stain(boolean[][][] solid, int[] n, int x, int y, int z, int axis) {
		int[] axes = axis == 0 ? new int[] {1, 2} : axis == 1 ? new int[] {0, 2} : new int[] {0, 1};
		int[] p = {x, y, z};
		int best = 99;
		for (int da = -2; da <= 2; da++) {
			for (int db = -2; db <= 2; db++) {
				int[] q = p.clone();
				q[axes[0]] += da;
				q[axes[1]] += db;
				if (q[axes[0]] < 0 || q[axes[1]] < 0 || q[axes[0]] >= n[axes[0]] || q[axes[1]] >= n[axes[1]]) {
					continue;
				}
				if (!solid[q[0]][q[1]][q[2]]) {
					best = Math.min(best, Math.max(Math.abs(da), Math.abs(db)));
				}
			}
		}
		return switch (best) {
			case 1 -> 0xFF8A2A24;
			case 2 -> 0xFFC07068;
			default -> 0xFFFFFFFF;
		};
	}

	/** Removes the voxels a mark's weapon went through. */
	private static void carve(boolean[][][] solid, int[] n, WoundMarks.Mark mark) {
		int face = mark.face();
		int axis = face / 2;
		boolean positive = face % 2 == 1;
		int[] axes = WoundMarks.faceAxes(face);
		double ca = mark.s() * n[axes[0]];
		double cb = mark.t() * n[axes[1]];
		double angle = Math.toRadians(mark.angle());
		double cos = Math.cos(angle);
		double sin = Math.sin(angle);
		WoundMarks.Type type = mark.kind();
		int[] c = new int[3];
		for (c[0] = 0; c[0] < n[0]; c[0]++) {
			for (c[1] = 0; c[1] < n[1]; c[1]++) {
				for (c[2] = 0; c[2] < n[2]; c[2]++) {
					double depth = positive ? n[axis] - (c[axis] + 0.5) : c[axis] + 0.5;
					double da = c[axes[0]] + 0.5 - ca;
					double db = c[axes[1]] + 0.5 - cb;
					double along = da * cos + db * sin;
					double across = -da * sin + db * cos;
					if (depth < reach(type, along, across, depth)) {
						solid[c[0]][c[1]][c[2]] = false;
					}
				}
			}
		}
	}

	/**
	 * How deep (in voxels, half a unit each) a weapon cuts at a point of the face: 0 where it didn't
	 * touch. Along/across are measured along the cut and across it.
	 */
	private static double reach(WoundMarks.Type type, double along, double across, double depth) {
		switch (type) {
			case CHOP -> {
				// A wedge: wide at the surface, narrowing as it goes in, deepest in the middle of the cut.
				double half = 6.5;
				double width = depth < 1.5 ? 1.6 : depth < 3.5 ? 1.1 : 0.6;
				if (Math.abs(along) > half || Math.abs(across) > width) {
					return 0;
				}
				double k = along / half;
				return 6.5 * (1 - k * k) + 0.6;
			}
			case SLASH -> {
				// Long and shallow.
				double half = 7.5;
				if (Math.abs(along) > half || Math.abs(across) > 0.6) {
					return 0;
				}
				double k = along / half;
				return 2.4 * (1 - k * k) + 0.6;
			}
			case CRUSH -> {
				// A bowl, deepest at the point of impact.
				double r = Math.sqrt(along * along + across * across);
				if (r > 3.8) {
					return 0;
				}
				double k = r / 4.0;
				return 2.8 * (1 - k * k) + 0.4;
			}
			case PIERCE -> {
				return Math.sqrt(along * along + across * across) <= 1.1 ? 7.5 : 0;
			}
			case HOLE -> {
				return Math.sqrt(along * along + across * across) <= 0.75 ? 6.0 : 0;
			}
		}
		return 0;
	}

	private static float[][] corners(float[] min, float step, int x, int y, int z, int face) {
		float x0 = min[0] + x * step;
		float y0 = min[1] + y * step;
		float z0 = min[2] + z * step;
		float x1 = x0 + step;
		float y1 = y0 + step;
		float z1 = z0 + step;
		return switch (face) {
			case 0 -> new float[][] {{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}};
			case 1 -> new float[][] {{x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}};
			case 2 -> new float[][] {{x0, y0, z1}, {x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}};
			case 3 -> new float[][] {{x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}};
			case 4 -> new float[][] {{x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}, {x1, y1, z0}};
			default -> new float[][] {{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}};
		};
	}

	/** Texture coordinates across one face of the box, from its polygon's corners. */
	private record FaceMap(float[] p0, float[] e1, float[] e3, float[] uv0, float[] du1, float[] du3) {
		FaceMap(ModelPart.Vertex[] v) {
			this(new float[] {v[0].x(), v[0].y(), v[0].z()},
				new float[] {v[1].x() - v[0].x(), v[1].y() - v[0].y(), v[1].z() - v[0].z()},
				new float[] {v[3].x() - v[0].x(), v[3].y() - v[0].y(), v[3].z() - v[0].z()},
				new float[] {v[0].u(), v[0].v()},
				new float[] {v[1].u() - v[0].u(), v[1].v() - v[0].v()},
				new float[] {v[3].u() - v[0].u(), v[3].v() - v[0].v()});
		}

		float[] uv(float[] p) {
			float s = project(p, this.e1);
			float t = project(p, this.e3);
			return new float[] {this.uv0[0] + s * this.du1[0] + t * this.du3[0], this.uv0[1] + s * this.du1[1] + t * this.du3[1]};
		}

		private float project(float[] p, float[] e) {
			float len = e[0] * e[0] + e[1] * e[1] + e[2] * e[2];
			if (len < 1e-6F) {
				return 0;
			}
			return ((p[0] - this.p0[0]) * e[0] + (p[1] - this.p0[1]) * e[1] + (p[2] - this.p0[2]) * e[2]) / len;
		}
	}

	private static final class FloatList {
		private float[] data = new float[1024];
		private int size;

		void add(float... values) {
			if (this.size + values.length > this.data.length) {
				this.data = java.util.Arrays.copyOf(this.data, Math.max(this.data.length * 2, this.size + values.length));
			}
			System.arraycopy(values, 0, this.data, this.size, values.length);
			this.size += values.length;
		}

		float[] toArray() {
			return java.util.Arrays.copyOf(this.data, this.size);
		}
	}
}
