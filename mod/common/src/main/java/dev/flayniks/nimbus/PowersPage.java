package dev.flayniks.nimbus;

/**
 * Your player model's powers (G): its faces, as pictures to click, its forms and its power. A panel
 * along the bottom, so you can see what you pick on yourself; everyone else sees it too (ModelState).
 */
final class PowersPage extends Page {
	private static final int BAR = 22;

	private CosmeticModel.Item item;
	private boolean gWasDown = true; // the G that opened the menu is still held
	private int px1;
	private int py1;
	private int px2;
	private int py2;
	private int formsX;
	private int formsY;

	PowersPage(Object parent) {
		super(parent);
	}

	@Override
	public String title() {
		return item == null ? "Powers" : item.name + " powers";
	}

	@Override
	public boolean pauses() {
		return false;
	}

	// ------------------------------------------------------------------ layout

	@Override
	protected void init() {
		item = ModelState.worn();
		CosmeticModel.Model m = item == null ? null : item.model;
		int w = Math.min(width - 12, 430);
		int inside = w - 20;
		int faces = m != null && m.faces.length > 1 ? m.faces.length : 0;
		int forms = m != null && m.forms.length > 1 ? m.forms.length : 0;
		boolean power = m != null && m.power != null;

		int tile = 44;
		int gap = 4;
		int across = 1;
		int rows = 0;
		int room = height / 2 - BAR - 16 - (forms > 0 || power ? 26 : 0);
		if (faces > 0) {
			// smaller tiles when there are many, or the screen is short
			for (; tile > 26; tile -= 2) {
				across = Math.max(1, (inside + gap) / (tile + gap));
				rows = (faces + across - 1) / across;
				if (rows * (tile + 9 + gap) - gap <= room) break;
			}
			across = Math.max(1, (inside + gap) / (tile + gap));
			rows = (faces + across - 1) / across;
		}
		int h = BAR + 8 + rows * (tile + 9 + gap) + (forms > 0 || power ? 26 : 0) + (m == null ? 30 : 4);
		px1 = (width - w) / 2;
		px2 = px1 + w;
		py2 = height - 6;
		py1 = py2 - h;
		add("Close", px2 - 21, py1 + 4, 16, 16, this::close).kind("close");

		int y = py1 + BAR + 8;
		int rowW = Math.min(faces, across) * (tile + gap) - gap;
		for (int i = 0; i < faces; i++) {
			int pick = i;
			add(m.faces[i], px1 + (w - rowW) / 2 + i % across * (tile + gap), y + i / across * (tile + 9 + gap), tile, tile + 9,
				() -> ModelState.set(ModelState.form(), pick, ModelState.power())).kind("face", i, null);
		}
		y += rows * (tile + 9 + gap);
		int n = forms + (power ? 1 : 0);
		int bw = n == 0 ? 0 : Math.min(100, (inside - 40 + 4) / n - 4);
		formsX = px1 + 10;
		formsY = y;
		int x = px2 - 10 - (n * (bw + 4) - 4);
		for (int i = 0; i < forms; i++) {
			int pick = i;
			add(m.forms[i], x, y, bw, 20, () -> ModelState.set(pick, ModelState.face(), ModelState.power())).kind("form", i, null);
			x += bw + 4;
		}
		if (power) add(m.power, x, y, bw, 20, () -> ModelState.set(ModelState.form(), ModelState.face(), !ModelState.power())).kind("power");
	}

	/** The picture a face of the model wears, if its face is a picture. */
	private static String facePicture(CosmeticModel.Item it, int face) {
		// models with a skeleton come with a picture of each face
		if (it.model.rigs.length > 0) return "face_" + it.id.substring(6) + "_" + face;
		for (CosmeticModel.Part p : it.parts) {
			String t = facePicture(p, face, false);
			if (t != null) return t;
		}
		return null;
	}

	private static String facePicture(CosmeticModel.Part p, int face, boolean inFace) {
		boolean here = inFace || p.we == face;
		if (p.we >= 0 && p.we != face) return null;
		if (here) for (CosmeticModel.Shape s : p.shapes) if (s.tex != null) return s.tex;
		for (CosmeticModel.Part c : p.children) {
			String t = facePicture(c, face, here);
			if (t != null) return t;
		}
		return null;
	}

	// ------------------------------------------------------------------ painting

	@Override
	public void paint(Canvas c, int mx, int my) {
		// G closes it again
		boolean g = Game.it().keyDown(Game.KEY_G);
		if (g && !gWasDown) close();
		gWasDown = g;

		long ms = age();
		if (Game.it().world() == null) NimbusArt.menuBackdrop(c, ms, true);
		float k = NimbusArt.MENU_MOTION ? NimbusArt.easeOutCubic(NimbusArt.clamp01(ms * NimbusArt.SPEED / 200f)) : 1f;
		int lift = Math.round((1f - k) * (py2 - py1 + 10));
		if (lift > 0) c.push(0, lift, 1f);
		try {
			panel(c, mx, my);
		} finally {
			if (lift > 0) c.pop();
		}
	}

	private void panel(Canvas c, int mx, int my) {
		Ui.window(c, px1, py1, px2, py2);
		c.rect(px1 + 2, py1 + 2, px2 - 2, py1 + BAR, Ui.PANEL);
		c.rect(px1 + 2, py1 + 2, px2 - 2, py1 + 3, Ui.PANEL_3);
		c.rect(px1 + 2, py1 + BAR, px2 - 2, py1 + BAR + 1, Ui.OUTLINE);
		NimbusArt.block(c, px1 + 6, py1 + 4, 16, NimbusArt.CUBE_MOTION && NimbusArt.MENU_MOTION ? age() / 4000f : 0f);
		String title = title();
		c.text(title, px1 + 27, py1 + 8, Ui.TEXT, true);
		String hint = (Game.it().sharesLayers() ? "Everyone sees it" : "Only you see it in this version") + " · G closes this";
		int hx = px2 - 27 - c.textWidth(hint);
		if (item != null && hx > px1 + 40 + c.textWidth(title)) c.text(hint, hx, py1 + 8, Ui.MUTED, false);
		if (item == null) c.text(Ui.fit(c, "You're not wearing a character. Pick one in the launcher: Cosmetics.", px2 - px1 - 20), px1 + 10, py1 + BAR + 14, Ui.TEXT_2, false);

		int face = ModelState.face();
		int form = ModelState.form();
		boolean on = ModelState.power();
		boolean forms = false;
		for (Btn b : buttons) {
			boolean hot = b.hot(mx, my);
			int bx2 = b.x + b.w;
			int by2 = b.y + b.h;
			switch (b.kind) {
				case "close":
					if (hot) c.rect(b.x, b.y, bx2, by2, 0xFFB23A30);
					Ui.icon(c, "close", b.x + 4, b.y + 4, hot ? 0xFFFFFFFF : Ui.MUTED);
					break;
				case "face": {
					boolean worn = b.index == face;
					Ui.panel(c, b.x, b.y, bx2, by2, worn ? 0xFF000000 | NimbusArt.mix(0x232529, Ui.A1, 0.35f) : hot ? Ui.PANEL_3 : Ui.PANEL, worn ? Ui.ACCENT_2 : hot ? Ui.LINE_2 : Ui.LINE);
					int pic = b.w - 6;
					String tex = facePicture(item, b.index);
					if (tex != null) c.picture(tex, b.x + 3, b.y + 3, pic, pic);
					else c.text(String.valueOf(b.index + 1), b.x + (b.w - c.textWidth(String.valueOf(b.index + 1))) / 2, b.y + pic / 2, Ui.TEXT, false);
					String name = Ui.fit(c, b.label, Math.round((b.w - 4) / 0.6f));
					c.push(b.x + b.w / 2f, by2 - 7, 0.6f);
					c.text(name, -c.textWidth(name) / 2, 0, worn ? 0xFFFFFFFF : Ui.TEXT_2, false);
					c.pop();
					break;
				}
				case "form":
					if (!forms) c.text("Form", formsX, formsY + 6, Ui.MUTED, false);
					forms = true;
					Ui.button(c, b.x, b.y, b.w, b.h, b.label, null, b.index == form, true, hot);
					break;
				default:
					Ui.button(c, b.x, b.y, b.w, b.h, b.label + (on ? ": on" : ": off"), "star", on, true, hot);
			}
		}
	}
}
