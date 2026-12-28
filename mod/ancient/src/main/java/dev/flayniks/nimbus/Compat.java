package dev.flayniks.nimbus;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
//#if MC >= 10800
import net.minecraft.client.renderer.GlStateManager;
//#endif

/** Small things the versions disagree on. */
public final class Compat {
	private Compat() {
	}

	/** The window in GUI units, and how many pixels one is. */
	public static int[] scaled() {
		Minecraft mc = Minecraft.getMinecraft();
		//#if MC >= 10900
		ScaledResolution r = new ScaledResolution(mc);
		//#else
		ScaledResolution r = resolution(mc);
		//#endif
		return new int[] {r.getScaledWidth(), r.getScaledHeight(), r.getScaleFactor()};
	}

	//#if MC < 10900
	private static java.lang.reflect.Constructor<?> how;

	/** Up to 1.8.9 every other version wanted to be asked differently. */
	private static ScaledResolution resolution(Minecraft mc) {
		try {
			if (how == null) how = ScaledResolution.class.getConstructors()[0];
			Class<?>[] wants = how.getParameterTypes();
			Object first = wants[0] == Minecraft.class ? mc : mc.gameSettings;
			return (ScaledResolution) (wants.length == 1 ? how.newInstance(first) : how.newInstance(first, mc.displayWidth, mc.displayHeight));
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}
	//#endif

	// ------------------------------------------------------------------ switches the game keeps track of itself

	public static void color(float r, float g, float b, float a) {
		//#if MC >= 10800
		GlStateManager.color(r, g, b, a);
		//#else
		GL11.glColor4f(r, g, b, a);
		//#endif
	}

	public static void depth(boolean on) {
		//#if MC >= 10800
		if (on) GlStateManager.enableDepth();
		else GlStateManager.disableDepth();
		//#else
		if (on) GL11.glEnable(GL11.GL_DEPTH_TEST);
		else GL11.glDisable(GL11.GL_DEPTH_TEST);
		//#endif
	}

	public static void lighting(boolean on) {
		//#if MC >= 10800
		if (on) GlStateManager.enableLighting();
		else GlStateManager.disableLighting();
		//#else
		if (on) GL11.glEnable(GL11.GL_LIGHTING);
		else GL11.glDisable(GL11.GL_LIGHTING);
		//#endif
	}

	public static void blend() {
		//#if MC >= 10800
		GlStateManager.enableTexture2D();
		GlStateManager.enableBlend();
		GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
		//#else
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(770, 771);
		//#endif
	}

	// ------------------------------------------------------------------ pictures

	/** A texture of our own, by its number: works before the game has its textures, and on the loading screen's thread. */
	public static Integer makeTexture(byte[] png, boolean smooth) throws IOException {
		BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
		if (img == null) throw new IOException("not a picture");
		int w = img.getWidth();
		int h = img.getHeight();
		int[] argb = img.getRGB(0, 0, w, h, null, 0, w);
		ByteBuffer px = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
		for (int c : argb) px.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c).put((byte) (c >>> 24));
		px.flip();
		return upload(0, w, h, px, smooth);
	}

	private static ByteBuffer sheet;

	/** Puts pixels (red, green, blue, alpha) on a texture, or on a new one for 0. */
	public static int paint(int id, int w, int h, byte[] rgba) {
		int size = w * h * 4;
		// one to use again and again: these are only cleared away with the garbage
		if (sheet == null || sheet.capacity() < size) sheet = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder());
		sheet.clear();
		sheet.put(rgba, 0, size);
		sheet.flip();
		return upload(id, w, h, sheet, true);
	}

	private static int upload(int to, int w, int h, ByteBuffer px, boolean smooth) {
		GL11.glPushAttrib(GL11.GL_TEXTURE_BIT);
		GL11.glPushClientAttrib(GL11.GL_CLIENT_PIXEL_STORE_BIT);
		int id = to == 0 ? GL11.glGenTextures() : to;
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
		GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
		GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
		GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
		GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
		int filter = smooth ? GL11.GL_LINEAR : GL11.GL_NEAREST;
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
		if (to == 0) GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, px);
		else GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, px);
		GL11.glPopClientAttrib();
		GL11.glPopAttrib();
		return id;
	}
}
