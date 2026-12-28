package dev.flayniks.nimbus;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/** Every screenshot you took, in all your instances, and the clips F8 saved: click one to see it big, or to play it. */
final class GalleryPage extends Win {
	static final class Item {
		String id;
		String name;
		/** The instance it's from. */
		String from;
		long time;
		boolean clip;
	}

	private static final int GAP = 6;
	private static final int UNDER = 14;

	private static boolean clips;
	// the last answer is kept, so the page is there at once the next time
	private static volatile List<Item> shotList;
	private static volatile List<Item> clipList;
	private static volatile String trouble;
	private static volatile int version;

	private Pictures pictures;
	private int drawn = -1;
	private boolean asked;
	private int columns;
	private int tileW;
	private int tileH;

	GalleryPage(Object parent) {
		super(parent);
	}

	@Override
	Tab tab() {
		return Tab.GALLERY;
	}

	@Override
	public void removed() {
		if (pictures != null) pictures.close();
		pictures = null;
		asked = false; // the next time it's on the screen, look again
	}

	private static void ask() {
		Net.POOL.execute(() -> {
			try {
				JsonObject o = Bridge.get("gallery", 15_000);
				shotList = items(o.getAsJsonArray("shots"), false);
				clipList = items(o.getAsJsonArray("clips"), true);
				trouble = null;
			} catch (Exception e) {
				trouble = "The launcher isn't answering. Keep Nimbus Launcher open to look at your pictures here.";
			}
			version++;
		});
	}

	private static List<Item> items(JsonArray from, boolean clip) {
		List<Item> out = new ArrayList<>();
		for (JsonElement e : from) {
			JsonObject o = e.getAsJsonObject();
			Item it = new Item();
			it.id = Bridge.text(o, "id");
			it.name = Bridge.text(o, "name");
			it.from = Bridge.text(o, "from");
			it.time = o.get("time").getAsLong();
			it.clip = clip;
			out.add(it);
		}
		return out;
	}

	/** It's in the bin now. */
	static void forget(Item it) {
		List<Item> from = it.clip ? clipList : shotList;
		if (from == null) return;
		List<Item> left = new ArrayList<>(from);
		left.remove(it);
		if (it.clip) clipList = left;
		else shotList = left;
		version++;
	}

	private static List<Item> shown() {
		return clips ? clipList : shotList;
	}

	static String ago(long at) {
		long m = Math.max(0, (System.currentTimeMillis() - at) / 60_000L);
		if (m < 1) return "just now";
		if (m < 60) return m + " min ago";
		if (m < 48 * 60) return m / 60 + " h ago";
		if (m < 60 * 1440) return m / 1440 + " days ago";
		return m / 43_200 + " months ago";
	}

	// ------------------------------------------------------------------ layout

	@Override
	protected void init() {
		frame();
		if (pictures == null) pictures = new Pictures();
		if (!asked) {
			asked = true;
			ask();
		}
		drawn = version;
		add(count("Clips", clipList), x2 - 74, y1, 74, 18, () -> pick(true)).kind("switch", 1, null);
		add(count("Screenshots", shotList), x2 - 74 - 96, y1, 96, 18, () -> pick(false)).kind("switch", 0, null);

		int w = x2 - x1;
		columns = Math.max(2, Math.min(4, Math.round((w + GAP) / 126f)));
		tileW = (w - GAP * (columns - 1)) / columns;
		tileH = tileW * 9 / 16 + UNDER;
		List<Item> all = shown();
		int n = all == null ? 0 : all.size();
		for (int i = 0; i < n; i++) {
			Item it = all.get(i);
			int at = i;
			listed(it.from + ", " + ago(it.time), x1 + i % columns * (tileW + GAP), i / columns * (tileH + GAP), tileW, tileH,
				() -> Game.it().open(new ViewerPage(screen, all, at))).kind("tile", i, it);
		}
		list(y1 + 24, y2, (n + columns - 1) / columns * (tileH + GAP));
	}

	private static String count(String label, List<Item> list) {
		return list == null ? label : label + " " + list.size();
	}

	private void pick(boolean toClips) {
		if (clips == toClips) return;
		clips = toClips;
		toTop();
		rebuild.run();
	}

	// ------------------------------------------------------------------ painting

	@Override
	protected String help(int mx, int my) {
		return clips ? "F8 saves the last seconds of your game as a clip" : "F2 takes a screenshot. These are from all your instances";
	}

	@Override
	protected void body(Canvas c, int mx, int my, long ms) {
		if (drawn != version) rebuild.run();
		if (pictures != null) pictures.frame();
		heading(c, "Gallery");
		clipList(c);
		try {
			for (Btn b : buttons) if (b.kind.equals("tile") && b.hitH() > 0) tile(c, b, mx, my, ms);
		} finally {
			c.unclip();
		}
		for (Btn b : buttons) {
			if (!b.kind.equals("switch")) continue;
			boolean on = clips == (b.index == 1);
			boolean hot = b.hot(mx, my);
			Ui.panel(c, b.x, b.y, b.x + b.w, b.y + b.h, on ? Ui.PANEL_3 : hot ? Ui.PANEL_2 : Ui.PANEL, on ? Ui.ACCENT : Ui.LINE);
			String s = Ui.fit(c, b.label, b.w - 8);
			c.text(s, b.x + (b.w - c.textWidth(s)) / 2, b.y + 5, on ? Ui.TEXT : hot ? Ui.TEXT_2 : Ui.MUTED, on);
		}
		List<Item> all = shown();
		if (trouble != null || all == null || all.isEmpty()) {
			String s = trouble != null && (all == null || all.isEmpty()) ? trouble : all == null ? "Looking through your pictures…"
				: all.isEmpty() ? clips ? "No clips yet. Press F8 in game right after something cool happens." : "No screenshots yet. Press F2 in game to take one." : null;
			if (s != null) Ui.wrap(c, s, x1 + 2, y1 + 34, x2 - x1 - 4, trouble != null ? Ui.WARN : Ui.MUTED);
		}
		tips(c);
	}

	private void tile(Canvas c, Btn b, int mx, int my, long ms) {
		Item it = (Item) b.data;
		boolean hot = b.hot(mx, my);
		int bottom = b.y + b.h - UNDER;
		c.rect(b.x, b.y, b.x + b.w, bottom, hot ? Ui.ACCENT : Ui.OUTLINE);
		c.rect(b.x + 1, b.y + 1, b.x + b.w - 1, bottom - 1, Ui.WELL);
		float s = Ui.scale(c);
		int pw = Math.round((b.w - 2) * s);
		int ph = Math.round((bottom - b.y - 2) * s);
		Pictures.Pic p = pictures == null ? null : pictures.get("picture?id=" + Bridge.safe(it.id) + "&w=" + pw + "&h=" + ph + "&fill=1");
		int cx = b.x + b.w / 2;
		int cy = (b.y + bottom) / 2;
		if (p != null && p.id != null) c.image(p.id, b.x + 1, b.y + 1, b.w - 2, bottom - b.y - 2);
		else if (p != null && p.failed) Ui.icon(c, it.clip ? "play" : "picture", cx - 4, cy - 4, Ui.FAINT);
		else LanPage.spinner(c, cx, cy, ms);
		if (it.clip && p != null && p.id != null) {
			c.rect(cx - 11, cy - 11, cx + 11, cy + 11, hot ? Ui.ACCENT : 0xB3101113);
			Ui.icon(c, "play", cx - 3, cy - 4, 0xFFFFFFFF);
		}
		String when = ago(it.time);
		int w = c.textWidth(when);
		c.text(when, b.x + b.w - w, bottom + 3, Ui.FAINT, false);
		c.text(Ui.fit(c, it.from, b.w - w - 6), b.x + 1, bottom + 3, hot ? Ui.TEXT : Ui.MUTED, false);
	}
}
