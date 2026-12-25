package dev.flayniks.nimbus;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

/** Nimbus' buttons on the game's own title screen and pause menu, painted like the launcher's. */
final class MenuButtons {
	private static final class One {
		String label;
		String icon;
		int x;
		int y;
		int w;
		Runnable action;
		boolean active = true;
	}

	final GuiScreen screen;
	final int width;
	final int height;
	final boolean title;
	final long born = System.nanoTime() / 1_000_000L;
	private final List<One> buttons = new ArrayList<>();
	private One lan;

	private MenuButtons(GuiScreen screen, boolean title) {
		this.screen = screen;
		this.width = screen.width;
		this.height = screen.height;
		this.title = title;
	}

	private One add(String label, String icon, int x, int y, int w, Runnable action) {
		One b = new One();
		b.label = label;
		b.icon = icon;
		b.x = x;
		b.y = y;
		b.w = w;
		b.action = action;
		buttons.add(b);
		return b;
	}

	/** Under the badge on the title screen. */
	static MenuButtons title(GuiScreen self) {
		int[] at = TitleButtons.place(self.width, self.height, Buttons.of(self));
		MenuButtons m = new MenuButtons(self, true);
		m.add("Nimbus Menu", "hud", at[0], at[1], at[3], () -> NimbusHud.openMenu(self));
		m.add("Skins & Capes", "shirt", at[0], at[2], at[3], () -> NimbusHud.openSkins(self));
		return m;
	}

	/** Down the pause menu's left side (toasts cover the right). */
	static MenuButtons pause(GuiScreen self) {
		MenuButtons m = new MenuButtons(self, false);
		m.add("Nimbus Menu", "hud", 6, 30, TitleButtons.FULL_W, () -> NimbusHud.openMenu(self));
		m.add("Skins & Capes", "shirt", 6, 54, TitleButtons.FULL_W, () -> NimbusHud.openSkins(self));
		// your singleplayer world, open to friends through the launcher
		if (NimbusLan.available() && Minecraft.getMinecraft().getIntegratedServer() != null) {
			m.lan = m.add("Nimbus LAN", "world", 6, 78, TitleButtons.FULL_W, NimbusLan::open);
		}
		return m;
	}

	private static boolean over(One b, int mx, int my) {
		return Ui.inside(mx, my, b.x, b.y, b.x + b.w, b.y + TitleButtons.H);
	}

	/** A left click; true when it was on one of these. */
	boolean clicked(int mx, int my) {
		for (One b : buttons) {
			if (!b.active || !over(b, mx, my)) continue;
			PageScreen.click();
			b.action.run();
			return true;
		}
		return false;
	}

	/** {x, y, width, height} of the one under the mouse, or null. */
	int[] at(int mx, int my) {
		for (One b : buttons) if (over(b, mx, my)) return new int[] {b.x, b.y, b.w, TitleButtons.H};
		return null;
	}

	void paint(Canvas c, int mx, int my) {
		if (lan != null) lan.active = !NimbusLan.hosting();
		One tip = null;
		for (One b : buttons) {
			boolean hot = b.active && over(b, mx, my);
			boolean small = b.w < TitleButtons.FULL_W;
			String label = b == lan && NimbusLan.hosting() ? "Nimbus LAN: on" : b.label;
			Ui.button(c, b.x, b.y, b.w, TitleButtons.H, small ? "" : label, b.icon, false, b.active, hot);
			if (small && hot) tip = b;
		}
		if (tip == null) return;
		int x = tip.x + tip.w + 4;
		Ui.panel(c, x, tip.y + 2, x + c.textWidth(tip.label) + 10, tip.y + 18, Ui.BG, Ui.LINE_2);
		c.text(tip.label, x + 5, tip.y + 6, Ui.TEXT, false);
	}
}
