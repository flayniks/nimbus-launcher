package dev.flayniks.nimbus;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Your texts: write up to 20 lines of your own to show on the screen, each with a colour and a
 * style, switched on and off one by one. They're HUD boxes, so Edit HUD layout moves and sizes them.
 */
final class TextsPage extends Win {
	private static final int ROW = 24;

	private final Map<String, Float> knobs = new HashMap<>();
	private String draft = "";
	private String editing; // the id of the text being changed, or null for a new one
	private int color;
	private boolean box;
	private boolean enterWasDown = true; // the Enter that opened the menu may still be held
	private String flash = "";
	private long flashAt;

	TextsPage(Object parent) {
		super(parent);
	}

	@Override
	Tab tab() {
		return Tab.TEXTS;
	}

	// ------------------------------------------------------------------ layout

	@Override
	protected void init() {
		frame();
		add("Edit HUD layout", x2 - 112, y1, 112, 18, () -> {
			keepDraft();
			Game.it().open(new HudEditorPage(screen));
		}).kind("layout");

		int y = y1 + 23;
		int buttons = editing != null ? 100 : 56;
		field = new Field("Your text", draft, NimbusConfig.MAX_TEXT_LENGTH, x1, y, x2 - x1 - buttons - 4, 20);
		field.focus(true);
		if (editing != null) {
			add("Save", x2 - 100, y, 48, 20, this::submit).kind("primary");
			add("Cancel", x2 - 48, y, 48, 20, () -> {
				editing = null;
				field.value("");
				again();
			}).kind("plain");
		} else {
			add("Add", x2 - 56, y, 56, 20, this::submit).kind("primary").on(NimbusConfig.texts().size() < NimbusConfig.MAX_TEXTS);
		}

		y += 24;
		int sw = Math.min(15, (x2 - x1 - 60) / CustomTexts.COLOR_NAMES.length);
		for (int i = 0; i < CustomTexts.COLOR_NAMES.length; i++) {
			int pick = i;
			add(CustomTexts.COLOR_NAMES[i], x1 + i * sw, y, sw, 16, () -> {
				color = pick;
				again();
			}).kind("color", i, null);
		}
		add(box ? "In a box" : "Plain", x1 + sw * CustomTexts.COLOR_NAMES.length + 4, y, 54, 16, () -> {
			box = !box;
			again();
		}).kind("style");

		List<NimbusConfig.Text> texts = NimbusConfig.texts();
		for (int i = 0; i < texts.size(); i++) {
			NimbusConfig.Text t = texts.get(i);
			int ry = i * (ROW + 3);
			listed("Show or hide", x1, ry, 34, ROW, () -> NimbusConfig.set("hud." + t.id, !NimbusConfig.on("hud." + t.id, true))).kind("toggle", i, t);
			listed("Edit " + CustomTexts.plain(t.text), x1 + 34, ry, x2 - x1 - 34 - 24, ROW, () -> {
				editing = t.id;
				color = Math.floorMod(t.color, CustomTexts.COLOR_NAMES.length);
				box = t.box;
				field.value(t.text);
				again();
			}).kind("text", i, t);
			listed("Remove", x2 - 24, ry, 24, ROW, () -> {
				NimbusConfig.removeText(t.id);
				if (t.id.equals(editing)) {
					editing = null;
					field.value("");
				}
				say("Removed");
				again();
			}).kind("remove", i, t);
		}
		list(y + 23, y2, texts.size() * (ROW + 3) - 3);
	}

	private void keepDraft() {
		if (field != null) draft = field.value();
	}

	/** Lays the page out again, keeping what's typed. */
	private void again() {
		keepDraft();
		refresh();
	}

	private void submit() {
		String value = field == null ? draft : field.value();
		if (CustomTexts.plain(value).trim().isEmpty()) {
			say("Type something first");
			return;
		}
		if (editing != null) {
			if (NimbusConfig.text(editing) != null) NimbusConfig.updateText(editing, value, color, box);
			editing = null;
			say("Saved");
		} else {
			int n = NimbusConfig.texts().size();
			NimbusConfig.Text t = NimbusConfig.addText(value, color, box);
			if (t == null) {
				say("That's 20 texts, the most. Remove one first");
				return;
			}
			// new texts start near the middle, a little apart, so they don't land on each other
			NimbusConfig.place(t.id, 0.36f + (n % 4) * 0.02f, 0.18f + (n % 12) * 0.05f, 1f);
			say("Added. Move it with Edit HUD layout");
		}
		if (field != null) field.value("");
		again();
	}

	private void say(String message) {
		flash = message;
		flashAt = System.nanoTime();
	}

	// ------------------------------------------------------------------ painting

	@Override
	protected String help(int mx, int my) {
		if ((System.nanoTime() - flashAt) / 1_000_000L < 2600 && !flash.isEmpty()) return flash;
		for (Btn b : buttons) {
			if (!b.over(mx, my)) continue;
			switch (b.kind) {
				case "toggle":
					return NimbusConfig.on("hud." + ((NimbusConfig.Text) b.data).id, true) ? "On your screen. Click to hide it" : "Hidden. Click to show it";
				case "color":
					return b.label;
				case "style":
					return "Plain text, or in a box like the other HUD boxes";
				case "text":
					return "Click to change it";
				case "remove":
					return "Remove this text";
				default:
			}
		}
		return editing != null ? "Change it, then Save or press Enter"
			: NimbusConfig.texts().size() >= NimbusConfig.MAX_TEXTS ? "That's 20 texts, the most. Remove one to add another"
			: "&c, &a, &e… colour parts of a text";
	}

	@Override
	protected void body(Canvas c, int mx, int my, long ms) {
		keepFocus();
		// Enter adds (or saves) what's typed
		boolean enter = field != null && field.focused() && (Game.it().keyDown(Game.KEY_ENTER) || Game.it().keyDown(Game.KEY_KEYPAD_ENTER));
		if (enter && !enterWasDown) submit();
		enterWasDown = enter;

		heading(c, "Your texts");
		int count = NimbusConfig.texts().size();
		c.text(count + " / " + NimbusConfig.MAX_TEXTS, x1 + c.textWidth("Your texts") + 8, y1 + 5, Ui.FAINT, false);
		Ui.field(c, field, field.x, field.y, field.x + field.w, field.y + field.h, editing != null ? "The text…" : "Type a text for your screen…", "text", ms);

		int right = x1;
		int row = 0;
		for (Btn b : buttons) {
			boolean hot = b.hot(mx, my);
			switch (b.kind) {
				case "layout":
					Ui.button(c, b.x, b.y, b.w, b.h, b.label, "move", false, true, hot);
					break;
				case "primary":
					Ui.button(c, b, b.label, true, mx, my);
					break;
				case "plain":
					Ui.button(c, b, b.label, false, mx, my);
					break;
				case "style":
					Ui.button(c, b.x, b.y, b.w, b.h, b.label, null, false, true, hot);
					right = b.x + b.w + 8;
					row = b.y;
					break;
				case "color": {
					boolean on = b.index == color;
					c.rect(b.x, b.y + 1, b.x + b.w - 2, b.y + b.h - 1, on ? 0xFFFFFFFF : hot ? Ui.MUTED : Ui.OUTLINE);
					if (on) c.rect(b.x + 1, b.y + 2, b.x + b.w - 3, b.y + b.h - 2, Ui.OUTLINE);
					int in = on ? 2 : 1;
					swatch(c, b.index, b.x + in, b.y + 1 + in, b.x + b.w - 2 - in, b.y + b.h - 1 - in);
					break;
				}
				default:
			}
		}
		// how it will look
		String value = field.value();
		if (x2 - right > 40 && !value.trim().isEmpty()) {
			if (box) {
				c.rect(right, row, x2, row + 16, 0xFF17181B);
				c.rect(right, row, right + 2, row + 16, NimbusHud.accent());
			}
			preview(c, value, color, right + (box ? 6 : 0), row + 4, x2 - right - (box ? 8 : 0), true);
		}

		if (count == 0) {
			String empty = "No texts yet. Type one and press Add.";
			c.text(Ui.fit(c, empty, x2 - x1), x1 + Math.max(0, (x2 - x1 - c.textWidth(empty)) / 2), row + 44, Ui.FAINT, false);
		}
		clipList(c);
		try {
			for (Btn b : buttons) if (b.data instanceof NimbusConfig.Text && b.hitH() > 0) item(c, b, mx, my);
		} finally {
			c.unclip();
		}
		tips(c);
	}

	private static void swatch(Canvas c, int index, int ax, int ay, int bx, int by) {
		if (index != CustomTexts.RAINBOW) {
			c.rect(ax, ay, bx, by, CustomTexts.color(index));
			return;
		}
		for (int x = ax; x < bx; x++) c.rect(x, ay, x + 1, by, CustomTexts.hue((System.currentTimeMillis() % 2_600_000L) / 2600f + (x - ax) / (float) (bx - ax)));
	}

	/** A text as it looks on screen, cut to fit. */
	private static void preview(Canvas c, String text, int color, int x, int y, int room, boolean shown) {
		int used = 0;
		for (CustomTexts.Seg seg : CustomTexts.segments(text, color, System.currentTimeMillis())) {
			String part = seg.text();
			int w = c.textWidth(part);
			if (used + w > room) {
				part = Ui.fit(c, part, room - used);
				w = c.textWidth(part);
			}
			c.text(part, x + used, y, shown ? seg.color() : Ui.mix(seg.color(), Ui.PANEL, 0.6f), shown);
			used += w;
			if (used >= room) break;
		}
	}

	private void item(Canvas c, Btn b, int mx, int my) {
		NimbusConfig.Text t = (NimbusConfig.Text) b.data;
		boolean hot = b.hot(mx, my);
		boolean on = NimbusConfig.on("hud." + t.id, true);
		int by2 = b.y + b.h;
		switch (b.kind) {
			case "toggle": {
				// the row's background too, as the first of its three buttons
				boolean row = Ui.inside(mx, my, x1, b.hitY(), x2, b.hitY() + b.hitH());
				Ui.panel(c, x1, b.y, x2, by2, row ? Ui.PANEL_2 : Ui.PANEL, t.id.equals(editing) ? Ui.ACCENT : row ? Ui.LINE_2 : Ui.LINE);
				float k = knobs.getOrDefault(t.id, on ? 1f : 0f);
				k += ((on ? 1f : 0f) - k) * 0.35f;
				if (Math.abs(k - (on ? 1f : 0f)) < 0.01f) k = on ? 1f : 0f;
				knobs.put(t.id, k);
				Ui.toggle(c, b.x + 6, b.y + 6, k, true);
				break;
			}
			case "text":
				preview(c, t.text, t.color, b.x + 4, b.y + 8, b.w - 24, on);
				Ui.icon(c, "edit", b.x + b.w - 14, b.y + 7, hot ? Ui.TEXT : Ui.FAINT);
				break;
			default:
				Ui.icon(c, "close", b.x + 7, b.y + 7, hot ? Ui.BAD : Ui.FAINT);
		}
	}
}
