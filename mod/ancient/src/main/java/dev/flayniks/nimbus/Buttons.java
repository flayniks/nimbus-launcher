package dev.flayniks.nimbus;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

/** Where the buttons on one of the game's screens are; it keeps the list of them to itself. */
final class Buttons {
	private Buttons() {
	}

	private static Field list;
	private static Field height;

	private static Field open(Class<?> c, String name) throws NoSuchFieldException {
		Field f = c.getDeclaredField(name);
		f.setAccessible(true);
		return f;
	}

	/** {x, y, width, height} of every one that's showing. */
	static List<int[]> of(GuiScreen s) {
		List<int[]> out = new ArrayList<>();
		try {
			if (list == null) {
				list = open(GuiScreen.class, "field_146292_n");
				height = open(GuiButton.class, "field_146121_g");
			}
			for (Object o : (List<?>) list.get(s)) {
				GuiButton b = (GuiButton) o;
				if (b.visible) out.add(new int[] {b.x, b.y, b.getButtonWidth(), height.getInt(b)});
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			// as if there were none
		}
		return out;
	}
}
