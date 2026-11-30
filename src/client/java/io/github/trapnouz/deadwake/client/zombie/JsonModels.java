package io.github.trapnouz.deadwake.client.zombie;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.trapnouz.deadwake.Deadwake;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Builds entity models from the JSON written by tools/generate_zombie_models.py, the same file the
 * textures were painted from.
 */
public final class JsonModels {
	private JsonModels() {
	}

	public static LayerDefinition load(String name) {
		String path = "/assets/deadwake/models/entity/" + name + ".json";
		try (InputStream in = JsonModels.class.getResourceAsStream(path)) {
			if (in == null) {
				throw new IllegalStateException("Missing " + path);
			}
			JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			MeshDefinition mesh = new MeshDefinition();
			for (Map.Entry<String, JsonElement> part : json.getAsJsonObject("parts").entrySet()) {
				addPart(mesh.getRoot(), part.getKey(), part.getValue().getAsJsonObject());
			}
			JsonArray size = json.getAsJsonArray("texture_size");
			return LayerDefinition.create(mesh, size.get(0).getAsInt(), size.get(1).getAsInt());
		} catch (java.io.IOException e) {
			throw new IllegalStateException("Couldn't read " + path, e);
		}
	}

	/**
	 * A kind's head and arms on their own, each centred on its middle (for severed parts), laid out
	 * like {@link io.github.trapnouz.deadwake.client.BodyPartModel}: head, hat, right_arm, left_arm.
	 */
	public static LayerDefinition bodyParts(String name) {
		String path = "/assets/deadwake/models/entity/" + name + ".json";
		try (InputStream in = JsonModels.class.getResourceAsStream(path)) {
			JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			JsonObject parts = json.getAsJsonObject("parts");
			MeshDefinition mesh = new MeshDefinition();
			JsonObject head = parts.getAsJsonObject("head");
			centred(mesh.getRoot(), "head", head);
			centred(mesh.getRoot(), "hat", head.getAsJsonObject("children").getAsJsonObject("hat"));
			centred(mesh.getRoot(), "right_arm", parts.getAsJsonObject("right_arm"));
			centred(mesh.getRoot(), "left_arm", parts.getAsJsonObject("left_arm"));
			JsonArray size = json.getAsJsonArray("texture_size");
			return LayerDefinition.create(mesh, size.get(0).getAsInt(), size.get(1).getAsInt());
		} catch (java.io.IOException | RuntimeException e) {
			throw new IllegalStateException("Couldn't read " + path, e);
		}
	}

	private static void centred(PartDefinition root, String name, JsonObject part) {
		CubeListBuilder cubes = CubeListBuilder.create();
		JsonArray list = part.getAsJsonArray("cubes");
		if (!list.isEmpty()) {
			JsonObject cube = list.get(0).getAsJsonObject();
			float[] uv = floats(cube.getAsJsonArray("uv"));
			float[] size = floats(cube.getAsJsonArray("size"));
			cubes.texOffs((int) uv[0], (int) uv[1]).addBox(-size[0] / 2, -size[1] / 2, -size[2] / 2, size[0], size[1], size[2],
				new CubeDeformation(cube.get("inflate").getAsFloat()));
		}
		root.addOrReplaceChild(name, cubes, PartPose.ZERO);
	}

	private static void addPart(PartDefinition parent, String name, JsonObject json) {
		CubeListBuilder cubes = CubeListBuilder.create();
		for (JsonElement element : json.getAsJsonArray("cubes")) {
			JsonObject cube = element.getAsJsonObject();
			float[] uv = floats(cube.getAsJsonArray("uv"));
			float[] from = floats(cube.getAsJsonArray("from"));
			float[] size = floats(cube.getAsJsonArray("size"));
			float inflate = cube.get("inflate").getAsFloat();
			cubes.texOffs((int) uv[0], (int) uv[1]).addBox(from[0], from[1], from[2], size[0], size[1], size[2], new CubeDeformation(inflate));
		}
		float[] pivot = floats(json.getAsJsonArray("pivot"));
		float[] rot = floats(json.getAsJsonArray("rotation"));
		PartDefinition part = parent.addOrReplaceChild(name, cubes,
			PartPose.offsetAndRotation(pivot[0], pivot[1], pivot[2], rot[0], rot[1], rot[2]));
		for (Map.Entry<String, JsonElement> child : json.getAsJsonObject("children").entrySet()) {
			addPart(part, child.getKey(), child.getValue().getAsJsonObject());
		}
	}

	private static float[] floats(JsonArray array) {
		float[] out = new float[array.size()];
		for (int i = 0; i < out.length; i++) {
			out[i] = array.get(i).getAsFloat();
		}
		return out;
	}

	static void warn(String message) {
		Deadwake.LOGGER.warn(message);
	}
}
