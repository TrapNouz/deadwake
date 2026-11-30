package io.github.trapnouz.deadwake.client.gun;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.trapnouz.deadwake.Deadwake;
import io.github.trapnouz.deadwake.client.zombie.JsonModels;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The guns' models (made by tools/generate_guns.py): their model layers and textures, and the named
 * points in each (where the sights line up, the muzzle, where each hand holds it...).
 */
public final class GunAssets {
	public static final List<String> GUNS = List.of("pistol", "revolver", "pump_shotgun", "hunting_rifle", "assault_rifle");
	private static final Map<String, Map<String, Vector3f>> ANCHORS = new HashMap<>();

	private GunAssets() {
	}

	public static ModelLayerLocation layer(String gun) {
		return new ModelLayerLocation(Deadwake.id("gun/" + gun), "main");
	}

	public static Identifier texture(String gun) {
		return Deadwake.id("textures/entity/gun/" + gun + ".png");
	}

	public static void registerLayers() {
		for (String gun : GUNS) {
			ModelLayerRegistry.registerModelLayer(layer(gun), () -> JsonModels.load("gun/" + gun));
		}
	}

	/** A named point in the gun, in model units (x to the gun's left, y down, z back). */
	public static Vector3f anchor(String gun, String name) {
		Vector3f v = anchors(gun).get(name);
		return v == null ? new Vector3f() : new Vector3f(v);
	}

	private static Map<String, Vector3f> anchors(String gun) {
		return ANCHORS.computeIfAbsent(gun, g -> {
			Map<String, Vector3f> out = new HashMap<>();
			String path = "/assets/deadwake/models/entity/gun/" + g + ".json";
			try (InputStream in = GunAssets.class.getResourceAsStream(path)) {
				if (in != null) {
					JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
					for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("anchors").entrySet()) {
						var a = e.getValue().getAsJsonArray();
						out.put(e.getKey(), new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()));
					}
				}
			} catch (java.io.IOException | RuntimeException e) {
				Deadwake.LOGGER.warn("Couldn't read the anchors of {}", g, e);
			}
			return out;
		});
	}
}
