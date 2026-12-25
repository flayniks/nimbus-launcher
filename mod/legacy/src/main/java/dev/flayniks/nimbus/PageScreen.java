package dev.flayniks.nimbus;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
//#if MC >= 11400
import net.minecraft.client.gui.components.Button;
//#endif
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
//#if MC >= 11600
import com.mojang.blaze3d.vertex.PoseStack;
//#endif
//#if MC >= 11900
import net.minecraft.network.chat.Component;
//#elif MC >= 11400
import net.minecraft.network.chat.TextComponent;
//#endif

/**
 * Shows one of Nimbus' pages as a screen of the game's. The page paints everything; the game's own
 * buttons and text box sit behind it, never drawn, so clicks, Tab, typing and the narrator work the
 * way they do in every other menu.
 */
public final class PageScreen extends Screen {
	public final Page page;
	private final List<Button> widgets = new ArrayList<>();

	public PageScreen(Page page) {
		//#if MC >= 11900
		super(Component.literal(page.title()));
		//#elif MC >= 11400
		super(new TextComponent(page.title()));
		//#endif
		this.page = page;
		page.screen = this;
		page.rebuild = () -> init(Minecraft.getInstance(), width, height);
	}

	@Override
	protected void init() {
		page.layout(width, height);
		widgets.clear();
		for (Btn b : page.buttons) {
			Button w = Compat.button(b.label, b.x, b.y, b.w, b.h, () -> b.action.run());
			place(w, b);
			Hooks.addQuietly(this, w);
			widgets.add(w);
		}
		Field f = page.field;
		if (f == null) return;
		EditBox box = Compat.field(f.name, f.x, f.y, f.w, f.h);
		box.setMaxLength(f.max);
		box.setValue(f.value());
		Hooks.addQuietly(this, box);
		f.peer(new Field.Peer() {
			@Override
			public String value() {
				return box.getValue();
			}

			@Override
			public void value(String s) {
				box.setValue(s);
			}

			@Override
			public int cursor() {
				return box.getCursorPosition();
			}

			@Override
			public boolean focused() {
				return box.isFocused();
			}

			@Override
			public void focus() {
				setFocused(box);
				//#if MC >= 11904
				box.setFocused(true);
				//#else
				box.setFocus(true);
				//#endif
			}
		});
	}

	/** Puts the game's button where the page's is now (lists scroll). */
	private static void place(Button w, Btn b) {
		int h = b.hitH();
		Compat.place(w, b.x, b.hitY(), b.w, h);
		w.active = b.active;
		w.visible = h > 0;
	}

	@Override
	//#if MC >= 11600
	public void render(PoseStack pose, int mx, int my, float partialTick) {
	//#else
	public void render(int mx, int my, float partialTick) {
	//#endif
		page.hold(Hooks.leftHeld());
		boolean keys = Compat.keyboard();
		int n = Math.min(widgets.size(), page.buttons.size());
		for (int i = 0; i < n; i++) page.buttons.get(i).focused = keys && widgets.get(i).isFocused();
		GuiCanvas c = new GuiCanvas();
		page.paint(c, mx, my);
		c.done();
		n = Math.min(widgets.size(), page.buttons.size());
		for (int i = 0; i < n; i++) place(widgets.get(i), page.buttons.get(i));
	}

	@Override
	public boolean mouseClicked(double x, double y, int button) {
		if (button == 0) page.press(x, y);
		return super.mouseClicked(x, y, button);
	}

	@Override
	//#if MC >= 11400
	public boolean mouseScrolled(double x, double y, double notches) {
	//#else
	public boolean mouseScrolled(double notches) {
	//#endif
		page.scrolled(notches);
		return true;
	}

	@Override
	public void onClose() {
		page.close();
	}

	@Override
	public void removed() {
		page.removed();
	}

	@Override
	public boolean isPauseScreen() {
		return page.pauses();
	}

	//#if MC >= 11600
	@Override
	public void onFilesDrop(List<Path> files) {
		page.dropped(files);
	}
	//#endif
}
