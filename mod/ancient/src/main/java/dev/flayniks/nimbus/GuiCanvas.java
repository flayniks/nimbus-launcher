package dev.flayniks.nimbus;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayDeque;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

/**
 * Canvas for 1.7.10 to 1.12.2, in plain OpenGL. The game remembers what it has switched on and off and is confused
 * when anyone else does, so every batch puts OpenGL back exactly as it found it. Rectangles are collected and drawn
 * together; whoever makes a canvas calls done() at the end.
 */
public final class GuiCanvas implements Canvas {
	/** x1, y1, x2, y2 of the rectangles waiting to be drawn, and their colours. */
	private float[] box = new float[1024];
	private int[] colour = new int[256];
	private int waiting;

	private static final ArrayDeque<int[]> CLIPS = new ArrayDeque<>();

	private final int width;
	private final int height;
	private final int guiScale;

	// where the origin is, and how much bigger everything is, inside push()
	private float ox;
	private float oy;
	private float scale = 1f;
	private final ArrayDeque<float[]> pushed = new ArrayDeque<>();
	private final boolean whole;
	private boolean texting;
	private boolean depthWas;
	private boolean lightWas;

	public GuiCanvas() {
		this(false);
	}

	/** With `whole`, push() moves whatever the game draws too (until another canvas pops it). */
	public GuiCanvas(boolean whole) {
		int[] s = Compat.scaled();
		this.width = s[0];
		this.height = s[1];
		this.guiScale = s[2];
		this.whole = whole;
	}

	/** Before there's a game to ask. */
	GuiCanvas(int width, int height, int guiScale) {
		this.width = width;
		this.height = height;
		this.guiScale = guiScale;
		this.whole = false;
	}

	@Override
	public int width() {
		return width;
	}

	@Override
	public int height() {
		return height;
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

	// ------------------------------------------------------------------ OpenGL

	private static FloatBuffer corners = floats(4096);
	private static ByteBuffer colours = ByteBuffer.allocateDirect(8192).order(ByteOrder.nativeOrder());

	static FloatBuffer floats(int n) {
		return ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
	}

	/** See-through things are see-through, however faint, and nothing hides anything. */
	private static void begin(boolean textured) {
		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_LIGHTING_BIT);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_ALPHA_TEST);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glDisable(GL11.GL_DEPTH_TEST);
		GL11.glDisable(GL11.GL_FOG);
		GL11.glShadeModel(GL11.GL_FLAT);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		if (textured) GL11.glEnable(GL11.GL_TEXTURE_2D);
		else GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(1f, 1f, 1f, 1f);
	}

	/** From one colour at the top to another at the bottom. */
	static void fade(int x1, int y1, int x2, int y2, int top, int bottom) {
		begin(false);
		GL11.glShadeModel(GL11.GL_SMOOTH);
		GL11.glBegin(GL11.GL_QUADS);
		tint(top);
		GL11.glVertex2f(x2, y1);
		GL11.glVertex2f(x1, y1);
		tint(bottom);
		GL11.glVertex2f(x1, y2);
		GL11.glVertex2f(x2, y2);
		GL11.glEnd();
		GL11.glPopAttrib();
	}

	private static void tint(int argb) {
		GL11.glColor4f((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f);
	}

	/** Draws what's waiting. */
	private void flush() {
		int n = waiting;
		waiting = 0;
		if (n == 0) return;
		synchronized (GuiCanvas.class) { // the loading screen has a thread of its own
			if (corners.capacity() < n * 8) {
				corners = floats(n * 16);
				colours = ByteBuffer.allocateDirect(n * 32).order(ByteOrder.nativeOrder());
			}
			corners.clear();
			colours.clear();
			for (int i = 0; i < n; i++) {
				float x1 = box[i * 4];
				float y1 = box[i * 4 + 1];
				float x2 = box[i * 4 + 2];
				float y2 = box[i * 4 + 3];
				corners.put(x1).put(y2).put(x2).put(y2).put(x2).put(y1).put(x1).put(y1);
				int c = colour[i];
				for (int k = 0; k < 4; k++) colours.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c).put((byte) (c >>> 24));
			}
			corners.flip();
			colours.flip();
			begin(false);
			GL11.glPushClientAttrib(GL11.GL_CLIENT_VERTEX_ARRAY_BIT);
			GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
			GL11.glDisableClientState(GL11.GL_NORMAL_ARRAY);
			GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
			GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
			GL11.glVertexPointer(2, 0, corners);
			GL11.glColorPointer(4, true, 0, colours);
			GL11.glDrawArrays(GL11.GL_QUADS, 0, n * 4);
			GL11.glPopClientAttrib();
			GL11.glPopAttrib();
		}
	}

	/** Draws what's left and puts the game's drawing back the way it was. */
	public void done() {
		flush();
		if (!texting) return;
		texting = false;
		Compat.color(1f, 1f, 1f, 1f);
		Compat.depth(depthWas);
		Compat.lighting(lightWas);
	}

	@Override
	public void text(String s, int x, int y, int argb, boolean shadow) {
		// below 4 alpha the game treats the colour as opaque
		if ((argb >>> 24) < 4 || s.isEmpty()) return;
		FontRenderer font = Minecraft.getMinecraft().fontRenderer;
		if (font == null) return;
		flush();
		// the letters are the game's to draw, so its own idea of what's on has to be right
		if (!texting) {
			texting = true;
			depthWas = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
			lightWas = GL11.glIsEnabled(GL11.GL_LIGHTING);
			Compat.depth(false);
			Compat.lighting(false);
		}
		Compat.blend();
		GL11.glPushMatrix();
		GL11.glTranslatef(ox, oy, 0f);
		GL11.glScalef(scale, scale, 1f);
		//#if MC >= 10800
		font.drawString(s, (float) x, (float) y, argb, shadow);
		//#else
		font.drawString(s, x, y, argb, shadow);
		//#endif
		GL11.glPopMatrix();
	}

	@Override
	public int textWidth(String s) {
		return Minecraft.getMinecraft().fontRenderer.getStringWidth(s);
	}

	@Override
	public void picture(String name, int x, int y, int w, int h) {
		image(CosmeticsDraw.texture(name), x, y, w, h, 0f, 0f, 1f, 1f);
	}

	@Override
	public void image(Object id, int x, int y, int w, int h, float u0, float v0, float u1, float v1) {
		if (id == null || w <= 0 || h <= 0) return;
		flush();
		float x1 = ox + x * scale;
		float y1 = oy + y * scale;
		float x2 = ox + (x + w) * scale;
		float y2 = oy + (y + h) * scale;
		begin(true);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, (Integer) id);
		GL11.glBegin(GL11.GL_QUADS);
		GL11.glTexCoord2f(u0, v1);
		GL11.glVertex2f(x1, y2);
		GL11.glTexCoord2f(u1, v1);
		GL11.glVertex2f(x2, y2);
		GL11.glTexCoord2f(u1, v0);
		GL11.glVertex2f(x2, y1);
		GL11.glTexCoord2f(u0, v0);
		GL11.glVertex2f(x1, y1);
		GL11.glEnd();
		GL11.glPopAttrib();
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

	private void scissor() {
		int[] in = CLIPS.peek();
		if (in == null) {
			GL11.glDisable(GL11.GL_SCISSOR_TEST);
			return;
		}
		int x = in[0] * guiScale;
		int y = Display.getHeight() - in[3] * guiScale;
		GL11.glEnable(GL11.GL_SCISSOR_TEST);
		GL11.glScissor(x, y, Math.max(0, (in[2] - in[0]) * guiScale), Math.max(0, (in[3] - in[1]) * guiScale));
	}

	@Override
	public void push(float x, float y, float s) {
		if (whole) {
			GL11.glPushMatrix();
			GL11.glTranslatef(x, y, 0f);
			GL11.glScalef(s, s, 1f);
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
		GL11.glPopMatrix();
	}
}
