package dev.flayniks.nimbus;

import org.lwjgl.input.Keyboard;

/** The newer versions' key numbers (GLFW's, which Nimbus uses everywhere) to these versions' and back. */
final class Keys {
	private Keys() {
	}

	private static final int[][] SAME = {
		{Game.KEY_C, Keyboard.KEY_C}, {Game.KEY_Y, Keyboard.KEY_Y}, {Game.KEY_N, Keyboard.KEY_N}, {Game.KEY_G, Keyboard.KEY_G},
		{Game.KEY_F8, Keyboard.KEY_F8}, {Game.KEY_ENTER, Keyboard.KEY_RETURN}, {Game.KEY_KEYPAD_ENTER, Keyboard.KEY_NUMPADENTER},
		{Game.KEY_RIGHT_SHIFT, Keyboard.KEY_RSHIFT}, {Game.KEY_SPACE, Keyboard.KEY_SPACE},
		{259, Keyboard.KEY_BACK}, {261, Keyboard.KEY_DELETE}, {263, Keyboard.KEY_LEFT}, {262, Keyboard.KEY_RIGHT}, {268, Keyboard.KEY_HOME}, {269, Keyboard.KEY_END},
	};

	static int old(int glfw) {
		for (int[] k : SAME) if (k[0] == glfw) return k[1];
		return Keyboard.KEY_NONE;
	}

	static int glfw(int old) {
		for (int[] k : SAME) if (k[1] == old) return k[0];
		return -1;
	}
}
