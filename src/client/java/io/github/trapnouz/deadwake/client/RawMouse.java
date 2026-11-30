package io.github.trapnouz.deadwake.client;

import io.github.trapnouz.deadwake.Deadwake;
import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.sdl.SDL_Event;
import org.lwjgl.sdl.SDL_EventFilter;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Counts left-button presses straight from the window system, before any mod can intercept them.
 * The settings screen compares this with the clicks it was actually sent, so it can still react
 * when a launcher or mod swallows click events (OneConfig's mod list on macOS did).
 */
public final class RawMouse {
	private static final AtomicInteger PRESSES = new AtomicInteger();
	private static boolean started;
	private static boolean working;
	@SuppressWarnings("unused") // Kept so the native callback isn't freed.
	private static SDL_EventFilter watch;

	private RawMouse() {
	}

	/** Starts watching (once); false if this platform can't be watched. */
	public static synchronized boolean start() {
		if (!started) {
			started = true;
			try {
				watch = SDL_EventFilter.create((userdata, event) -> {
					SDL_Event e = SDL_Event.create(event);
					if (e.type() == SDLEvents.SDL_EVENT_MOUSE_BUTTON_DOWN && e.button().button() == SDLMouse.SDL_BUTTON_LEFT) {
						PRESSES.incrementAndGet();
					}
					return true;
				});
				working = SDLEvents.SDL_AddEventWatch(watch, 0L);
			} catch (Throwable t) {
				Deadwake.LOGGER.warn("Couldn't watch the mouse directly; settings clicks rely on click events", t);
				working = false;
			}
		}
		return working;
	}

	/** How many left presses the window has seen since the game started. */
	public static int presses() {
		return PRESSES.get();
	}

	/** Whether the left button is held right now. */
	public static boolean leftDown() {
		try {
			return (SDLMouse.SDL_GetMouseState(null, null) & SDLMouse.SDL_BUTTON_LMASK) != 0;
		} catch (Throwable t) {
			return false;
		}
	}
}
