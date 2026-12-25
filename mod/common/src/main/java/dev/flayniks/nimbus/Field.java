package dev.flayniks.nimbus;

/** A line to type in. It does its own typing, unless the screen hosting the page puts one of the game's text boxes behind it (a Peer). */
public final class Field {
	/** One of the game's own text boxes. */
	public interface Peer {
		String value();

		void value(String s);

		int cursor();

		boolean focused();

		void focus();
	}

	public final int x;
	public final int y;
	public final int w;
	public final int h;
	public final int max;
	/** For the narrator. */
	public final String name;
	private String value;
	private int cursor;
	private boolean focused;
	private Peer peer;

	Field(String name, String value, int max, int x, int y, int w, int h) {
		this.name = name;
		this.value = value;
		this.cursor = value.length();
		this.max = max;
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
	}

	public void peer(Peer p) {
		peer = p;
		if (focused) p.focus();
	}

	public String value() {
		return peer == null ? value : peer.value();
	}

	public void value(String s) {
		if (peer != null) peer.value(s);
		value = s;
		cursor = s.length();
	}

	int cursor() {
		return Math.max(0, Math.min(value().length(), peer == null ? cursor : peer.cursor()));
	}

	public boolean focused() {
		return peer == null ? focused : peer.focused();
	}

	public void focus(boolean on) {
		focused = on;
		if (on && peer != null) peer.focus();
	}

	/** A typed letter. */
	public boolean type(char ch) {
		if (!focused || ch < 32 || ch == 127 || ch == '\u00a7') return false;
		insert(String.valueOf(ch));
		return true;
	}

	private void insert(String s) {
		StringBuilder clean = new StringBuilder();
		for (char ch : s.toCharArray()) if (ch >= 32 && ch != 127 && ch != '\u00a7' && value.length() + clean.length() < max) clean.append(ch);
		value = value.substring(0, cursor) + clean + value.substring(cursor);
		cursor += clean.length();
	}

	/** An editing key, in GLFW's numbers; `paste` is what's on the clipboard when it's Ctrl+V, else null. */
	public boolean key(int key, String paste) {
		if (!focused) return false;
		if (paste != null) {
			insert(paste);
			return true;
		}
		switch (key) {
			case 259: // backspace
				if (cursor > 0) {
					value = value.substring(0, cursor - 1) + value.substring(cursor);
					cursor--;
				}
				return true;
			case 261: // delete
				if (cursor < value.length()) value = value.substring(0, cursor) + value.substring(cursor + 1);
				return true;
			case 263:
				cursor = Math.max(0, cursor - 1);
				return true;
			case 262:
				cursor = Math.min(value.length(), cursor + 1);
				return true;
			case 268:
				cursor = 0;
				return true;
			case 269:
				cursor = value.length();
				return true;
			default:
				return false;
		}
	}
}
