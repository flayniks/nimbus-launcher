package dev.flayniks.nimbus;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.TimeUnit;

/**
 * Pictures the launcher hands over (the gallery's, friends' heads) while a page shows them. They come in the
 * background, those looked at last first, and leave the graphics card with the page.
 */
final class Pictures {
	static final class Pic {
		/** For Canvas.image; null until it's there. */
		Object id;
		int w;
		int h;
		boolean failed;
		private boolean asked;
		private volatile long seen;
	}

	private static final class Come {
		final String what;
		final int w;
		final int h;
		final byte[] rgba;

		Come(String what, int w, int h, byte[] rgba) {
			this.what = what;
			this.w = w;
			this.h = h;
			this.rgba = rgba;
		}
	}

	private static final int KEEP = 80;
	private static int serial;

	private final Map<String, Pic> all = new HashMap<>();
	private final LinkedBlockingDeque<String> wanted = new LinkedBlockingDeque<>();
	private final ConcurrentLinkedQueue<Come> come = new ConcurrentLinkedQueue<>();
	private final Map<String, Pic> asked = new java.util.concurrent.ConcurrentHashMap<>();
	private volatile boolean closed;

	Pictures() {
		for (int i = 0; i < 3; i++) {
			Thread t = new Thread(this::work, "Nimbus pictures");
			t.setDaemon(true);
			t.start();
		}
	}

	/** The picture at one of the bridge's addresses, for this frame: still empty when it's on its way. */
	Pic get(String what) {
		Pic p = all.get(what);
		if (p == null) all.put(what, p = new Pic());
		p.seen = System.currentTimeMillis();
		if (p.id == null && !p.failed && !p.asked) {
			p.asked = true;
			asked.put(what, p);
			wanted.addFirst(what);
		}
		return p;
	}

	private void work() {
		while (!closed) {
			String what;
			try {
				what = wanted.pollFirst(500, TimeUnit.MILLISECONDS);
			} catch (InterruptedException e) {
				return;
			}
			if (what == null || closed) continue;
			Pic p = asked.get(what);
			// scrolled away before its turn: asked for again if it comes back
			if (p != null && System.currentTimeMillis() - p.seen > 700) {
				come.add(new Come(what, -1, 0, null));
				continue;
			}
			try {
				Net.Answer a = Net.get(Bridge.URL + "/" + what, 20_000);
				byte[] b = a.body;
				int w = a.code == 200 && b.length > 8 ? number(b, 0) : 0;
				int h = w > 0 ? number(b, 4) : 0;
				if (w <= 0 || h <= 0 || b.length != 8 + w * h * 4) come.add(new Come(what, 0, 0, null));
				else come.add(new Come(what, w, h, java.util.Arrays.copyOfRange(b, 8, b.length)));
			} catch (Exception e) {
				come.add(new Come(what, 0, 0, null));
			}
		}
	}

	static int number(byte[] b, int at) {
		return (b[at] & 255) << 24 | (b[at + 1] & 255) << 16 | (b[at + 2] & 255) << 8 | b[at + 3] & 255;
	}

	/** Call once a frame: brings in what has come, a few milliseconds' worth at a time. */
	void frame() {
		long until = System.nanoTime() + 5_000_000L;
		for (Come c; System.nanoTime() < until && (c = come.poll()) != null; ) {
			asked.remove(c.what);
			Pic p = all.get(c.what);
			if (p == null) continue;
			p.asked = false;
			if (c.w < 0) continue;
			if (c.rgba == null) {
				p.failed = true;
				continue;
			}
			try {
				Object id = Game.it().makePicture(c.w, c.h, "picture_" + ++serial);
				Game.it().paintPicture(id, c.w, c.h, c.rgba);
				p.id = id;
				p.w = c.w;
				p.h = c.h;
			} catch (Throwable t) {
				p.failed = true;
				Net.oops("a picture", t);
			}
		}
		while (all.size() > KEEP) {
			String oldest = null;
			long at = System.currentTimeMillis() - 1000;
			for (Map.Entry<String, Pic> e : all.entrySet()) {
				if (e.getValue().asked || e.getValue().seen >= at) continue;
				at = e.getValue().seen;
				oldest = e.getKey();
			}
			if (oldest == null) return;
			drop(all.remove(oldest));
		}
	}

	private static void drop(Pic p) {
		if (p.id == null) return;
		try {
			Game.it().releaseTexture(p.id);
		} catch (Throwable ignored) {
			// it goes with the game then
		}
		p.id = null;
	}

	void close() {
		closed = true;
		for (Pic p : all.values()) drop(p);
		all.clear();
		wanted.clear();
	}
}
