package dev.flayniks.nimbus;

/**
 * Nimbus' gameplay tweaks that need a little work every frame: zoom, fullbright and
 * the background FPS limit. Zoom and fullbright bend vanilla options past their normal
 * range for as long as they are on, and put the real values back afterwards.
 */
final class Tweaks {
	private Tweaks() {
	}

	static final int[] ZOOM_LEVELS = {2, 3, 4, 6, 8};
	static final int[] BACKGROUND_FPS = {0, 5, 10, 15, 30};

	private static float zoom = 1f;
	private static Integer fovBefore;
	private static Double sensitivityBefore;
	private static boolean brightened;
	private static long lastFrame = System.nanoTime();

	static void frame() {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - lastFrame) / 1e9f);
		lastFrame = now;
		zoom(dt);
		fullbright();
		limitBackgroundFps();
	}

	// ---------------------------------------------------------------- zoom

	private static void zoom(float dt) {
		boolean wanted = NimbusConfig.on("zoom", true) && Game.it().screen() == null && Game.it().self() != null && Game.it().keyDown(Game.KEY_C);
		float target = wanted ? ZOOM_LEVELS[Math.floorMod(NimbusConfig.value("zoom.level", 2), ZOOM_LEVELS.length)] : 1f;
		if (zoom == 1f && target == 1f) return;
		if (fovBefore == null) {
			Object fov = Game.it().option(Game.Opt.FOV);
			Object sens = Game.it().option(Game.Opt.SENSITIVITY);
			if (!(fov instanceof Integer f) || !(sens instanceof Double s)) return;
			fovBefore = f;
			sensitivityBefore = s;
		}
		boolean smooth = NimbusConfig.on("zoom.smooth", true);
		zoom = smooth ? zoom + (target - zoom) * Math.min(1f, dt * 14f) : target;
		if (Math.abs(zoom - target) < 0.02f) zoom = target;
		if (zoom <= 1.001f && target == 1f) {
			// fully zoomed out: put the player's own settings back
			zoom = 1f;
			Game.it().bendOption(Game.Opt.FOV, fovBefore);
			Game.it().bendOption(Game.Opt.SENSITIVITY, sensitivityBefore);
			fovBefore = null;
			sensitivityBefore = null;
			return;
		}
		Game.it().bendOption(Game.Opt.FOV, Math.max(1, Math.round(fovBefore / zoom)));
		Game.it().bendOption(Game.Opt.SENSITIVITY, sensitivityBefore / Math.sqrt(zoom));
	}

	// ---------------------------------------------------------------- fullbright

	private static void fullbright() {
		boolean on = NimbusConfig.on("fullbright", false);
		Object gamma = Game.it().option(Game.Opt.GAMMA);
		if (!(gamma instanceof Double g)) return;
		if (on) {
			if (g < 10) {
				if (!brightened) NimbusConfig.setNumber("fullbright.before", Math.min(1, g));
				brightened = true;
				Game.it().bendOption(Game.Opt.GAMMA, 16.0);
			}
		} else if (g > 1.0) {
			brightened = false;
			Game.it().bendOption(Game.Opt.GAMMA, NimbusConfig.number("fullbright.before", 0.5));
		}
	}

	// ---------------------------------------------------------------- background FPS

	private static long lastPaced = System.nanoTime();

	/** When the window is in the background, draw only a few frames a second (saves power and heat). */
	static void limitBackgroundFps() {
		int fps = BACKGROUND_FPS[Math.floorMod(NimbusConfig.value("background.fps", 2), BACKGROUND_FPS.length)];
		long now = System.nanoTime();
		boolean active;
		try {
			active = Game.it().focused();
		} catch (Throwable t) {
			active = true;
		}
		if (fps > 0 && !active) {
			long frame = 1_000_000_000L / fps;
			long wait = frame - (now - lastPaced);
			if (wait > 0) {
				try {
					Thread.sleep(Math.min(250, wait / 1_000_000L));
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}
		}
		lastPaced = System.nanoTime();
	}

	// ---------------------------------------------------------------- presets

	static final String[] PRESETS = {"Max FPS", "Balanced", "Quality"};

	/** One click to a whole set of video options. */
	static void applyPreset(int which) {
		int rd = new int[] {8, 12, 16}[which];
		int sim = new int[] {6, 8, 12}[which];
		// first: from 1.21.11 this one sets most of the others too
		Game.it().setOption(Game.Opt.GRAPHICS, which == 0 ? 0 : 1);
		Game.it().setOption(Game.Opt.RENDER_DISTANCE, rd);
		Game.it().setOption(Game.Opt.SIMULATION_DISTANCE, sim);
		Game.it().setOption(Game.Opt.PARTICLES, which == 0 ? 2 : which == 1 ? 1 : 0);
		Game.it().setOption(Game.Opt.CLOUDS, which == 0 ? 0 : which == 1 ? 1 : 2);
		Game.it().setOption(Game.Opt.ENTITY_SHADOWS, which != 0);
		Game.it().setOption(Game.Opt.SMOOTH_LIGHTING, which != 0);
		Game.it().setOption(Game.Opt.BIOME_BLEND, new int[] {0, 2, 5}[which]);
		Game.it().setOption(Game.Opt.ENTITY_DISTANCE, new double[] {0.75, 1.0, 1.25}[which]);
		if (which == 0) {
			Game.it().setOption(Game.Opt.VSYNC, false);
			Game.it().setOption(Game.Opt.FRAMERATE, 260);
		}
	}
}
