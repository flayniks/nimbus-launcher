package dev.flayniks.nimbus;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Small web requests and JSON, with nothing newer than Java 8 (Minecraft 1.16.5 and older run on it). */
final class Net {
	private Net() {
	}

	static final class Answer {
		final int code;
		final byte[] body;

		Answer(int code, byte[] body) {
			this.code = code;
			this.body = body;
		}

		String text() {
			return new String(body, StandardCharsets.UTF_8);
		}
	}

	static final ExecutorService POOL = Executors.newCachedThreadPool((r) -> {
		Thread t = new Thread(r, "Nimbus web");
		t.setDaemon(true);
		return t;
	});

	/** @param headers name, value, name, value... */
	static Answer send(String method, String url, byte[] body, int timeoutMs, String... headers) throws IOException {
		HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
		try {
			c.setConnectTimeout(Math.min(timeoutMs, 10_000));
			c.setReadTimeout(timeoutMs);
			c.setRequestMethod(method);
			c.setUseCaches(false);
			c.setRequestProperty("User-Agent", "NimbusCore");
			for (int i = 0; i + 1 < headers.length; i += 2) c.setRequestProperty(headers[i], headers[i + 1]);
			if (body != null) {
				c.setDoOutput(true);
				c.setFixedLengthStreamingMode(body.length);
				try (OutputStream out = c.getOutputStream()) {
					out.write(body);
				}
			}
			int code = c.getResponseCode();
			InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
			return new Answer(code, in == null ? new byte[0] : bytes(in));
		} finally {
			c.disconnect();
		}
	}

	static Answer get(String url, int timeoutMs, String... headers) throws IOException {
		return send("GET", url, null, timeoutMs, headers);
	}

	static Answer post(String url, String json, int timeoutMs) throws IOException {
		return send("POST", url, json.getBytes(StandardCharsets.UTF_8), timeoutMs, "content-type", "application/json");
	}

	static byte[] bytes(InputStream in) throws IOException {
		try (InputStream src = in) {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] buf = new byte[16384];
			for (int n; (n = src.read(buf)) > 0; ) out.write(buf, 0, n);
			return out.toByteArray();
		}
	}

	/** A file from Nimbus' own jar, or null. */
	static byte[] asset(String path) throws IOException {
		InputStream in = Net.class.getResourceAsStream("/assets/nimbus/" + path);
		return in == null ? null : bytes(in);
	}

	private static final java.util.Set<String> TOLD = java.util.concurrent.ConcurrentHashMap.newKeySet();

	/** Something didn't work that the game can do without: said once in the log. */
	static void oops(String what, Throwable t) {
		if (!TOLD.add(what + t)) return;
		System.err.println("[Nimbus] Trouble with " + what + ": " + t);
		if (System.getProperty("nimbus.debug") != null) t.printStackTrace();
	}

	static JsonElement json(String s) {
		return new JsonParser().parse(s);
	}

	static String read(Path f) throws IOException {
		return new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
	}

	static void write(Path f, String s) throws IOException {
		Files.write(f, s.getBytes(StandardCharsets.UTF_8));
	}

	static boolean blank(String s) {
		return s == null || s.trim().isEmpty();
	}
}
