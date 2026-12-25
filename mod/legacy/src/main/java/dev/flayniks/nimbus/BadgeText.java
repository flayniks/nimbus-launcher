package dev.flayniks.nimbus;

import java.util.UUID;
import net.minecraft.network.chat.Component;
//#if MC < 11900
import net.minecraft.network.chat.TextComponent;
//#endif
//#if MC >= 11600
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
//#else
import net.minecraft.ChatFormatting;
//#endif

/** The Nimbus badge as the game's own kind of text. */
public final class BadgeText {
	private BadgeText() {
	}

	/** `name` with the badge in front, when the player is on Nimbus (and badges are on). */
	public static Component decorate(UUID uuid, String plain, Component name) {
		if (name == null || !Badge.wears(uuid, plain) || name.getString().startsWith(Badge.CLOUD)) return name;
		//#if MC >= 11900
		return Component.literal(Badge.CLOUD).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(Badge.COLOUR))).append(name);
		//#elif MC >= 11600
		return new TextComponent(Badge.CLOUD).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(Badge.COLOUR))).append(name);
		//#else
		// only the sixteen chat colours here: the nearest
		ChatFormatting best = ChatFormatting.WHITE;
		int off = Integer.MAX_VALUE;
		for (ChatFormatting f : ChatFormatting.values()) {
			Integer rgb = f.getColor();
			if (rgb == null) continue;
			int r = (rgb >> 16 & 255) - (Badge.COLOUR >> 16 & 255);
			int g = (rgb >> 8 & 255) - (Badge.COLOUR >> 8 & 255);
			int b = (rgb & 255) - (Badge.COLOUR & 255);
			int d = r * r + g * g + b * b;
			if (d < off) {
				off = d;
				best = f;
			}
		}
		// the name keeps its own colour
		return new TextComponent("").append(new TextComponent(Badge.CLOUD).withStyle(best)).append(name);
		//#endif
	}
}
