package dev.flayniks.nimbus;

import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/** The Nimbus badge as the game's own kind of text. */
public final class BadgeText {
	private BadgeText() {
	}

	/** `name` with the badge in front, when the player is on Nimbus (and badges are on). */
	public static Component decorate(UUID uuid, String plain, Component name) {
		if (name == null || !Badge.wears(uuid, plain) || name.getString().startsWith(Badge.CLOUD)) return name;
		MutableComponent out = Component.literal(Badge.CLOUD).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(Badge.COLOUR)));
		return out.append(name);
	}
}
