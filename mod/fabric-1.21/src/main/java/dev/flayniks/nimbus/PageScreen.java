package dev.flayniks.nimbus;

import net.minecraft.client.gui.GuiGraphics;

/** Nimbus' pages on 1.20-1.21.11. */
public final class PageScreen extends PageHost {
	public PageScreen(Page page) {
		super(page);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		frame(new GuiCanvas(graphics), mouseX, mouseY);
	}

	/** The page has a background of its own (from 1.20.2 the game would darken and blur everything first). */
	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
	}

	/** Up to 1.21.8; the click is an object after that, and seen by watching the button instead. */
	@Override
	public boolean mouseClicked(double x, double y, int button) {
		if (button == 0) pressed(x, y);
		return super.mouseClicked(x, y, button);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double sideways, double notches) {
		return wheel(notches);
	}

	/** 1.20 and 1.20.1, under Fabric's neutral name (this jar is built against 1.21.1). */
	public boolean method_25401(double x, double y, double notches) {
		return wheel(notches);
	}
}
