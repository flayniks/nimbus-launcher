package dev.flayniks.nimbus;

import java.util.List;

/** Drag the HUD boxes wherever you like and resize them. They snap to the screen's edges and centre lines. */
final class HudEditorPage extends Page {
	private static final int SNAP = 5;

	private String selected;
	private String dragging;
	private int grabX;
	private int grabY;
	private boolean snapX;
	private boolean snapY;
	private float pendingScale = -1f;
	// the size buttons, which follow the selected box
	private Btn minus;
	private Btn plus;
	private Btn hide;

	HudEditorPage(Object parent) {
		super(parent);
		NimbusHud.editing = true;
	}

	@Override
	public String title() {
		return "Edit HUD layout";
	}

	@Override
	public void removed() {
		NimbusHud.editing = false;
	}

	@Override
	protected void init() {
		NimbusHud.editing = true;
		int y = height - 28;
		add("Reset layout", width / 2 - 104, y, 100, 20, () -> {
			NimbusConfig.clearPlaces();
			selected = null;
		}).kind("reset");
		add("Done", width / 2 + 4, y, 100, 20, this::close).kind("done");
		minus = tool("Smaller", () -> resizeSelected(-0.1f));
		plus = tool("Bigger", () -> resizeSelected(0.1f));
		hide = tool("Hide", () -> {
			if (selected != null) NimbusConfig.set("hud." + selected, false);
			selected = null;
		});
	}

	private Btn tool(String label, Runnable action) {
		Btn b = add(label, 0, 0, 16, 16, action);
		b.visible = false;
		return b;
	}

	private void resizeSelected(float by) {
		for (NimbusHud.Module m : NimbusHud.enabled()) {
			if (!m.id.equals(selected)) continue;
			NimbusConfig.Place p = NimbusConfig.place(m.id);
			float s = Math.round(Math.max(0.5f, Math.min(2.5f, NimbusHud.scale(m) + by)) * 10f) / 10f;
			if (p != null) NimbusConfig.place(m.id, p.x, p.y, s);
			else pendingScale = s;
		}
	}

	@Override
	public void scrolled(double notches) {
		if (selected != null) resizeSelected(notches > 0 ? 0.1f : -0.1f);
	}

	// ------------------------------------------------------------------ painting

	@Override
	public void paint(Canvas c, int mx, int my) {
		if (Game.it().world() == null) NimbusArt.menuBackdrop(c, age(), true);
		else c.rect(0, 0, width, height, 0x40000000);

		List<NimbusHud.Module> mods = NimbusHud.enabled();
		List<int[]> boxes = NimbusHud.layout(c, mods);
		mouse(mx, my, mods, boxes);

		// guides while dragging
		if (dragging != null) {
			if (snapX) c.rect(width / 2, 0, width / 2 + 1, height, NimbusArt.argb(Ui.A2, 0.7f));
			if (snapY) c.rect(0, height / 2, width, height / 2 + 1, NimbusArt.argb(Ui.A2, 0.7f));
		}

		String hovered = null;
		for (int i = mods.size() - 1; i >= 0 && hovered == null; i--) {
			int[] r = boxes.get(i);
			if (Ui.inside(mx, my, r[0], r[1], r[0] + r[2], r[1] + r[3])) hovered = mods.get(i).id;
		}
		for (int i = 0; i < mods.size(); i++) {
			NimbusHud.Module m = mods.get(i);
			int[] r = boxes.get(i);
			NimbusHud.draw(c, m, r);
			boolean sel = m.id.equals(selected);
			boolean hov = m.id.equals(hovered);
			outline(c, r[0] - 1, r[1] - 1, r[0] + r[2] + 1, r[1] + r[3] + 1, sel ? Ui.ACCENT_2 : hov ? 0xC0FFFFFF : 0x60FFFFFF, sel || hov);
			if (hov && !sel && dragging == null) {
				int ly = r[1] > 14 ? r[1] - 13 : r[1] + r[3] + 2;
				Ui.panel(c, r[0] - 1, ly - 1, r[0] + c.textWidth(m.title) + 7, ly + 12, Ui.PANEL_2, Ui.OUTLINE);
				c.text(m.title, r[0] + 3, ly + 2, Ui.TEXT, false);
			}
		}
		toolbar(c, mx, my, mods, boxes);

		String hint = mods.isEmpty() ? "No HUD boxes are on. Switch some on in the HUD tab first."
			: "Drag boxes to move them · click one to size or hide it";
		c.text(hint, (width - c.textWidth(hint)) / 2, height - 42, Ui.TEXT, true);
		for (Btn b : buttons) {
			if (b.kind.equals("reset")) Ui.button(c, b.x, b.y, b.w, b.h, b.label, "turn", false, true, b.hot(mx, my));
			else if (b.kind.equals("done")) Ui.button(c, b.x, b.y, b.w, b.h, b.label, "check", true, true, b.hot(mx, my));
		}
	}

	/** The size buttons under the selected box. */
	private void toolbar(Canvas c, int mx, int my, List<NimbusHud.Module> mods, List<int[]> boxes) {
		boolean shown = false;
		for (int i = 0; i < mods.size(); i++) {
			NimbusHud.Module m = mods.get(i);
			if (!m.id.equals(selected)) continue;
			int[] r = boxes.get(i);
			if (pendingScale > 0) {
				// first resize of a box that was never moved: pin it where it is
				NimbusConfig.place(m.id, r[0] / (float) width, r[1] / (float) height, pendingScale);
				pendingScale = -1f;
			}
			String pct = Math.round(NimbusHud.scale(m) * 100) + "%";
			int pw = 34;
			int w = 16 + pw + 16 + 4 + 16;
			int tx = Math.max(2, Math.min(width - w - 2, r[0]));
			int ty = r[1] + r[3] + 20 <= height - 32 ? r[1] + r[3] + 4 : r[1] - 20;
			put(minus, tx, ty);
			put(plus, tx + 16 + pw, ty);
			put(hide, tx + 16 + pw + 20, ty);
			Ui.button(c, minus, "-", false, mx, my);
			Ui.well(c, tx + 16, ty, tx + 16 + pw, ty + 16);
			c.text(pct, tx + 16 + (pw - c.textWidth(pct) + 1) / 2, ty + 4, Ui.TEXT, false);
			Ui.button(c, plus, "+", false, mx, my);
			Ui.button(c, hide.x, hide.y, 16, 16, "", null, false, true, hide.hot(mx, my));
			Ui.icon(c, "close", hide.x + 4, hide.y + 3, hide.hot(mx, my) ? Ui.BAD : Ui.TEXT_2);
			c.text(m.title, tx, ty + 19 <= height - 42 && ty > r[1] ? ty + 19 : ty - 11, Ui.ACCENT_2, true);
			shown = true;
		}
		minus.visible = shown;
		plus.visible = shown;
		hide.visible = shown;
	}

	private static void put(Btn b, int x, int y) {
		b.x = x;
		b.y = y;
		b.visible = true;
	}

	private static void outline(Canvas c, int x1, int y1, int x2, int y2, int color, boolean solid) {
		if (solid) {
			c.rect(x1, y1, x2, y1 + 1, color);
			c.rect(x1, y2 - 1, x2, y2, color);
			c.rect(x1, y1 + 1, x1 + 1, y2 - 1, color);
			c.rect(x2 - 1, y1 + 1, x2, y2 - 1, color);
			return;
		}
		for (int x = x1; x < x2; x += 4) {
			c.rect(x, y1, Math.min(x + 2, x2), y1 + 1, color);
			c.rect(x, y2 - 1, Math.min(x + 2, x2), y2, color);
		}
		for (int y = y1; y < y2; y += 4) {
			c.rect(x1, y, x1 + 1, Math.min(y + 2, y2), color);
			c.rect(x2 - 1, y, x2, Math.min(y + 2, y2), color);
		}
	}

	private void mouse(int mx, int my, List<NimbusHud.Module> mods, List<int[]> boxes) {
		int[] click = click();
		if (click != null) {
			for (Btn b : buttons) if (b.over(click[0], click[1])) return;
			selected = null;
			for (int i = mods.size() - 1; i >= 0; i--) {
				int[] r = boxes.get(i);
				if (!Ui.inside(click[0], click[1], r[0], r[1], r[0] + r[2], r[1] + r[3])) continue;
				selected = mods.get(i).id;
				dragging = selected;
				grabX = click[0] - r[0];
				grabY = click[1] - r[1];
				break;
			}
		}
		if (dragging == null) return;
		int at = -1;
		for (int i = 0; i < mods.size(); i++) if (mods.get(i).id.equals(dragging)) at = i;
		if (at < 0 || !held()) {
			dragging = null;
			NimbusConfig.save();
			return;
		}
		int[] r = boxes.get(at);
		int x = mx - grabX;
		int y = my - grabY;
		if (x == r[0] && y == r[1]) return; // only clicked
		// snap to the edges and the centre lines
		snapX = false;
		snapY = false;
		if (Math.abs(x) < SNAP) x = 0;
		if (Math.abs(y) < SNAP) y = 0;
		if (Math.abs(x + r[2] - width) < SNAP) x = width - r[2];
		if (Math.abs(y + r[3] - height) < SNAP) y = height - r[3];
		if (Math.abs(x + r[2] / 2 - width / 2) < SNAP) {
			x = width / 2 - r[2] / 2;
			snapX = true;
		}
		if (Math.abs(y + r[3] / 2 - height / 2) < SNAP) {
			y = height / 2 - r[3] / 2;
			snapY = true;
		}
		x = Math.max(0, Math.min(width - r[2], x));
		y = Math.max(0, Math.min(height - r[3], y));
		NimbusConfig.place(mods.get(at).id, x / (float) width, y / (float) height, NimbusHud.scale(mods.get(at)), false);
	}
}
