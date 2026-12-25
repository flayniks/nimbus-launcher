package dev.flayniks.nimbus;

import dev.flayniks.nimbus.mixin.WidgetAccess;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Shows one of Nimbus' pages as a screen of the game's. The page paints everything; the game's own
 * buttons and text box sit behind it, never drawn, so clicks, Tab, typing and the narrator work the
 * way they do in every other menu.
 */
public abstract class PageHost extends Screen {
	public final Page page;
	private final List<Button> widgets = new ArrayList<>();
	private boolean clicks;
	private boolean wasDown = true; // the click that opened the page may still be held

	protected PageHost(Page page) {
		super(Component.literal(page.title()));
		this.page = page;
		page.screen = this;
		page.rebuild = this::rebuildWidgets;
	}

	@Override
	protected void init() {
		page.layout(width, height);
		widgets.clear();
		for (Btn b : page.buttons) {
			Button w = Button.builder(Component.literal(b.label), (x) -> b.action.run()).bounds(b.x, b.y, b.w, b.h).build();
			place(w, b);
			addWidget(w);
			widgets.add(w);
		}
		Field f = page.field;
		if (f == null) return;
		EditBox box = new EditBox(Minecraft.getInstance().font, f.x, f.y, f.w, f.h, Component.literal(f.name));
		box.setMaxLength(f.max);
		box.setValue(f.value());
		addWidget(box);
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
			}
		});
	}

	/** Puts the game's button where the page's is now (lists scroll). */
	private static void place(Button w, Btn b) {
		int h = b.hitH();
		w.setX(b.x);
		w.setY(b.hitY());
		w.setWidth(b.w);
		((WidgetAccess) w).nimbus$setHeight(h);
		w.active = b.active;
		Compat.show(w, h > 0);
	}

	/** The screen's own mouse event saw a click (the versions where it can be overridden). */
	protected final void pressed(double x, double y) {
		clicks = true;
		page.press(x, y);
	}

	protected final void frame(Canvas c, int mx, int my) {
		boolean down = Compat.mouseHeld();
		if (down && !wasDown && !clicks) page.press(mx, my);
		wasDown = down;
		page.hold(down);
		boolean keys = Minecraft.getInstance().getLastInputType().isKeyboard();
		int n = Math.min(widgets.size(), page.buttons.size());
		for (int i = 0; i < n; i++) page.buttons.get(i).focused = keys && widgets.get(i).isFocused();
		page.paint(c, mx, my);
		n = Math.min(widgets.size(), page.buttons.size());
		for (int i = 0; i < n; i++) place(widgets.get(i), page.buttons.get(i));
	}

	/** The mouse wheel, from the versions' own events. */
	protected final boolean wheel(double notches) {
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

	@Override
	public void onFilesDrop(List<Path> files) {
		page.dropped(files);
	}
}
