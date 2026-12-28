package dev.flayniks.nimbus;

import com.google.gson.JsonObject;

/**
 * Replay clips: F8 asks the launcher to save the last seconds it has been recording of this
 * window. The launcher does the recording (so it works the same on every Minecraft version and
 * costs the game nothing); this only sends the key press and shows the answer.
 */
public final class Clips {
	private Clips() {
	}

	private static boolean was;
	private static volatile boolean saving;

	/** Every frame, in the world and in menus. */
	public static void tick() {
		boolean down;
		try {
			down = Game.it().keyDown(Game.KEY_F8);
		} catch (Throwable t) {
			down = false;
		}
		key(down);
	}

	/**
	 * F8 went down or up. The game's own key events come here as well: a quick tap while the game hangs for a
	 * moment is over before the next frame looks.
	 */
	public static void key(boolean down) {
		boolean press = down && !was;
		was = down;
		if (press && NimbusConfig.on("clips.key", true)) save();
	}

	private static void save() {
		if (!Bridge.there()) {
			NimbusLan.notice("Replay clips need the Nimbus Launcher", 3000);
			return;
		}
		if (saving) return;
		saving = true;
		NimbusLan.notice("Saving your clip…", 130_000);
		Net.POOL.execute(() -> {
			try {
				// the launcher gives up on its own after two minutes
				JsonObject o = Bridge.post("clip", new JsonObject(), 130_000);
				if (Bridge.yes(o, "ok")) {
					int s = o.has("seconds") ? o.get("seconds").getAsInt() : 0;
					NimbusLan.notice("Clip saved" + (s > 0 ? " (" + s + " s)" : "") + ". Watch it in Nimbus Menu, Gallery", 6000);
				} else {
					NimbusLan.notice(o.has("error") ? o.get("error").getAsString() : "Couldn't save the clip", 6000);
				}
			} catch (Throwable t) {
				NimbusLan.notice("Couldn't reach the launcher to save the clip", 5000);
			} finally {
				saving = false;
			}
		});
	}
}
