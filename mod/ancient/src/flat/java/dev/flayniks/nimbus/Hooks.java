package dev.flayniks.nimbus;

import com.mojang.blaze3d.platform.GlStateManager;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.PanoramaRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.MinecraftForgeClient;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

/** What META-INF/nimbus-hooks.js has the game call: what the mixins do in every newer version. */
public final class Hooks {
	private Hooks() {
	}

	private static int oops;

	/** Nimbus never takes the game down with it. */
	private static void oops(Throwable t) {
		if (oops++ > 5) return;
		System.err.println("[Nimbus] Something went wrong:");
		t.printStackTrace();
	}

	private static Minecraft mc() {
		return Minecraft.getInstance();
	}

	// ------------------------------------------------------------------ for the rest of Nimbus

	/** Puts a widget on a screen without the game drawing it. */
	@SuppressWarnings("unchecked")
	static void addQuietly(Screen screen, GuiEventListener w) {
		((java.util.List<GuiEventListener>) screen.children()).add(w);
	}

	/** Is the left button held right now? (The game itself only keeps track while no screen is open.) */
	static boolean leftHeld() {
		try {
			return GLFW.glfwGetMouseButton(Compat.window().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
		} catch (Throwable t) {
			return false;
		}
	}

	// ------------------------------------------------------------------ loading

	/** Forge is about to load its mods; there's a window, and not much else. */
	public static void loading() {
		if (!NimbusArt.LOADING) return;
		try {
			EarlyScreen.start();
		} catch (Throwable t) {
			oops(t);
		}
	}

	/** Something has got its name. */
	public static void named() {
		EarlyScreen.step();
	}

	/** Instead of the one picture the game shows for all of it. */
	public static void picture(Object game) {
		if (NimbusArt.LOADING) return;
		Compat.window().setupOverlay();
		mc().screen.render(0, 0, 0f);
		Compat.window().updateDisplay(false);
	}

	public static void loaded() {
		try {
			EarlyScreen.stop();
		} catch (Throwable t) {
			oops(t);
		}
	}

	// ------------------------------------------------------------------ every tick, every frame

	public static void tick() {
		try {
			Progress.tick();
		} catch (Throwable t) {
			oops(t);
		}
	}

	public static void hud() {
		try {
			GuiCanvas c = new GuiCanvas();
			NimbusHud.render(c);
			c.done();
		} catch (Throwable t) {
			oops(t);
		}
	}

	private static Screen drawing;

	/** The game is told about a key: a quick tap can be over before the next frame looks. */
	public static void key() {
		Clips.tick();
	}

	public static void beforeScreen() {
		try {
			drawing = mc().screen;
			if (drawing == null) return;
			GuiCanvas c = new GuiCanvas(true);
			CrazyFx.beforeScreen(c, drawing);
			c.done();
		} catch (Throwable t) {
			oops(t);
		}
	}

	public static void afterScreen() {
		Screen s = drawing;
		drawing = null;
		if (s == null) return;
		try {
			MouseHandler mouse = mc().mouseHandler;
			int mx = (int) (mouse.xpos() * Compat.window().getGuiScaledWidth() / Math.max(1, Compat.window().getScreenWidth()));
			int my = (int) (mouse.ypos() * Compat.window().getGuiScaledHeight() / Math.max(1, Compat.window().getScreenHeight()));
			GuiCanvas on = new GuiCanvas();
			decorate(on, s, mx, my);
			on.done();
			GuiCanvas c = new GuiCanvas();
			CrazyFx.afterScreen(c, s, mx, my);
			NimbusHud.overMenu(c);
			c.done();
		} catch (Throwable t) {
			oops(t);
		}
	}

	// ------------------------------------------------------------------ the game's own screens

	private static final Map<Screen, MenuButtons> BUTTONS = new WeakHashMap<>();
	private static final Map<Screen, Long> SHOWN = new WeakHashMap<>();
	private static Screen title;

	public static void titleInit(Object screen) {
		try {
			title = (Screen) screen;
			BUTTONS.put(title, MenuButtons.title(title).on(title));
		} catch (Throwable t) {
			oops(t);
		}
	}

	public static void pauseInit(Object screen) {
		try {
			Screen s = (Screen) screen;
			BUTTONS.put(s, MenuButtons.pause(s).on(s));
		} catch (Throwable t) {
			oops(t);
		}
	}

	private static void decorate(GuiCanvas c, Screen s, int mx, int my) {
		boolean bag = s instanceof InventoryScreen || s instanceof CreativeModeInventoryScreen;
		MenuButtons buttons = BUTTONS.get(s);
		if (buttons == null && !bag) return;
		long now = System.nanoTime() / 1_000_000L;
		long age = now - SHOWN.computeIfAbsent(s, k -> now);
		if (bag) {
			if (NimbusConfig.on("inventory.watermark", true)) NimbusArt.watermark(c, age);
			return;
		}
		if (s == title) NimbusArt.badge(c, age);
		else NimbusArt.badgeAt(c, 6, 4, age);
		buttons.paint(c, mx, my);
	}

	/** Menu background: the Nimbus landscape or your picture instead of the spinning panorama. */
	public static void panorama(Object panorama, float pt) {
		try {
			GuiCanvas c = new GuiCanvas();
			boolean ours = MenuBackground.draw(c);
			c.done();
			if (ours) {
				// the game lays a fade over it and counts on its panorama for this
				GlStateManager.enableBlend();
				GlStateManager.blendFuncSeparate(770, 771, 1, 0);
				return;
			}
		} catch (Throwable t) {
			oops(t);
		}
		((PanoramaRenderer) panorama).render(pt);
	}

	/** The inventory's picture of you shows your own skin, not your player model. */
	public static void dollIn() {
		Cosmetics.doll++;
	}

	public static void dollOut() {
		Cosmetics.doll = Math.max(0, Cosmetics.doll - 1);
	}

	// ------------------------------------------------------------------ what you do with your hands

	public static void attacked(Object hands, Object player, Object target) {
		try {
			CrazyFx.attacked();
			Progress.attacked(target);
		} catch (Throwable t) {
			oops(t);
		}
	}

	private static BlockState breaking;

	public static void breaking(Object hands, Object pos) {
		breaking = null;
		try {
			if (mc().level != null) breaking = mc().level.getBlockState((BlockPos) pos);
		} catch (Throwable t) {
			oops(t);
		}
	}

	public static boolean broke(boolean gone) {
		try {
			if (gone && breaking != null && !breaking.isAir()) Progress.broke(String.valueOf(Registry.BLOCK.getKey(breaking.getBlock())));
		} catch (Throwable t) {
			oops(t);
		}
		breaking = null;
		return gone;
	}

	private static BlockPos at;
	private static BlockPos next;
	private static BlockState before;
	private static BlockState nextBefore;

	private static boolean room(BlockState s) {
		return s.isAir() || s.getMaterial().isReplaceable();
	}

	public static void placing(Object hands, Object player, Object level, Object pos, Object side) {
		at = null;
		try {
			if (!Progress.enabled() || mc().level == null) return;
			BlockPos p = (BlockPos) pos;
			next = p.relative((Direction) side);
			before = mc().level.getBlockState(p);
			nextBefore = mc().level.getBlockState(next);
			at = p;
		} catch (Throwable t) {
			oops(t);
		}
	}

	/** A block appeared where there was room for one. Doors opening and the like don't count. */
	private static boolean appeared(BlockState was, BlockState is) {
		return was != is && room(was) && !room(is);
	}

	public static void placed() {
		if (at == null) return;
		try {
			if (appeared(before, mc().level.getBlockState(at)) || appeared(nextBefore, mc().level.getBlockState(next))) Progress.placed();
		} catch (Throwable t) {
			oops(t);
		}
		at = null;
	}

	// ------------------------------------------------------------------ names

	/**
	 * The name above a player's head. Only players in this game's own world get the badge: the singleplayer server's
	 * copies don't, so chat and death messages stay as they are.
	 */
	public static Object displayName(Object name, Object player) {
		try {
			if (!(player instanceof AbstractClientPlayer p)) return name;
			return BadgeText.decorate(p.getUUID(), p.getName().getString(), (Component) name);
		} catch (Throwable t) {
			oops(t);
			return name;
		}
	}

	/** The same badge in the player list (Tab). */
	public static Object tabName(Object name, Object list, Object info) {
		try {
			return BadgeText.decorate(Badge.profileId(((PlayerInfo) info).getProfile()), null, (Component) name);
		} catch (Throwable t) {
			oops(t);
			return name;
		}
	}

	// ------------------------------------------------------------------ player models and cosmetics

	private static final CosmeticMesh MESH = new CosmeticMesh();

	/** Everything alive has been drawn. */
	public static void entities(Object renderer, Object viewer, Object camera, float pt) {
		try {
			// Forge goes round twice, the second time for see-through things
			if (MinecraftForgeClient.getRenderPass() > 0) return;
			CosmeticMesh mesh = MESH;
			mesh.clear();
			boolean firstPerson = mc().options.thirdPersonView == 0;
			Cosmetics.collectAll(BlockEntityRenderDispatcher.xOff, BlockEntityRenderDispatcher.yOff, BlockEntityRenderDispatcher.zOff, pt, firstPerson, mesh);
			CosmeticsDraw.draw(mesh);
		} catch (Throwable t) {
			oops(t);
		}
	}

	/** A player wearing a player model isn't drawn (their model is, by Cosmetics): the body and all on it shrink to nothing. */
	public static void shrink(Object renderer, Object player) {
		try {
			if (Cosmetics.hidesVanilla(player)) GL11.glScalef(1e-4f, 1e-4f, 1e-4f);
		} catch (Throwable t) {
			oops(t);
		}
	}

	/**
	 * The skin layers the game tells the server about: while you wear a player model with powers they carry its form,
	 * face and power instead (see ModelState), so every player sees them.
	 */
	@SuppressWarnings("unchecked")
	public static Object layers(Object parts) {
		try {
			Set<PlayerModelPart> mine = (Set<PlayerModelPart>) parts;
			int real = 0;
			for (PlayerModelPart part : mine) real |= part.getMask();
			int bits = ModelState.layers(real);
			if (bits == real) return parts;
			Set<PlayerModelPart> out = EnumSet.noneOf(PlayerModelPart.class);
			for (PlayerModelPart part : PlayerModelPart.values()) if ((bits & part.getMask()) != 0) out.add(part);
			return Collections.unmodifiableSet(out);
		} catch (Throwable t) {
			oops(t);
			return parts;
		}
	}
}
