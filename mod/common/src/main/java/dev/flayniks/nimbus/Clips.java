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

	/** Every frame, from the HUD and the menus. */
	public static void tick() {
		boolean down;
		try {
			down = NimbusConfig.on("clips.key", true) && Game.it().keyDown(Game.KEY_F8);
		} catch (Throwable t) {
			down = false;
		}
		if (down && !was) save();
		was = down;
	}

	private static void save() {
		String bridge = System.getProperty("nimbus.bridge");
		if (Net.blank(bridge)) {
			NimbusLan.notice("Replay clips need the Nimbus Launcher", 3000);
			return;
		}
		if (saving) return;
		saving = true;
		NimbusLan.notice("Saving your clip…", 8000);
		Net.POOL.execute(() -> {
			try {
				JsonObject o = Net.json(Net.post(bridge + "/clip", "{}", 20_000).text()).getAsJsonObject();
				if (o.has("ok") && o.get("ok").getAsBoolean()) {
					int s = o.has("seconds") ? o.get("seconds").getAsInt() : 0;
					NimbusLan.notice("Clip saved" + (s > 0 ? " (" + s + " s)" : "") + ", find it in the launcher's Gallery", 5000);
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
