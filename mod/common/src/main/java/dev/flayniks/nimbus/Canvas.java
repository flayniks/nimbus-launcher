package dev.flayniks.nimbus;

/**
 * The few drawing calls Nimbus needs, in GUI units: filled rectangles, text and pictures.
 * Each Minecraft version wraps its own GUI class in one of these, so the
 * art itself never touches version-specific APIs.
 */
public interface Canvas {
	int width();

	int height();

	/** Fills [x1, x2) x [y1, y2) with an ARGB colour. */
	void rect(int x1, int y1, int x2, int y2, int argb);

	/** Minecraft's own font; only available once the game has loaded its resources. */
	default void text(String s, int x, int y, int argb, boolean shadow) {
	}

	default int textWidth(String s) {
		return s.length() * 6;
	}

	/** A player model's picture (assets/nimbus/textures/models/<name>.png) over [x, x+w) x [y, y+h). */
	default void picture(String name, int x, int y, int w, int h) {
	}

	/** Part of a texture (made by Game.makeTexture) over [x, x+w) x [y, y+h); u and v run 0 to 1 across it. */
	default void image(Object id, int x, int y, int w, int h, float u0, float v0, float u1, float v1) {
	}

	default void image(Object id, int x, int y, int w, int h) {
		image(id, x, y, w, h, 0f, 0f, 1f, 1f);
	}

	/** Until unclip(), only what's inside this box shows (not moved by push). */
	default void clip(int x1, int y1, int x2, int y2) {
	}

	default void unclip() {
	}

	/** Moves the origin to (x, y) and scales everything drawn until pop(). */
	default void push(float x, float y, float scale) {
	}

	default void pop() {
	}
}
