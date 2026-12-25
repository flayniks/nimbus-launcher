package dev.flayniks.nimbus;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

/** Draws the cosmetics mesh, in plain OpenGL; lit here, by the game's light and the two lamps in Shade. */
public final class CosmeticsDraw {
	private CosmeticsDraw() {
	}

	private static final Map<String, Object> TEXTURES = new HashMap<>();
	private static Object white;
	private static boolean failed;

	private static FloatBuffer places = GuiCanvas.floats(12288);
	private static FloatBuffer pictures = GuiCanvas.floats(8192);
	private static ByteBuffer colours = ByteBuffer.allocateDirect(16384).order(ByteOrder.nativeOrder());
	private static ShortBuffer lights = ByteBuffer.allocateDirect(16384).order(ByteOrder.nativeOrder()).asShortBuffer();

	private static Object white() throws java.io.IOException {
		if (white == null) {
			try (InputStream in = CosmeticsDraw.class.getResourceAsStream("/assets/nimbus/textures/misc/white.png")) {
				white = Compat.makeTexture(in.readAllBytes(), false);
			}
		}
		return white;
	}

	/** A player model's picture (assets/nimbus/textures/models/<name>.png), loaded once; null if it can't be. */
	public static synchronized Object texture(String name) {
		if (TEXTURES.containsKey(name)) return TEXTURES.get(name);
		Object id = null;
		try (InputStream in = CosmeticsDraw.class.getResourceAsStream("/assets/nimbus/textures/models/" + name + ".png")) {
			// smoothed, so faces stay clean from a distance
			if (in != null) id = Compat.makeTexture(in.readAllBytes(), true);
		} catch (Throwable ignored) {
			// drawn without it
		}
		TEXTURES.put(name, id);
		return id;
	}

	/** Under the camera's own matrix. */
	public static void draw(CosmeticMesh mesh, float pt) {
		if (failed || mesh.isEmpty()) return;
		Minecraft mc = Minecraft.getMinecraft();
		//#if MC >= 10800
		mc.entityRenderer.enableLightmap();
		//#else
		mc.entityRenderer.enableLightmap(pt);
		//#endif
		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_LIGHTING_BIT);
		GL11.glPushClientAttrib(GL11.GL_CLIENT_VERTEX_ARRAY_BIT);
		try {
			GL11.glEnable(GL11.GL_TEXTURE_2D);
			GL11.glEnable(GL11.GL_DEPTH_TEST);
			GL11.glDisable(GL11.GL_LIGHTING);
			GL11.glDisable(GL11.GL_CULL_FACE);
			GL11.glEnable(GL11.GL_ALPHA_TEST);
			GL11.glAlphaFunc(GL11.GL_GREATER, 0.1f);
			GL11.glShadeModel(GL11.GL_SMOOTH);
			for (int b = 0; b < mesh.batches; b++) {
				int n = mesh.count[b];
				if (n == 0) continue;
				Object id = b < 3 ? white() : texture(mesh.tex[b]);
				if (id == null) continue;
				GL11.glBindTexture(GL11.GL_TEXTURE_2D, (Integer) id);
				if (b == CosmeticMesh.SEE || b == CosmeticMesh.GLOW) {
					GL11.glEnable(GL11.GL_BLEND);
					GL11.glBlendFunc(b == CosmeticMesh.SEE ? GL11.GL_SRC_ALPHA : GL11.GL_ONE, b == CosmeticMesh.SEE ? GL11.GL_ONE_MINUS_SRC_ALPHA : GL11.GL_ONE);
				} else GL11.glDisable(GL11.GL_BLEND);
				GL11.glDepthMask(b != CosmeticMesh.GLOW);
				fill(mesh, b, n);
				GL11.glDisableClientState(GL11.GL_NORMAL_ARRAY);
				GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
				GL11.glVertexPointer(3, 0, places);
				GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
				GL11.glColorPointer(4, true, 0, colours);
				GL13.glClientActiveTexture(GL13.GL_TEXTURE1);
				GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
				GL11.glTexCoordPointer(2, 0, lights);
				GL13.glClientActiveTexture(GL13.GL_TEXTURE0);
				GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
				GL11.glTexCoordPointer(2, 0, pictures);
				GL11.glDrawArrays(GL11.GL_QUADS, 0, n);
			}
		} catch (Throwable t) {
			failed = true; // something here doesn't fit: stop trying
			System.err.println("[Nimbus] Cosmetics are off: " + t);
		}
		GL13.glClientActiveTexture(GL13.GL_TEXTURE0);
		GL11.glPopClientAttrib();
		GL11.glPopAttrib();
		//#if MC >= 10800
		mc.entityRenderer.disableLightmap();
		//#else
		mc.entityRenderer.disableLightmap(pt);
		//#endif
	}

	private static void fill(CosmeticMesh mesh, int b, int n) {
		if (colours.capacity() < n * 4) {
			places = GuiCanvas.floats(n * 6);
			pictures = GuiCanvas.floats(n * 4);
			colours = ByteBuffer.allocateDirect(n * 8).order(ByteOrder.nativeOrder());
			lights = ByteBuffer.allocateDirect(n * 8).order(ByteOrder.nativeOrder()).asShortBuffer();
		}
		places.clear();
		pictures.clear();
		colours.clear();
		lights.clear();
		float[] pos = mesh.pos[b];
		float[] uv = mesh.uv[b];
		int[] col = mesh.col[b];
		for (int i = 0; i < n; i++) {
			places.put(pos, i * 6, 3);
			float k = b == CosmeticMesh.GLOW ? 1f : Shade.of(pos[i * 6 + 3], pos[i * 6 + 4], pos[i * 6 + 5]);
			int argb = col[i * 2];
			colours.put((byte) (((argb >> 16) & 255) * k)).put((byte) (((argb >> 8) & 255) * k)).put((byte) ((argb & 255) * k)).put((byte) (argb >>> 24));
			int light = col[i * 2 + 1];
			lights.put((short) light).put((short) (light >> 16));
		}
		pictures.put(uv, 0, n * 2);
		places.flip();
		pictures.flip();
		colours.flip();
		lights.flip();
	}
}
