package dev.flayniks.nimbus;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;

/** Nimbus Launcher, as the game it started talks to it: friends, the gallery and clips are all on its side. */
final class Bridge {
	private Bridge() {
	}

	/** The launcher's local address for this game, when it was started by Nimbus. */
	static final String URL = System.getProperty("nimbus.bridge");

	static boolean there() {
		return !Net.blank(URL);
	}

	static JsonObject get(String what, int timeoutMs) throws IOException {
		return object(Net.get(URL + "/" + what, timeoutMs));
	}

	static JsonObject post(String what, JsonObject body, int timeoutMs) throws IOException {
		return object(Net.post(URL + "/" + what, body.toString(), timeoutMs));
	}

	private static JsonObject object(Net.Answer a) throws IOException {
		if (a.code != 200) throw new IOException("the launcher answered " + a.code);
		try {
			return Net.json(a.text()).getAsJsonObject();
		} catch (RuntimeException e) {
			throw new IOException("the launcher's answer makes no sense", e);
		}
	}

	/** Tells it something, without waiting. */
	static void tell(String what, JsonObject body) {
		if (!there()) return;
		String json = body.toString();
		Net.POOL.execute(() -> {
			try {
				Net.post(URL + "/" + what, json, 3000);
			} catch (IOException ignored) {
				// the launcher is gone
			}
		});
	}

	static String safe(String s) {
		try {
			return URLEncoder.encode(s, "UTF-8");
		} catch (UnsupportedEncodingException e) {
			throw new IllegalStateException(e);
		}
	}

	static String text(JsonObject o, String key) {
		return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : null;
	}

	static boolean yes(JsonObject o, String key) {
		return o.has(key) && !o.get(key).isJsonNull() && o.get(key).getAsBoolean();
	}
}
