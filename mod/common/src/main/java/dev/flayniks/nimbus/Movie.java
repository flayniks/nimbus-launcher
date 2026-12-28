package dev.flayniks.nimbus;

import com.google.gson.JsonObject;
import java.io.DataInputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * A clip playing in the game. The launcher plays it (with its sound) and keeps sending the picture it's at; here
 * they're read in the background, and the newest one goes to the graphics card once a frame.
 */
final class Movie {
	private static final int PAUSED = 1;
	private static final int ENDED = 2;
	private static final int TROUBLE = 4;
	private static int serial;
	/** One after the other, or a seek could overtake the one before. */
	private static final java.util.concurrent.ExecutorService SAY = java.util.concurrent.Executors.newSingleThreadExecutor((r) -> {
		Thread t = new Thread(r, "Nimbus clip controls");
		t.setDaemon(true);
		return t;
	});

	private final Object lock = new Object();
	private byte[] ready;
	private int readyW;
	private int readyH;
	private boolean fresh;
	private volatile boolean closed;
	private volatile HttpURLConnection line;

	private Object id;
	private int madeW;
	private int madeH;

	/** Where it is and how long it takes, in seconds. */
	volatile float time;
	volatile float length;
	volatile boolean paused;
	volatile boolean ended;
	volatile String error;

	/** @param w how many pixels there's room for */
	Movie(String clip, int w, int h, float volume) {
		String at = Bridge.URL + "/movie?id=" + Bridge.safe(clip) + "&w=" + w + "&h=" + h + "&volume=" + volume;
		Thread t = new Thread(() -> {
			try {
				read(at);
			} catch (Throwable e) {
				if (!closed) error = "The launcher stopped playing it";
			}
		}, "Nimbus clip");
		t.setDaemon(true);
		t.start();
	}

	private void read(String at) throws IOException {
		HttpURLConnection c = (HttpURLConnection) new URL(at).openConnection();
		line = c;
		c.setConnectTimeout(5000);
		c.setReadTimeout(15_000);
		if (c.getResponseCode() != 200) throw new IOException("no such clip");
		byte[] filling = null;
		try (DataInputStream in = new DataInputStream(c.getInputStream())) {
			while (!closed) {
				int w = in.readInt();
				int h = in.readInt();
				int flags = in.readInt();
				time = in.readInt() / 1000f;
				length = in.readInt() / 1000f;
				paused = (flags & PAUSED) != 0;
				ended = (flags & ENDED) != 0;
				if ((flags & TROUBLE) != 0) error = "This clip doesn't play";
				if (w <= 0 || h <= 0) continue;
				if (w > 8192 || h > 8192) throw new IOException("not a picture");
				int n = w * h * 4;
				if (filling == null || filling.length != n) filling = new byte[n];
				in.readFully(filling);
				synchronized (lock) {
					byte[] old = ready;
					ready = filling;
					readyW = w;
					readyH = h;
					fresh = true;
					filling = old;
				}
			}
		}
	}

	/** Call once a frame; true when there's a picture to draw. */
	boolean frame() {
		synchronized (lock) {
			if (fresh && !closed) {
				fresh = false;
				try {
					if (id == null || madeW != readyW || madeH != readyH) {
						Object old = id;
						id = Game.it().makePicture(readyW, readyH, "clip_" + ++serial);
						madeW = readyW;
						madeH = readyH;
						if (old != null) Game.it().releaseTexture(old);
					}
					Game.it().paintPicture(id, readyW, readyH, ready);
				} catch (Throwable t) {
					error = "This Minecraft can't show it";
					Net.oops("a clip", t);
				}
			}
		}
		return id != null;
	}

	Object texture() {
		return id;
	}

	int width() {
		return madeW;
	}

	int height() {
		return madeH;
	}

	private void say(JsonObject o) {
		SAY.execute(() -> {
			try {
				if (!closed) Bridge.post("movie-do", o, 3000);
			} catch (IOException ignored) {
				// the reader notices when the launcher is gone
			}
		});
	}

	void play(boolean on) {
		JsonObject o = new JsonObject();
		o.addProperty("play", on);
		say(o);
	}

	void seek(float to) {
		JsonObject o = new JsonObject();
		o.addProperty("seek", to);
		say(o);
		time = to;
	}

	void volume(float to) {
		JsonObject o = new JsonObject();
		o.addProperty("volume", to);
		say(o);
	}

	void close() {
		if (closed) return;
		closed = true;
		HttpURLConnection c = line;
		// hanging up can wait for the reader, so not on the game's thread
		if (c != null) Net.POOL.execute(c::disconnect);
		if (id != null) {
			try {
				Game.it().releaseTexture(id);
			} catch (Throwable ignored) {
				// it goes with the game then
			}
		}
		id = null;
	}
}
