package dev.flayniks.nimbus;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
//#if MC >= 11500
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;
//#endif

/** The system's "open file" window, through the tinyfd library from 1.15. */
final class FilePicker {
	private FilePicker() {
	}

	private static String ask(String title, String kind, boolean several) throws java.io.IOException {
		//#if MC >= 11500
		try (MemoryStack stack = MemoryStack.stackPush()) {
			PointerBuffer filters = stack.mallocPointer(1);
			filters.put(stack.UTF8("*.png"));
			filters.flip();
			return TinyFileDialogs.tinyfd_openFileDialog(title, null, filters, kind, several);
		}
		//#else
		return AskFile.png(title, several);
		//#endif
	}

	/** One picture; gives null when cancelled. */
	static void one(Consumer<String> done) {
		String path = null;
		try {
			path = ask("Choose a background picture", "PNG pictures", false);
		} catch (Throwable ignored) {
			// no dialog on this system
		}
		done.accept(path);
	}

	static void many(Consumer<List<Path>> chosen, Runnable fallback) {
		boolean mac = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");
		Runnable job = () -> {
			List<Path> out = new ArrayList<>();
			boolean failed = false;
			try {
				String res = ask("Add skins to your Nimbus wardrobe", "PNG skin files", true);
				if (res != null) for (String p : res.split("\\|")) if (!p.trim().isEmpty()) out.add(Paths.get(p));
			} catch (Throwable e) {
				failed = true;
			}
			boolean fail = failed;
			Minecraft.getInstance().execute(() -> {
				chosen.accept(out);
				if (fail) fallback.run();
			});
		};
		// macOS only allows dialogs from the main thread; elsewhere keep the game running meanwhile
		if (mac) {
			job.run();
			return;
		}
		Thread t = new Thread(job, "Nimbus file picker");
		t.setDaemon(true);
		t.start();
	}
}
