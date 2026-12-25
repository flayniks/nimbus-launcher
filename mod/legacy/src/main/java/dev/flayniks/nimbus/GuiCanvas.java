package dev.flayniks.nimbus;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import java.util.ArrayDeque;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.resources.ResourceLocation;
//#if MC >= 11500
import com.mojang.blaze3d.systems.RenderSystem;
//#else
import com.mojang.blaze3d.platform.GlStateManager;
//#endif
//#if MC >= 11600
import com.mojang.blaze3d.vertex.PoseStack;
//#endif
//#if MC >= 11700
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
//#else
import org.lwjgl.opengl.GL11;
//#endif

/**
 * Canvas for 1.14 to 1.19.4, straight onto the game's Tesselator: these versions have no drawing class of their
 * own to wrap. Rectangles are collected and drawn together; whoever makes a canvas calls done() at the end.
 */
public final class GuiCanvas implements Canvas {
	/** x1, y1, x2, y2 of the rectangles waiting to be drawn, and their colours. */
	private static float[] box = new float[4096];
	private static int[] colour = new int[1024];
	private static int waiting;

	private static final ArrayDeque<int[]> CLIPS = new ArrayDeque<>();

	// where the origin is, and how much bigger everything is, inside push()
	private float ox;
	private float oy;
	private float scale = 1f;
	private final ArrayDeque<float[]> pushed = new ArrayDeque<>();
	private final boolean whole;
	private boolean drew;

	public GuiCanvas() {
		this(false);
	}

	/** With `whole`, push() moves whatever the game draws too (until another canvas pops it). */
	public GuiCanvas(boolean whole) {
		this.whole = whole;
		waiting = 0;
	}

	@Override
	public int width() {
		return Compat.window().getGuiScaledWidth();
	}

	@Override
	public int height() {
		return Compat.window().getGuiScaledHeight();
	}

	@Override
	public void rect(int x1, int y1, int x2, int y2, int argb) {
		if ((argb >>> 24) == 0 || x2 <= x1 || y2 <= y1) return;
		if (waiting == colour.length) {
			colour = Arrays.copyOf(colour, waiting * 2);
			box = Arrays.copyOf(box, waiting * 8);
		}
		int i = waiting * 4;
		box[i] = ox + x1 * scale;
		box[i + 1] = oy + y1 * scale;
		box[i + 2] = ox + x2 * scale;
		box[i + 3] = oy + y2 * scale;
		colour[waiting++] = argb;
	}

	/** Draws what's waiting. */
	private void flush() {
		int n = waiting;
		waiting = 0;
		if (n == 0) return;
		blend();
		Tesselator t = Tesselator.getInstance();
		BufferBuilder b = t.getBuilder();
		//#if MC >= 11700
		RenderSystem.setShader(GameRenderer::getPositionColorShader);
		RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
		b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
		//#elif MC >= 11500
		RenderSystem.disableTexture();
		b.begin(7, DefaultVertexFormat.POSITION_COLOR);
		//#else
		GlStateManager.disableTexture();
		b.begin(7, DefaultVertexFormat.POSITION_COLOR);
		//#endif
		for (int i = 0; i < n; i++) {
			int c = colour[i];
			int alpha = c >>> 24;
			int r = (c >> 16) & 255;
			int g = (c >> 8) & 255;
			int bl = c & 255;
			float x1 = box[i * 4];
			float y1 = box[i * 4 + 1];
			float x2 = box[i * 4 + 2];
			float y2 = box[i * 4 + 3];
			b.vertex(x1, y2, 0.0).color(r, g, bl, alpha).endVertex();
			b.vertex(x2, y2, 0.0).color(r, g, bl, alpha).endVertex();
			b.vertex(x2, y1, 0.0).color(r, g, bl, alpha).endVertex();
			b.vertex(x1, y1, 0.0).color(r, g, bl, alpha).endVertex();
		}
		t.end();
		//#if MC < 11500
		GlStateManager.enableTexture();
		//#elif MC < 11700
		RenderSystem.enableTexture();
		//#endif
	}

	/** See-through things are see-through, however faint. */
	private void blend() {
		drew = true;
		//#if MC >= 11500
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		//#if MC < 11700
		RenderSystem.disableAlphaTest();
		RenderSystem.color4f(1f, 1f, 1f, 1f);
		//#endif
		//#else
		GlStateManager.enableBlend();
		GlStateManager.blendFuncSeparate(770, 771, 1, 0);
		GlStateManager.disableAlphaTest();
		GlStateManager.disableLighting();
		GlStateManager.color4f(1f, 1f, 1f, 1f);
		//#endif
	}

	/** Draws what's left and puts the game's drawing back the way it leaves it itself. */
	public void done() {
		flush();
		if (!drew) return;
		drew = false;
		//#if MC >= 11700
		RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
		RenderSystem.disableBlend();
		//#elif MC >= 11500
		RenderSystem.color4f(1f, 1f, 1f, 1f);
		RenderSystem.enableAlphaTest();
		RenderSystem.disableBlend();
		//#else
		GlStateManager.color4f(1f, 1f, 1f, 1f);
		GlStateManager.enableAlphaTest();
		GlStateManager.disableBlend();
		//#endif
	}

	@Override
	public void text(String s, int x, int y, int argb, boolean shadow) {
		// below 4 alpha the game treats the colour as opaque
		if ((argb >>> 24) < 4 || s.isEmpty()) return;
		Font font = Minecraft.getInstance().font;
		if (font == null) return;
		flush();
		blend();
		//#if MC >= 11600
		PoseStack p = new PoseStack();
		p.translate(ox, oy, 0f);
		p.scale(scale, scale, 1f);
		if (shadow) font.drawShadow(p, s, x, y, argb);
		else font.draw(p, s, x, y, argb);
		//#elif MC >= 11500
		RenderSystem.pushMatrix();
		RenderSystem.translatef(ox, oy, 0f);
		RenderSystem.scalef(scale, scale, 1f);
		if (shadow) font.drawShadow(s, x, y, argb);
		else font.draw(s, x, y, argb);
		RenderSystem.popMatrix();
		//#else
		GlStateManager.pushMatrix();
		GlStateManager.translatef(ox, oy, 0f);
		GlStateManager.scalef(scale, scale, 1f);
		if (shadow) font.drawShadow(s, x, y, argb);
		else font.draw(s, x, y, argb);
		GlStateManager.popMatrix();
		//#endif
	}

	@Override
	public int textWidth(String s) {
		return Minecraft.getInstance().font.width(s);
	}

	@Override
	public void picture(String name, int x, int y, int w, int h) {
		image(CosmeticsDraw.texture(name), x, y, w, h, 0f, 0f, 1f, 1f);
	}

	@Override
	public void image(Object id, int x, int y, int w, int h, float u0, float v0, float u1, float v1) {
		if (id == null || w <= 0 || h <= 0) return;
		flush();
		blend();
		//#if MC >= 11700
		RenderSystem.setShader(GameRenderer::getPositionTexShader);
		RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
		RenderSystem.setShaderTexture(0, (ResourceLocation) id);
		//#else
		if (id instanceof Integer number) {
			//#if MC >= 11500
			RenderSystem.bindTexture(number);
			//#else
			GlStateManager.bindTexture(number);
			//#endif
		} else Minecraft.getInstance().getTextureManager().bind((ResourceLocation) id);
		GL11.glEnable(GL11.GL_TEXTURE_2D); // Forge's loading messages switch it off behind the game's back
		//#endif
		float x1 = ox + x * scale;
		float y1 = oy + y * scale;
		float x2 = ox + (x + w) * scale;
		float y2 = oy + (y + h) * scale;
		Tesselator t = Tesselator.getInstance();
		BufferBuilder b = t.getBuilder();
		//#if MC >= 11700
		b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
		//#else
		b.begin(7, DefaultVertexFormat.POSITION_TEX);
		//#endif
		b.vertex(x1, y2, 0.0).uv(u0, v1).endVertex();
		b.vertex(x2, y2, 0.0).uv(u1, v1).endVertex();
		b.vertex(x2, y1, 0.0).uv(u1, v0).endVertex();
		b.vertex(x1, y1, 0.0).uv(u0, v0).endVertex();
		t.end();
	}

	@Override
	public void clip(int x1, int y1, int x2, int y2) {
		flush();
		int[] in = CLIPS.peek();
		CLIPS.push(in == null ? new int[] {x1, y1, x2, y2} : new int[] {Math.max(x1, in[0]), Math.max(y1, in[1]), Math.min(x2, in[2]), Math.min(y2, in[3])});
		scissor();
	}

	@Override
	public void unclip() {
		flush();
		CLIPS.poll();
		scissor();
	}

	private static void scissor() {
		int[] in = CLIPS.peek();
		if (in == null) {
			//#if MC >= 11700
			RenderSystem.disableScissor();
			//#else
			GL11.glDisable(GL11.GL_SCISSOR_TEST);
			//#endif
			return;
		}
		double s = Compat.window().getGuiScale();
		int x = (int) (in[0] * s);
		int y = (int) (Compat.window().getHeight() - in[3] * s);
		int w = Math.max(0, (int) ((in[2] - in[0]) * s));
		int h = Math.max(0, (int) ((in[3] - in[1]) * s));
		//#if MC >= 11700
		RenderSystem.enableScissor(x, y, w, h);
		//#else
		GL11.glEnable(GL11.GL_SCISSOR_TEST);
		GL11.glScissor(x, y, w, h);
		//#endif
	}

	@Override
	public void push(float x, float y, float s) {
		if (whole) {
			//#if MC >= 11700
			PoseStack all = RenderSystem.getModelViewStack();
			all.pushPose();
			all.translate(x, y, 0f);
			all.scale(s, s, 1f);
			RenderSystem.applyModelViewMatrix();
			//#elif MC >= 11500
			RenderSystem.pushMatrix();
			RenderSystem.translatef(x, y, 0f);
			RenderSystem.scalef(s, s, 1f);
			//#else
			GlStateManager.pushMatrix();
			GlStateManager.translatef(x, y, 0f);
			GlStateManager.scalef(s, s, 1f);
			//#endif
			return;
		}
		pushed.push(new float[] {ox, oy, scale});
		ox += x * scale;
		oy += y * scale;
		scale *= s;
	}

	@Override
	public void pop() {
		float[] was = pushed.poll();
		if (was != null) {
			ox = was[0];
			oy = was[1];
			scale = was[2];
			return;
		}
		// one that a `whole` canvas pushed
		flush();
		//#if MC >= 11700
		RenderSystem.getModelViewStack().popPose();
		RenderSystem.applyModelViewMatrix();
		//#elif MC >= 11500
		RenderSystem.popMatrix();
		//#else
		GlStateManager.popMatrix();
		//#endif
	}
}
