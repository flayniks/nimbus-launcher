package dev.flayniks.nimbus;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The Nimbus menu: HUD boxes as cards that show themselves, and rows of settings for the rest. */
final class FeaturesPage extends Win {
	private static Tab last = Tab.HUD;
	private static final Map<Tab, Integer> INDEX = new HashMap<>();

	static {
		INDEX.put(Tab.HUD, 0);
		INDEX.put(Tab.SPEED, 1);
		INDEX.put(Tab.TOOLS, 2);
		INDEX.put(Tab.FX, 3);
	}

	private static final int ROW = 30;
	private static final int CARD = 56;

	private Tab tab;
	private final Map<Object, Float> knobs = new HashMap<>();
	private long rowsAt = System.nanoTime();
	private List<Features.Row> rows;
	private int cards; // how high the cards are, above the rows

	FeaturesPage(Object parent, Tab tab) {
		super(parent);
		this.tab = tab;
		last = tab;
	}

	/** Opens at the tab last looked at. */
	static void open(Object parent) {
		Win.open(parent, last);
	}

	@Override
	Tab tab() {
		return tab;
	}

	@Override
	protected void go(Tab t) {
		if (!INDEX.containsKey(t)) {
			super.go(t);
			return;
		}
		tab = t;
		last = t;
		rowsAt = System.nanoTime();
		toTop();
		rebuild.run();
	}

	// ------------------------------------------------------------------ layout

	@Override
	protected void init() {
		frame();
		int top = y1 + 22;
		int w = x2 - x1;
		int y = 0;
		if (tab == Tab.HUD) {
			add("Edit HUD layout", x2 - 112, y1, 112, 18, () -> Game.it().open(new HudEditorPage(screen))).kind("layout");
			int across = Math.max(1, (w + 6) / 100);
			int cw = (w + 6) / across - 6;
			int i = 0;
			for (NimbusHud.Module m : NimbusHud.MODULES) {
				Features.Row row = Features.module(m);
				listed(m.title, x1 + i % across * (cw + 6), i / across * (CARD + 6), cw, CARD, row::click).kind("card", i, m);
				i++;
			}
			y = (i + across - 1) / across * (CARD + 6) + 4;
		}
		cards = y;
		rows = Features.tab(INDEX.get(tab));
		for (int i = 0; i < rows.size(); i++) {
			Features.Row row = rows.get(i);
			int ry = y + i * (ROW + 4);
			int by = ry + 7;
			if (!row.available()) continue;
			if (row.kind == Features.Kind.TOGGLE) {
				listed(row.name, x1, ry, w, ROW, row::click).kind("toggle", i, row);
			} else if (row.kind == Features.Kind.ACTION) {
				listed(row.name + ": " + row.valueLabel(), x2 - 78, by, 70, 16, row::click).kind("action", i, row);
			} else if (row.labels.length <= 3) {
				// a few choices: all of them side by side
				int each = 0;
				for (String s : row.labels) each = Math.max(each, s.length() * 6 + 8);
				each = Math.min(each, (w * 3 / 5) / row.labels.length);
				for (int k = 0; k < row.labels.length; k++) {
					int pick = k;
					listed(row.name + ": " + row.labels[k], x2 - 8 - (row.labels.length - k) * each, by, each, 16, () -> row.pick(pick)).kind("choice", k, row);
				}
			} else {
				listed(row.name + ": back", x2 - 24 - 84, by, 16, 16, () -> row.step(-1)).kind("prev", i, row);
				listed(row.name + ": next", x2 - 24, by, 16, 16, () -> row.step(1)).kind("next", i, row);
			}
		}
		list(top, y2, y + rows.size() * (ROW + 4) - 4);
	}

	// ------------------------------------------------------------------ painting

	private static final Map<Tab, String> HELP = new HashMap<>();

	static {
		HELP.put(Tab.HUD, "Click a box to put it on your screen");
		HELP.put(Tab.SPEED, "Lower settings, more FPS");
		HELP.put(Tab.TOOLS, "Handy extras. Hold C to zoom");
		HELP.put(Tab.FX, "Off by default. Switch on Crazy animations and hold on tight");
	}

	@Override
	protected String help(int mx, int my) {
		for (Btn b : buttons) {
			if (b.data instanceof NimbusHud.Module && b.over(mx, my)) return ((NimbusHud.Module) b.data).description;
		}
		if (Ui.inside(mx, my, x1, y1 + 22, x2, y2)) {
			int i = Math.floorDiv(my - listY() - cards, ROW + 4);
			if (my - listY() >= cards && i < rows.size()) {
				Features.Row row = rows.get(i);
				return !row.available() ? "This Minecraft version doesn't have it" : !row.usable() ? row.needsHint : row.description;
			}
		}
		return HELP.get(tab);
	}

	private float knob(Object key, boolean on) {
		float to = on ? 1f : 0f;
		float k = knobs.getOrDefault(key, to);
		k += (to - k) * 0.35f;
		if (Math.abs(k - to) < 0.01f) k = to;
		knobs.put(key, k);
		return k;
	}

	@Override
	protected void body(Canvas c, int mx, int my, long ms) {
		heading(c, tab == Tab.HUD ? "HUD boxes" : tab.name);
		for (Btn b : buttons) if (b.kind.equals("layout")) Ui.button(c, b.x, b.y, b.w, b.h, b.label, "move", true, true, b.hot(mx, my));

		// with Crazy animations on, the rows fly in from both sides
		float since = (System.nanoTime() - rowsAt) / 1e9f;
		boolean crazy = CrazyFx.on();
		clipList(c);
		try {
			for (Btn b : buttons) if (b.kind.equals("card") && b.hitH() > 0) card(c, b, mx, my);
			for (int i = 0; i < rows.size(); i++) {
				int y = listY() + cards + i * (ROW + 4);
				if (y > y2 || y + ROW < y1 + 22) continue;
				float slide = crazy ? CrazyFx.slideIn(since, i) : 0f;
				if (Math.abs(slide) >= 0.5f) c.push(slide, 0f, 1f);
				row(c, i, y, mx, my);
				if (Math.abs(slide) >= 0.5f) c.pop();
			}
		} finally {
			c.unclip();
		}
		tips(c);
	}

	/** A HUD box: what it looks like, its name and its switch. */
	private void card(Canvas c, Btn b, int mx, int my) {
		NimbusHud.Module m = (NimbusHud.Module) b.data;
		boolean on = NimbusConfig.on("hud." + m.id, m.defaultOn);
		boolean hot = b.hot(mx, my);
		int bx2 = b.x + b.w;
		int by2 = b.y + b.h;
		Ui.panel(c, b.x, b.y, bx2, by2, hot ? Ui.PANEL_2 : Ui.PANEL, on ? Ui.ACCENT : hot ? Ui.LINE_2 : Ui.LINE);
		c.rect(b.x + 1, b.y + 1, bx2 - 1, b.y + 36, on ? 0xFF1A1F1B : Ui.WELL);
		try {
			int[] size = m.paint(c, false);
			float s = Math.min(1f, Math.min((b.w - 10f) / size[0], 29f / size[1]));
			c.push(b.x + (b.w - size[0] * s) / 2f, b.y + 1 + (35 - size[1] * s) / 2f, s);
			try {
				m.paint(c, true);
			} finally {
				c.pop();
			}
			if (!on) c.rect(b.x + 1, b.y + 1, bx2 - 1, b.y + 36, 0x66131416);
		} catch (Throwable ignored) {
			// no preview then
		}
		Ui.toggle(c, bx2 - 28, by2 - 16, knob(m, on), true);
		c.text(Ui.fit(c, m.title, b.w - 36), b.x + 5, by2 - 14, on ? Ui.TEXT : Ui.TEXT_2, false);
	}

	private void row(Canvas c, int i, int y, int mx, int my) {
		Features.Row row = rows.get(i);
		boolean exists = row.available();
		boolean usable = exists && row.usable();
		boolean over = usable && Ui.inside(mx, my, x1, Math.max(y, y1 + 22), x2, Math.min(y + ROW, y2));
		Ui.panel(c, x1, y, x2, y + ROW, over ? Ui.PANEL_2 : Ui.PANEL, over ? Ui.LINE_2 : Ui.LINE);
		int room = x2 - 8;
		if (!exists) {
			String none = "Not in this version";
			c.text(none, x2 - 8 - c.textWidth(none), y + 11, Ui.FAINT, false);
			room -= c.textWidth(none) + 8;
		}
		for (Btn b : buttons) {
			if (b.data != row) continue;
			b.active = usable;
			boolean hot = b.hot(mx, my);
			switch (b.kind) {
				case "toggle": {
					boolean on = "On".equals(row.valueLabel());
					if (b.focused && usable) Ui.panel(c, x1, y, x2, y + ROW, Ui.PANEL_2, Ui.ACCENT);
					if (on && usable) c.rect(x1, y, x1 + 2, y + ROW, Ui.ACCENT);
					Ui.toggle(c, x2 - 32, y + 9, knob(row, on), usable);
					room = x2 - 40;
					break;
				}
				case "action":
					Ui.button(c, b.x, b.y, b.w, b.h, row.valueLabel(), null, true, usable, hot);
					room = b.x - 8;
					break;
				case "choice": {
					boolean on = row.at() == b.index;
					if (b.index == 0) {
						c.rect(b.x - 1, b.y - 1, b.x + b.w * row.labels.length + 1, b.y + b.h + 1, Ui.OUTLINE);
						room = b.x - 8;
					}
					int face = !usable ? 0xFF25272B : on ? Ui.ACCENT : hot ? 0xFF444950 : Ui.PANEL_3;
					c.rect(b.x, b.y, b.x + b.w - (b.index < row.labels.length - 1 ? 1 : 0), b.y + b.h, face);
					if (on && usable) c.rect(b.x, b.y, b.x + b.w - (b.index < row.labels.length - 1 ? 1 : 0), b.y + 1, Ui.ACCENT_2);
					String s = Ui.fit(c, row.labels[b.index], b.w - 4);
					c.text(s, b.x + (b.w - c.textWidth(s)) / 2, b.y + 4, !usable ? Ui.FAINT : on ? 0xFFFFFFFF : hot ? Ui.TEXT : Ui.MUTED, on && usable);
					break;
				}
				case "prev": {
					Ui.button(c, b.x, b.y, b.w, b.h, "", "left", false, usable, hot);
					int to = x2 - 24;
					Ui.well(c, b.x + b.w, b.y, to, b.y + b.h);
					String s = Ui.fit(c, row.valueLabel(), to - b.x - b.w - 4);
					c.text(s, b.x + b.w + (to - b.x - b.w - c.textWidth(s)) / 2, b.y + 4, usable ? Ui.TEXT : Ui.FAINT, false);
					room = b.x - 8;
					break;
				}
				default:
					Ui.button(c, b.x, b.y, b.w, b.h, "", "right", false, usable, hot);
			}
		}
		int max = room - x1 - 9;
		c.text(Ui.fit(c, row.name, max), x1 + 9, y + 5, usable ? Ui.TEXT : Ui.FAINT, usable);
		c.text(Ui.fit(c, row.description, max), x1 + 9, y + 17, usable ? Ui.MUTED : 0xFF55595F, false);
	}
}
