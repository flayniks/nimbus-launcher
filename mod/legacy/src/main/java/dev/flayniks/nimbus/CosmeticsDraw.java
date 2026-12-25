package dev.flayniks.nimbus;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
//#if MC >= 11500
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
//#else
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
//#endif

/** Hands the cosmetics mesh to Minecraft: through its render types from 1.15, by hand before that. */
public final class CosmeticsDraw {
	private CosmeticsDraw() {
	}

	private static final Map<String, Object> TEXTURES = new HashMap<>();
	private static ResourceLocation white;
	private static boolean failed;

	private static ResourceLocation white() throws java.io.IOException {
		if (white == null) {
			try (InputStream in = CosmeticsDraw.class.getResourceAsStream("/assets/nimbus/textures/misc/white.png")) {
				white = (ResourceLocation) Compat.makeTexture(in.readAllBytes(), "cosmetics_white");
			}
		}
		return white;
	}

	/** A player model's picture (assets/nimbus/textures/models/<name>.png), loaded once; null if it can't be. */
	public static synchronized Object texture(String name) {
		if (TEXTURES.containsKey(name)) return TEXTURES.get(name);
		Object id = null;
		try (InputStream in = CosmeticsDraw.class.getResourceAsStream("/assets/nimbus/textures/models/" + name + ".png")) {
			if (in != null) {
				id = Compat.makeTexture(in.readAllBytes(), "models/" + name);
				// smoothed, so faces stay clean from a distance
				//#if MC >= 11500
				Minecraft.getInstance().getTextureManager().getTexture((ResourceLocation) id).setFilter(true, false);
				//#else
				Minecraft.getInstance().getTextureManager().bind((ResourceLocation) id);
				((net.minecraft.client.renderer.texture.AbstractTexture) Minecraft.getInstance().getTextureManager().getTexture((ResourceLocation) id)).setFilter(true, false);
				//#endif
			}
		} catch (Throwable ignored) {
			// drawn without it
		}
		TEXTURES.put(name, id);
		return id;
	}

	//#if MC >= 11500
	private static final int OVERLAY = 10 << 16; // OverlayTexture.NO_OVERLAY

	/** Straight into the frame's buffers. */
	public static void draw(PoseStack pose, MultiBufferSource buffers, CosmeticMesh mesh) {
		if (failed || mesh.isEmpty()) return;
		try {
			// where the matrix takes the three directions and the origin: enough to move every point by hand
			float[] m = Compat.columns(pose);
			for (int b = 0; b < mesh.batches; b++) {
				if (mesh.count[b] == 0) continue;
				Object id = b < 3 ? white() : texture(mesh.tex[b]);
				if (id == null) continue;
				ResourceLocation tex = (ResourceLocation) id;
				RenderType type = b == CosmeticMesh.SEE ? RenderType.entityTranslucent(tex) : b == CosmeticMesh.GLOW ? RenderType.eyes(tex) : RenderType.entityCutoutNoCull(tex);
				emit(buffers.getBuffer(type), m, mesh.pos[b], mesh.uv[b], mesh.col[b], mesh.count[b]);
			}
		} catch (Throwable t) {
			failed = true; // something here doesn't fit: stop trying
		}
	}

	private static void emit(VertexConsumer vc, float[] m, float[] pos, float[] uv, int[] col, int n) {
		for (int i = 0; i < n; i++) {
			float x = pos[i * 6];
			float y = pos[i * 6 + 1];
			float z = pos[i * 6 + 2];
			float nx = pos[i * 6 + 3];
			float ny = pos[i * 6 + 4];
			float nz = pos[i * 6 + 5];
			int argb = col[i * 2];
			vc.vertex(m[0] * x + m[3] * y + m[6] * z + m[9], m[1] * x + m[4] * y + m[7] * z + m[10], m[2] * x + m[5] * y + m[8] * z + m[11],
				((argb >> 16) & 255) / 255f, ((argb >> 8) & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f, uv[i * 2], uv[i * 2 + 1], OVERLAY, col[i * 2 + 1],
				m[0] * nx + m[3] * ny + m[6] * nz, m[1] * nx + m[4] * ny + m[7] * nz, m[2] * nx + m[5] * ny + m[8] * nz);
		}
	}
	//#else

	/** Under the camera's own matrix; lit here, as the plain vertex format has no normals. */
	public static void draw(CosmeticMesh mesh) {
		if (failed || mesh.isEmpty()) return;
		Minecraft mc = Minecraft.getInstance();
		GlStateManager.disableLighting();
		GlStateManager.disableCull();
		GlStateManager.enableAlphaTest();
		GlStateManager.disableBlend(); // the game leaves the one for breaking blocks on
		GlStateManager.color4f(1f, 1f, 1f, 1f);
		mc.gameRenderer.turnOnLightLayer();
		try {
			for (int b = 0; b < mesh.batches; b++) {
				int n = mesh.count[b];
				if (n == 0) continue;
				Object id = b < 3 ? white() : texture(mesh.tex[b]);
				if (id == null) continue;
				mc.getTextureManager().bind((ResourceLocation) id);
				if (b == CosmeticMesh.SEE || b == CosmeticMesh.GLOW) {
					GlStateManager.enableBlend();
					GlStateManager.blendFuncSeparate(b == CosmeticMesh.SEE ? 770 : 1, b == CosmeticMesh.SEE ? 771 : 1, 1, 0);
					GlStateManager.depthMask(b == CosmeticMesh.SEE);
				}
				float[] pos = mesh.pos[b];
				float[] uv = mesh.uv[b];
				int[] col = mesh.col[b];
				Tesselator t = Tesselator.getInstance();
				BufferBuilder q = t.getBuilder();
				q.begin(7, DefaultVertexFormat.BLOCK);
				for (int i = 0; i < n; i++) {
					int argb = col[i * 2];
					int light = col[i * 2 + 1];
					float k = b == CosmeticMesh.GLOW ? 1f : Shade.of(pos[i * 6 + 3], pos[i * 6 + 4], pos[i * 6 + 5]);
					q.vertex(pos[i * 6], pos[i * 6 + 1], pos[i * 6 + 2])
						.color((int) (((argb >> 16) & 255) * k), (int) (((argb >> 8) & 255) * k), (int) ((argb & 255) * k), argb >>> 24)
						.uv(uv[i * 2], uv[i * 2 + 1]).uv2(light >> 16 & 65535, light & 65535).endVertex();
				}
				t.end();
				GlStateManager.disableBlend();
				GlStateManager.depthMask(true);
			}
		} catch (Throwable t) {
			failed = true;
		}
		mc.gameRenderer.turnOffLightLayer();
		GlStateManager.blendFuncSeparate(770, 771, 1, 0);
		GlStateManager.enableCull();
		GlStateManager.enableLighting();
	}
	//#endif
}
