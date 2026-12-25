package dev.flayniks.nimbus;

/** The game's two lamps for mobs and items, worked out by hand for the versions where Nimbus draws without them. */
public final class Shade {
	private Shade() {
	}

	private static final float LEN = (float) Math.sqrt(0.2 * 0.2 + 1 + 0.7 * 0.7);

	/** How bright a surface facing (x, y, z) in the world is, 0.4 to 1. */
	public static float of(float x, float y, float z) {
		float a = (0.2f * x + y - 0.7f * z) / LEN;
		float b = (-0.2f * x + y + 0.7f * z) / LEN;
		return Math.min(1f, 0.4f + 0.6f * Math.max(0f, a) + 0.6f * Math.max(0f, b));
	}
}
