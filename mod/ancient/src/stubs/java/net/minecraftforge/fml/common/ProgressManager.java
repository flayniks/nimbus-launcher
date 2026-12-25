package net.minecraftforge.fml.common;

import java.util.Iterator;

/** Only here to compile against; Forge brings the real one. Not in the jar. */
public class ProgressManager {
	public static Iterator<ProgressBar> barIterator() {
		throw new UnsupportedOperationException();
	}

	public static class ProgressBar {
		public int getSteps() {
			throw new UnsupportedOperationException();
		}

		public int getStep() {
			throw new UnsupportedOperationException();
		}
	}
}
