package dev.flayniks.nimbus;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import org.lwjgl.system.MemoryUtil;

/** Whole pictures into the game's own images at once: pixel by pixel is far too slow for a clip. */
final class Pixels {
	private Pixels() {
	}

	/** @param rgba red, green, blue and alpha of each pixel, which is how the game keeps them too */
	static void fill(NativeImage image, int w, int h, byte[] rgba) throws IOException {
		int size = w * h * 4;
		if (rgba.length < size || image.getWidth() != w || image.getHeight() != h) throw new IOException("not that size");
		long at = 0;
		try {
			// two long numbers in there: where the pixels are, and how much room they take
			for (Field f : NativeImage.class.getDeclaredFields()) {
				if (f.getType() != long.class || Modifier.isStatic(f.getModifiers())) continue;
				f.setAccessible(true);
				long v = f.getLong(image);
				if (v != size) at = v;
			}
		} catch (ReflectiveOperationException e) {
			throw new IOException("no way to the pixels", e);
		}
		if (at == 0) throw new IOException("the picture is closed");
		MemoryUtil.memByteBuffer(at, size).put(rgba, 0, size);
	}

	private static Object smooth;

	/** The game's sampler for smooth pictures (textures have had one since 1.21.11), of the type asked for. */
	static Object sampler(Class<?> type) throws ReflectiveOperationException {
		if (smooth != null) return smooth;
		for (Method cache : RenderSystem.class.getMethods()) {
			if (!Modifier.isStatic(cache.getModifiers()) || cache.getParameterCount() != 0 || cache.getReturnType().isPrimitive()) continue;
			for (Method m : cache.getReturnType().getMethods()) {
				Class<?>[] p = m.getParameterTypes();
				if (p.length != 1 || !p[0].isEnum() || m.getReturnType() != type) continue;
				for (Object way : p[0].getEnumConstants()) {
					if (!((Enum<?>) way).name().equals("LINEAR")) continue;
					Object s = m.invoke(cache.invoke(null), way);
					if (smooth == null || m.getName().equals("getClampToEdge")) smooth = s;
				}
			}
			if (smooth != null) return smooth;
		}
		throw new NoSuchMethodException("a smooth sampler");
	}
}
