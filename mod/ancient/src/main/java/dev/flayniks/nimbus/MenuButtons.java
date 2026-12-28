package dev.flayniks.nimbus;

import java.util.ArrayList;
import java.util.List;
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

	private void all(GuiScreen self, int x, int y, int w) {
		add("Nimbus Menu", "hud", x, y, w, () -> NimbusHud.openMenu(self));
		add("Skins & Capes", "shirt", x, y += TitleButtons.STEP, w, () -> NimbusHud.openSkins(self));
		if (!NimbusLan.available()) return; // friends and pictures come through the launcher
		lan = add("Nimbus LAN", "world", x, y += TitleButtons.STEP, w, () -> NimbusHud.openLan(self));
		add("Gallery", "picture", x, y + TitleButtons.STEP, w, () -> NimbusHud.openGallery(self));
	}

	/** Under the badge on the title screen. */
	static MenuButtons title(GuiScreen self) {
		MenuButtons m = new MenuButtons(self, true);
		int[] at = TitleButtons.place(self.width, self.height, Buttons.of(self), NimbusLan.available() ? 4 : 2);
		m.all(self, at[0], at[1], at[2]);
		return m;
	}

	/** Down the pause menu's left side (toasts cover the right). */
	static MenuButtons pause(GuiScreen self) {
		MenuButtons m = new MenuButtons(self, false);
		m.all(self, 6, 30, TitleButtons.pauseWidth(self.width));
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
