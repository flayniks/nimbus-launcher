package dev.flayniks.nimbus;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Nimbus LAN, the in-game half. Hosting: opens your singleplayer world, tells the launcher (which
 * tells your friends), and asks you when someone wants in: "NICK wants to join your world", Y to
 * let them in, N to say no. Joining: asks for a friend's world from the menu (LanPage) and goes
 * there when they say yes, without leaving the game. The launcher does the networking.
 */
public final class NimbusLan {
	private NimbusLan() {
	}

	static final int ASK_SECONDS = 90;

	record Ask(String id, String name, long at) {
	}

	/** Where joining a friend stands; what the launcher last said. */
	record Join(String id, String uuid, String name, String world, String mc, String status, String error, String note, boolean here) {
		boolean busy() {
			return status.equals("asking") || status.equals("connecting") || status.equals("starting") || status.equals("ready");
		}

		static Join of(JsonObject o) {
			return new Join(Bridge.text(o, "id"), Bridge.text(o, "uuid"), Bridge.text(o, "name"), Bridge.text(o, "world"), Bridge.text(o, "mc"),
				String.valueOf(Bridge.text(o, "status")), Bridge.text(o, "error"), Bridge.text(o, "note"), Bridge.yes(o, "here"));
		}
	}

	private static volatile boolean hosting;
	private static final ConcurrentLinkedDeque<Ask> ASKS = new ConcurrentLinkedDeque<>();
	private static volatile String notice;
	private static volatile long noticeUntil;
	private static volatile Join join;
	private static String joinSaid = "";
	private static Thread listener;
	/** The world's server when it was opened: a new one means you left and came back. */
	private static Object hostedServer;
	private static boolean yWas;
	private static boolean nWas;

	public static boolean available() {
		return Bridge.there();
	}

	public static boolean hosting() {
		return hosting;
	}

	static Join join() {
		return join;
	}

	static List<Ask> asks() {
		return new ArrayList<>(ASKS);
	}

	/** Opens your world to friends. */
	public static void open() {
		if (!available() || hosting) return;
		int port = Game.it().publishLan();
		if (port <= 0) {
			notice("Couldn't open your world to Nimbus LAN", 6000);
			return;
		}
		JsonObject body = new JsonObject();
		body.addProperty("port", port);
		body.addProperty("world", Game.it().worldName());
		body.addProperty("mc", System.getProperty("nimbus.mc", ""));
		body.addProperty("loader", System.getProperty("nimbus.loader", ""));
		Bridge.tell("host", body);
		hostedServer = Game.it().ownServer();
		hosting = true;
		notice("Your world is on Nimbus LAN", 8000);
	}

	static void stop() {
		if (!hosting) return;
		hosting = false;
		hostedServer = null;
		ASKS.clear();
		Bridge.tell("unhost", new JsonObject());
	}

	// ------------------------------------------------------------------ what the launcher has to say

	/** One thread asks for news as long as the game runs: someone wants in, or a friend's world is ready for you. */
	private static void listen() {
		if (listener != null || !available()) return;
		listener = new Thread(() -> {
			while (true) {
				try {
					JsonObject o = Bridge.get("news", 3000);
					JsonElement j = o.get("joining");
					joined(j == null || j.isJsonNull() ? null : Join.of(j.getAsJsonObject()));
					for (JsonElement e : o.getAsJsonArray("events")) handle(e.getAsJsonObject());
				} catch (Throwable ignored) {
					// launcher busy or gone: try again
				}
				try {
					Thread.sleep(hosting || join != null ? 700 : 1500);
				} catch (InterruptedException e) {
					return;
				}
			}
		}, "Nimbus LAN");
		listener.setDaemon(true);
		listener.start();
	}

	private static void handle(JsonObject e) {
		String type = e.get("type").getAsString();
		String id = e.has("id") ? e.get("id").getAsString() : "";
		String name = e.has("name") ? e.get("name").getAsString() : "Someone";
		switch (type) {
			case "join-request" -> ASKS.add(new Ask(id, name, System.currentTimeMillis()));
			case "join-cancel" -> {
				ASKS.removeIf((a) -> a.id.equals(id));
				notice(name + " stopped asking", 4000);
			}
			case "joining" -> {
				ASKS.removeIf((a) -> a.id.equals(id));
				notice("Letting " + name + " in…", 6000);
			}
			case "decided" -> ASKS.removeIf((a) -> a.id.equals(id));
			case "connect" -> {
				String address = e.get("address").getAsString();
				Game.it().later(() -> go(address, name));
			}
			default -> {
			}
		}
	}

	/** The friend said yes and the way there is open. */
	private static void go(String address, String name) {
		try {
			notice("Going to " + name + "'s world…", 5000);
			Game.it().connect(address, name + "'s world");
		} catch (Throwable t) {
			Net.oops("joining a friend", t);
			notice("Go to Multiplayer, Direct Connection: " + address, 60_000);
		}
	}

	/** Says how joining goes when it changes; the page shows it too, but you may have closed that. */
	private static synchronized void joined(Join j) {
		join = j;
		String now = j == null || !j.here ? "" : j.id + j.status;
		if (now.equals(joinSaid)) return;
		joinSaid = now;
		if (now.isEmpty()) return;
		switch (j.status) {
			case "connecting" -> notice(j.name + " said yes! Connecting…", 20_000);
			case "starting" -> notice("Starting Minecraft " + j.mc + " for " + j.name + "'s world", 15_000);
			case "failed" -> notice("cancelled".equals(j.error) || j.error == null ? "Couldn't join " + j.name : j.error, 8000);
			default -> {
			}
		}
	}

	/** Asks a friend to let you in. */
	static void ask(String uuid, String name) {
		joined(new Join("", uuid, name, "", "", "asking", null, null, true));
		JsonObject body = new JsonObject();
		body.addProperty("uuid", uuid);
		Net.POOL.execute(() -> {
			try {
				JsonObject o = Bridge.post("join", body, 15_000);
				if (Bridge.yes(o, "ok")) joined(Join.of(o.getAsJsonObject("joining")));
				else joined(new Join("no" + System.nanoTime(), uuid, name, "", "", "failed", Bridge.text(o, "error"), null, true));
			} catch (Exception e) {
				joined(new Join("no" + System.nanoTime(), uuid, name, "", "", "failed", "The launcher isn't answering. Is Nimbus Launcher still open?", null, true));
			}
		});
	}

	static void cancel() {
		joined(null);
		Bridge.tell("join-cancel", new JsonObject());
	}

	static void decide(Ask ask, boolean allow) {
		ASKS.remove(ask);
		JsonObject body = new JsonObject();
		body.addProperty("id", ask.id);
		body.addProperty("allow", allow);
		Bridge.tell("decide", body);
		if (!allow) notice("Told " + ask.name + " no", 3000);
	}

	static void notice(String text, long ms) {
		notice = text;
		noticeUntil = System.currentTimeMillis() + ms;
	}

	// ------------------------------------------------------------------ every frame

	/**
	 * Every frame, with a menu open or not. Stops hosting once the world it opened has closed (the HUD isn't drawn
	 * while you leave a world, so checking only there missed it), and takes the keys for the question.
	 */
	static void tick() {
		listen();
		if (hosting) {
			try {
				Object now = Game.it().ownServer();
				if (now == null || now != hostedServer) stop();
			} catch (Throwable ignored) {
				// leave it
			}
		}
		long now = System.currentTimeMillis();
		ASKS.removeIf((a) -> now - a.at > ASK_SECONDS * 1000L);
		Ask ask = ASKS.peekFirst();
		boolean free = ask != null && free();
		boolean y = free && Game.it().keyDown(Game.KEY_Y);
		boolean n = free && Game.it().keyDown(Game.KEY_N);
		if (y && !yWas) decide(ask, true);
		else if (n && !nWas) decide(ask, false);
		yWas = y;
		nWas = n;
	}

	/** Whether Y and N mean us: not while you may be typing. */
	private static boolean free() {
		Object open = Game.it().screen();
		if (open == null || Game.it().kind(open) == Game.Kind.PAUSE) return true;
		Page page = Game.it().page(open);
		return page != null && page.field == null;
	}

	/** The question (or a short notice) at the top of the screen, over whatever is there. */
	public static void draw(Canvas c) {
		Object open = Game.it().screen();
		boolean onPage = open != null && Game.it().page(open) instanceof LanPage; // which shows all of this itself
		Ask ask = onPage ? null : ASKS.peekFirst();
		Join j = onPage ? null : join;
		long now = System.currentTimeMillis();
		String title;
		String line = null;
		if (ask != null) {
			long left = Math.max(0, ASK_SECONDS - (now - ask.at) / 1000);
			title = ask.name + " wants to join your world";
			line = (free() ? "[Y] Let them in   [N] No" : "Close this menu to answer") + "   · " + left + "s";
		} else if (notice != null && now < noticeUntil && !(onPage && j == null && join != null)) {
			title = notice;
		} else if (j != null && j.here && j.status.equals("asking")) {
			title = "Waiting for " + j.name + " to let you in…";
		} else {
			return;
		}
		int w = Math.max(c.textWidth(title), line == null ? 0 : c.textWidth(line)) + 40;
		int h = line == null ? 24 : 34;
		// in the pause menu, stay clear of the Nimbus buttons down the left side
		int minX = open != null && Game.it().kind(open) == Game.Kind.PAUSE ? 118 : 4;
		int x = Math.max(minX, (c.width() - w) / 2);
		if (x + w > c.width() - 4) x = Math.max(4, c.width() - 4 - w);
		int y = 8;
		Ui.window(c, x, y, x + w, y + h);
		if (ask != null) {
			// the time left to answer, running out along the bottom
			float left = 1f - (now - ask.at) / (ASK_SECONDS * 1000f);
			c.rect(x + 2, y + h - 4, x + 2 + Math.round((w - 4) * left), y + h - 2, Ui.A1);
		}
		NimbusArt.block(c, x + 8, y + (h - 18) / 2, 18);
		c.text(title, x + 33, y + (line == null ? 8 : 7), Ui.TEXT, true);
		if (line != null) c.text(line, x + 33, y + 18, Ui.TEXT_2, false);
	}
}
