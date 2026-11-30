package io.github.trapnouz.deadwake.client.voice;

import io.github.trapnouz.deadwake.Deadwake;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.TargetDataLine;

/**
 * Listens to the default microphone on a background thread and keeps one number: how loud it is
 * right now. The sound itself is read into a small buffer, measured, and overwritten; it is never
 * stored, recorded or sent anywhere.
 */
public final class Microphone {
	private static final AudioFormat FORMAT = new AudioFormat(16000.0F, 16, 1, true, false);
	/** 50 ms of sound at a time. */
	private static final int CHUNK = 1600;

	private static volatile Thread thread;
	private static volatile boolean running;
	/** Loudness in decibels below full scale (-90 silent, 0 as loud as it gets), smoothed. */
	private static volatile float level = -90.0F;
	private static volatile String problem;

	private Microphone() {
	}

	/** Starts listening. Returns false (and says why in {@link #problem()}) if there's no usable microphone. */
	public static synchronized boolean start() {
		if (running) {
			return true;
		}
		TargetDataLine line;
		try {
			DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);
			if (!AudioSystem.isLineSupported(info)) {
				problem = "no microphone found";
				return false;
			}
			line = (TargetDataLine) AudioSystem.getLine(info);
			line.open(FORMAT, CHUNK * 4);
		} catch (LineUnavailableException | SecurityException | IllegalArgumentException e) {
			problem = "the microphone can't be opened (" + e.getMessage() + ")";
			return false;
		}
		problem = null;
		running = true;
		line.start();
		thread = new Thread(() -> listen(line), "Deadwake microphone level");
		thread.setDaemon(true);
		thread.start();
		return true;
	}

	private static void listen(TargetDataLine line) {
		byte[] buffer = new byte[CHUNK];
		try {
			while (running) {
				int read = line.read(buffer, 0, buffer.length);
				if (read <= 0) {
					continue;
				}
				level = smooth(level, decibels(buffer, read));
				// The samples are discarded: overwritten by the next read.
			}
		} finally {
			line.stop();
			line.close();
			level = -90.0F;
		}
	}

	/** Rises fast (a shout counts at once) and falls slowly (so a word doesn't flicker). */
	static float smooth(float current, float measured) {
		return measured > current ? current + (measured - current) * 0.6F : current + (measured - current) * 0.15F;
	}

	/** The RMS loudness of 16-bit little-endian samples, in dB below full scale. */
	public static float decibels(byte[] buffer, int length) {
		double sum = 0;
		int samples = length / 2;
		for (int i = 0; i + 1 < length; i += 2) {
			int s = (short) ((buffer[i] & 0xFF) | (buffer[i + 1] << 8));
			sum += (double) s * s;
		}
		double rms = Math.sqrt(sum / Math.max(1, samples)) / 32768.0;
		return (float) Math.max(-90.0, 20.0 * Math.log10(Math.max(rms, 1.0E-9)));
	}

	public static synchronized void stop() {
		running = false;
		thread = null;
	}

	public static boolean running() {
		return running;
	}

	public static float level() {
		return level;
	}

	public static String problem() {
		return problem;
	}

	/**
	 * How loud, 0 to 1, given the threshold (0 to 1): the threshold maps -60 dB (quiet speech at a
	 * desk mic) to -20 dB, and anything up to a shout at -6 dB scales from 0 to 1. Below it: -1.
	 */
	public static float loudness(float decibels, double threshold) {
		float floor = (float) (-60.0 + 40.0 * threshold);
		if (decibels < floor) {
			return -1.0F;
		}
		return Math.min(1.0F, (decibels - floor) / Math.max(1.0F, -6.0F - floor));
	}

	static void log(String message) {
		Deadwake.LOGGER.info("Voice: {}", message);
	}
}
