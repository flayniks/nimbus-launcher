package dev.flayniks.nimbus;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/**
 * Nimbus LAN without leaving the game: open your world to friends, answer the ones who knock, see who's
 * hosting and go there. The friends are the ones from the launcher's Friends page.
 */
final class LanPage extends Win {
	private static final int ROW = 32;
	private static final int STEP = ROW + 4;

	private static final class Friend {
		String uuid;
		String name;
		boolean online;
		long seen;
		String playing;
		/** Their open world, or null. */
		String world;
		String mc;
		String loader;
		boolean fits;
	}

	private enum Kind { HOST, JOIN, ASK, FRIEND }

	private static final class Row {
		final Kind kind;
		final Object data;

		Row(Kind kind, Object data) {
			this.kind = kind;
			this.data = data;
		}
	}

	// the last answer is kept, so the page is there at once the next time
	private static volatile List<Friend> friends;
	private static volatile List<String> guests = new ArrayList<>();
	private static volatile String trouble;
	private static volatile boolean signedIn = true;
	private static volatile boolean asking;

	private long askedAt;
	private Pictures pictures;
	private List<Row> rows = new ArrayList<>();
	private String laidOut = "";

	LanPage(Object parent) {
		super(parent);
	}

	@Override
	Tab tab() {
		return Tab.LAN;
	}

	@Override
	public void removed() {
		if (pictures != null) pictures.close();
		pictures = null;
	}

	// ------------------------------------------------------------------ data

	private void poll() {
		long now = System.currentTimeMillis();
		if (asking || now - askedAt < 1000) return;
		askedAt = now;
		asking = true;
		Net.POOL.execute(() -> {
			try {
				JsonObject o = Bridge.get("friends", 5000);
				List<Friend> list = new ArrayList<>();
				for (JsonElement e : o.getAsJsonArray("friends")) list.add(friend(e.getAsJsonObject()));
				List<String> in = new ArrayList<>();
				JsonArray names = o.getAsJsonArray("guests");
				for (JsonElement e : names) in.add(e.getAsString());
				guests = in;
				signedIn = Bridge.yes(o, "signedIn");
				trouble = Bridge.text(o, "error");
				friends = list;
			} catch (Exception e) {
				trouble = "The launcher isn't answering. Keep Nimbus Launcher open to play with friends.";
			} finally {
				asking = false;
			}
		});
	}

	private static Friend friend(JsonObject o) {
		Friend f = new Friend();
		f.uuid = Bridge.text(o, "uuid");
		f.name = Bridge.text(o, "name");
		f.online = Bridge.yes(o, "online");
		f.seen = o.get("seen").getAsLong();
		JsonElement p = o.get("playing");
		if (p != null && p.isJsonObject()) f.playing = Bridge.text(p.getAsJsonObject(), "mc") + " " + loader(Bridge.text(p.getAsJsonObject(), "loader"));
		JsonElement h = o.get("hosting");
		if (h != null && h.isJsonObject()) {
			JsonObject w = h.getAsJsonObject();
			f.world = Bridge.text(w, "world");
			f.mc = Bridge.text(w, "mc");
			f.loader = Bridge.text(w, "loader");
			f.fits = Bridge.yes(w, "fits");
		}
		return f;
	}

	private static String loader(String id) {
		if (id == null) return "";
		switch (id) {
			case "fabric": return "Fabric";
			case "quilt": return "Quilt";
			case "forge": return "Forge";
			case "neoforge": return "NeoForge";
			default: return "";
		}
	}

	private static String ago(long at) {
		long m = (System.currentTimeMillis() - at) / 60_000L;
		if (at <= 0) return "Offline";
		if (m < 2) return "Offline · just left";
		if (m < 60) return "Offline · " + m + " minutes ago";
		if (m < 48 * 60) return "Offline · " + m / 60 + (m < 120 ? " hour ago" : " hours ago");
		return "Offline · " + m / 1440 + " days ago";
	}

	private List<Row> current() {
		List<Row> out = new ArrayList<>();
		out.add(new Row(Kind.HOST, null));
		for (NimbusLan.Ask a : NimbusLan.asks()) out.add(new Row(Kind.ASK, a));
		NimbusLan.Join j = NimbusLan.join();
		if (j != null) out.add(new Row(Kind.JOIN, j));
		if (friends != null) for (Friend f : friends) out.add(new Row(Kind.FRIEND, f));
		return out;
	}

	/** What decides where the buttons are and what they do. */
	private static String key(List<Row> rows) {
		StringBuilder s = new StringBuilder();
		s.append(Game.it().ownServer() != null).append(NimbusLan.hosting());
		for (Row r : rows) {
			s.append('|').append(r.kind);
			if (r.data instanceof NimbusLan.Ask a) s.append(a.id());
			if (r.data instanceof NimbusLan.Join j) s.append(j.id()).append(j.status());
			if (r.data instanceof Friend f) s.append(f.uuid).append(f.world != null).append(f.fits);
		}
		return s.toString();
	}

	// ------------------------------------------------------------------ layout

	@Override
	protected void init() {
		frame();
		if (pictures == null) pictures = new Pictures();
		rows = current();
		laidOut = key(rows);
		int y = 0;
		for (int i = 0; i < rows.size(); i++, y += STEP) {
			Row r = rows.get(i);
			switch (r.kind) {
				case HOST:
					if (NimbusLan.hosting()) button("Stop", 56, y, 0, NimbusLan::stop, i, false);
					else if (Game.it().ownServer() != null) button("Open to friends", 100, y, 0, NimbusLan::open, i, true);
					break;
				case ASK: {
					NimbusLan.Ask a = (NimbusLan.Ask) r.data;
					button("No", 34, y, 0, () -> NimbusLan.decide(a, false), i, false);
					button("Let them in", 78, y, 38, () -> NimbusLan.decide(a, true), i, true);
					break;
				}
				case JOIN: {
					NimbusLan.Join j = (NimbusLan.Join) r.data;
					if (!j.status().equals("playing")) button(j.busy() ? "Cancel" : "OK", 56, y, 0, NimbusLan::cancel, i, false);
					break;
				}
				default: {
					Friend f = (Friend) r.data;
					NimbusLan.Join j = NimbusLan.join();
					if (f.world != null && (j == null || !j.busy() && !j.status().equals("playing"))) button("Join", 56, y, 0, () -> NimbusLan.ask(f.uuid, f.name), i, true);
				}
			}
		}
		list(y1 + 22, y2, y + (friends == null || friends.isEmpty() ? 40 : 0));
	}

	private void button(String label, int w, int y, int fromRight, Runnable action, int row, boolean primary) {
		listed(label, x2 - 7 - fromRight - w, y + 7, w, 18, action).kind(primary ? "primary" : "plain", row, null);
	}

	// ------------------------------------------------------------------ painting

	@Override
	protected String help(int mx, int my) {
		for (Btn b : buttons) {
			if (!b.scrolls || !b.hot(mx, my)) continue;
			Row r = rows.get(b.index);
			if (r.data instanceof Friend f) return f.fits ? "Asks " + f.name + ". When they say yes you go straight there" : f.name + " is on " + f.mc + ": Nimbus starts that Minecraft for you";
			if (r.kind == Kind.HOST && !NimbusLan.hosting()) return "Friends see it and can ask. Nobody gets in without your yes";
		}
		return "Add friends on the Friends page of the launcher";
	}

	@Override
	protected void body(Canvas c, int mx, int my, long ms) {
		poll();
		if (pictures != null) pictures.frame();
		List<Row> now = current();
		if (!key(now).equals(laidOut)) rebuild.run();
		else rows = now; // the same rows with fresher words

		heading(c, "Nimbus LAN");
		if (friends != null && signedIn) {
			int on = 0;
			for (Friend f : friends) if (f.online) on++;
			String s = on + (on == 1 ? " friend online" : " friends online");
			c.text(s, x2 - c.textWidth(s), y1 + 5, Ui.MUTED, false);
		}
		clipList(c);
		try {
			for (int i = 0; i < rows.size(); i++) {
				int y = listY() + i * STEP;
				if (y > y2 || y + ROW < y1 + 22) continue;
				row(c, i, y, mx, my, ms);
			}
			if (friends == null || friends.isEmpty()) {
				String s = trouble != null ? trouble : friends == null ? "Looking for your friends…" : "No friends yet. Add them by name on the launcher's Friends page.";
				Ui.wrap(c, s, x1 + 4, listY() + rows.size() * STEP + 6, x2 - x1 - 8, trouble != null ? Ui.WARN : Ui.MUTED);
			}
		} finally {
			c.unclip();
		}
		tips(c);
	}

	private void row(Canvas c, int i, int y, int mx, int my, long ms) {
		Row r = rows.get(i);
		int left = x2 - 8;
		for (Btn b : buttons) if (b.scrolls && b.index == i) left = Math.min(left, b.x - 6);
		int tx = x1 + 34;
		String title;
		String line;
		int colour = Ui.MUTED;
		int edge = Ui.LINE;
		String icon = null;
		switch (r.kind) {
			case HOST: {
				boolean own = Game.it().ownServer() != null;
				boolean on = NimbusLan.hosting();
				title = on ? "Your world is open" : own ? "Your world" : "Host a world";
				line = !own ? "Open one of your singleplayer worlds first" : !on ? "Friends can't see it yet"
					: guests.isEmpty() ? "Friends can ask to join" : "In here: " + String.join(", ", guests);
				icon = "world";
				if (on) {
					colour = Ui.GOOD;
					edge = Ui.ACCENT;
				}
				break;
			}
			case ASK:
				title = ((NimbusLan.Ask) r.data).name() + " wants to join";
				line = "Let them into your world?";
				icon = "person";
				edge = Ui.WARN;
				colour = Ui.TEXT_2;
				break;
			case JOIN: {
				NimbusLan.Join j = (NimbusLan.Join) r.data;
				title = j.status().equals("failed") ? "Couldn't join " + j.name() : j.status().equals("playing") ? "In " + j.name() + "'s world" : "Joining " + j.name();
				switch (j.status()) {
					case "asking": line = "Waiting for them to let you in…"; break;
					case "connecting": line = "They said yes! Connecting…"; break;
					case "starting": line = "Starting Minecraft " + j.mc() + "…"; break;
					case "ready": line = j.note() != null ? j.note() : "Going there…"; break;
					case "playing": line = "Have fun!"; break;
					default: line = j.error() == null ? "That didn't work" : j.error();
				}
				boolean bad = j.status().equals("failed");
				edge = bad ? Ui.BAD : Ui.ACCENT;
				colour = bad ? Ui.BAD : Ui.TEXT_2;
				if (!j.busy()) icon = bad ? "close" : "check";
				else if (j.note() != null) icon = "world";
				break;
			}
			default: {
				Friend f = (Friend) r.data;
				title = f.name;
				if (f.world != null) {
					line = (f.world.isEmpty() ? "Hosting a world" : "Hosting \"" + f.world + "\"") + " · " + f.mc + (loader(f.loader).isEmpty() ? "" : " " + loader(f.loader));
					colour = Ui.ACCENT_2;
				} else {
					line = f.playing != null ? "Playing " + f.playing.trim() : f.online ? "Online" : ago(f.seen);
				}
			}
		}
		Ui.panel(c, x1, y, x2, y + ROW, Ui.PANEL, edge);
		int bx = x1 + 6;
		int by = y + 6;
		if (r.kind == Kind.FRIEND) {
			Friend f = (Friend) r.data;
			int px = Math.round(20 * Ui.scale(c));
			Pictures.Pic p = pictures == null ? null : pictures.get("head?uuid=" + Bridge.safe(f.uuid) + "&size=" + px);
			if (p != null && p.id != null) c.image(p.id, bx, by, 20, 20);
			else {
				Ui.well(c, bx, by, bx + 20, by + 20);
				Ui.icon(c, "person", bx + 6, by + 6, Ui.FAINT);
			}
			if (!f.online) c.rect(bx, by, bx + 20, by + 20, 0x99232529);
			c.rect(bx + 15, by + 15, bx + 22, by + 22, Ui.PANEL);
			c.rect(bx + 16, by + 16, bx + 21, by + 21, f.online ? Ui.GOOD : Ui.FAINT);
		} else {
			Ui.well(c, bx, by, bx + 20, by + 20);
			if (icon != null) Ui.icon(c, icon, bx + 6, by + 6, colour == Ui.MUTED ? Ui.TEXT_2 : colour);
			else spinner(c, bx + 10, by + 10, ms);
		}
		int max = left - tx;
		boolean off = r.data instanceof Friend f && !f.online;
		c.text(Ui.fit(c, title, max), tx, y + 6, off ? Ui.MUTED : Ui.TEXT, !off);
		c.text(Ui.fit(c, line, max), tx, y + 18, off ? Ui.FAINT : colour, false);
		for (Btn b : buttons) if (b.scrolls && b.index == i) Ui.button(c, b, b.label, b.kind.equals("primary"), mx, my);
	}

	/** Eight dots, one after the other. */
	static void spinner(Canvas c, int x, int y, long ms) {
		int at = (int) (ms / 90 % 8);
		int[][] dots = {{0, -6}, {4, -4}, {6, 0}, {4, 4}, {0, 6}, {-4, 4}, {-6, 0}, {-4, -4}};
		for (int i = 0; i < 8; i++) {
			int back = Math.floorMod(at - i, 8);
			c.rect(x + dots[i][0] - 1, y + dots[i][1] - 1, x + dots[i][0] + 1, y + dots[i][1] + 1, Ui.mix(Ui.ACCENT_2, Ui.PANEL_2, Math.min(1f, back / 5f)));
		}
	}
}
