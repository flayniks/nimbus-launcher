package dev.flayniks.nimbus;

import java.util.UUID;

/** The Nimbus badge: a little cloud before the name of every player on Nimbus. The game's side turns it into its own kind of text. */
public final class Badge {
	private Badge() {
	}

	public static final String CLOUD = "\u2601 ";
	/** The launcher's accent. */
	public static final int COLOUR = Ui.A2;

	private static java.lang.reflect.Method idMethod;

	/** A GameProfile's uuid: getId() up to 1.21.8, id() since profiles became records in 1.21.9. */
	public static UUID profileId(Object profile) {
		if (profile == null) return null;
		try {
			if (idMethod == null || !idMethod.getDeclaringClass().isInstance(profile)) {
				java.lang.reflect.Method m;
				try {
					m = profile.getClass().getMethod("getId");
				} catch (NoSuchMethodException e) {
					m = profile.getClass().getMethod("id");
				}
				idMethod = m;
			}
			return (UUID) idMethod.invoke(profile);
		} catch (ReflectiveOperationException | ClassCastException e) {
			return null;
		}
	}

	/** Whether this player's name gets the badge: they're on Nimbus, and badges are on. */
	public static boolean wears(UUID uuid, String plain) {
		return NimbusConfig.on("badge.nametag", true) && Cosmetics.isNimbus(uuid, plain);
	}
}
