package dev.flayniks.nimbus;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;

/** Nimbus' pages on 26.x. */
public final class PageScreen extends PageHost {
	public PageScreen(Page page) {
		super(page);
		Compat.pageHeld = false;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		frame(new GuiCanvas(graphics), mouseX, mouseY);
	}

	/** 26.4 on: screens find the mouse themselves */
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		frame(new GuiCanvas(graphics), Compat.mouseX(), Compat.mouseY());
	}

	/** The page has a background of its own (the game would darken and blur everything first). */
	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
	}

	public void extractBackground(GuiGraphicsExtractor graphics) {
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == Compat.leftButton()) {
			Compat.pageHeld = true;
			pressed(event.x(), event.y());
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (event.button() == Compat.leftButton()) Compat.pageHeld = false;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double sideways, double notches) {
		return wheel(notches);
	}
}
