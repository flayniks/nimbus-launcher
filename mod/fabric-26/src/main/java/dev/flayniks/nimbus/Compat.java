package dev.flayniks.nimbus;

import net.minecraft.network.chat.Component;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;

/**
 * The few calls that differ between Minecraft versions, for 26.x. Key codes are given in
 * GLFW numbers; 26.3 moved to SDL, whose numbers differ, so they are translated.
 */
public final class Compat {

	private static Method legacyIsKeyDown;
	private static boolean sdl = true;

	private Compat() {
	}

	/** Minecraft's own millisecond clock (the one its ping chart uses). */
	public static long millis() {
		return net.minecraft.util.Util.getMillis();
	}

	public static boolean keyDown(int glfwKey) {
		try {
			if (sdl) {
				try {
					return InputConstants.isKeyDown(toSdl(glfwKey));
				} catch (NoSuchMethodError e) {
					sdl = false; // 26.1 and 26.2: GLFW, isKeyDown(Window, int)
				}
			}
			if (legacyIsKeyDown == null) legacyIsKeyDown = InputConstants.class.getMethod("isKeyDown", Window.class, int.class);
			return (Boolean) legacyIsKeyDown.invoke(null, Minecraft.getInstance().getWindow(), glfwKey);
		} catch (Throwable t) {
			return false;
		}
	}

	private static Method isVisible;
	private static Method setVisible;

	static {
		try {
			isVisible = AbstractWidget.class.getMethod("isVisible");
			setVisible = AbstractWidget.class.getMethod("setVisible", boolean.class);
		} catch (NoSuchMethodException e) {
			isVisible = null; // before 26.4 it is a field anyone may use
		}
	}

	public static boolean shown(AbstractWidget w) {
		try {
			return isVisible == null ? w.visible : (Boolean) isVisible.invoke(w);
		} catch (ReflectiveOperationException e) {
			return true;
		}
	}

	public static void show(AbstractWidget w, boolean on) {
		try {
			if (isVisible == null) w.visible = on;
			else setVisible.invoke(w, on);
		} catch (ReflectiveOperationException e) {
			// stays as it was
		}
	}

	/** Where the mouse is, in GUI units. */
	public static int mouseX() {
		Minecraft mc = Minecraft.getInstance();
		return (int) mc.mouseHandler.getScaledXPos(mc.getWindow());
	}

	public static int mouseY() {
		Minecraft mc = Minecraft.getInstance();
		return (int) mc.mouseHandler.getScaledYPos(mc.getWindow());
	}

	private static java.lang.reflect.Field activeButton;

	/** Is a mouse button held? */
	public static boolean mouseDown(boolean left) {
		var mouse = Minecraft.getInstance().mouseHandler;
		if (activeButton == null) {
			try {
				return left ? mouse.isLeftPressed() : mouse.isRightPressed();
			} catch (NoSuchMethodError e) {
				// 26.4 only keeps which button it is
			}
		}
		try {
			if (activeButton == null) {
				activeButton = mouse.getClass().getDeclaredField("activeButton");
				activeButton.setAccessible(true);
			}
			var held = (net.minecraft.client.input.MouseButtonInfo) activeButton.get(mouse);
			return held != null && held.button() == (left ? leftButton() : leftButton() == 0 ? 1 : 3);
		} catch (ReflectiveOperationException e) {
			return false;
		}
	}

	/** Is the left button held right now, in a menu too? */
	public static boolean mouseHeld() {
		return pageHeld;
	}

	/** Kept by the page on screen, from its own mouse events. */
	static boolean pageHeld;

	private static int leftButton = -1;

	/**
	 * The left mouse button's number: 0 under GLFW (26.1, 26.2), 1 under SDL (26.3). Read at run
	 * time, since the compiled-in constant would always be 26.3's.
	 */
	public static int leftButton() {
		if (leftButton < 0) {
			try {
				leftButton = InputConstants.class.getField("MOUSE_BUTTON_LEFT").getInt(null);
			} catch (ReflectiveOperationException e) {
				leftButton = 0;
			}
		}
		return leftButton;
	}

	/** Whether a key event's number is F8's, which only one of the two libraries counts as that. */
	public static boolean isF8(int key) {
		keyDown(Game.KEY_F8); // finds out which one it is
		return key == (sdl ? toSdl(Game.KEY_F8) : Game.KEY_F8);
	}

	private static int toSdl(int glfwKey) {
		return switch (glfwKey) {
			case 344 -> 229; // right shift
			case 67 -> 6; // C
			case 89 -> 28; // Y
			case 78 -> 17; // N
			case 71 -> 10; // G (player model powers)
			case 297 -> 65; // F8 (replay clips)
			case 257 -> 40; // Enter
			case 335 -> 88; // keypad Enter
			case 32 -> 44; // space
			case 262 -> 79; // right
			case 263 -> 80; // left
			default -> glfwKey;
		};
	}

	/** 26.2 moved the open screen onto Gui; 26.1 still has Minecraft.screen. */
	public static Screen screen() {
		Minecraft mc = Minecraft.getInstance();
		try {
			return mc.gui.screen();
		} catch (NoSuchMethodError e) {
			return (Screen) field(mc, "screen");
		}
	}

	/** F1: Hud.isHidden() from 26.2, Options.hideGui in 26.1. */
	public static boolean hudHidden() {
		Minecraft mc = Minecraft.getInstance();
		try {
			return mc.gui.hud.isHidden();
		} catch (NoSuchFieldError | NoSuchMethodError e) {
			Object v = field(mc.options, "hideGui");
			return v instanceof Boolean b && b;
		}
	}

	public static long dayTime() {
		return Minecraft.getInstance().level.getOverworldClockTime();
	}

	/** 26.x replaced Fast/Fancy/Fabulous with a graphics preset (same first three, plus Custom). */
	public static OptionInstance<?> graphics(Options options) {
		return options.graphicsPreset();
	}

	private static Object field(Object owner, String name) {
		try {
			java.lang.reflect.Field f = owner.getClass().getField(name);
			return f.get(owner);
		} catch (ReflectiveOperationException e) {
			return null;
		}
	}

	/** 26.2 moved setScreen from Minecraft to its Gui. */
	public static void setScreen(Screen screen) {
		Minecraft mc = Minecraft.getInstance();
		try {
			mc.gui.setScreen(screen);
		} catch (NoSuchMethodError e) {
			try {
				Minecraft.class.getMethod("setScreen", Screen.class).invoke(mc, screen);
			} catch (ReflectiveOperationException ex) {
				throw new IllegalStateException("Could not open the screen", ex);
			}
		}
	}

	private static java.lang.reflect.Field swingState;
	private static java.lang.reflect.Method swingAnimation;
	private static boolean swingLooked;

	/** A player's seven skin-layer switches as bits (they carry their model's state). */
	public static int modelParts(net.minecraft.world.entity.player.Player p) {
		int bits = 0;
		try {
			for (net.minecraft.world.entity.player.PlayerModelPart part : net.minecraft.world.entity.player.PlayerModelPart.values()) if (p.isModelPartShown(part)) bits |= part.getMask();
		} catch (Throwable t) {
			return 127;
		}
		return bits;
	}

	/** How far into a swing of the arm a player is, 0 to 1 (26.x keeps it in a private SwingState). */
	public static float attackAnim(net.minecraft.world.entity.player.Player p, float pt) {
		try {
			if (!swingLooked) {
				swingLooked = true;
				swingState = net.minecraft.world.entity.LivingEntity.class.getDeclaredField("swingState");
				swingState.setAccessible(true);
				swingAnimation = swingState.getType().getMethod("getAnimation", float.class);
			}
			return swingState == null ? 0f : (Float) swingAnimation.invoke(swingState.get(p), pt);
		} catch (Throwable t) {
			return 0f;
		}
	}

	// ---------------------------------------------------------------- pictures (menu background)

	/** The window's size in real pixels. */
	public static int[] framebuffer() {
		Window w = Minecraft.getInstance().getWindow();
		return new int[] {w.getWidth(), w.getHeight()};
	}

	/** Turns a PNG into a texture Minecraft can draw; returns its id. */
	public static Object makeTexture(byte[] png, String name) throws IOException {
		NativeImage image = NativeImage.read(new ByteArrayInputStream(png));
		Identifier id = Identifier.fromNamespaceAndPath("nimbus", name);
		if (register(id, image, false)) image.close(); // it's on the graphics card
		return id;
	}

	/** True when the picture isn't needed any more after that. */
	private static boolean register(Identifier id, NativeImage image, boolean smooth) throws IOException {
		if (!providers) {
			try {
				Until26_3.register(id, image);
				return false;
			} catch (LinkageError e) {
				providers = true;
			}
		}
		// 26.4 on: the texture manager is given something that hands out the finished texture
		try {
			String at = "net.minecraft.client.renderer.texture.";
			Class<?> resources = Class.forName(at + "TextureResources");
			Supplier<String> label = () -> "nimbus " + id;
			Object texture = null;
			if (smooth) {
				for (Method m : resources.getMethods()) {
					if (m.getName().equals("from2dImage") && m.getParameterCount() == 3) texture = m.invoke(null, label, image, Pixels.sampler(m.getParameterTypes()[2]));
				}
			}
			if (texture == null) texture = resources.getMethod("from2dImage", Supplier.class, NativeImage.class).invoke(null, label, image);
			Object provider = Class.forName(at + "ExternalTextureProvider").getConstructor(resources).newInstance(texture);
			var textures = Minecraft.getInstance().getTextureManager();
			textures.getClass().getMethod("registerProvider", Identifier.class, Class.forName(at + "TextureProvider")).invoke(textures, id, provider);
		} catch (ReflectiveOperationException e) {
			throw new IOException("no way to make a texture", e);
		}
		return true;
	}

	private static boolean providers;
	/** From 26.4 on: what the pictures of makePicture were painted on. */
	private static final Map<Object, NativeImage> SHEETS = new HashMap<>();

	/** A texture to put pixels on with paintPicture. */
	public static Object makePicture(int w, int h, String name) throws IOException {
		NativeImage image = new NativeImage(w, h, true);
		Identifier id = Identifier.fromNamespaceAndPath("nimbus", name);
		if (register(id, image, true)) SHEETS.put(id, image);
		return id;
	}

	public static void paintPicture(Object id, int w, int h, byte[] rgba) throws IOException {
		if (!providers) {
			Until26_3.paint((Identifier) id, w, h, rgba);
			return;
		}
		NativeImage image = SHEETS.get(id);
		if (image == null) throw new IOException("no such picture");
		Pixels.fill(image, w, h, rgba);
		register((Identifier) id, image, true); // the one before is thrown away
	}

	/** Apart from the rest, so that Java only looks for these classes where they still are. */
	private static final class Until26_3 {
		static void register(Identifier id, NativeImage image) {
			Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "nimbus " + id, image));
		}

		private static java.lang.reflect.Field sampler;

		static void paint(Identifier id, int w, int h, byte[] rgba) throws IOException {
			if (!(Minecraft.getInstance().getTextureManager().getTexture(id) instanceof DynamicTexture texture)) throw new IOException("no such picture");
			Pixels.fill(texture.getPixels(), w, h, rgba);
			texture.upload();
			try {
				if (sampler == null) {
					sampler = AbstractTexture.class.getDeclaredField("sampler");
					sampler.setAccessible(true);
				}
				sampler.set(texture, Pixels.sampler(sampler.getType()));
			} catch (ReflectiveOperationException e) {
				Net.oops("smooth pictures", e);
			}
		}
	}

	public static void releaseTexture(Object id) {
		Minecraft.getInstance().getTextureManager().release((Identifier) id);
		NativeImage sheet = SHEETS.remove(id);
		if (sheet != null) sheet.close();
	}

	/** Part of a texture (u and v from 0 to 1) over [x, x+w) x [y, y+h). */
	public static void blit(Object graphics, Object id, int x, int y, int w, int h, float u0, float v0, float u1, float v1) {
		((GuiGraphicsExtractor) graphics).blit((Identifier) id, x, y, x + w, y + h, u0, u1, v0, v1);
	}

	/**
	 * A native "open file" dialog for a PNG; gives null when cancelled. 26.1 and 26.2 still
	 * ship LWJGL's tinyfd; 26.3 runs on SDL, which has its own (asynchronous) dialog.
	 */
	public static void pickPng(Consumer<String> done) {
		if (!pick("Choose a background picture", done)) done.accept(null);
	}

	/** The same for a skin; `fallback` when there's no such window here. */
	public static void pickSkins(Consumer<List<Path>> done, Runnable fallback) {
		if (pick("Add a skin to your Nimbus wardrobe", (p) -> done.accept(p == null ? List.of() : List.of(Path.of(p))))) return;
		done.accept(List.of());
		fallback.run();
	}

	private static boolean pick(String title, Consumer<String> done) {
		try {
			Class<?> tinyfd = Class.forName("org.lwjgl.util.tinyfd.TinyFileDialogs");
			Method open = tinyfd.getMethod("tinyfd_openFileDialog", CharSequence.class, CharSequence.class, PointerBuffer.class, CharSequence.class, boolean.class);
			String path;
			try (MemoryStack stack = MemoryStack.stackPush()) {
				PointerBuffer filters = stack.mallocPointer(1);
				filters.put(stack.UTF8("*.png"));
				filters.flip();
				path = (String) open.invoke(null, title, null, filters, "PNG pictures", false);
			}
			done.accept(path);
			return true;
		} catch (ClassNotFoundException e) {
			// SDL below
		} catch (Throwable e) {
			return false;
		}
		try {
			SdlPicker.open(done);
			return true;
		} catch (Throwable e) {
			return false;
		}
	}

	// ---------------------------------------------------------------- crazy animations

	/** The hotbar slot in hand. */
	public static int selectedSlot(net.minecraft.world.entity.player.Player player) {
		return player.getInventory().getSelectedSlot();
	}

	// ---------------------------------------------------------------- Nimbus LAN

	public static String worldName() {
		try {
			return Minecraft.getInstance().getSingleplayerServer().getWorldData().getLevelName();
		} catch (Throwable t) {
			return "World";
		}
	}

	/**
	 * Opens the singleplayer world on a local port (what "Open to LAN" does) and returns the
	 * port, or -1. 26.1/26.2 take (GameType, cheats, port); 26.3 takes (MultiplayerScope, guest commands, port).
	 */
	public static int publishLan() {
		try {
			var server = Minecraft.getInstance().getSingleplayerServer();
			if (server == null) return -1;
			if (server.isPublished()) return server.getPort();
			int port = net.minecraft.util.HttpUtil.getAvailablePort();
			for (Method m : server.getClass().getMethods()) {
				if (!m.getName().equals("publishServer") || m.getParameterCount() != 3) continue;
				Class<?> first = m.getParameterTypes()[0];
				Object mode;
				if (first == net.minecraft.world.level.GameType.class) mode = server.getDefaultGameType();
				else if (first.isEnum()) mode = enumConstant(first, "LAN");
				else continue;
				return Boolean.TRUE.equals(m.invoke(server, mode, false, port)) ? port : -1;
			}
		} catch (Throwable ignored) {
			// no world to open
		}
		return -1;
	}

	/** Out of the world you're in, as "Save and quit" (or "Disconnect") does it, and to the server at an address. */
	public static void connect(String address, String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) mc.disconnectFromWorld(Component.translatable("menu.savingLevel"));
		ServerData data = new ServerData(name, address, ServerData.Type.OTHER);
		ConnectScreen.startConnecting(new JoinMultiplayerScreen(new TitleScreen()), mc, ServerAddress.parseString(address), data, false, null);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static Object enumConstant(Class<?> type, String name) {
		return Enum.valueOf((Class) type, name);
	}
}
