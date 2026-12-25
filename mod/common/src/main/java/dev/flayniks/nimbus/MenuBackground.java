package dev.flayniks.nimbus;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * What's behind the title screen and the menus: Minecraft's panorama, the Nimbus landscape, or
 * a picture of your own. The picture is fitted to the window on a background thread, then
 * handed to Minecraft as a texture; it is redone when the window changes size or the file
 * changes.
 */
public final class MenuBackground {
	private MenuBackground() {
	}

	static final String[] MODES = {"Minecraft", "Nimbus", "Your picture"};

	private static volatile Object texture;
	private static volatile int texW;
	private static volatile int texH;
	private static volatile long texStamp;
	private static volatile boolean loading;
	private static volatile long failedStamp;
	private static int serial;
	private static long shown = -1;

	/** The picture file: the launcher passes its own, otherwise one in the config folder. */
	static Path file() {
		String p = System.getProperty("nimbus.menu.image");
		if (!Net.blank(p)) return Paths.get(p);
		return Game.it().dir().resolve("config").resolve("nimbus-background.png");
	}

	static int mode() {
		return Math.floorMod(NimbusConfig.value("menu.background", 0), MODES.length);
	}

	/** Paints the background; false means leave it to Minecraft's panorama. */
	public static boolean draw(Canvas c) {
		int mode = mode();
		if (mode == 0) return false;
		long now = System.currentTimeMillis();
		if (shown < 0) shown = now;
		try {
			if (mode == 2 && picture(c)) return true;
		} catch (Throwable t) {
			// a texture call this version doesn't have: the Nimbus landscape instead
			failedStamp = texStamp;
		}
		NimbusArt.menuBackdrop(c, now - shown, true);
		return true;
	}

	private static boolean picture(Canvas c) {
		Path f = file();
		long stamp;
		try {
			stamp = Files.exists(f) ? Files.getLastModifiedTime(f).toMillis() : 0;
		} catch (IOException e) {
			stamp = 0;
		}
		if (stamp == 0) return false;
		int[] fb = Game.it().framebuffer();
		int w = Math.max(1, Math.min(fb[0], 3840));
		int h = Math.max(1, Math.min(fb[1], 2160));
		boolean fresh = texture != null && texStamp == stamp && texW == w && texH == h;
		if (!fresh && !loading && failedStamp != stamp) load(f, stamp, w, h);
		if (texture == null) return false;
		c.image(texture, 0, 0, c.width(), c.height());
		return true;
	}

	private static void load(Path f, long stamp, int w, int h) {
		loading = true;
		Thread t = new Thread(() -> {
			try {
				byte[] png = Picture.coverPng(Png.read(Files.readAllBytes(f)), w, h);
				Game.it().later(() -> {
					try {
						Object old = texture;
						texture = Game.it().makeTexture(png, "menu_background_" + (++serial));
						texW = w;
						texH = h;
						texStamp = stamp;
						if (old != null) Game.it().releaseTexture(old);
					} catch (Throwable e) {
						failedStamp = stamp;
					} finally {
						loading = false;
					}
				});
			} catch (Throwable e) {
				failedStamp = stamp;
				loading = false;
			}
		}, "Nimbus menu background");
		t.setDaemon(true);
		t.start();
	}

	/** Opens a file picker for a PNG and makes it the menu background. */
	static void choose() {
		Game.it().pickPng(MenuBackground::use);
	}

	private static void use(String path) {
		if (Net.blank(path)) return;
		try {
			byte[] data = Files.readAllBytes(Paths.get(path));
			Png.read(data); // refuse anything we can't show
			Path target = file();
			if (target.getParent() != null) Files.createDirectories(target.getParent());
			Files.write(target, data);
			failedStamp = 0;
			NimbusConfig.set("menu.background", 2);
		} catch (Throwable e) {
			// not a PNG we can read: the background stays as it was
		}
	}
}
