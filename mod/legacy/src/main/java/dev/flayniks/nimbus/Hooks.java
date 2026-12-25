package dev.flayniks.nimbus;

//#if MC >= 11600
import dev.flayniks.nimbus.mixin.ScreenAccess;
//#else
import net.minecraft.client.gui.components.events.GuiEventListener;
//#endif
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;
//#if MC < 11700
import org.lwjgl.opengl.GL11;
//#if MC >= 11500
import com.mojang.blaze3d.systems.RenderSystem;
//#else
import com.mojang.blaze3d.platform.GlStateManager;
//#endif
//#endif

/** What the mixins share. */
public final class Hooks {
	private Hooks() {
	}

	/** Puts a widget on a screen without the game drawing it. */
	@SuppressWarnings("unchecked")
	public static void addQuietly(Screen screen, AbstractWidget w) {
		//#if MC >= 11600
		((ScreenAccess) screen).nimbus$addWidget(w);
		//#else
		// the screen's own list; Forge 1.14 loads Screen before a mixin can get at it
		((java.util.List<GuiEventListener>) screen.children()).add(w);
		//#endif
	}

	/** Is the left button held right now? (The game itself only keeps track while no screen is open.) */
	public static boolean leftHeld() {
		try {
			return GLFW.glfwGetMouseButton(Compat.window().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
		} catch (Throwable t) {
			return false;
		}
	}

	private static Screen drawing;

	/** Right before a screen draws. */
	public static void beforeScreen() {
		drawing = Minecraft.getInstance().screen;
		if (drawing == null) return;
		GuiCanvas c = new GuiCanvas(true);
		CrazyFx.beforeScreen(c, drawing);
		c.done();
	}

	/** Right after. */
	public static void afterScreen() {
		if (drawing == null) return;
		MouseHandler mouse = Minecraft.getInstance().mouseHandler;
		int mx = (int) (mouse.xpos() * Compat.window().getGuiScaledWidth() / Math.max(1, Compat.window().getScreenWidth()));
		int my = (int) (mouse.ypos() * Compat.window().getGuiScaledHeight() / Math.max(1, Compat.window().getScreenHeight()));
		NimbusLan.watch();
		GameStatus.frame();
		GuiCanvas c = new GuiCanvas();
		CrazyFx.afterScreen(c, drawing, mx, my);
		c.done();
		drawing = null;
	}

	public static void hud() {
		GuiCanvas c = new GuiCanvas();
		NimbusHud.render(c);
		c.done();
	}

	private static boolean loaded;
	private static Runnable waiting;

	/** Keeps this for when the game has loaded; false if it already has. */
	public static boolean whenLoaded(Runnable then) {
		if (loaded) return false;
		waiting = then;
		return true;
	}

	public static void tick() {
		if (loaded || Minecraft.getInstance().getOverlay() != null) return;
		loaded = true;
		Runnable then = waiting;
		waiting = null;
		if (then != null && Minecraft.getInstance().screen instanceof ConnectScreen) then.run();
	}

	/** When the loading screen came up: the game's goes on where the one over Forge's was. */
	public static long begun(long now) {
		//#if MC < 11700
		if (forgeBorn >= 0) return forgeBorn;
		//#endif
		return now;
	}

	//#if MC < 11700
	private static long forgeBorn = -1L;

	/** The loading screen while Forge builds its mods: nothing of the game is there yet but its window. */
	public static void forgeLoading() {
		long now = net.minecraft.Util.getMillis();
		// the first picture stays for seconds, so it's one with everything in place
		if (forgeBorn < 0) forgeBorn = Math.max(0, now - 900);
		net.minecraft.client.Options o = Minecraft.getInstance().options;
		double s = Compat.window().calculateScale(o == null ? 0 : o.guiScale, o != null && o.forceUnicodeFont);
		Compat.window().setGuiScale(s);
		//#if MC >= 11500
		RenderSystem.matrixMode(GL11.GL_PROJECTION);
		RenderSystem.loadIdentity();
		RenderSystem.ortho(0.0, Compat.window().getWidth() / s, Compat.window().getHeight() / s, 0.0, 1000.0, 3000.0);
		RenderSystem.matrixMode(GL11.GL_MODELVIEW);
		//#else
		GlStateManager.matrixMode(GL11.GL_PROJECTION);
		GlStateManager.loadIdentity();
		GlStateManager.ortho(0.0, Compat.window().getWidth() / s, Compat.window().getHeight() / s, 0.0, 1000.0, 3000.0);
		GlStateManager.matrixMode(GL11.GL_MODELVIEW);
		//#endif
		GL11.glColor4f(1f, 1f, 1f, 1f); // Forge's own colours go past the game's
		// so does the rest: textures are on without the game knowing, and what's drawn first would hide what comes over it
		//#if MC >= 11500
		RenderSystem.enableTexture();
		//#else
		GlStateManager.enableTexture();
		//#endif
		boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
		GL11.glDisable(GL11.GL_DEPTH_TEST);
		GuiCanvas c = new GuiCanvas();
		NimbusArt.loading(c, 0f, 1f, 1f, true, now - forgeBorn, false);
		c.done();
		if (depth) GL11.glEnable(GL11.GL_DEPTH_TEST);
	}
	//#endif
}
