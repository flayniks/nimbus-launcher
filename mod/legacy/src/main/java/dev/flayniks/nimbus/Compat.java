package dev.flayniks.nimbus;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.entity.Entity;
//#if MC >= 11600
import net.minecraft.network.chat.Component;
//#endif
//#if MC < 11900
import net.minecraft.network.chat.TextComponent;
//#endif
//#if MC >= 11400
import dev.flayniks.nimbus.mixin.WidgetAccess;
import net.minecraft.client.gui.components.Button;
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

/** Small things the game calls differently from version to version, 1.13.2 to 1.19.4. */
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

	//#if MC < 11400
	private static java.lang.reflect.Field height;

	private static java.lang.reflect.Field height() throws ReflectiveOperationException {
		if (height == null) {
			height = AbstractWidget.class.getDeclaredField("field_146121_g");
			height.setAccessible(true);
		}
		return height;
	}
	//#endif

	public static int height(AbstractWidget w) {
		//#if MC >= 11400
		return ((WidgetAccess) w).nimbus$height();
		//#else
		try {
			return height().getInt(w);
		} catch (ReflectiveOperationException e) {
			return 20;
		}
		//#endif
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
		//#if MC >= 11400
		((WidgetAccess) w).nimbus$setHeight(height);
		//#else
		try {
			height().setInt(w, height);
		} catch (ReflectiveOperationException ignored) {
			// as high as it was
		}
		//#endif
	}

	public static Button button(String label, int x, int y, int w, int h, Runnable action) {
		//#if MC >= 11903
		return Button.builder(Component.literal(label), (b) -> action.run()).bounds(x, y, w, h).build();
		//#elif MC >= 11900
		return new Button(x, y, w, h, Component.literal(label), (b) -> action.run());
		//#elif MC >= 11600
		return new Button(x, y, w, h, new TextComponent(label), (b) -> action.run());
		//#elif MC >= 11400
		return new Button(x, y, w, h, label, (b) -> action.run());
		//#else
		return new Button(x, y, w, h, label, action);
		//#endif
	}

	public static EditBox field(String label, int x, int y, int w, int h) {
		//#if MC >= 11900
		return new EditBox(Minecraft.getInstance().font, x, y, w, h, Component.literal(label));
		//#elif MC >= 11600
		return new EditBox(Minecraft.getInstance().font, x, y, w, h, new TextComponent(label));
		//#elif MC >= 11400
		return new EditBox(Minecraft.getInstance().font, x, y, w, h, label);
		//#else
		return new EditBox(0, Minecraft.getInstance().font, x, y, w, h);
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

	/** The pictures of makePicture, by their names. */
	private static final java.util.Map<Object, DynamicTexture> PICTURES = new java.util.HashMap<>();

	/** A texture to put pixels on with paintPicture. */
	public static Object makePicture(int w, int h, String name) {
		DynamicTexture texture = new DynamicTexture(new NativeImage(w, h, false));
		//#if MC >= 11600
		ResourceLocation id = new ResourceLocation("nimbus", name);
		Minecraft.getInstance().getTextureManager().register(id, texture);
		//#else
		ResourceLocation id = Minecraft.getInstance().getTextureManager().register("nimbus/" + name, texture);
		//#endif
		PICTURES.put(id, texture);
		return id;
	}

	public static void paintPicture(Object id, int w, int h, byte[] rgba) throws IOException {
		DynamicTexture texture = PICTURES.get(id);
		NativeImage image = texture == null ? null : texture.getPixels();
		if (image == null) throw new IOException("no such picture");
		int size = w * h * 4;
		if (rgba.length < size || image.getWidth() != w || image.getHeight() != h) throw new IOException("not that size");
		long at = 0;
		try {
			// two numbers in there: where the pixels are, and how much room they take
			for (java.lang.reflect.Field f : NativeImage.class.getDeclaredFields()) {
				if (f.getType() != long.class || java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
				f.setAccessible(true);
				long v = f.getLong(image);
				if (v != size) at = v;
			}
		} catch (ReflectiveOperationException e) {
			throw new IOException("no way to the pixels", e);
		}
		if (at == 0) throw new IOException("the picture is closed");
		org.lwjgl.system.MemoryUtil.memByteBuffer(at, size).put(rgba, 0, size);
		texture.upload(); // leaves it bound, and blocky at other sizes
		texture.setFilter(true, false);
	}

	public static void releaseTexture(Object id) {
		PICTURES.remove(id);
		Minecraft.getInstance().getTextureManager().release((ResourceLocation) id);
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
