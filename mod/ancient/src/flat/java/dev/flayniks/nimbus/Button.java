package dev.flayniks.nimbus;

import net.minecraft.client.gui.components.AbstractWidget;

/** 1.13 has no button one can simply give something to do. */
final class Button extends AbstractWidget {
	private final Runnable action;

	Button(int x, int y, int w, int h, String label, Runnable action) {
		super(0, x, y, w, h, label);
		this.action = action;
	}

	@Override
	public void onClick(double x, double y) {
		action.run();
	}

	/** Tab only goes to text boxes here. */
	boolean isFocused() {
		return false;
	}
}
