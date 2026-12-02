package io.github.trapnouz.deadwake.client;

import net.fabricmc.api.ClientModInitializer;

public class DeadwakeClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ZombieVisuals.init();
		io.github.trapnouz.deadwake.client.ragdoll.Ragdolls.init();
		io.github.trapnouz.deadwake.client.voice.VoiceClient.init();
		io.github.trapnouz.deadwake.client.airdrop.AirdropClient.init();
		WalkerSkins.init();
		ConditionHud.init();
		DayHud.init();
		VignetteHud.init();
		MedicalTooltips.init();
		MedicalAnimations.init();
		io.github.trapnouz.deadwake.client.compat.PunchyCompat.init();
		io.github.trapnouz.deadwake.client.compat.EmfCompat.init();
		io.github.trapnouz.deadwake.client.backpack.BackpackClient.init();
	}
}
