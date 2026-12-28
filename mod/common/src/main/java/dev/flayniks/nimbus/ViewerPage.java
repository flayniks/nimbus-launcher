package dev.flayniks.nimbus;

import com.google.gson.JsonObject;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** One screenshot as big as the window, or a clip playing. Left and right go to the next ones. */
final class ViewerPage extends Page {
	private static final int TOP = 24;

	private final List<GalleryPage.Item> all;
	private int at;

	private Pictures pictures;
	private Movie movie;
	private boolean sure;
	private long sureAt;
	private volatile String said;
	private volatile boolean bad;
	private volatile long saidUntil;
	/** What's dragged: 0 nothing, 1 the time, 2 the volume. */
	private int drag;
	private long sought;
	private boolean leftWas = true;
	private boolean rightWas = true;
	private boolean spaceWas = true;

	ViewerPage(Object parent, List<GalleryPage.Item> all, int at) {
		super(parent);
		this.all = new ArrayList<>(all);
		this.at = at;
	}

	private GalleryPage.Item item() {
		return all.get(at);
	}

	@Override
	public String title() {
		return "Gallery";
	}

	@Override
	public void removed() {
		if (movie != null) movie.close();
		movie = null;
		if (pictures != null) pictures.close();
		pictures = null;
	}

	private int foot() {
		return item().clip ? 30 : 6;
	}

	@Override
	protected void init() {
		if (pictures == null) pictures = new Pictures();
		boolean clip = item().clip;
		int y = height - 24;
		// first, so that the space bar means this one when the keyboard moves through the buttons
		if (clip) add("Play or pause", 8, y, 18, 18, this::playPause).kind("play");
		if (all.size() > 1) {
			add("Next", width - 24, height / 2 - 16, 18, 32, () -> step(1)).kind("next");
			add("Previous", 6, height / 2 - 16, 18, 32, () -> step(-1)).kind("previous");
		}
		if (clip) add("Sound on or off", width - 78, y, 18, 18, () -> volume(volume() > 0 ? 0 : 0.7f)).kind("sound");
		int x = width - 22;
		add("Back", x, 4, 18, 16, this::close).kind("close");
		add("Delete", x -= 24, 4, 18, 16, this::delete).kind("trash");
		add("Show in folder", x -= 22, 4, 18, 16, () -> tell("show", "Your computer shows it now")).kind("folder");
		if (!clip) add("Copy", x - 22, 4, 18, 16, () -> tell("copy", "Copied. Paste it anywhere")).kind("copy");
	}

	private void step(int by) {
		if (all.size() < 2) return;
		at = Math.floorMod(at + by, all.size());
		change();
	}

	private void change() {
		if (movie != null) movie.close();
		movie = null;
		sure = false;
		drag = 0;
		rebuild.run();
	}

	private static float volume() {
		return (float) NimbusConfig.number("gallery.volume", 0.7);
	}

	private void volume(float to) {
		NimbusConfig.setNumber("gallery.volume", to);
		if (movie != null) movie.volume(to);
	}

	private void playPause() {
		if (movie == null) return;
		movie.play(movie.paused || movie.ended);
	}

	private void say(String s, boolean trouble) {
		said = s;
		bad = trouble;
		saidUntil = System.currentTimeMillis() + 4000;
	}

	private void tell(String what, String done) {
		GalleryPage.Item it = item();
		JsonObject o = new JsonObject();
		o.addProperty("id", it.id);
		o.addProperty("what", what);
		Net.POOL.execute(() -> {
			String error;
			try {
				JsonObject a = Bridge.post("gallery-do", o, 15_000);
				error = Bridge.yes(a, "ok") ? null : String.valueOf(Bridge.text(a, "error"));
			} catch (Exception e) {
				error = "The launcher isn't answering";
			}
			String wrong = error;
			Game.it().later(() -> {
				say(wrong != null ? wrong : done, wrong != null);
				if (wrong == null && what.equals("delete")) gone(it);
			});
		});
	}

	private void delete() {
		if (!sure || System.currentTimeMillis() - sureAt > 4000) {
			sure = true;
			sureAt = System.currentTimeMillis();
			return;
		}
		sure = false;
		tell("delete", "It's in your computer's bin");
	}

	private void gone(GalleryPage.Item it) {
		GalleryPage.forget(it);
		int i = all.indexOf(it);
		if (i < 0 || pictures == null) return;
		if (all.size() == 1) {
			close();
			return;
		}
		boolean shown = i == at;
		all.remove(i);
		if (at > i || at >= all.size()) at--;
		if (shown) change();
	}

	// ------------------------------------------------------------------ painting

	private void keys() {
		boolean tabbed = false;
		for (Btn b : buttons) tabbed |= b.focused;
		boolean l = Game.it().keyDown(Game.KEY_ARROW_LEFT);
		boolean r = Game.it().keyDown(Game.KEY_ARROW_RIGHT);
		boolean s = Game.it().keyDown(Game.KEY_SPACE);
		boolean left = l && !leftWas;
		boolean right = r && !rightWas;
		boolean space = s && !spaceWas && !tabbed; // on a button it's that button's
		leftWas = l;
		rightWas = r;
		spaceWas = s;
		if (space) playPause();
		if (left) step(-1);
		else if (right) step(1);
	}

	@Override
	public void paint(Canvas c, int mx, int my) {
		keys();
		if (pictures != null) pictures.frame();
		GalleryPage.Item it = item();
		c.rect(0, 0, width, height, 0xFF0C0D0F);
		int edge = all.size() > 1 ? 30 : 6;
		int x1 = edge;
		int y1 = TOP + 4;
		int x2 = width - edge;
		int y2 = height - foot();
		float s = Ui.scale(c);
		int pw = Math.round((x2 - x1) * s);
		int ph = Math.round((y2 - y1) * s);
		if (it.clip) {
			if (movie == null) movie = new Movie(it.id, pw, ph, volume());
			if (movie.frame()) Ui.photo(c, movie.texture(), movie.width(), movie.height(), x1, y1, x2, y2);
			else if (movie.error == null) LanPage.spinner(c, width / 2, (y1 + y2) / 2, age());
			if (movie.error != null) middle(c, movie.error, (y1 + y2) / 2 - 4, Ui.BAD);
		} else {
			// small first (the gallery had it already), then as sharp as the window can show it
			Pictures.Pic p = pictures == null ? null : pictures.get("picture?id=" + Bridge.safe(it.id) + "&w=" + pw + "&h=" + ph);
			if (p != null && p.id != null) Ui.photo(c, p.id, p.w, p.h, x1, y1, x2, y2);
			else if (p != null && p.failed) middle(c, "This picture doesn't open", (y1 + y2) / 2 - 4, Ui.BAD);
			else LanPage.spinner(c, width / 2, (y1 + y2) / 2, age());
		}

		c.rect(0, 0, width, TOP, Ui.PANEL);
		c.rect(0, TOP, width, TOP + 1, Ui.OUTLINE);
		Ui.icon(c, it.clip ? "play" : "picture", 9, 8, Ui.ACCENT_2);
		int room = width - 24 - 100;
		String title = Ui.fit(c, it.from, room);
		c.text(title, 24, 8, Ui.TEXT, true);
		String when = new SimpleDateFormat("d MMM yyyy, HH:mm", Locale.ENGLISH).format(new Date(it.time)) + (all.size() > 1 ? "  ·  " + (at + 1) + " of " + all.size() : "");
		int tx = 24 + c.textWidth(title) + 8;
		if (tx + 30 < 24 + room) c.text(Ui.fit(c, when, 24 + room - tx), tx, 8, Ui.MUTED, false);

		if (it.clip) controls(c, mx, my);
		else click(); // nothing to grab here

		if (sure && System.currentTimeMillis() - sureAt > 4000) sure = false;
		Btn tip = null;
		for (Btn b : new ArrayList<>(buttons)) {
			boolean hot = b.hot(mx, my);
			String icon = b.kind;
			if (icon.equals("play")) icon = movie != null && !movie.paused && !movie.ended ? "pause" : "play";
			else if (icon.equals("sound") && volume() <= 0) icon = "mute";
			boolean red = b.kind.equals("trash") && sure;
			if (icon.equals("next") || icon.equals("previous")) {
				Ui.panel(c, b.x, b.y, b.x + b.w, b.y + b.h, hot ? Ui.PANEL_3 : Ui.PANEL, hot ? Ui.LINE_2 : Ui.LINE);
				arrow(c, b.x + b.w / 2, b.y + b.h / 2, icon.equals("next") ? 1 : -1, hot ? Ui.TEXT : Ui.TEXT_2);
			} else {
				if (red || hot) c.rect(b.x, b.y, b.x + b.w, b.y + b.h, red || b.kind.equals("close") ? 0xFFB23A30 : Ui.PANEL_3);
				Ui.icon(c, icon, b.x + (b.w - 9) / 2, b.y + (b.h - 9) / 2, red || hot ? 0xFFFFFFFF : Ui.TEXT_2);
				if (hot) tip = b;
			}
		}
		if (sure) for (Btn b : buttons) if (b.kind.equals("trash")) tip = b;
		if (tip != null) {
			String label = tip.kind.equals("trash") && sure ? "Click again to delete it" : tip.kind.equals("play") ? movie != null && !movie.paused && !movie.ended ? "Pause" : "Play" : tip.label;
			int w = c.textWidth(label) + 10;
			int x = Math.max(4, Math.min(width - 4 - w, tip.x + tip.w / 2 - w / 2));
			int y = tip.y < height / 2 ? tip.y + tip.h + 5 : tip.y - 20;
			Ui.panel(c, x, y, x + w, y + 15, Ui.PANEL_3, Ui.OUTLINE);
			c.text(label, x + 5, y + 4, Ui.TEXT, false);
		}
		String now = said;
		if (now != null && System.currentTimeMillis() < saidUntil) {
			int w = c.textWidth(now) + 16;
			int y = y2 - 24;
			Ui.panel(c, (width - w) / 2, y, (width + w) / 2, y + 18, Ui.PANEL_2, bad ? Ui.BAD : Ui.ACCENT);
			middle(c, now, y + 5, Ui.TEXT);
		}
	}

	private void middle(Canvas c, String s, int y, int color) {
		c.text(s, (width - c.textWidth(s)) / 2, y, color, true);
	}

	/** A chevron, 5 wide and 9 high. */
	private static void arrow(Canvas c, int x, int y, int way, int color) {
		for (int i = -4; i <= 4; i++) {
			int dx = way * (2 - Math.abs(i));
			c.rect(x + dx - 1, y + i, x + dx + 1, y + i + 1, color);
		}
	}

	private static String clock(float s) {
		int t = Math.max(0, Math.round(s));
		return t / 60 + ":" + (t % 60 < 10 ? "0" : "") + t % 60;
	}

	private void controls(Canvas c, int mx, int my) {
		int y = height - 24;
		c.rect(0, y - 4, width, height, Ui.PANEL);
		c.rect(0, y - 5, width, y - 4, Ui.OUTLINE);
		float length = movie == null ? 0 : movie.length;
		String times = clock(movie == null ? 0 : movie.time) + " / " + clock(length);
		int tw = c.textWidth("0:00 / 0:00") + 4;
		c.text(times, 32, y + 5, Ui.TEXT_2, false);
		int bx1 = 32 + tw + 6;
		int bx2 = width - 88;
		int vx1 = width - 56;
		int vx2 = width - 8;

		int[] click = click();
		if (click != null && click[1] >= y - 3) {
			if (click[0] >= bx1 - 3 && click[0] <= bx2 + 3) drag = 1;
			else if (click[0] >= vx1 - 3 && click[0] <= vx2 + 3) drag = 2;
		}
		long now = System.currentTimeMillis();
		if (drag == 1 && movie != null && length > 0) {
			float to = Math.max(0f, Math.min(1f, (mx - bx1) / (float) (bx2 - bx1))) * length;
			// every so often while dragging, and where it's let go
			if (!held() || now - sought > 120) {
				movie.seek(to);
				sought = now;
			}
			movie.time = to;
		}
		if (drag == 2) {
			float to = Math.max(0f, Math.min(1f, (mx - vx1) / (float) (vx2 - vx1)));
			if (Math.abs(to - volume()) > 0.01f) volume(to);
		}
		if (!held()) drag = 0;

		boolean hot = drag == 1 || Ui.inside(mx, my, bx1 - 3, y - 3, bx2 + 3, height);
		bar(c, bx1, bx2, y + 9, length > 0 && movie != null ? movie.time / length : 0, hot);
		bar(c, vx1, vx2, y + 9, volume(), drag == 2 || Ui.inside(mx, my, vx1 - 3, y - 3, vx2 + 3, height));
	}

	private static void bar(Canvas c, int x1, int x2, int y, float k, boolean hot) {
		int at = x1 + Math.round((x2 - x1) * Math.max(0f, Math.min(1f, k)));
		c.rect(x1, y - 2, x2, y + 2, Ui.OUTLINE);
		c.rect(x1, y - 1, x2, y + 1, Ui.LINE_2);
		c.rect(x1, y - 2, at, y + 2, hot ? Ui.ACCENT_2 : Ui.ACCENT);
		c.rect(at - 2, y - 4, at + 2, y + 4, 0xFFFFFFFF);
	}
}
