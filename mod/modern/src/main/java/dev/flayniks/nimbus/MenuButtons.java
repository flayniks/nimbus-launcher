package dev.flayniks.nimbus;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Nimbus' buttons on the game's own title screen and pause menu, painted like the launcher's. The
 * game's buttons are behind them, so they're wherever the game (or another mod) has put them.
 */
public final class MenuButtons {
	private final List<Button> buttons = new ArrayList<>();
	private final List<String> labels = new ArrayList<>();
	private final List<String> icons = new ArrayList<>();
	private Button lan;

	private Button add(String label, String icon, int x, int y, int w, Runnable action) {
		Button b = Button.builder(Component.literal(label), (it) -> action.run()).bounds(x, y, w, TitleButtons.H).build();
		buttons.add(b);
		labels.add(label);
		icons.add(icon);
		return b;
	}

	/** Under the badge on the title screen. */
	public static MenuButtons title(Screen self) {
		List<int[]> taken = new ArrayList<>();
		for (GuiEventListener l : self.children()) {
			if (l instanceof AbstractWidget w) taken.add(new int[] {w.getX(), w.getY(), w.getWidth(), w.getHeight()});
		}
		int[] at = TitleButtons.place(self.width, self.height, taken);
		MenuButtons m = new MenuButtons();
		m.add("Nimbus Menu", "hud", at[0], at[1], at[3], () -> NimbusHud.openMenu(self));
		m.add("Skins & Capes", "shirt", at[0], at[2], at[3], () -> NimbusHud.openSkins(self));
		return m;
	}

	/** Down the pause menu's left side (toasts cover the right). */
	public static MenuButtons pause(Screen self) {
		MenuButtons m = new MenuButtons();
		m.add("Nimbus Menu", "hud", 6, 30, TitleButtons.FULL_W, () -> NimbusHud.openMenu(self));
		m.add("Skins & Capes", "shirt", 6, 54, TitleButtons.FULL_W, () -> NimbusHud.openSkins(self));
		// your singleplayer world, open to friends through the launcher
		if (NimbusLan.available() && Minecraft.getInstance().getSingleplayerServer() != null) {
			m.lan = m.add("Nimbus LAN", "world", 6, 78, TitleButtons.FULL_W, NimbusLan::open);
		}
		return m;
	}

	/** To put on the screen, unpainted. */
	public List<Button> widgets() {
		return buttons;
	}

	public void paint(Canvas c, int mx, int my) {
		if (lan != null) lan.active = !NimbusLan.hosting();
		String tip = null;
		int tipY = 0;
		boolean keys = Minecraft.getInstance().getLastInputType().isKeyboard();
		for (int i = 0; i < buttons.size(); i++) {
			Button b = buttons.get(i);
			if (!Compat.shown(b)) continue;
			int x = b.getX();
			int y = b.getY();
			boolean over = Ui.inside(mx, my, x, y, x + b.getWidth(), y + b.getHeight());
			boolean hot = b.active && (over || keys && b.isFocused());
			boolean small = b.getWidth() < TitleButtons.FULL_W;
			String label = b == lan && NimbusLan.hosting() ? "Nimbus LAN: on" : labels.get(i);
			Ui.button(c, x, y, b.getWidth(), b.getHeight(), small ? "" : label, icons.get(i), false, b.active, hot);
			if (small && hot) {
				tip = label;
				tipY = y;
			}
		}
		if (tip != null) {
			int x = buttons.get(0).getX() + buttons.get(0).getWidth() + 4;
			Ui.panel(c, x, tipY + 2, x + c.textWidth(tip) + 10, tipY + 18, Ui.BG, Ui.LINE_2);
			c.text(tip, x + 5, tipY + 6, Ui.TEXT, false);
		}
	}
}
