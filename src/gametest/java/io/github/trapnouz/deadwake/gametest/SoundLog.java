package io.github.trapnouz.deadwake.gametest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Deadwake sounds the server played during the test run (filled in by SoundRecorderMixin). */
public final class SoundLog {
	/** One played sound: its id and how long the player had been using their item when it played. */
	public record Played(String id, int useTicks) {
	}

	public static final List<Played> PLAYED = Collections.synchronizedList(new ArrayList<>());

	private SoundLog() {
	}
}
