package dev.flayniks.nimbus;

import java.util.HashMap;
import java.util.Map;

/**
 * What Nimbus draws outside its menus: the loading screen (a landscape, the turning grass block,
 * the wordmark and a chunky bar), the badge and the background behind menus. The pictures are the
 * launcher's own (textures/gui); should one not load, plain rectangles stand in for it.
 */
public final class NimbusArt {
	public static final int BG = 0x17181B;
	static final int WHITE = 0xFFFFFF;

	private NimbusArt() {
	}

	// ------------------------------------------------------------------ animation options

	/** Settings, Animations in the launcher, passed in as -Dnimbus.anim.* when the game starts. */
	public static final boolean LOADING = flag("loading");
	static final boolean PARTICLES = flag("particles");
	/** Ways the block moves on the loading screen. */
	static final java.util.List<String> STYLES = java.util.Arrays.asList("spin", "bounce", "splash", "pulse", "flip", "still");
	/** When the game starts; the older on/off "cube" switch maps to spin or still. */
	static final String STYLE = pick(System.getProperty("nimbus.anim.style"), flag("cube") ? "spin" : "still");
	/** When resource packs load in game. */
	static final String RELOAD_STYLE = pick(System.getProperty("nimbus.anim.reloadStyle"), STYLE);
	static final boolean CUBE_MOTION = !"still".equals(STYLE);
	public static final boolean BADGE = flag("badge");
	static final boolean MENU_MOTION = flag("menus");
	static final float SPEED = speed();

	private static String pick(String value, String fallback) {
		return value != null && STYLES.contains(value) ? value : fallback;
	}

	private static boolean flag(String name) {
		return !"false".equalsIgnoreCase(System.getProperty("nimbus.anim." + name));
	}

	private static float speed() {
		try {
			float v = Float.parseFloat(System.getProperty("nimbus.anim.speed", "1"));
			return v > 0.1f && v < 5f ? v : 1f;
		} catch (NumberFormatException e) {
			return 1f;
		}
	}

	// ------------------------------------------------------------------ pictures

	private static final Map<String, Object> TEXTURES = new HashMap<>();

	/** One of textures/gui as a texture, made the first time it's needed; null if this can't be done. */
	private static Object texture(String name) {
		if (TEXTURES.containsKey(name)) return TEXTURES.get(name);
		Object id = null;
		try {
			byte[] png = Net.asset("textures/gui/" + name + ".png");
			if (png != null) id = Game.it().makeTexture(png, "gui/" + name);
		} catch (Throwable ignored) {
			// rectangles instead
		}
		TEXTURES.put(name, id);
		return id;
	}

	/** Which landscape: the launcher's pick, or by the time of day and the season, like its Home page. */
	private static String scene() {
		String s = System.getProperty("nimbus.scene", "");
		if (java.util.Arrays.asList("meadow", "cherry", "autumn", "snow", "dusk", "night", "nether").contains(s)) return s;
		int hour = java.time.LocalTime.now().getHour();
		if (hour >= 21 || hour < 6) return "night";
		if (hour >= 17) return "dusk";
		int month = java.time.LocalDate.now().getMonthValue();
		return month == 12 || month < 3 ? "snow" : month < 6 ? "cherry" : month < 9 ? "meadow" : "autumn";
	}

	private static String scene;
	private static final int FRAMES = 24;

	/** Fills [0, w) x [0, h) with the landscape. With `gone` above 0 it breaks up block by block, and what's behind shows. */
	private static void landscape(Canvas c, int w, int h, float gone, float drift) {
		if (scene == null) scene = scene();
		Object id = texture("scene_" + scene);
		// the picture is twice as wide as high: cover the screen with it
		float aspect = w / (float) Math.max(1, h);
		float u = Math.min(1f, aspect / 2f);
		float v = Math.min(1f, 2f / aspect);
		float zoom = 0.94f;
		u *= zoom;
		v *= zoom;
		float u0 = (1f - u) * (0.6f + 0.4f * drift);
		float v0 = (1f - v) * 0.6f;
		int across = 16;
		int size = Math.max(1, (w + across - 1) / across);
		int down = (h + size - 1) / size;
		if (gone <= 0f) {
			sceneTile(c, id, 0, 0, w, h, w, h, u0, v0, u, v);
			return;
		}
		for (int row = 0; row < down; row++) {
			int start = -1;
			for (int col = 0; col <= across; col++) {
				boolean there = col < across && hash(row * 31 + col * 7 + 3) * 0.75f + 0.25f * row / Math.max(1f, down) > gone;
				if (there && start < 0) start = col;
				if (!there && start >= 0) {
					int x1 = start * size;
					int y1 = row * size;
					sceneTile(c, id, x1, y1, Math.min(w, col * size), Math.min(h, y1 + size), w, h, u0, v0, u, v);
					start = -1;
				}
			}
		}
	}

	/** The landscape in a box, for something to stand in front of. */
	static void scenery(Canvas c, int x1, int y1, int x2, int y2) {
		if (scene == null) scene = scene();
		Object id = texture("scene_" + scene);
		int w = x2 - x1;
		int h = y2 - y1;
		if (w <= 0 || h <= 0) return;
		if (id == null) {
			c.rect(x1, y1, x2, y1 + h * 3 / 4, 0xFF7FB2D9);
			c.rect(x1, y1 + h * 3 / 4, x2, y2, 0xFF4F8A34);
			return;
		}
		float u = Math.min(1f, w / (float) h / 2f);
		c.image(id, x1, y1, w, h, 0.62f - u / 2, 0f, 0.62f + u / 2, 1f);
		c.rect(x1, y1, x2, y2, 0x30101214);
	}

	private static void sceneTile(Canvas c, Object id, int x1, int y1, int x2, int y2, int w, int h, float u0, float v0, float u, float v) {
		if (x2 <= x1 || y2 <= y1) return;
		if (id != null) {
			c.image(id, x1, y1, x2 - x1, y2 - y1, u0 + u * x1 / w, v0 + v * y1 / h, u0 + u * x2 / w, v0 + v * y2 / h);
		} else {
			// sky over grass
			int step = Math.max(1, h / 40);
			for (int y = y1; y < y2; y += step) {
				float k = y / (float) h;
				int rgb = k < 0.62f ? mix(0x3A6EA8, 0xA8CDE8, k / 0.62f) : mix(0x4F8A34, 0x2C4F20, (k - 0.62f) / 0.38f);
				c.rect(x1, y, x2, Math.min(y2, y + step), argb(rgb, 1f));
			}
		}
		// darker towards the bottom, where the bar and the words are
		int step = Math.max(2, h / 60);
		for (int y = y1; y < y2; y += step) {
			float k = y / (float) h;
			float dark = k < 0.45f ? 0.12f + 0.25f * k / 0.45f : 0.37f + 0.53f * Math.min(1f, (k - 0.45f) / 0.4f);
			c.rect(x1, y, x2, Math.min(y2, y + step), argb(0x0E1012, dark));
		}
	}

	/** The grass block, `size` square at (x, y); `turn` counts quarter turns. */
	static void block(Canvas c, int x, int y, int size, float turn) {
		block(c, x, y, size, size, turn);
	}

	static void block(Canvas c, int x, int y, int size) {
		block(c, x, y, size, size, 0f);
	}

	static void block(Canvas c, int x, int y, int w, int h, float turn) {
		if (w <= 0 || h <= 0) return;
		int real = w;
		try {
			real = w * Game.it().framebuffer()[0] / Math.max(1, c.width());
		} catch (Throwable ignored) {
			// the big picture then
		}
		Object id = texture(real <= 60 ? "block_small" : "block");
		if (id == null) {
			c.rect(x + w / 8, y + h / 8, x + w - w / 8, y + h * 3 / 8, 0xFF66A844);
			c.rect(x + w / 8, y + h * 3 / 8, x + w - w / 8, y + h - h / 8, 0xFF6D4C37);
			return;
		}
		int i = Math.floorMod((int) Math.floor(turn * FRAMES), FRAMES);
		int col = i % 6;
		int row = i / 6;
		c.image(id, x, y, w, h, col / 6f, row / 4f, (col + 1) / 6f, (row + 1) / 4f);
	}

	/** "Nimbus" in the launcher's lettering, `h` high; gives back how wide it is. */
	static int word(Canvas c, int x, int y, int h) {
		int w = wordWidth(h);
		Object id = texture(h > 20 ? "wordmark" : "wordmark_small");
		if (id != null) {
			c.image(id, x, y, w, h);
		} else {
			int cell = Math.max(1, h / 9);
			text(c, "NIMBUS", x, y + cell, cell, 1, WHITE, 1f);
		}
		return w;
	}

	static int wordWidth(int h) {
		return Math.round(h * (h > 20 ? 419f / 131f : 126f / 40f));
	}

	// ------------------------------------------------------------------ loading screen

	/**
	 * @param progress 0..1, Minecraft's smoothed reload progress
	 * @param alpha    how much of the overlay is there (it comes and goes with vanilla's)
	 * @param barAlpha the same for the bar, which leaves first
	 * @param opaque   nothing shows behind it
	 * @param millis   time since this loading screen appeared
	 * @param reload   true when resource packs are loading in game, false when the game starts
	 */
	public static void loading(Canvas c, float progress, float alpha, float barAlpha, boolean opaque, long millis, boolean reload) {
		if (alpha <= 0.01f) return;
		int w = c.width();
		int h = c.height();
		float t = millis * SPEED / 1000f;
		landscape(c, w, h, opaque ? 0f : 1f - alpha, 0.5f * (float) Math.sin(t * 0.05f));
		if (PARTICLES) sparks(c, w, h, t, alpha);

		// everything in the middle drops out of sight as the bar goes
		float here = Math.min(alpha, barAlpha);
		int leave = Math.round((1f - easeOutCubic(here)) * h * 0.7f);
		int size = clamp(Math.round(h * 0.26f), 40, 150);
		int cx = w / 2;
		int wordH = clamp(Math.round(h * 0.13f), 18, 80);
		int top = Math.round(h * 0.42f) - (size + wordH) / 2 + leave;
		animatedBlock(c, reload ? RELOAD_STYLE : STYLE, cx, top + size / 2, size, t);
		float in = easeOutBack(clamp01((t - 0.15f) / 0.5f));
		int wordY = top + size + Math.max(2, h / 90) + Math.round((1f - in) * 14);
		if (t > 0.15f) word(c, cx - wordWidth(wordH) / 2, wordY, wordH);

		int barW = clamp(Math.round(w * 0.46f), 120, 320);
		int barH = clamp(Math.round(h / 30f), 8, 14);
		int barX = cx - barW / 2;
		int barY = Math.round(h * 0.82f) + leave;
		if (barY < h) {
			bar(c, barX, barY, barW, barH, progress, t);
			int cell = h >= 480 ? 2 : 1;
			String dots = "...".substring(0, (int) (t * 2.5f) % 4);
			String status = progress >= 0.999f ? "READY" : reload ? "LOADING RESOURCE PACKS" + dots : "LOADING MINECRAFT" + dots;
			text(c, status, barX, barY - 7 * cell - 5, cell, 1, 0xC5C9D0, 1f);
			String pct = Math.round(progress * 100) + "%";
			text(c, pct, barX + barW - textWidth(pct, cell, 1), barY - 7 * cell - 5, cell, 1, WHITE, 1f);
		}
	}

	/** Little squares in the accent colours, rising. */
	private static void sparks(Canvas c, int w, int h, float t, float alpha) {
		for (int i = 0; i < 26; i++) {
			float speed = 6 + hash(i * 3 + 2) * 16;
			float phase = hash(i * 3 + 3);
			int s = 1 + (int) (hash(i * 7 + 5) * 2.99f);
			float span = h + 20;
			float y = span - ((t * speed + phase * span) % span) - 10;
			int x = Math.round(hash(i * 3 + 1) * w);
			float fade = clamp01(y / (h * 0.35f)) * clamp01((h - y) / (h * 0.2f));
			c.rect(x, Math.round(y), x + s, Math.round(y) + s, argb(mix(Ui.A1, Ui.A2, hash(i * 13)), (0.2f + hash(i * 11) * 0.45f) * fade * alpha));
		}
	}

	/** The launcher's chunky bar: a dark well, a lit fill with a shine and a shadow. */
	private static void bar(Canvas c, int x, int y, int w, int h, float p, float t) {
		c.rect(x - 2, y - 2, x + w + 2, y + h + 2, 0xFF0C0D0E);
		c.rect(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF42464D);
		c.rect(x, y, x + w, y + h, 0xFF131416);
		int fill = Math.round(w * clamp01(p));
		if (fill <= 0) return;
		int a1 = Ui.A1 & 0xFFFFFF;
		int a2 = Ui.A2 & 0xFFFFFF;
		int edge = Math.max(1, h / 5);
		c.rect(x, y, x + fill, y + h, argb(a1, 1f));
		c.rect(x, y, x + fill, y + edge, argb(a2, 1f));
		c.rect(x, y + h - edge, x + fill, y + h, argb(mix(a1, 0, 0.35f), 1f));
		// notches, and a shine that keeps moving so the bar never looks frozen
		for (int nx = x + 10; nx < x + fill; nx += 10) c.rect(nx, y + edge, nx + 1, y + h - edge, argb(0, 0.12f));
		int hx = x - 24 + Math.round((t * 110) % (fill + 48));
		int ha = Math.max(x, hx);
		int hb = Math.min(x + fill, hx + 18);
		if (hb > ha) c.rect(ha, y, hb, y + h, argb(WHITE, 0.25f));
	}

	/**
	 * The block on the loading screen, moving in the chosen style: spin (turns and bobs), bounce
	 * (hops with squash and stretch), splash (drops in and lands in rippling water), pulse (beats
	 * and sends out waves), flip (tosses itself up now and then) or still.
	 */
	private static void animatedBlock(Canvas c, String style, int cx, int cy, int size, float t) {
		float in = easeOutBack(clamp01(t / 0.45f));
		float sx = Math.max(0.05f, in);
		float sy = sx;
		int dy = 0;
		float turn = 0f;
		int ground = cy + Math.round(size * 0.52f);
		switch (style) {
			case "bounce": {
				float p = (t % 0.9f) / 0.9f;
				float up = 4 * p * (1 - p);
				float contact = Math.max(0f, 1f - Math.min(p, 1 - p) / 0.12f);
				dy = -Math.round(up * size * 0.42f) + Math.round(contact * size * 0.06f);
				sx *= 1f + 0.18f * contact - 0.04f * up;
				sy *= 1f - 0.2f * contact + 0.06f * up;
				turn = (float) Math.floor(t / 0.9f) * 0.25f + easeInOut(p) * 0.25f;
				shadow(c, cx, ground, size, 1f - up * 0.55f);
				break;
			}
			case "splash": {
				float fall = clamp01(t / 0.7f);
				sx = sy = 1f;
				if (fall < 1f) {
					dy = -Math.round((1 - fall * fall) * size * 1.7f);
					sy = 1f + 0.12f * fall;
					sx = 1f - 0.06f * fall;
				} else {
					float k = t - 0.7f;
					float wob = (float) (Math.exp(-k * 6) * Math.sin(k * 26));
					sx = 1f + 0.2f * wob;
					sy = 1f - 0.2f * wob;
					dy = Math.round((float) Math.sin(Math.max(0, k - 0.6f) * Math.PI * 2 / 2.4) * size * 0.04f);
					splash(c, cx, ground - size / 10, size / 2, k);
				}
				break;
			}
			case "pulse": {
				float p = t % 1.3f;
				float beat = bump(p, 0.12f, 0.12f) + 0.7f * bump(p, 0.36f, 0.1f);
				sx *= 1f + 0.14f * beat;
				sy *= 1f + 0.14f * beat;
				for (float start : new float[] {0.12f, 0.36f}) {
					float k = p - start;
					if (k < 0) k += 1.3f;
					if (k < 0.9f) wave(c, cx, cy + size / 8, size * (0.6f + k * 1.2f), size * (0.25f + k * 0.55f), Math.max(1, size / 24), (1 - k / 0.9f) * 0.6f, 0);
				}
				break;
			}
			case "flip": {
				float p = (t % 2.2f) / 2.2f;
				if (p > 0.35f && p < 0.75f) {
					float k = (p - 0.35f) / 0.4f;
					dy = -Math.round((float) Math.sin(Math.PI * k) * size * 0.4f);
					turn = easeInOut(k) * 3f;
				}
				shadow(c, cx, ground, size, 0.9f + dy / (float) size);
				break;
			}
			case "still":
				sx = sy = 1f;
				shadow(c, cx, ground, size, 0.9f);
				break;
			default:
				turn = t * 0.55f;
				dy = Math.round((float) Math.sin(t * Math.PI * 2 / 2.4) * size * 0.05f);
				shadow(c, cx, ground, size, 0.95f + dy / (float) size);
		}
		int w = Math.round(size * sx);
		int h = Math.round(size * sy);
		block(c, cx - w / 2, cy + size / 2 - h + dy, w, h, turn);
	}

	/** A soft bump 0..1..0 centred on `at`, `width` seconds wide. */
	private static float bump(float x, float at, float width) {
		float d = Math.abs(x - at) / width;
		return d >= 1f ? 0f : (float) (0.5 + 0.5 * Math.cos(Math.PI * d));
	}

	private static float easeInOut(float k) {
		return k < 0.5f ? 2 * k * k : 1 - (float) Math.pow(-2 * k + 2, 2) / 2;
	}

	/** A dark ellipse on the ground under the block. */
	private static void shadow(Canvas c, int cx, int y, int size, float scale) {
		float rx = size * 0.44f * scale;
		float ry = size * 0.09f * Math.max(0.5f, scale);
		int step = Math.max(1, Math.round(ry / 4));
		for (int row = -Math.round(ry); row < Math.round(ry); row += step) {
			float k = (row + step / 2f) / ry;
			if (k * k >= 1f) continue;
			int half = Math.round(rx * (float) Math.sqrt(1 - k * k));
			c.rect(cx - half, y + row, cx + half, y + row + step, argb(0x000000, 0.2f));
		}
	}

	/** Landing in water: rings spreading out every couple of seconds, and a burst of drops at first. */
	private static void splash(Canvas c, int cx, int y, int size, float k) {
		int cell = Math.max(1, size / 12);
		for (int i = 0; i < 3; i++) {
			float r = (k - i * 0.22f) % 2.4f;
			if (r < 0 || r > 1.4f) continue;
			float f = r / 1.4f;
			wave(c, cx, y, size * (0.9f + f * 2.6f), size * (0.25f + f * 0.7f), cell, (1 - f) * 0.8f, 0x8FD3FF);
		}
		if (k < 0.9f) {
			for (int i = 0; i < 12; i++) {
				float vx = (hash(i * 5 + 1) - 0.5f) * size * 5f;
				float vy = -(0.9f + hash(i * 5 + 2)) * size * 3.4f;
				int x = cx + Math.round(vx * k);
				int yy = y + Math.round(vy * k + 9f * size * k * k);
				c.rect(x, yy, x + cell, yy + cell, argb(i % 3 == 0 ? 0x5FA8E8 : i % 3 == 1 ? 0x8FD3FF : WHITE, 1 - k / 0.9f));
			}
		}
	}

	/** A flat ellipse outline in pixels, for ripples and pulse waves. `rgb` 0 means the accent colours. */
	static void wave(Canvas c, int cx, int cy, float rx, float ry, int cell, float alpha, int rgb) {
		if (alpha <= 0.01f) return;
		int steps = Math.max(48, Math.round(rx * 6f / cell));
		int lastX = Integer.MIN_VALUE;
		int lastY = Integer.MIN_VALUE;
		for (int i = 0; i < steps; i++) {
			double ang = i * Math.PI * 2 / steps;
			int x = cx + Math.floorDiv((int) Math.round(Math.cos(ang) * rx), cell) * cell;
			int y = cy + Math.floorDiv((int) Math.round(Math.sin(ang) * ry), cell) * cell;
			if (x == lastX && y == lastY) continue;
			lastX = x;
			lastY = y;
			float along = (float) (Math.cos(ang) + 1) / 2;
			int col = rgb != 0 ? rgb : along < 0.5f ? mix(Ui.A1, Ui.A2, along * 2) : mix(Ui.A2, WHITE, (along * 2 - 1) * 0.5f);
			c.rect(x, y, x + cell, y + cell, argb(col, alpha));
		}
	}

	// ------------------------------------------------------------------ badge and menu background

	private static final int BADGE_H = 20;

	/** Width and height of a badge, for laying it out. */
	public static int[] badgeSize() {
		return new int[] {BADGE_H + 4 + wordWidth(15), BADGE_H};
	}

	/** The badge at any spot, fully shown (for the HUD and the inventory). */
	public static void badgeAt(Canvas c, int x, int y, long millis) {
		float t = millis * SPEED / 1000f;
		float in = easeOutBack(clamp01(t / 0.35f));
		int size = Math.round(BADGE_H * in);
		block(c, x + (BADGE_H - size) / 2, y + BADGE_H - size, size, CUBE_MOTION ? t * 0.25f : 0f);
		if (t > 0.1f) word(c, x + BADGE_H + 4, y + 3, 15);
	}

	/** The badge while your inventory is open: bottom-left, because the HUD boxes start in the top corner. */
	public static void watermark(Canvas c, long millis) {
		badgeAt(c, 6, c.height() - BADGE_H - 6, millis);
	}

	/** The corner badge on the title screen. */
	public static void badge(Canvas c, long millis) {
		if (!BADGE) return;
		float t = millis * SPEED / 1000f;
		int slide = Math.round((1 - easeOutCubic(clamp01((t - 0.2f) / 0.6f))) * -90);
		if (slide > -90) badgeAt(c, 6 + slide, 4, millis - Math.round(200 / SPEED));
	}

	/** Behind a menu: the landscape when there's no world (`opaque`), else the game a little darker. */
	public static void menuBackdrop(Canvas c, long millis, boolean opaque) {
		int w = c.width();
		int h = c.height();
		if (!opaque) {
			c.rect(0, 0, w, h, 0x9C0E1012);
			return;
		}
		// "Moving menus" off: nothing drifts
		float t = MENU_MOTION ? millis * SPEED / 1000f : 0f;
		landscape(c, w, h, 0f, 0.5f * (float) Math.sin(t * 0.05f));
		if (PARTICLES && MENU_MOTION) sparks(c, w, h, t, 0.8f);
	}

	// ------------------------------------------------------------------ pixel font

	/** Draws text in the 5x7 pixel font, merging lit cells on a row into one rectangle. */
	public static void text(Canvas c, String s, int x, int y, int cell, int tracking, int rgb, float alpha) {
		if (alpha <= 0.01f) return;
		int color = argb(rgb, alpha);
		int cursor = x;
		for (int i = 0; i < s.length(); i++) {
			String[] g = glyph(s.charAt(i));
			for (int row = 0; row < g.length; row++) {
				String line = g[row];
				int col = 0;
				while (col < line.length()) {
					if (line.charAt(col) != '#') { col++; continue; }
					int start = col;
					while (col < line.length() && line.charAt(col) == '#') col++;
					c.rect(cursor + start * cell, y + row * cell, cursor + col * cell, y + row * cell + cell, color);
				}
			}
			cursor += (g[0].length() + tracking) * cell;
		}
	}

	public static int textWidth(String s, int cell, int tracking) {
		int w = 0;
		for (int i = 0; i < s.length(); i++) w += (glyph(s.charAt(i))[0].length() + tracking) * cell;
		return Math.max(0, w - tracking * cell);
	}

	private static final Map<Character, String[]> FONT = new HashMap<>();

	private static void def(char ch, String... rows) {
		FONT.put(ch, rows);
	}

	static {
		def('A', ".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#");
		def('B', "####.", "#...#", "#...#", "####.", "#...#", "#...#", "####.");
		def('C', ".###.", "#...#", "#....", "#....", "#....", "#...#", ".###.");
		def('D', "####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####.");
		def('E', "#####", "#....", "#....", "####.", "#....", "#....", "#####");
		def('F', "#####", "#....", "#....", "####.", "#....", "#....", "#....");
		def('G', ".###.", "#...#", "#....", "#.###", "#...#", "#...#", ".####");
		def('H', "#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#");
		def('I', "###", ".#.", ".#.", ".#.", ".#.", ".#.", "###");
		def('J', "..###", "...#.", "...#.", "...#.", "...#.", "#..#.", ".##..");
		def('K', "#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#");
		def('L', "#....", "#....", "#....", "#....", "#....", "#....", "#####");
		def('M', "#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#");
		def('N', "#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#", "#...#");
		def('O', ".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###.");
		def('P', "####.", "#...#", "#...#", "####.", "#....", "#....", "#....");
		def('Q', ".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#");
		def('R', "####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#");
		def('S', ".####", "#....", "#....", ".###.", "....#", "....#", "####.");
		def('T', "#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#..");
		def('U', "#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###.");
		def('V', "#...#", "#...#", "#...#", "#...#", "#...#", ".#.#.", "..#..");
		def('W', "#...#", "#...#", "#...#", "#.#.#", "#.#.#", "##.##", "#...#");
		def('X', "#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#");
		def('Y', "#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#..");
		def('Z', "#####", "....#", "...#.", "..#..", ".#...", "#....", "#####");
		def('0', ".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###.");
		def('1', ".#.", "##.", ".#.", ".#.", ".#.", ".#.", "###");
		def('2', ".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####");
		def('3', "####.", "....#", "....#", ".###.", "....#", "....#", "####.");
		def('4', "...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#.");
		def('5', "#####", "#....", "####.", "....#", "....#", "#...#", ".###.");
		def('6', ".###.", "#....", "#....", "####.", "#...#", "#...#", ".###.");
		def('7', "#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#...");
		def('8', ".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###.");
		def('9', ".###.", "#...#", "#...#", ".####", "....#", "....#", ".###.");
		def('%', "##..#", "##..#", "...#.", "..#..", ".#...", "#..##", "#..##");
		def('.', ".", ".", ".", ".", ".", ".", "#");
		def(':', ".", "#", ".", ".", ".", "#", ".");
		def('-', "...", "...", "...", "###", "...", "...", "...");
		def('/', "....#", "...#.", "...#.", "..#..", ".#...", ".#...", "#....");
		def('!', "#", "#", "#", "#", "#", ".", "#");
		def(' ', "..", "..", "..", "..", "..", "..", "..");
	}

	private static String[] glyph(char ch) {
		String[] g = FONT.get(Character.toUpperCase(ch));
		return g != null ? g : FONT.get(' ');
	}

	// ------------------------------------------------------------------ maths

	static int argb(int rgb, float a) {
		int alpha = Math.round(clamp01(a) * 255f);
		return (alpha << 24) | (rgb & 0xFFFFFF);
	}

	static int mix(int c1, int c2, float t) {
		t = clamp01(t);
		int r = Math.round(((c1 >> 16) & 255) * (1 - t) + ((c2 >> 16) & 255) * t);
		int g = Math.round(((c1 >> 8) & 255) * (1 - t) + ((c2 >> 8) & 255) * t);
		int b = Math.round((c1 & 255) * (1 - t) + (c2 & 255) * t);
		return (r << 16) | (g << 8) | b;
	}

	public static float clamp01(float v) {
		return v < 0 ? 0 : v > 1 ? 1 : v;
	}

	private static int clamp(int v, int lo, int hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	static float easeOutCubic(float k) {
		float x = 1 - k;
		return 1 - x * x * x;
	}

	static float easeOutBack(float k) {
		float c1 = 1.70158f;
		float c3 = c1 + 1;
		float x = k - 1;
		return 1 + c3 * x * x * x + c1 * x * x;
	}

	/** Stable pseudo-random 0..1 per index, so particles do not jump between frames. */
	static float hash(int n) {
		int x = n * 0x27d4eb2d;
		x ^= x >>> 15;
		x *= 0x85ebca6b;
		x ^= x >>> 13;
		return (x & 0xFFFFFF) / (float) 0x1000000;
	}
}
