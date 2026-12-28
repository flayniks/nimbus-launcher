package dev.flayniks.nimbus;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Everything Nimbus asks of Minecraft. The code beside this file never names one of the game's own
 * classes, so it's the same in every jar; each family of versions brings a GameImpl that answers
 * these in its own way. Players, screens and mobs are passed around as plain Objects.
 */
public abstract class Game {
	// keys, in GLFW's numbers (a GameImpl translates them where the game counts otherwise)
	public static final int KEY_RIGHT_SHIFT = 344;
	public static final int KEY_C = 67;
	public static final int KEY_Y = 89;
	public static final int KEY_N = 78;
	public static final int KEY_G = 71;
	public static final int KEY_F8 = 297;
	public static final int KEY_SPACE = 32;
	public static final int KEY_ARROW_RIGHT = 262;
	public static final int KEY_ARROW_LEFT = 263;
	public static final int KEY_ENTER = 257;
	public static final int KEY_KEYPAD_ENTER = 335;

	private static Game it;

	public static Game it() {
		if (it == null) {
			try {
				it = (Game) Class.forName("dev.flayniks.nimbus.GameImpl").getDeclaredConstructor().newInstance();
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException("Nimbus Core is missing its game half", e);
			}
		}
		return it;
	}

	// ------------------------------------------------------------------ the program

	/** The instance's folder. */
	public abstract Path dir();

	/** The signed-in account's token. */
	public abstract String token();

	/** Minecraft's own millisecond clock. */
	public abstract long millis();

	/** Runs something on the game's thread. */
	public abstract void later(Runnable r);

	public abstract boolean keyDown(int key);

	/** Whether a mouse button is held, with a menu open or not. */
	public abstract boolean mouseDown(boolean left);

	/** Whether the window is the active one. */
	public abstract boolean focused();

	public abstract int fps();

	/** The window's size in real pixels. */
	public abstract int[] framebuffer();

	// ------------------------------------------------------------------ screens

	/** The open screen, or null. */
	public abstract Object screen();

	public abstract void show(Object screen);

	/** A screen that shows a Nimbus page. */
	public abstract Object host(Page page);

	/** The Nimbus page on a screen, or null. */
	public abstract Page page(Object screen);

	public void open(Page page) {
		show(host(page));
	}

	/** Which of the game's screens it is. */
	public enum Kind { CHAT, PAUSE, CONTAINER, OTHER }

	public abstract Kind kind(Object screen);

	/** F1. */
	public abstract boolean hudHidden();

	/** The button under the mouse on one of the game's screens: {x, y, width, height}, or null. */
	public abstract int[] widgetAt(Object screen, int mx, int my);

	// ------------------------------------------------------------------ pictures

	/** Turns a PNG into a texture; the id goes into Canvas.image. */
	public abstract Object makeTexture(byte[] png, String name) throws IOException;

	public abstract void releaseTexture(Object id);

	/** A picture without anything on it yet, for paintPicture(); the id goes into Canvas.image. Drawn smoothly at other sizes, where the game can. */
	public abstract Object makePicture(int w, int h, String name) throws IOException;

	/** Puts new pixels on one of those: red, green, blue and alpha for each, row by row from the top. */
	public abstract void paintPicture(Object id, int w, int h, byte[] rgba) throws IOException;

	/** The system's "open file" window for a PNG; gives null when cancelled. */
	public abstract void pickPng(Consumer<String> done);

	/** The same for skins, several at once. `fallback` runs where there's no such window. */
	public abstract void pickSkins(Consumer<List<Path>> done, Runnable fallback);

	// ------------------------------------------------------------------ the world

	/** The world you're in (another object for another world), or null. */
	public abstract Object world();

	/** You, or null. */
	public abstract Object self();

	/** What you're up to, or null without a world. */
	public abstract Me me();

	public abstract Collection<?> players();

	public abstract boolean isPlayer(Object entity);

	public abstract UUID uuid(Object player);

	public abstract String name(Object player);

	/** Invisible, or a spectator. */
	public abstract boolean unseen(Object player);

	/** Everything needed to pose something like a player, `pt` of the way through the current tick. */
	public abstract Avatar avatar(Object player, float pt);

	/** A player's seven skin-layer switches as bits, or 127 (all on). */
	public abstract int skinLayers(Object player);

	/** Tells the server your skin layers again. */
	public abstract void sendSkinLayers();

	/** The packed light where a player stands. */
	public abstract int light(Object player, float pt);

	/** Alive things you can hit. */
	public abstract boolean living(Object entity);

	public abstract boolean dead(Object entity);

	public abstract boolean gone(Object entity);

	public abstract boolean hostile(Object entity);

	/** Whether your weapon has swung back up (always, before 1.9). */
	public abstract boolean swungBack();

	/** How many fish you carry. */
	public abstract int fish();

	/** What you carry, by name. */
	public abstract Map<String, Integer> bag();

	// ------------------------------------------------------------------ for the HUD

	public static final int KEY_FORWARD = 0;
	public static final int KEY_LEFT = 1;
	public static final int KEY_BACK = 2;
	public static final int KEY_RIGHT = 3;
	public static final int KEY_JUMP = 4;
	public static final int KEY_ATTACK = 5;
	public static final int KEY_USE = 6;

	/** Whether one of the game's own controls is held. */
	public abstract boolean control(int which);

	/** Something you hold or wear: how worn it is, when it wears. */
	public static final class Thing {
		public final String name;
		public final int count;
		public final int max;
		public final int left;

		public Thing(String name, int count, int max, int left) {
			this.name = name;
			this.count = count;
			this.max = max;
			this.left = left;
		}

		boolean wears() {
			return max > 0;
		}
	}

	/** In your main hand, or null. */
	public abstract Thing held();

	/** Helmet, chest, legs, boots; null where nothing is worn. */
	public abstract Thing[] armor();

	/** Like "minecraft:dark_forest" or "Dark Forest", or null. */
	public abstract String biome();

	public abstract int lightLevel();

	/** Ticks the world's clock has run, or -1. */
	public abstract long dayTime();

	/** The tab list's number for you, or -1. */
	public abstract int tabPing();

	/** The server's address, or null in singleplayer. */
	public abstract String server();

	/** The connection to the server (another object for another server), or null. */
	public abstract Object connection();

	/** Sends the server one of F3's pings; false where the version has none. */
	public abstract boolean sendPing(long time);

	// ------------------------------------------------------------------ singleplayer

	/** Your singleplayer world's server, or null. */
	public abstract Object ownServer();

	public abstract String worldName();

	/** Opens the singleplayer world on a local port (what "Open to LAN" does); the port, or -1. */
	public abstract int publishLan();

	/** Leaves the world you're in, if there is one (yours gets saved), and goes to the server at an address. */
	public abstract void connect(String address, String name) throws Exception;

	// ------------------------------------------------------------------ the game's own options

	/** Names for the options the menu shows. */
	public enum Opt {
		FOV, SENSITIVITY, GAMMA, RENDER_DISTANCE, SIMULATION_DISTANCE, FRAMERATE, VSYNC, GRAPHICS, PARTICLES, CLOUDS, ENTITY_SHADOWS,
		SMOOTH_LIGHTING, BIOME_BLEND, ENTITY_DISTANCE, TOGGLE_SPRINT, TOGGLE_SNEAK, HURT_SHAKE, VIEW_BOBBING
	}

	/** An option's value: a Boolean, a Double or an Integer (a choice's place in its list). Null where the version has no such option. */
	public abstract Object option(Opt o);

	/** Sets an option as if in the menu (range checks and side effects included) and saves it. */
	public abstract void setOption(Opt o, Object value);

	/** Sets an option past its range, without saving. */
	public abstract void bendOption(Opt o, Object value);

	/** Whether there's a third kind of graphics, Fabulous. */
	public boolean fabulous() {
		return true;
	}

	/** Whether players tell each other their skin layers, which carry a player model's face and powers. */
	public boolean sharesLayers() {
		return true;
	}
}
