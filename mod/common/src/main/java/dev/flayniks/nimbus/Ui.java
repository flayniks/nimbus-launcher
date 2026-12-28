package dev.flayniks.nimbus;

/**
 * The launcher's look, in game: its colours, and the boxes, buttons, switches and little pixel
 * icons every Nimbus menu is made of.
 */
final class Ui {
	private Ui() {
	}

	/** The accent you picked in the launcher (-Dnimbus.accent=4ca93a,8ddb6c), as RGB. */
	static final int A1 = accent(0, 0x4CA93A);
	static final int A2 = accent(1, 0x8DDB6C);

	private static int accent(int i, int fallback) {
		try {
			return Integer.parseInt(System.getProperty("nimbus.accent", "").split(",")[i].trim(), 16) & 0xFFFFFF;
		} catch (RuntimeException e) {
			return fallback;
		}
	}

	static final int ACCENT = 0xFF000000 | A1;
	static final int ACCENT_2 = 0xFF000000 | A2;
	static final int BG = 0xFF17181B;
	static final int SIDE = 0xFF1B1D20;
	static final int PANEL = 0xFF232529;
	static final int PANEL_2 = 0xFF2B2E33;
	static final int PANEL_3 = 0xFF363A40;
	static final int WELL = 0xFF131416;
	static final int LINE = 0xFF2E3136;
	static final int LINE_2 = 0xFF42464D;
	static final int OUTLINE = 0xFF0C0D0E;
	static final int TEXT = 0xFFF3F4F6;
	static final int TEXT_2 = 0xFFC5C9D0;
	static final int MUTED = 0xFF8D929B;
	static final int FAINT = 0xFF666B74;
	static final int GOOD = 0xFF5FCE4C;
	static final int WARN = 0xFFF7BF3F;
	static final int BAD = 0xFFEF5A4C;

	// ------------------------------------------------------------------ boxes

	/** A flat box with a line round it. */
	static void panel(Canvas c, int x1, int y1, int x2, int y2, int fill, int edge) {
		c.rect(x1, y1, x2, y1 + 1, edge);
		c.rect(x1, y2 - 1, x2, y2, edge);
		c.rect(x1, y1 + 1, x1 + 1, y2 - 1, edge);
		c.rect(x2 - 1, y1 + 1, x2, y2 - 1, edge);
		c.rect(x1 + 1, y1 + 1, x2 - 1, y2 - 1, fill);
	}

	/** Something pressed into the page: lists' pictures, text fields. */
	static void well(Canvas c, int x1, int y1, int x2, int y2) {
		c.rect(x1, y1, x2, y2, WELL);
		c.rect(x1, y1, x2, y1 + 1, OUTLINE);
		c.rect(x1, y1, x1 + 1, y2, OUTLINE);
		c.rect(x1 + 1, y2 - 1, x2, y2, LINE);
		c.rect(x2 - 1, y1 + 1, x2, y2, LINE);
	}

	/** Something raised: a face, light along the top, a shadow along the bottom. */
	static void raised(Canvas c, int x1, int y1, int x2, int y2, int face, int light, int dark) {
		c.rect(x1, y1, x2, y2, OUTLINE);
		c.rect(x1 + 1, y1 + 1, x2 - 1, y2 - 1, face);
		c.rect(x1 + 1, y1 + 1, x2 - 1, y1 + 2, light);
		c.rect(x1 + 1, y1 + 2, x1 + 2, y2 - 3, mix(face, light, 0.45f));
		c.rect(x1 + 1, y2 - 3, x2 - 1, y2 - 1, dark);
	}

	/** A window or a note floating over the game. */
	static void window(Canvas c, int x1, int y1, int x2, int y2) {
		c.rect(x1 + 2, y2, x2 + 2, y2 + 2, 0x55000000);
		c.rect(x2, y1 + 2, x2 + 2, y2, 0x55000000);
		c.rect(x1, y1, x2, y2, OUTLINE);
		c.rect(x1 + 1, y1 + 1, x2 - 1, y2 - 1, LINE_2);
		c.rect(x1 + 2, y1 + 2, x2 - 2, y2 - 2, BG);
	}

	static boolean inside(int mx, int my, int x1, int y1, int x2, int y2) {
		return mx >= x1 && my >= y1 && mx < x2 && my < y2;
	}

	// ------------------------------------------------------------------ buttons

	static void button(Canvas c, Btn b, String label, boolean primary, int mx, int my) {
		if (b.visible) button(c, b.x, b.y, b.w, b.h, label, null, primary, b.active, b.hot(mx, my));
	}

	static void button(Canvas c, int x, int y, int w, int h, String label, String icon, boolean primary, boolean active, boolean hot) {
		int face = !active ? 0xFF25272B : primary ? hot ? 0xFF000000 | mix(A1, A2, 0.45f) : ACCENT : hot ? 0xFF444950 : PANEL_3;
		int light = !active ? 0xFF2E3136 : primary ? ACCENT_2 : hot ? 0xFF646A74 : 0xFF4C5159;
		int dark = !active ? 0xFF1B1C1F : primary ? 0xFF000000 | mix(A1, 0, 0.45f) : 0xFF202327;
		raised(c, x, y, x + w, y + h, face, light, dark);
		int iconW = icon == null ? 0 : 9 + (label.isEmpty() ? 0 : 4);
		String text = fit(c, label, w - 6 - iconW);
		int tx = x + (w - c.textWidth(text) - iconW + 1) / 2;
		int ty = y + (h - 9) / 2;
		int colour = active ? 0xFFFFFFFF : FAINT;
		if (icon != null) icon(c, icon, tx, ty - (h % 2 == 0 ? 0 : 1), active ? primary ? 0xFFFFFFFF : ACCENT_2 : FAINT);
		if (!text.isEmpty()) c.text(text, tx + iconW, ty, colour, active);
	}

	/** An on/off switch, 24 by 12; `t` runs 0 (off) to 1 (on) so it can slide. */
	static void toggle(Canvas c, int x, int y, float t, boolean enabled) {
		int w = 24;
		int h = 12;
		int off = 0xFF33363C;
		int on = enabled ? ACCENT : 0xFF000000 | mix(A1, 0x33363C, 0.6f);
		int track = 0xFF000000 | mix(off, on, t);
		c.rect(x, y, x + w, y + h, OUTLINE);
		c.rect(x + 1, y + 1, x + w - 1, y + h - 1, track);
		c.rect(x + 1, y + 1, x + w - 1, y + 3, 0xFF000000 | mix(track, 0, 0.3f));
		int kx = x + 1 + Math.round(t * (w - 12));
		c.rect(kx, y, kx + 10, y + h, OUTLINE);
		c.rect(kx + 1, y + 1, kx + 9, y + h - 1, enabled ? 0xFFD3D6DB : 0xFF7D828B);
		c.rect(kx + 1, y + 1, kx + 9, y + 2, enabled ? 0xFFFFFFFF : 0xFF92979F);
		c.rect(kx + 1, y + h - 3, kx + 9, y + h - 1, enabled ? 0xFF8E939C : 0xFF5B6068);
	}

	/** A text field, with what's typed and the cursor. */
	static void field(Canvas c, Field f, int x1, int y1, int x2, int y2, String empty, String icon, long ms) {
		boolean focused = f != null && f.focused();
		well(c, x1, y1, x2, y2);
		if (focused) {
			c.rect(x1, y1, x2, y1 + 1, ACCENT);
			c.rect(x1, y2 - 1, x2, y2, ACCENT);
			c.rect(x1, y1, x1 + 1, y2, ACCENT);
			c.rect(x2 - 1, y1, x2, y2, ACCENT);
		}
		int ty = y1 + (y2 - y1 - 8) / 2;
		int tx = x1 + 6;
		if (icon != null) {
			icon(c, icon, tx - 1, ty - 1, focused ? ACCENT_2 : MUTED);
			tx += 12;
		}
		int room = x2 - tx - 5;
		String value = f == null ? "" : f.value();
		boolean blink = focused && (ms / 500) % 2 == 0;
		if (value.isEmpty()) {
			c.text(fit(c, empty, room), tx + (focused ? 3 : 0), ty, FAINT, false);
			if (blink) c.rect(tx, ty - 1, tx + 1, ty + 9, TEXT);
			return;
		}
		int cursor = f.cursor();
		int start = 0;
		while (start < cursor && c.textWidth(value.substring(start, cursor)) > room - 2) start++;
		String shown = value.substring(start);
		while (!shown.isEmpty() && c.textWidth(shown) > room) shown = shown.substring(0, shown.length() - 1);
		c.text(shown, tx, ty, TEXT, false);
		if (blink) {
			int at = tx + c.textWidth(value.substring(start, cursor));
			c.rect(at, ty - 1, at + 1, ty + 9, TEXT);
		}
	}

	// ------------------------------------------------------------------ text

	/** Two colours mixed; the result has no alpha of its own (opaque when either of them was). */
	static int mix(int a, int b, float t) {
		int rgb = NimbusArt.mix(a & 0xFFFFFF, b & 0xFFFFFF, t);
		return ((a | b) >>> 24) != 0 ? 0xFF000000 | rgb : rgb;
	}

	static String fit(Canvas c, String s, int max) {
		if (c.textWidth(s) <= max) return s;
		String dots = "…";
		int end = s.length();
		while (end > 0 && c.textWidth(s.substring(0, end) + dots) > max) end--;
		return s.substring(0, end).trim() + dots;
	}

	/** How many real pixels one of our units is. */
	static float scale(Canvas c) {
		return Math.max(1f, Game.it().framebuffer()[0] / (float) Math.max(1, c.width()));
	}

	/** A picture `pw` by `ph` pixels big, as large as it fits into a box, in the middle of it; back comes where it is. */
	static int[] photo(Canvas c, Object id, int pw, int ph, int x1, int y1, int x2, int y2) {
		float s = scale(c);
		float k = Math.min((x2 - x1) * s / pw, (y2 - y1) * s / ph);
		if (Math.abs(k - 1f) < 0.02f) k = 1f; // pixel for pixel
		int w = Math.round(pw * k);
		int h = Math.round(ph * k);
		int x = Math.round(((x1 + x2) * s - w) / 2f);
		int y = Math.round(((y1 + y2) * s - h) / 2f);
		c.push(x / s, y / s, 1f / s);
		try {
			c.image(id, 0, 0, w, h);
		} finally {
			c.pop();
		}
		return new int[] {Math.round(x / s), Math.round(y / s), Math.round((x + w) / s), Math.round((y + h) / s)};
	}

	/** Word-wrapped text; gives back how many lines it took. */
	static int wrap(Canvas c, String s, int x, int y, int max, int color) {
		StringBuilder line = new StringBuilder();
		int lines = 0;
		for (String word : s.split(" ")) {
			String longer = line.length() == 0 ? word : line + " " + word;
			if (c.textWidth(longer) > max && line.length() > 0) {
				c.text(line.toString(), x, y + lines++ * 11, color, false);
				line = new StringBuilder(word);
			} else {
				line = new StringBuilder(longer);
			}
		}
		if (line.length() > 0) c.text(line.toString(), x, y + lines++ * 11, color, false);
		return lines;
	}

	// ------------------------------------------------------------------ icons

	private static final java.util.Map<String, String[]> ICONS = new java.util.HashMap<>();

	private static void icon(String name, String... rows) {
		ICONS.put(name, rows);
	}

	static {
		icon("hud", "#########", "#.......#", "#.###...#", "#.......#", "#.##....#", "#.......#", "#########", "...###...", "..#####..");
		icon("speed", "....###..", "...###...", "..###....", ".#######.", "....###..", "...###...", "..##.....", ".##......", ".#.......");
		icon("tools", ".##...##.", "###...###", "####.####", ".#######.", "..#####..", "...###...", "...###...", "...###...", "...###...");
		icon("star", "....#....", "....#....", "...###...", "#########", ".#######.", "..#####..", ".##...##.", ".#.....#.", ".........");
		icon("text", "#########", "#...#...#", "....#....", "....#....", "....#....", "....#....", "....#....", "....#....", "...###...");
		icon("shirt", ".##...##.", "####.####", "#########", "##.###.##", "...###...", "..#####..", "..#####..", "..#####..", "..#####..");
		icon("power", "..#####..", ".#.....#.", "#..#.#..#", "#..#.#..#", "#.......#", "#.#...#.#", "#..###..#", ".#.....#.", "..#####..");
		icon("move", "....#....", "...###...", "....#....", ".#..#..#.", "#########", ".#..#..#.", "....#....", "...###...", "....#....");
		icon("search", "..###....", ".#...#...", "#.....#..", "#.....#..", "#.....#..", ".#...#...", "..#####..", "......##.", ".......##");
		icon("close", ".........", ".#.....#.", ".##...##.", "..##.##..", "...###...", "..##.##..", ".##...##.", ".#.....#.", ".........");
		icon("left", ".........", ".....#...", "....##...", "...##....", "..##.....", "...##....", "....##...", ".....#...", ".........");
		icon("right", ".........", "...#.....", "...##....", "....##...", ".....##..", "....##...", "...##....", "...#.....", ".........");
		icon("check", ".........", "........#", ".......##", "......##.", "#....##..", "##..##...", ".####....", "..##.....", ".........");
		icon("turn", "..####...", ".#....#..", "#......#.", "#.....###", "#......#.", "#........", ".#....#..", "..####...", ".........");
		icon("plus", ".........", "....#....", "....#....", "....#....", ".#######.", "....#....", "....#....", "....#....", ".........");
		icon("edit", "......##.", ".....####", "....####.", "...####..", "..####...", ".####....", ".###.....", ".#.......", ".........");
		icon("world", "..#####..", ".##.#.##.", "#..###..#", "#########", "#..###..#", "#########", "#..###..#", ".##.#.##.", "..#####..");
		icon("picture", "#########", "#.......#", "#.##....#", "#.##..#.#", "#....####", "#.#.#####", "#########", "#########", ".........");
		icon("play", ".........", "..#......", "..###....", "..#####..", "..#######", "..#####..", "..###....", "..#......", ".........");
		icon("pause", ".........", "..##.##..", "..##.##..", "..##.##..", "..##.##..", "..##.##..", "..##.##..", "..##.##..", ".........");
		icon("trash", "...###...", "#########", ".........", ".#######.", ".#.#.#.#.", ".#.#.#.#.", ".#.#.#.#.", ".#.#.#.#.", ".#######.");
		icon("folder", ".........", "####.....", "#########", "#########", "#########", "#########", "#########", "#########", ".........");
		icon("copy", "######...", "#....#...", "#.######.", "#.#....#.", "#.#....#.", "###....#.", "..#....#.", "..######.", ".........");
		icon("sound", "....#....", "...##..#.", "####.#..#", "####..#.#", "####..#.#", "####..#.#", "####.#..#", "...##..#.", "....#....");
		icon("mute", "....#....", "...##....", "####.....", "####.#.#.", "####..#..", "####.#.#.", "####.....", "...##....", "....#....");
		icon("person", "...###...", "...###...", "...###...", ".........", ".#######.", ".#######.", ".#######.", "...###...", "...#.#...");
	}

	/** One of the 9 by 9 icons, with a small shadow. */
	static void icon(Canvas c, String name, int x, int y, int argb) {
		String[] rows = ICONS.get(name);
		if (rows == null) return;
		for (int pass = 0; pass < 2; pass++) {
			int col = pass == 0 ? 0x50000000 : argb;
			int o = pass == 0 ? 1 : 0;
			for (int r = 0; r < rows.length; r++) {
				String row = rows[r];
				for (int i = 0; i < row.length(); i++) {
					if (row.charAt(i) != '#') continue;
					int from = i;
					while (i < row.length() && row.charAt(i) == '#') i++;
					c.rect(x + from + o, y + r + o, x + i + o, y + r + 1 + o, col);
				}
			}
		}
	}
}
