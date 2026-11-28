package io.github.trapnouz.deadwake.gametest.mixin;

import com.mojang.renderpearl.backend.opengl.GlBackend;
import org.lwjgl.sdl.SDLVideo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Test environment only: the headless X server used for automated tests has no sRGB-capable
 * framebuffer configs, so skip that one window attribute when the tests run there.
 */
@Mixin(GlBackend.class)
public abstract class GlBackendMixin {
	private static final int SDL_GL_FRAMEBUFFER_SRGB_CAPABLE = 22;

	@Redirect(method = "createWindow", at = @At(value = "INVOKE", target = "Lorg/lwjgl/sdl/SDLVideo;SDL_GL_SetAttribute(II)Z"), remap = false)
	private boolean deadwakeTest$skipSrgb(int attribute, int value) {
		if (attribute == SDL_GL_FRAMEBUFFER_SRGB_CAPABLE && System.getenv("DEADWAKE_HEADLESS_TEST") != null) {
			return SDLVideo.SDL_GL_SetAttribute(attribute, 0);
		}
		return SDLVideo.SDL_GL_SetAttribute(attribute, value);
	}
}
