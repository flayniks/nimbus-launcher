package dev.flayniks.nimbus;

import org.lwjgl.opengl.ContextCapabilities;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

/**
 * The loading screen where Forge has none of its own (up to 1.7.2, and later when it's switched off): the game shows
 * one picture and is then busy until it's done. But it can't get anywhere without loading classes, and the Weaver
 * hears of every one, so that's when the next picture is drawn. It never names a class of the game's: the Weaver
 * knows this one long before there are any.
 */
public final class EarlyScreen {
	private EarlyScreen() {
	}

	/** How many classes it takes to get two thirds of the way; there are more with more mods, so the bar slows down. */
	private static final float SOME = 250f;
	private static final long EVERY = 33_000_000L;

	private static volatile Thread thread;
	private static boolean busy;
	private static int classes;
	private static long born;
	private static long last;

	/** From here on; called where the game would show its own picture, which it then doesn't. */
	static void start() {
		thread = Thread.currentThread();
		classes = 0;
		born = System.nanoTime();
		frame(0f);
	}

	/** The game is about to load another class. */
	public static void step() {
		if (thread != Thread.currentThread() || busy) return;
		classes++;
		if (System.nanoTime() - last < EVERY) return;
		frame(0.97f * (1f - (float) Math.exp(-classes / SOME)));
	}

	static void stop() {
		if (thread == null) return;
		frame(1f);
		thread = null;
		if (System.getProperty("nimbus.debug") != null) System.out.println("[Nimbus] loading took " + classes + " classes and " + (System.nanoTime() - born) / 1_000_000L + " ms");
	}

	private static void frame(float at) {
		busy = true;
		try {
			// not into a list of things to draw later, nor into a picture that's being made
			if (GL11.glGetInteger(GL11.GL_LIST_INDEX) != 0 || elsewhere()) return;
			GL11.glPushAttrib(GL11.GL_VIEWPORT_BIT | GL11.GL_TRANSFORM_BIT | GL11.GL_SCISSOR_BIT | GL11.GL_COLOR_BUFFER_BIT);
			GL11.glDisable(GL11.GL_SCISSOR_TEST);
			GL11.glViewport(0, 0, Display.getWidth(), Display.getHeight());
			GL11.glClearColor(0f, 0f, 0f, 1f);
			GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
			Splash.paint(at, (System.nanoTime() - born) / 1_000_000L);
			GL11.glPopAttrib();
			Display.swapBuffers();
			Display.processMessages(); // or the system takes the window for a frozen one
		} catch (Throwable t) {
			thread = null; // then without
			System.err.println("[Nimbus] The loading screen stopped: " + t);
		} finally {
			last = System.nanoTime();
			busy = false;
		}
	}

	private static boolean elsewhere() {
		ContextCapabilities can = GLContext.getCapabilities();
		return (can.OpenGL30 || can.GL_ARB_framebuffer_object || can.GL_EXT_framebuffer_object) && GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING) != 0;
	}
}
