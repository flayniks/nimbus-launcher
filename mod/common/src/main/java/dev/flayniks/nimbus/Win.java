package dev.flayniks.nimbus;

/**
 * The Nimbus window most pages live in, laid out like the launcher: a title bar, tabs down the
 * left side, the page beside them and a line of help along the bottom. Pages can have one list
 * that scrolls.
 */
abstract class Win extends Page {
	enum Tab {
		HUD("HUD", "hud"), SPEED("Performance", "speed"), TOOLS("Utilities", "tools"), FX("Animations", "star"),
		TEXTS("Your texts", "text"), SKINS("Skins & Capes", "shirt"), LAN("Nimbus LAN", "world"), GALLERY("Gallery", "picture"),
		POWERS("Powers", "power");

		final String name;
		final String icon;

		Tab(String name, String icon) {
			this.name = name;
			this.icon = icon;
		}
	}

	private static final int BAR = 22;
	private static final int FOOT = 17;

	/** The window. */
	protected int wx1;
	protected int wy1;
	protected int wx2;
	protected int wy2;
	private int side;
	/** The page's own part of it. */
	protected int x1;
	protected int y1;
	protected int x2;
	protected int y2;
	/** The page is shown right after another one: no opening move. */
	private final boolean switched;
	private static long closedAt;

	// the list
	private int listTop;
	private int listBottom;
	private int listHeight;
	private float scroll;
	private float scrollTo;
	private boolean dragging;
	private int dragFrom;
	private float dragScroll;

	Win(Object parent) {
		super(parent);
		switched = System.nanoTime() - closedAt < 200_000_000L;
	}

	abstract Tab tab();

	@Override
	public String title() {
		return tab().name;
	}

	/** Goes to another tab. */
	protected void go(Tab t) {
		closedAt = System.nanoTime();
		open(parent, t);
	}

	/** Opens the window at a tab. */
	static void open(Object parent, Tab t) {
		Page p;
		switch (t) {
			case TEXTS:
				p = new TextsPage(parent);
				break;
			case SKINS:
				p = new SkinsPage(parent);
				break;
			case LAN:
				p = new LanPage(parent);
				break;
			case GALLERY:
				p = new GalleryPage(parent);
				break;
			case POWERS:
				p = new PowersPage(parent);
				break;
			default:
				p = new FeaturesPage(parent, t);
		}
		Game.it().open(p);
	}

	// ------------------------------------------------------------------ layout

	/** Works out the window and its frame's buttons; call first in init(). */
	protected final void frame() {
		int w = Math.min(width - 12, 500);
		int h = Math.min(height - 12, 310);
		wx1 = (width - w) / 2;
		wy1 = (height - h) / 2;
		wx2 = wx1 + w;
		wy2 = wy1 + h;
		side = w >= 380 ? 104 : 26;
		x1 = wx1 + 2 + side + 8;
		x2 = wx2 - 10;
		y1 = wy1 + BAR + 8;
		y2 = wy2 - FOOT - 6;
		int y = wy1 + BAR + 6;
		int room = wy2 - 2 - 26 - y;
		int each = Math.min(21, room / Tab.values().length);
		for (Tab t : Tab.values()) {
			if (t == Tab.POWERS && !hasPowers()) continue;
			if ((t == Tab.LAN || t == Tab.GALLERY) && !Bridge.there()) continue; // started without the launcher
			add(t.name, wx1 + 2, y, side, each, () -> {
				if (t != tab()) go(t);
			}).kind("tab", t.ordinal(), t);
			y += each;
		}
		add(side > 30 ? "Done" : "", wx1 + 7, wy2 - 25, side - 10, 18, this::close).kind("done");
		add("Close", wx2 - 21, wy1 + 4, 16, 16, this::close).kind("close");
	}

	static boolean hasPowers() {
		CosmeticModel.Item it = ModelState.worn();
		return it != null && it.model.powers();
	}

	/** Says where the list is and how high all of it would be; its buttons are the ones added with listed(). */
	protected final void list(int top, int bottom, int height) {
		listTop = top;
		listBottom = bottom;
		listHeight = height;
		scrollTo = Math.max(0, Math.min(maxScroll(), scrollTo));
		scroll = Math.max(0, Math.min(maxScroll(), scroll));
		placeListed();
	}

	/** A button in the list, `y` down from the list's start. */
	protected final Btn listed(String label, int x, int y, int w, int h, Runnable action) {
		Btn b = add(label, x, y, w, h, action);
		b.scrolls = true;
		return b;
	}

	protected final int maxScroll() {
		return Math.max(0, listHeight - (listBottom - listTop));
	}

	/** Where the top of the list is now. */
	protected final int listY() {
		return listTop - Math.round(scroll);
	}

	/** How far the list is scrolled, or on its way to. */
	protected final float scrolledTo() {
		return scrollTo;
	}

	/** Scrolls so that this part of the list is in sight. */
	protected final void show(int y, int h) {
		int room = listBottom - listTop;
		if (y >= scrollTo && y + h <= scrollTo + room) return;
		scrollTo = Math.max(0, Math.min(maxScroll(), y - (room - h) / 2f));
		scroll = scrollTo;
		placeListed();
	}

	protected final void toTop() {
		scroll = 0;
		scrollTo = 0;
	}

	protected final void clipList(Canvas c) {
		c.clip(x1 - 2, listTop, x2 + 2, listBottom);
	}

	private void placeListed() {
		for (Btn b : buttons) {
			if (!b.scrolls) continue;
			b.y = listY() + b.baseY;
			b.window(listTop, listBottom);
		}
	}

	@Override
	public void scrolled(double notches) {
		scrollTo = Math.max(0, Math.min(maxScroll(), scrollTo - (float) notches * 34f));
	}

	private void moveList(int my) {
		int[] click = click();
		int max = maxScroll();
		if (max > 0) {
			int track = listBottom - listTop;
			int thumb = Math.max(14, track * track / listHeight);
			if (click != null && Ui.inside(click[0], click[1], x2 + 1, listTop, x2 + 9, listBottom)) {
				int at = listTop + Math.round((track - thumb) * scroll / max);
				if (click[1] < at || click[1] >= at + thumb) scroll = Math.max(0, Math.min(max, (click[1] - listTop - thumb / 2f) * max / (track - thumb)));
				dragging = true;
				dragFrom = click[1];
				dragScroll = scroll;
			}
			if (dragging && held()) {
				scroll = Math.max(0, Math.min(max, dragScroll + (my - dragFrom) * max / (float) Math.max(1, track - thumb)));
				scrollTo = scroll;
			} else {
				dragging = false;
			}
		}
		scroll += (scrollTo - scroll) * 0.35f;
		if (Math.abs(scrollTo - scroll) < 0.5f) scroll = scrollTo;
		// Tab brought the focus to a button out of sight: go there
		for (Btn b : buttons) {
			if (!b.scrolls || !b.focused || b.hitH() >= b.h) continue;
			scrollTo = Math.max(0, Math.min(max, b.baseY - (listBottom - listTop - b.h) / 2f));
		}
		placeListed();
	}

	// ------------------------------------------------------------------ painting

	/** The page itself; the frame round it is drawn already. */
	protected abstract void body(Canvas c, int mx, int my, long ms);

	/** The line of help along the bottom. */
	protected abstract String help(int mx, int my);

	protected int helpColor() {
		return Ui.MUTED;
	}

	/** Behind the window. */
	protected void backdrop(Canvas c, long ms) {
		NimbusArt.menuBackdrop(c, ms, Game.it().world() == null);
	}

	@Override
	public void paint(Canvas c, int mx, int my) {
		long ms = age();
		moveList(my);
		backdrop(c, ms);
		float k = switched || !NimbusArt.MENU_MOTION ? 1f : NimbusArt.easeOutCubic(NimbusArt.clamp01(ms * NimbusArt.SPEED / 220f));
		int lift = Math.round((1f - k) * 18);
		if (lift > 0) c.push(0, lift, 1f);
		try {
			frame(c, mx, my);
			body(c, mx, my, ms);
			if (maxScroll() > 0) scrollbar(c, mx, my);
		} finally {
			if (lift > 0) c.pop();
		}
	}

	private void frame(Canvas c, int mx, int my) {
		Ui.window(c, wx1, wy1, wx2, wy2);
		// title bar
		c.rect(wx1 + 2, wy1 + 2, wx2 - 2, wy1 + BAR, Ui.PANEL);
		c.rect(wx1 + 2, wy1 + 2, wx2 - 2, wy1 + 3, Ui.PANEL_3);
		c.rect(wx1 + 2, wy1 + BAR, wx2 - 2, wy1 + BAR + 1, Ui.OUTLINE);
		NimbusArt.block(c, wx1 + 6, wy1 + 4, 16, NimbusArt.CUBE_MOTION && NimbusArt.MENU_MOTION ? age() / 4000f : 0f);
		int word = NimbusArt.word(c, wx1 + 26, wy1 + 5, 14);
		String title = title();
		if (side <= 30) c.text("· " + title, wx1 + 30 + word, wy1 + 8, Ui.MUTED, false);

		// tabs
		c.rect(wx1 + 2, wy1 + BAR + 1, wx1 + 2 + side, wy2 - 2, Ui.SIDE);
		c.rect(wx1 + 2 + side, wy1 + BAR + 1, wx1 + 3 + side, wy2 - 2, Ui.OUTLINE);
		// help
		c.rect(wx1 + 3 + side, wy2 - FOOT, wx2 - 2, wy2 - 2, Ui.SIDE);
		c.rect(wx1 + 3 + side, wy2 - FOOT - 1, wx2 - 2, wy2 - FOOT, Ui.LINE);
		String help = help(mx, my);
		if (help != null) c.text(Ui.fit(c, help, x2 - x1 + 6), x1 - 2, wy2 - FOOT + 4, helpColor(), false);

		for (Btn b : buttons) {
			if (b.kind.equals("tab")) {
				Tab t = (Tab) b.data;
				boolean on = t == tab();
				boolean hot = b.hot(mx, my);
				if (on) {
					c.rect(b.x, b.y, b.x + b.w, b.y + b.h, Ui.PANEL_2);
					c.rect(b.x, b.y, b.x + 2, b.y + b.h, Ui.ACCENT);
				} else if (hot) {
					c.rect(b.x, b.y, b.x + b.w, b.y + b.h, Ui.PANEL);
				}
				Ui.icon(c, t.icon, b.x + 9, b.y + (b.h - 9) / 2, on ? Ui.ACCENT_2 : hot ? Ui.TEXT_2 : Ui.MUTED);
				if (side > 30) c.text(t.name, b.x + 24, b.y + (b.h - 7) / 2, on ? Ui.TEXT : hot ? Ui.TEXT_2 : Ui.MUTED, on);
				else if (b.over(mx, my)) tip = b;
			} else if (b.kind.equals("done")) {
				Ui.button(c, b.x, b.y, b.w, b.h, b.label, side > 30 ? null : "check", false, true, b.hot(mx, my));
			} else if (b.kind.equals("close")) {
				boolean hot = b.hot(mx, my);
				if (hot) c.rect(b.x, b.y, b.x + b.w, b.y + b.h, 0xFFB23A30);
				Ui.icon(c, "close", b.x + 4, b.y + 4, hot ? 0xFFFFFFFF : Ui.MUTED);
			}
		}
	}

	private Btn tip;

	/** The name of a tab shown as an icon only, over everything else; call at the end of body(). */
	protected final void tips(Canvas c) {
		if (tip == null) return;
		int w = c.textWidth(tip.label) + 8;
		int x = tip.x + tip.w + 3;
		Ui.panel(c, x, tip.y + 2, x + w, tip.y + 16, Ui.PANEL_3, Ui.OUTLINE);
		c.text(tip.label, x + 4, tip.y + 5, Ui.TEXT, false);
		tip = null;
	}

	private void scrollbar(Canvas c, int mx, int my) {
		int track = listBottom - listTop;
		int thumb = Math.max(14, track * track / listHeight);
		int y = listTop + Math.round((track - thumb) * scroll / maxScroll());
		boolean hot = dragging || Ui.inside(mx, my, x2 + 1, listTop, x2 + 9, listBottom);
		c.rect(x2 + 3, listTop, x2 + 7, listBottom, Ui.WELL);
		c.rect(x2 + 3, y, x2 + 7, y + thumb, hot ? 0xFF6B717B : Ui.LINE_2);
	}

	/** A page's heading. */
	protected final void heading(Canvas c, String s) {
		c.text(s, x1, y1 + 5, Ui.TEXT, true);
	}
}
