package dev.flayniks.nimbus;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import dev.flayniks.nimbus.mixin.WidgetAccess;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.entity.Entity;
//#if MC >= 11600
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
//#endif
//#if MC < 11900
import net.minecraft.network.chat.TextComponent;
//#endif
//#if MC >= 11500
import com.mojang.blaze3d.vertex.PoseStack;
//#endif
//#if MC >= 11500
//#if MC < 11903
import com.mojang.math.Matrix4f;
import com.mojang.math.Vector4f;
//#endif
//#endif

/** Small things the game calls differently from version to version, 1.14 to 1.19.4. */
public final class Compat {
	private Compat() {
	}

	public static Window window() {
		//#if MC >= 11500
		return Minecraft.getInstance().getWindow();
		//#else
		return Minecraft.getInstance().window;
		//#endif
	}

	// ------------------------------------------------------------------ widgets

	public static int x(AbstractWidget w) {
		//#if MC >= 11903
		return w.getX();
		//#else
		return w.x;
		//#endif
	}

	public static int y(AbstractWidget w) {
		//#if MC >= 11903
		return w.getY();
		//#else
		return w.y;
		//#endif
	}

	public static int height(AbstractWidget w) {
		return ((WidgetAccess) w).nimbus$height();
	}

	public static void place(AbstractWidget w, int x, int y, int width, int height) {
		//#if MC >= 11903
		w.setX(x);
		w.setY(y);
		//#else
		w.x = x;
		w.y = y;
		//#endif
		w.setWidth(width);
		((WidgetAccess) w).nimbus$setHeight(height);
	}

	public static Button button(String label, int x, int y, int w, int h, Runnable action) {
		//#if MC >= 11903
		return Button.builder(Component.literal(label), (b) -> action.run()).bounds(x, y, w, h).build();
		//#elif MC >= 11900
		return new Button(x, y, w, h, Component.literal(label), (b) -> action.run());
		//#elif MC >= 11600
		return new Button(x, y, w, h, new TextComponent(label), (b) -> action.run());
		//#else
		return new Button(x, y, w, h, label, (b) -> action.run());
		//#endif
	}

	public static EditBox field(String label, int x, int y, int w, int h) {
		//#if MC >= 11900
		return new EditBox(Minecraft.getInstance().font, x, y, w, h, Component.literal(label));
		//#elif MC >= 11600
		return new EditBox(Minecraft.getInstance().font, x, y, w, h, new TextComponent(label));
		//#else
		return new EditBox(Minecraft.getInstance().font, x, y, w, h, label);
		//#endif
	}

	/** Whether the focused button should show it: from 1.19.4 a click focuses it as well, before that only Tab does. */
	public static boolean keyboard() {
		//#if MC >= 11904
		return Minecraft.getInstance().getLastInputType().isKeyboard();
		//#else
		return true;
		//#endif
	}

	// ------------------------------------------------------------------ players

	public static double x(Entity e) {
		//#if MC >= 11500
		return e.getX();
		//#else
		return e.x;
		//#endif
	}

	public static double y(Entity e) {
		//#if MC >= 11500
		return e.getY();
		//#else
		return e.y;
		//#endif
	}

	public static double z(Entity e) {
		//#if MC >= 11500
		return e.getZ();
		//#else
		return e.z;
		//#endif
	}

	// ------------------------------------------------------------------ pictures

	//#if MC < 11700
	private static final java.util.List<DynamicTexture> BARE = new java.util.ArrayList<>();
	//#endif

	/** Turns a PNG into a texture Minecraft can draw; returns its id. */
	public static Object makeTexture(byte[] png, String name) throws IOException {
		NativeImage image = NativeImage.read(new ByteArrayInputStream(png));
		//#if MC < 11700
		if (Minecraft.getInstance().getTextureManager() == null) {
			// Forge loads its mods before there is one (Hooks.forgeLoading): just the number of the picture then
			DynamicTexture bare = new DynamicTexture(image);
			BARE.add(bare);
			return bare.getId();
		}
		//#endif
		//#if MC >= 11600
		ResourceLocation id = new ResourceLocation("nimbus", name);
		Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(image));
		return id;
		//#else
		return Minecraft.getInstance().getTextureManager().register("nimbus/" + name, new DynamicTexture(image));
		//#endif
	}

	//#if MC >= 11500
	/** Where a matrix takes the directions x, y and z, and the origin: twelve numbers. */
	public static float[] columns(PoseStack pose) {
		float[] out = new float[12];
		//#if MC >= 11903
		org.joml.Matrix4f m = pose.last().pose();
		org.joml.Vector4f v = new org.joml.Vector4f();
		//#else
		Matrix4f m = pose.last().pose();
		Vector4f v = new Vector4f();
		//#endif
		for (int i = 0; i < 4; i++) {
			v.set(i == 0 ? 1f : 0f, i == 1 ? 1f : 0f, i == 2 ? 1f : 0f, i == 3 ? 1f : 0f);
			//#if MC >= 11903
			m.transform(v);
			//#else
			v.transform(m);
			//#endif
			out[i * 3] = v.x();
			out[i * 3 + 1] = v.y();
			out[i * 3 + 2] = v.z();
		}
		return out;
	}
	//#endif
}
