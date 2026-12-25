package dev.flayniks.nimbus;

/** A button on a page: where it is, what it says and what it does. The page paints it; the screen that hosts the page brings the clicks. */
public final class Btn {
	public int x;
	public int y;
	public int w;
	public int h;
	/** For the narrator, and what most buttons show. */
	public String label;
	public boolean active = true;
	public boolean visible = true;
	/** Reached with Tab. */
	public boolean focused;
	public final Runnable action;
	/** What it is to its page. */
	String kind = "";
	int index;
	Object data;
	/** In a list that scrolls: where it would be unscrolled, and the part of the page the list shows. */
	boolean scrolls;
	int baseY;
	private int top = Integer.MIN_VALUE;
	private int bottom = Integer.MAX_VALUE;

	Btn(String label, int x, int y, int w, int h, Runnable action) {
		this.label = label;
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
		this.baseY = y;
		this.action = action;
	}

	void window(int top, int bottom) {
		this.top = top;
		this.bottom = bottom;
	}

	/** The part that can be clicked (a list may hide some of it): from here... */
	public int hitY() {
		return Math.max(y, top);
	}

	/** ...this high, 0 when it's out of sight. */
	public int hitH() {
		return visible ? Math.max(0, Math.min(y + h, bottom) - hitY()) : 0;
	}

	public boolean over(int mx, int my) {
		return mx >= x && mx < x + w && my >= hitY() && my < hitY() + hitH();
	}

	boolean hot(int mx, int my) {
		return active && visible && (focused || over(mx, my));
	}

	Btn kind(String kind) {
		this.kind = kind;
		return this;
	}

	Btn kind(String kind, int index, Object data) {
		this.kind = kind;
		this.index = index;
		this.data = data;
		return this;
	}

	Btn on(boolean active) {
		this.active = active;
		return this;
	}
}
