package dev.flayniks.nimbus;

import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;
//#if MC >= 10700
import java.util.Iterator;
//#endif
//#if MC >= 10800
import net.minecraftforge.fml.common.ProgressManager;
//#elif MC >= 10700
import cpw.mods.fml.common.ProgressManager;
//#endif

/** The loading screen: over Forge's own, on the thread Forge draws that from (or see EarlyScreen). */
final class Splash {
	private Splash() {
	}

	//#if MC >= 10700
	private static long born = -1L;
	private static float shown;

	/** How far Forge is: each bar is a part of the one before it. */
	private static float progress() {
		float at = 0f;
		float part = 1f;
		Iterator<ProgressManager.ProgressBar> bars = ProgressManager.barIterator();
		while (bars.hasNext()) {
			ProgressManager.ProgressBar b = bars.next();
			int steps = Math.max(1, b.getSteps());
			at += part * Math.max(0, b.getStep() - 1) / steps;
			part /= steps;
		}
		return at;
	}

	/** One more, on the screen and behind it, for when Forge has cleared its own away. */
	static void last() throws org.lwjgl.LWJGLException {
		shown = 1f;
		frame();
		Display.swapBuffers();
		frame();
		GL11.glClearColor(0f, 0f, 0f, 1f); // Forge left it white
	}

	static void frame() {
		long now = System.nanoTime() / 1_000_000L;
		if (born < 0) born = now;
		try {
			// never backwards, and smoothly
			shown += Math.max(0f, Math.min(1f, progress()) - shown) * 0.08f;
		} catch (Throwable ignored) {
			// bars come and go on the other thread
		}
		paint(shown, now - born);
	}
	//#endif

	static void paint(float at, long age) {
		int w = Math.max(1, Display.getWidth());
		int h = Math.max(1, Display.getHeight());
		int s = 1;
		while (s < 8 && w / (s + 1) >= 320 && h / (s + 1) >= 240) s++;
		GL11.glMatrixMode(GL11.GL_PROJECTION);
		GL11.glPushMatrix();
		GL11.glLoadIdentity();
		GL11.glOrtho(0, w / (double) s, h / (double) s, 0, -1, 1);
		GL11.glMatrixMode(GL11.GL_MODELVIEW);
		GL11.glPushMatrix();
		GL11.glLoadIdentity();
		GuiCanvas c = new GuiCanvas((w + s - 1) / s, (h + s - 1) / s, s);
		NimbusArt.loading(c, at, 1f, 1f, true, age, false);
		c.done();
		GL11.glPopMatrix();
		GL11.glMatrixMode(GL11.GL_PROJECTION);
		GL11.glPopMatrix();
		GL11.glMatrixMode(GL11.GL_MODELVIEW);
	}
}
