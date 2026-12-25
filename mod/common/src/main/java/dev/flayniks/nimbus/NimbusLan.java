package dev.flayniks.nimbus;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Nimbus LAN, the in-game half: opens your singleplayer world, tells the launcher (which
 * tells your friends), and asks you when someone wants in: "NICK wants to join your world",
 * Y to let them in, N to say no. The launcher does the networking.
 */
public final class NimbusLan {
	private NimbusLan() {
	}

	/** The launcher's local address for us, when this game was started by Nimbus. */
	private static final String BRIDGE = System.getProperty("nimbus.bridge");
	static final int ASK_SECONDS = 90;

	record Ask(String id, String name, long at) {
	}

	private static volatile boolean hosting;
	private static final ConcurrentLinkedDeque<Ask> ASKS = new ConcurrentLinkedDeque<>();
	private static volatile String notice;
	private static volatile long noticeUntil;
	private static volatile Thread poller;
	/** The world's server when it was opened: a new one means you left and came back. */
	private static Object hostedServer;
	private static boolean yWas;
	private static boolean nWas;

	public static boolean available() {
		return !Net.blank(BRIDGE);
	}

	public static boolean hosting() {
		return hosting;
	}

	/** The pause menu's "Open to Nimbus LAN". */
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
		post("host", body);
		hostedServer = Game.it().ownServer();
		hosting = true;
		notice("Your world is on Nimbus LAN", 8000);
		startPoller();
	}

	static void stop() {
		if (!hosting) return;
		hosting = false;
		hostedServer = null;
		ASKS.clear();
		post("unhost", new JsonObject());
	}

	private static void startPoller() {
		if (poller != null && poller.isAlive()) return;
		poller = new Thread(() -> {
			while (hosting) {
				try {
					JsonArray events = Net.json(Net.get(BRIDGE + "/events", 3000).text()).getAsJsonObject().getAsJsonArray("events");
					for (JsonElement e : events) handle(e.getAsJsonObject());
				} catch (Throwable ignored) {
					// launcher busy or gone: try again
				}
				try {
					Thread.sleep(1000);
				} catch (InterruptedException e) {
					return;
				}
			}
		}, "Nimbus LAN");
		poller.setDaemon(true);
		poller.start();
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
			case "joining" -> notice("Letting " + name + " in…", 6000);
			default -> {
			}
		}
	}

	static void decide(Ask ask, boolean allow) {
		ASKS.remove(ask);
		JsonObject body = new JsonObject();
		body.addProperty("id", ask.id);
		body.addProperty("allow", allow);
		post("decide", body);
		if (!allow) notice("Told " + ask.name + " no", 3000);
	}

	static void post(String action, JsonObject body) {
		if (!available()) return;
		String json = body.toString();
		Net.POOL.execute(() -> {
			try {
				Net.post(BRIDGE + "/" + action, json, 3000);
			} catch (java.io.IOException ignored) {
				// the launcher is gone
			}
		});
	}

	static void notice(String text, long ms) {
		notice = text;
		noticeUntil = System.currentTimeMillis() + ms;
	}

	/**
	 * Stops hosting once the world it opened has closed. Runs from menus too (ScreenFxMixin):
	 * the HUD isn't drawn while you leave a world, so checking only there missed it, and the
	 * world stayed "on Nimbus LAN" after you came back.
	 */
	public static void watch() {
		if (!hosting) return;
		try {
			Object now = Game.it().ownServer();
			if (now == null || now != hostedServer) stop();
		} catch (Throwable ignored) {
			// leave it
		}
	}

	/** Every frame: keys for the question, and noticing when the world closes. */
	static void tick() {
		watch();
		long now = System.currentTimeMillis();
		ASKS.removeIf((a) -> now - a.at > ASK_SECONDS * 1000L);
		Ask ask = ASKS.peekFirst();
		Object open = Game.it().screen();
		boolean free = open == null || Game.it().kind(open) == Game.Kind.PAUSE;
		boolean y = free && ask != null && Game.it().keyDown(Game.KEY_Y);
		boolean n = free && ask != null && Game.it().keyDown(Game.KEY_N);
		if (ask != null && y && !yWas) decide(ask, true);
		else if (ask != null && n && !nWas) decide(ask, false);
		yWas = y;
		nWas = n;
	}

	/** The question (or a short notice) at the top of the screen. */
	public static void draw(Canvas c) {
		Ask ask = ASKS.peekFirst();
		long now = System.currentTimeMillis();
		String title;
		String line;
		if (ask != null) {
			long left = Math.max(0, ASK_SECONDS - (now - ask.at) / 1000);
			title = ask.name + " wants to join your world";
			line = "[Y] Let them in   [N] No   · " + left + "s";
		} else if (notice != null && now < noticeUntil) {
			title = notice;
			line = null;
		} else {
			return;
		}
		int w = Math.max(c.textWidth(title), line == null ? 0 : c.textWidth(line)) + 40;
		int h = line == null ? 24 : 34;
		// in the pause menu, stay clear of the Nimbus buttons down the left side
		int minX = Game.it().screen() != null ? 118 : 4;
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
