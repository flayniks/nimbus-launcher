package dev.flayniks.nimbus;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Window;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWCharModsCallback;
import org.lwjgl.glfw.GLFWCursorPosCallback;
import org.lwjgl.glfw.GLFWFramebufferSizeCallback;
import org.lwjgl.glfw.GLFWKeyCallback;
import org.lwjgl.glfw.GLFWMouseButtonCallback;
import org.lwjgl.glfw.GLFWWindowFocusCallback;
import org.lwjgl.glfw.GLFWWindowPosCallback;
import org.lwjgl.glfw.GLFWWindowSizeCallback;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

/**
 * The loading screen of 1.13, which has none: the game shows one picture and is then busy until it's done. But all it
 * loads has a name, a ResourceLocation, and whenever another of those is made the next picture is drawn.
 */
final class EarlyScreen {
	private EarlyScreen() {
	}

	/** How many names it takes to get two thirds of the way; there are more with more mods, so the bar slows down. */
	private static final float SOME = 450_000f;
	private static final long EVERY = 33_000_000L;

	private static volatile Thread thread;
	private static boolean busy;
	private static int names;
	private static long born;
	private static long last;

	// what the game listens to; it isn't ready for any of it yet
	private static long window;
	private static GLFWFramebufferSizeCallback inner;
	private static GLFWWindowSizeCallback outer;
	private static GLFWWindowPosCallback place;
	private static GLFWWindowFocusCallback focus;
	private static GLFWCursorPosCallback cursor;
	private static GLFWMouseButtonCallback click;
	private static GLFWKeyCallback key;
	private static GLFWCharModsCallback typed;

	/** From here on; there's a window by now. */
	static void start() {
		if (thread != null) return;
		window = Compat.window().getWindow();
		inner = GLFW.glfwSetFramebufferSizeCallback(window, null);
		outer = GLFW.glfwSetWindowSizeCallback(window, null);
		place = GLFW.glfwSetWindowPosCallback(window, null);
		focus = GLFW.glfwSetWindowFocusCallback(window, null);
		cursor = GLFW.glfwSetCursorPosCallback(window, null);
		click = GLFW.glfwSetMouseButtonCallback(window, null);
		key = GLFW.glfwSetKeyCallback(window, null);
		typed = GLFW.glfwSetCharModsCallback(window, null);
		Compat.window().resize();
		names = 0;
		born = System.nanoTime() - 900_000_000L; // Forge is busy with the mods first: the logo is there from the start
		thread = Thread.currentThread();
		frame(0f);
	}

	/** Another name: one of very many, on any thread. */
	static void step() {
		if (thread != Thread.currentThread() || busy) return;
		names++;
		if ((names & 7) != 0 || System.nanoTime() - last < EVERY) return;
		frame(0.97f * (1f - (float) Math.exp(-names / SOME)));
	}

	static void stop() {
		if (thread == null) return;
		frame(1f);
		thread = null;
		GLFW.glfwSetFramebufferSizeCallback(window, inner);
		GLFW.glfwSetWindowSizeCallback(window, outer);
		GLFW.glfwSetWindowPosCallback(window, place);
		GLFW.glfwSetWindowFocusCallback(window, focus);
		GLFW.glfwSetCursorPosCallback(window, cursor);
		GLFW.glfwSetMouseButtonCallback(window, click);
		GLFW.glfwSetKeyCallback(window, key);
		GLFW.glfwSetCharModsCallback(window, typed);
		int[] a = new int[1];
		int[] b = new int[1];
		GLFW.glfwGetWindowPos(window, a, b);
		if (place != null) place.invoke(window, a[0], b[0]);
		if (focus != null) focus.invoke(window, GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE);
		if (System.getProperty("nimbus.debug") != null) System.out.println("[Nimbus] loading took " + names + " names and " + (System.nanoTime() - born) / 1_000_000L + " ms");
	}

	/** Whatever happened to the window's size since the game last looked. */
	private static void size() {
		int[] w = new int[1];
		int[] h = new int[1];
		GLFW.glfwGetFramebufferSize(window, w, h);
		if (w[0] <= 0 || h[0] <= 0 || w[0] == Compat.window().getWidth() && h[0] == Compat.window().getHeight()) return;
		int fw = w[0];
		int fh = h[0];
		GLFW.glfwGetWindowSize(window, w, h);
		if (outer != null) outer.invoke(window, w[0], h[0]);
		if (inner != null) inner.invoke(window, fw, fh);
	}

	private static void set(int what, boolean on) {
		switch (what) {
			case GL11.GL_BLEND -> {
				if (on) GlStateManager.enableBlend();
				else GlStateManager.disableBlend();
			}
			case GL11.GL_ALPHA_TEST -> {
				if (on) GlStateManager.enableAlphaTest();
				else GlStateManager.disableAlphaTest();
			}
			case GL11.GL_LIGHTING -> {
				if (on) GlStateManager.enableLighting();
				else GlStateManager.disableLighting();
			}
			default -> {
				if (on) GlStateManager.enableTexture();
				else GlStateManager.disableTexture();
			}
		}
	}

	private static final int[] SWITCHES = {GL11.GL_BLEND, GL11.GL_ALPHA_TEST, GL11.GL_LIGHTING, GL11.GL_TEXTURE_2D};

	private static void frame(float at) {
		busy = true;
		try {
			// not into a list of things to draw later, nor into a picture that's being made
			if (GL11.glGetInteger(GL11.GL_LIST_INDEX) != 0 || GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING) != 0 || GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) != GL13.GL_TEXTURE0) return;
			// the game remembers what it has switched on, so it's all put back the game's way
			boolean[] was = new boolean[SWITCHES.length];
			for (int i = 0; i < was.length; i++) was[i] = GL11.glIsEnabled(SWITCHES[i]);
			int[] mix = {GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB), GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA)};
			int picture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
			size();
			Window w = Compat.window();
			GL11.glPushAttrib(GL11.GL_VIEWPORT_BIT | GL11.GL_TRANSFORM_BIT | GL11.GL_SCISSOR_BIT | GL11.GL_DEPTH_BUFFER_BIT);
			GL11.glDisable(GL11.GL_DEPTH_TEST);
			GL11.glDisable(GL11.GL_SCISSOR_TEST);
			GL11.glViewport(0, 0, w.getWidth(), w.getHeight());
			GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
			GL11.glMatrixMode(GL11.GL_PROJECTION);
			GL11.glPushMatrix();
			GL11.glLoadIdentity();
			GL11.glOrtho(0, w.getWidth() / w.getGuiScale(), w.getHeight() / w.getGuiScale(), 0, -1, 1);
			GL11.glMatrixMode(GL11.GL_MODELVIEW);
			GL11.glPushMatrix();
			GL11.glLoadIdentity();
			GlStateManager.enableTexture(); // so that the game knows it's on: the canvas doesn't ask it
			GuiCanvas c = new GuiCanvas();
			NimbusArt.loading(c, at, 1f, 1f, true, (System.nanoTime() - born) / 1_000_000L, false);
			c.done();
			GL11.glPopMatrix();
			GL11.glMatrixMode(GL11.GL_PROJECTION);
			GL11.glPopMatrix();
			GL11.glPopAttrib();
			for (int i = 0; i < was.length; i++) set(SWITCHES[i], was[i]);
			GlStateManager.blendFuncSeparate(mix[0], mix[1], mix[2], mix[3]);
			GlStateManager.bindTexture(picture);
			GLFW.glfwSwapBuffers(window);
			GLFW.glfwPollEvents(); // or the system takes the window for a frozen one
		} catch (Throwable t) {
			System.err.println("[Nimbus] The loading screen stopped: " + t);
			last = Long.MAX_VALUE / 2; // then without
			return;
		} finally {
			busy = false;
		}
		last = System.nanoTime();
	}
}
