package dev.flayniks.nimbus;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Canvas over the 26.x GUI extractor. */
public final class GuiCanvas implements Canvas {
	private final GuiGraphicsExtractor g;

	public GuiCanvas(GuiGraphicsExtractor g) {
		this.g = g;
	}

	@Override
	public int width() {
		return g.guiWidth();
	}

	@Override
	public int height() {
		return g.guiHeight();
	}

	@Override
	public void rect(int x1, int y1, int x2, int y2, int argb) {
		if ((argb >>> 24) == 0 || x2 <= x1 || y2 <= y1) return;
		g.fill(x1, y1, x2, y2, argb);
	}

	@Override
	public void text(String s, int x, int y, int argb, boolean shadow) {
		if ((argb >>> 24) < 4 || s.isEmpty()) return;
		g.text(Minecraft.getInstance().font, s, x, y, argb, shadow);
	}

	@Override
	public void picture(String name, int x, int y, int w, int h) {
		Object id = CosmeticsDraw.texture(name);
		image(id, x, y, w, h, 0f, 0f, 1f, 1f);
	}

	@Override
	public void image(Object id, int x, int y, int w, int h, float u0, float v0, float u1, float v1) {
		if (id != null && w > 0 && h > 0) Compat.blit(g, id, x, y, w, h, u0, v0, u1, v1);
	}

	@Override
	public void clip(int x1, int y1, int x2, int y2) {
		g.enableScissor(x1, y1, x2, y2);
	}

	@Override
	public void unclip() {
		g.disableScissor();
	}

	@Override
	public void push(float x, float y, float scale) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
	}

	@Override
	public void pop() {
		g.pose().popMatrix();
	}

	@Override
	public int textWidth(String s) {
		return Minecraft.getInstance().font.width(s);
	}
}
