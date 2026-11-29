package io.github.trapnouz.deadwake.client.compat;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import io.github.trapnouz.deadwake.client.DeadwakeConfigScreen;

/**
 * Gives Deadwake a Config button in Mod Menu and in mod lists that use the same API. Only loaded by
 * those mods, so Deadwake still runs without any of them installed.
 */
public class ModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return DeadwakeConfigScreen::new;
	}
}
