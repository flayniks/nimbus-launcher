package dev.flayniks.nimbus;

import net.minecraft.network.chat.Component;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import java.lang.reflect.Modifier;
import java.lang.reflect.Field;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

/** The few calls that differ between Minecraft versions, for 1.20–1.21.x. */
public final class Compat {
	private Compat() {
	}

	public static boolean shown(net.minecraft.client.gui.components.AbstractWidget w) {
		return w.visible;
	}

	public static void show(net.minecraft.client.gui.components.AbstractWidget w, boolean on) {
		w.visible = on;
	}

	/** Is a mouse button held? */
	public static boolean mouseDown(boolean left) {
		var mouse = Minecraft.getInstance().mouseHandler;
		return left ? mouse.isLeftPressed() : mouse.isRightPressed();
	}

	/** Minecraft's own millisecond clock (the one its ping chart uses). */
	public static long millis() {
		return net.minecraft.Util.getMillis();
	}

	public static boolean keyDown(int key) {
		try {
			return GLFW.glfwGetKey(Minecraft.getInstance().getWindow().getWindow(), key) == GLFW.GLFW_PRESS;
		} catch (Throwable t) {
			return false;
		}
	}

	/** Is the left button held right now? (The game itself only keeps track while no screen is open.) */
	public static boolean mouseHeld() {
		try {
			return GLFW.glfwGetMouseButton(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
		} catch (Throwable t) {
			return false;
		}
	}

	public static Screen screen() {
		return Minecraft.getInstance().screen;
	}

	public static boolean hudHidden() {
		return Minecraft.getInstance().options.hideGui;
	}

	public static long dayTime() {
		return Minecraft.getInstance().level.getDayTime();
	}

	/** Fast / Fancy / Fabulous; 1.21.11 has a graphics preset instead (the same first three, plus Custom). */
	public static OptionInstance<?> graphics(Options options) throws ReflectiveOperationException {
		try {
			return options.graphicsMode();
		} catch (NoSuchMethodError e) {
			if (graphicsPreset == null) graphicsPreset = named(Options.class, "method_75329", "graphicsPreset");
			return (OptionInstance<?>) graphicsPreset.invoke(options);
		}
	}

	private static Method graphicsPreset;

	/** A public method without arguments, by whichever of its names this game uses. */
	private static Method named(Class<?> c, String... names) throws NoSuchMethodException {
		for (String n : names) {
			try {
				return c.getMethod(n);
			} catch (NoSuchMethodException ignored) {
				// the next name
			}
		}
		throw new NoSuchMethodException(names[0]);
	}

	public static void setScreen(Screen screen) {
		Minecraft.getInstance().setScreen(screen);
	}

	// ---------------------------------------------------------------- pictures (menu background)

	/** The window's size in real pixels. */
	public static int[] framebuffer() {
		var w = Minecraft.getInstance().getWindow();
		return new int[] {w.getWidth(), w.getHeight()};
	}

	/** Turns a PNG into a texture Minecraft can draw; returns its id. */
	public static Object makeTexture(byte[] png, String name) throws IOException {
		return register(NativeImage.read(new ByteArrayInputStream(png)), name);
	}

	private static Object register(NativeImage image, String name) throws IOException {
		ResourceLocation id = ResourceLocation.tryBuild("nimbus", name);
		AbstractTexture texture = null;
		for (Constructor<?> k : DynamicTexture.class.getConstructors()) {
			Class<?>[] p = k.getParameterTypes();
			// (NativeImage) up to 1.21.4, (Supplier<String> label, NativeImage) from 1.21.5
			try {
				if (p.length == 1 && p[0] == NativeImage.class) texture = (AbstractTexture) k.newInstance(image);
				else if (p.length == 2 && p[0] == Supplier.class && p[1] == NativeImage.class) texture = (AbstractTexture) k.newInstance((Supplier<String>) () -> "nimbus " + name, image);
			} catch (ReflectiveOperationException e) {
				throw new IOException("no way to make a texture", e);
			}
			if (texture != null) break;
		}
		if (texture == null) throw new IOException("no way to make a texture");
		Minecraft.getInstance().getTextureManager().register(id, texture);
		return id;
	}

	/** A texture to put pixels on with paintPicture. */
	public static Object makePicture(int w, int h, String name) throws IOException {
		return register(new NativeImage(w, h, false), name);
	}

	public static void paintPicture(Object id, int w, int h, byte[] rgba) throws IOException {
		if (!(Minecraft.getInstance().getTextureManager().getTexture((ResourceLocation) id) instanceof DynamicTexture texture)) throw new IOException("no such picture");
		Pixels.fill(texture.getPixels(), w, h, rgba);
		texture.upload();
		smooth(texture);
	}

	private static Field sampler;
	private static boolean smoothFails;

	/** Drawn at another size it's smoothed, not blocky. Up to 1.21.4 each upload puts it back. */
	private static void smooth(AbstractTexture texture) {
		if (smoothFails) return;
		try {
			if (sampler == null) {
				try {
					texture.setFilter(true, false);
					return;
				} catch (NoSuchMethodError e) {
					// 1.21.11: textures carry a sampler instead
					for (Field f : AbstractTexture.class.getDeclaredFields()) if (f.getType().getSimpleName().equals("GpuSampler")) sampler = f;
					sampler.setAccessible(true);
				}
			}
			sampler.set(texture, Pixels.sampler(sampler.getType()));
		} catch (Throwable t) {
			smoothFails = true;
			Net.oops("smooth pictures", t);
		}
	}

	public static void releaseTexture(Object id) {
		Minecraft.getInstance().getTextureManager().release((ResourceLocation) id);
	}

	private static Method blit;
	private static int blitKind;
	private static Function<ResourceLocation, Object> guiTextured;

	/** Pretended to be every texture's size, so that whole numbers can name any part of one. */
	private static final int UNIT = 1 << 20;

	/** Part of a texture (u and v from 0 to 1) over [x, x+w) x [y, y+h). */
	public static void blit(Object graphics, Object id, int x, int y, int w, int h, float u0, float v0, float u1, float v1) {
		try {
			if (blit == null) findBlit();
			ResourceLocation tex = (ResourceLocation) id;
			int uw = Math.round((u1 - u0) * UNIT);
			int vh = Math.round((v1 - v0) * UNIT);
			switch (blitKind) {
				case 3 -> blit.invoke(graphics, tex, x, y, x + w, y + h, u0, u1, v0, v1);
				case 2 -> blit.invoke(graphics, guiTextured, tex, x, y, u0 * UNIT, v0 * UNIT, w, h, uw, vh, UNIT, UNIT);
				default -> {
					// pictures drawn this way are only see-through when told so
					RenderSystem.enableBlend();
					RenderSystem.defaultBlendFunc();
					blit.invoke(graphics, tex, x, y, w, h, u0 * UNIT, v0 * UNIT, uw, vh, UNIT, UNIT);
				}
			}
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void findBlit() throws ReflectiveOperationException {
		Class<?> i = int.class;
		Class<?> f = float.class;
		Class<?> rl = ResourceLocation.class;
		for (Method m : GuiGraphics.class.getMethods()) {
			Class<?>[] p = m.getParameterTypes();
			// 1.21.6+: (texture, x0, y0, x1, y1, u0, u1, v0, v1)
			if (Arrays.equals(p, new Class<?>[] {rl, i, i, i, i, f, f, f, f})) {
				blit = m;
				blitKind = 3;
				return;
			}
		}
		for (Method m : GuiGraphics.class.getMethods()) {
			Class<?>[] p = m.getParameterTypes();
			// 1.21.2 - 1.21.5: (RenderType::guiTextured, texture, x, y, u, v, w, h, uw, vh, texW, texH)
			if (Arrays.equals(p, new Class<?>[] {Function.class, rl, i, i, f, f, i, i, i, i, i, i})) {
				Method gui = null;
				for (Method r : RenderType.class.getMethods()) {
					if (r.getName().equals("method_62277") || r.getName().equals("guiTextured")) gui = r;
				}
				if (gui == null) throw new NoSuchMethodException("RenderType.guiTextured");
				Method g = gui;
				guiTextured = (loc) -> {
					try {
						return g.invoke(null, loc);
					} catch (ReflectiveOperationException e) {
						throw new IllegalStateException(e);
					}
				};
				blit = m;
				blitKind = 2;
				return;
			}
		}
		for (Method m : GuiGraphics.class.getMethods()) {
			// 1.20 - 1.21.1: (texture, x, y, w, h, u, v, uw, vh, texW, texH)
			if (Arrays.equals(m.getParameterTypes(), new Class<?>[] {rl, i, i, i, i, f, f, i, i, i, i})) {
				blit = m;
				blitKind = 1;
				return;
			}
		}
		throw new NoSuchMethodException("GuiGraphics.blit");
	}

	/** A native "open file" dialog for a PNG; gives null when cancelled. */
	public static void pickPng(Consumer<String> done) {
		String path = null;
		try (MemoryStack stack = MemoryStack.stackPush()) {
			PointerBuffer filters = stack.mallocPointer(1);
			filters.put(stack.UTF8("*.png"));
			filters.flip();
			path = TinyFileDialogs.tinyfd_openFileDialog("Choose a background picture", null, filters, "PNG pictures", false);
		} catch (Throwable ignored) {
			// no dialog on this system
		}
		done.accept(path);
	}

	/** The same for skins, several at once. */
	public static void pickSkins(Consumer<List<Path>> done, Runnable fallback) {
		FilePicker.pick(done, fallback);
	}

	// ---------------------------------------------------------------- player models

	private static Method avatarPartShown;
	private static boolean avatarLooked;

	/**
	 * A player's seven skin-layer switches as bits (they carry their model's state). Player had
	 * isModelPartShown up to 1.21.8; from 1.21.9 Avatar has it, under another intermediary name.
	 */
	public static int modelParts(net.minecraft.world.entity.player.Player p) {
		int bits = 0;
		for (net.minecraft.world.entity.player.PlayerModelPart part : net.minecraft.world.entity.player.PlayerModelPart.values()) {
			boolean on;
			try {
				if (avatarPartShown == null) on = p.isModelPartShown(part);
				else on = (Boolean) avatarPartShown.invoke(p, part);
			} catch (NoSuchMethodError e) {
				if (avatarLooked) return 127;
				avatarLooked = true;
				avatarPartShown = findPartShown(p.getClass());
				if (avatarPartShown == null) return 127;
				return modelParts(p);
			} catch (Throwable t) {
				return 127;
			}
			if (on) bits |= part.getMask();
		}
		return bits;
	}

	private static Method findPartShown(Class<?> c) {
		for (Class<?> k = c; k != null; k = k.getSuperclass()) {
			for (Method m : k.getDeclaredMethods()) {
				Class<?>[] ps = m.getParameterTypes();
				if (m.getReturnType() == boolean.class && ps.length == 1 && ps[0] == net.minecraft.world.entity.player.PlayerModelPart.class
					&& (m.getName().equals("method_74091") || m.getName().equals("isModelPartShown"))) {
					m.setAccessible(true);
					return m;
				}
			}
		}
		return null;
	}

	/** How far into a swing of the arm a player is, 0 to 1. */
	public static float attackAnim(net.minecraft.world.entity.player.Player p, float pt) {
		return p.getAttackAnim(pt);
	}

	// ---------------------------------------------------------------- player models (1.21.2+)

	private static java.lang.reflect.Field stateScale;
	private static java.lang.reflect.Field stateName;
	private static boolean stateLooked;

	/**
	 * A player wearing a player model: their render state gets a tiny scale (nothing of theirs is
	 * drawn but the name) and the name goes up above the model. Fields by intermediary name
	 * (LivingEntityRenderState.scale, EntityRenderState.nameTagAttachment).
	 */
	public static void hideForModel(Object entity, Object state) {
		try {
			if (!Cosmetics.hidesVanilla(entity)) return;
			if (!stateLooked) {
				stateLooked = true;
				stateScale = field(state.getClass(), "field_53453", "scale");
				stateName = field(state.getClass(), "field_53338", "nameTagAttachment");
			}
			if (stateScale != null) stateScale.setFloat(state, 1e-4f);
			double top = Cosmetics.modelTop(entity);
			if (stateName != null && top > 0) {
				Object v = stateName.get(state);
				if (v instanceof net.minecraft.world.phys.Vec3 at && at.y < top + 0.25) stateName.set(state, new net.minecraft.world.phys.Vec3(at.x, top + 0.25, at.z));
			}
		} catch (Throwable ignored) {
			// drawn as usual
		}
	}

	private static java.lang.reflect.Field field(Class<?> c, String... names) {
		for (Class<?> k = c; k != null; k = k.getSuperclass()) {
			for (String n : names) {
				try {
					java.lang.reflect.Field f = k.getDeclaredField(n);
					f.setAccessible(true);
					return f;
				} catch (NoSuchFieldException ignored) {
					// the next name
				}
			}
		}
		return null;
	}

	// ---------------------------------------------------------------- cosmetics (1.21.9+ path)

	private static Method cameraPos;
	private static Method cameraDetached;
	private static Method deltaTracker;
	private static Method partialTick;

	/**
	 * {x, y, z, partial tick, 1 if third person} for the camera, found by name: Camera.position()
	 * and Minecraft.getDeltaTracker() were renamed in 1.21.9.
	 */
	public static double[] camera() {
		try {
			Minecraft mc = Minecraft.getInstance();
			Object cam = mc.gameRenderer.getMainCamera();
			if (cameraPos == null) {
				for (String n : new String[] {"method_71156", "method_19326", "position", "getPosition"}) {
					try {
						cameraPos = cam.getClass().getMethod(n);
						break;
					} catch (NoSuchMethodException ignored) {
						// older or newer name
					}
				}
				for (String n : new String[] {"method_19333", "isDetached"}) {
					try {
						cameraDetached = cam.getClass().getMethod(n);
						break;
					} catch (NoSuchMethodException ignored) {
						// try the other name
					}
				}
				for (Method m : Minecraft.class.getMethods()) {
					if (m.getParameterCount() == 0 && (m.getName().equals("method_61966") || m.getName().equals("method_60646") || m.getName().equals("getDeltaTracker"))) {
						deltaTracker = m;
						break;
					}
				}
			}
			net.minecraft.world.phys.Vec3 p = (net.minecraft.world.phys.Vec3) cameraPos.invoke(cam);
			float pt = 1f;
			if (deltaTracker != null) {
				Object dt = deltaTracker.invoke(mc);
				if (partialTick == null) {
					for (String n : new String[] {"method_60637", "getGameTimeDeltaPartialTick"}) {
						try {
							partialTick = dt.getClass().getMethod(n, boolean.class);
							break;
						} catch (NoSuchMethodException ignored) {
							// try the other name
						}
					}
				}
				if (partialTick != null) pt = (Float) partialTick.invoke(dt, false);
			}
			boolean detached = cameraDetached != null && (Boolean) cameraDetached.invoke(cam);
			return new double[] {p.x, p.y, p.z, pt, detached ? 1 : 0};
		} catch (Throwable t) {
			return null;
		}
	}

	// ---------------------------------------------------------------- crazy animations

	private static Method selectedMethod;
	private static java.lang.reflect.Field selectedField;
	private static boolean selectedLooked;

	/** The hotbar slot in hand: a public field up to 1.21.4, getSelectedSlot() from 1.21.5. */
	public static int selectedSlot(net.minecraft.world.entity.player.Player player) {
		Class<?> inv = net.minecraft.world.entity.player.Inventory.class;
		if (!selectedLooked) {
			selectedLooked = true;
			for (String name : new String[] {"method_67532", "getSelectedSlot"}) {
				try {
					selectedMethod = inv.getMethod(name);
					break;
				} catch (NoSuchMethodException ignored) {
					// older version
				}
			}
			if (selectedMethod == null) {
				for (String name : new String[] {"field_7545", "selected"}) {
					try {
						selectedField = inv.getDeclaredField(name);
						selectedField.setAccessible(true);
						break;
					} catch (ReflectiveOperationException | RuntimeException ignored) {
						// try the other name
					}
				}
			}
		}
		try {
			Object i = player.getInventory();
			if (selectedMethod != null) return (Integer) selectedMethod.invoke(i);
			if (selectedField != null) return selectedField.getInt(i);
		} catch (ReflectiveOperationException | RuntimeException ignored) {
			// unknown
		}
		return -1;
	}

	// ---------------------------------------------------------------- Nimbus LAN

	public static String worldName() {
		try {
			return Minecraft.getInstance().getSingleplayerServer().getWorldData().getLevelName();
		} catch (Throwable t) {
			return "World";
		}
	}

	/** Opens the singleplayer world on a local port (what "Open to LAN" does) and returns the port, or -1. */
	public static int publishLan() {
		try {
			var server = Minecraft.getInstance().getSingleplayerServer();
			if (server == null) return -1;
			if (server.isPublished()) return server.getPort();
			int port = net.minecraft.util.HttpUtil.getAvailablePort();
			return server.publishServer(server.getDefaultGameType(), false, port) ? port : -1;
		} catch (Throwable t) {
			return -1;
		}
	}

	/** Out of the world you're in, as "Save and quit" (or "Disconnect") does it, and to the server at an address. */
	public static void connect(String address, String name) throws Exception {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) leave(mc);
		Screen back = new JoinMultiplayerScreen(new TitleScreen());
		ServerAddress to = ServerAddress.parseString(address);
		ServerData data = null;
		for (Constructor<?> k : ServerData.class.getConstructors()) {
			Class<?>[] p = k.getParameterTypes();
			// (name, address, is it on the network at home) up to 1.20.1, then (name, address, what kind of server)
			if (p.length != 3 || p[0] != String.class || p[1] != String.class) continue;
			if (p[2] == boolean.class) data = (ServerData) k.newInstance(name, address, false);
			else for (Object kind : p[2].getEnumConstants()) if (((Enum<?>) kind).name().equals("OTHER")) data = (ServerData) k.newInstance(name, address, kind);
		}
		for (Method m : ConnectScreen.class.getMethods()) {
			Class<?>[] p = m.getParameterTypes();
			// (screen, game, address, server, quick play), from 1.20.5 also what another server handed over
			if (!Modifier.isStatic(m.getModifiers()) || p.length < 5 || p[0] != Screen.class || p[1] != Minecraft.class || p[2] != ServerAddress.class || p[3] != ServerData.class) continue;
			if (p.length == 5) m.invoke(null, back, mc, to, data, false);
			else m.invoke(null, back, mc, to, data, false, null);
			return;
		}
		throw new NoSuchMethodException("ConnectScreen.startConnecting");
	}

	private static void leave(Minecraft mc) throws Exception {
		Component saving = Component.translatable("menu.savingLevel");
		for (Method m : Minecraft.class.getMethods()) {
			// 1.21.9
			if ((m.getName().equals("method_73360") || m.getName().equals("disconnectFromWorld")) && m.getParameterCount() == 1) {
				m.invoke(mc, saving);
				return;
			}
		}
		for (Method m : PauseScreen.class.getMethods()) {
			// 1.21.6
			if ((m.getName().equals("method_72130") || m.getName().equals("disconnectFromWorld")) && m.getParameterCount() == 2) {
				m.invoke(null, mc, saving);
				return;
			}
		}
		mc.level.disconnect();
		Screen wait;
		try {
			wait = new GenericMessageScreen(saving);
		} catch (LinkageError e) {
			wait = new TitleScreen();
		}
		for (Method m : Minecraft.class.getMethods()) {
			Class<?>[] p = m.getParameterTypes();
			if (!m.getName().equals("method_18096") && !m.getName().equals("disconnect") || p.length == 0 || p[0] != Screen.class) continue;
			if (p.length == 1) m.invoke(mc, wait);
			else if (p.length == 2 && p[1] == boolean.class) m.invoke(mc, wait, false);
			else continue;
			return;
		}
		throw new NoSuchMethodException("Minecraft.disconnect");
	}
}
