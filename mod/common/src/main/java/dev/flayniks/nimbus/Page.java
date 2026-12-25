package dev.flayniks.nimbus;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * One of Nimbus' own menus. It lays out its buttons and paints everything itself; a screen of the
 * game's (made by Game.host) shows it, and passes on clicks, typing and the mouse wheel.
 */
public abstract class Page {
	/** The screen to go back to. */
	public final Object parent;
	/** The game's screen this is shown on. */
	public Object screen;
	/** Lays the page out again, through the screen (so its widgets are made again too). */
	public Runnable rebuild = () -> { };

	public int width;
	public int height;
	public final List<Btn> buttons = new ArrayList<>();
	public Field field;

	protected final long openedAt = System.nanoTime();

	// the mouse, kept up to date by the screen
	private boolean held;
	private boolean clicked;
	private int clickX;
	private int clickY;

	protected Page(Object parent) {
		this.parent = parent;
	}

	public abstract String title();

	protected abstract void init();

	/** The whole frame. */
	public abstract void paint(Canvas c, int mx, int my);

	public final void layout(int w, int h) {
		width = w;
		height = h;
		buttons.clear();
		field = null;
		init();
	}

	public void close() {
		Game.it().show(parent);
	}

	/** Whether singleplayer stands still behind it. */
	public boolean pauses() {
		return true;
	}

	/** It's gone from the screen. */
	public void removed() {
	}

	/** Files dropped on the window. */
	public void dropped(List<Path> files) {
	}

	/** The mouse wheel, in notches (up is positive). */
	public void scrolled(double notches) {
	}

	/** A mouse button going down on the page. */
	public final void press(double x, double y) {
		clicked = true;
		clickX = (int) x;
		clickY = (int) y;
		held = true;
	}

	public final void hold(boolean down) {
		held = down;
	}

	/** Whether the left button is held. */
	protected final boolean held() {
		return held;
	}

	/** Where a click landed since the last time this was asked, or null. */
	protected final int[] click() {
		if (!clicked) return null;
		clicked = false;
		return new int[] {clickX, clickY};
	}

	protected final Btn add(String label, int x, int y, int w, int h, Runnable action) {
		Btn b = new Btn(label, x, y, w, h, action);
		buttons.add(b);
		return b;
	}

	private boolean refocus;

	/** Lays the page out again and, once the click that asked for it is over, puts the cursor back in the field. */
	protected final void refresh() {
		rebuild.run();
		refocus = true;
	}

	/** Call at the start of a frame, on pages with a field. */
	protected final void keepFocus() {
		if (refocus && field != null) field.focus(true);
		refocus = false;
	}

	protected final long age() {
		return (System.nanoTime() - openedAt) / 1_000_000L;
	}
}
