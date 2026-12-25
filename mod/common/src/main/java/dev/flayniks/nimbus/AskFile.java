package dev.flayniks.nimbus;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The system's "open file" window for the versions whose own libraries can't show one: asked for through what each
 * system brings (PowerShell, osascript, zenity or kdialog).
 */
public final class AskFile {
	private AskFile() {
	}

	/** Waits for an answer: the PNGs picked, with | between them, or null. Throws where there's nothing to ask with. */
	public static String png(String title, boolean several) throws IOException {
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		if (os.contains("win")) {
			return run(Arrays.asList("powershell", "-NoProfile", "-STA", "-Command",
				"[Console]::OutputEncoding=[Text.Encoding]::UTF8;Add-Type -AssemblyName System.Windows.Forms;$d=New-Object Windows.Forms.OpenFileDialog;$d.Title='" + title
					+ "';$d.Filter='PNG pictures|*.png';$d.Multiselect=$" + several + ";$f=New-Object Windows.Forms.Form;$f.TopMost=$true;if($d.ShowDialog($f) -eq 'OK'){[Console]::Write($d.FileNames -join '|')}"));
		}
		if (os.contains("mac")) {
			String pick = "choose file with prompt \"" + title + "\" of type {\"png\", \"public.png\"}" + (several ? " with multiple selections allowed" : "");
			return run(Arrays.asList("osascript", "-e", "set fs to " + (several ? pick : "{" + pick + "}"), "-e", "set out to \"\"", "-e",
				"repeat with f in fs\nset out to out & POSIX path of f & \"|\"\nend repeat", "-e", "out"));
		}
		try {
			return run(several ? Arrays.asList("zenity", "--file-selection", "--multiple", "--separator=|", "--title=" + title, "--file-filter=*.png")
				: Arrays.asList("zenity", "--file-selection", "--title=" + title, "--file-filter=*.png"));
		} catch (IOException noZenity) {
			String out = run(several ? Arrays.asList("kdialog", "--title", title, "--multiple", "--separate-output", "--getopenfilename", ".", "*.png")
				: Arrays.asList("kdialog", "--title", title, "--getopenfilename", ".", "*.png"));
			return out == null ? null : out.replace('\n', '|');
		}
	}

	private static String run(List<String> command) throws IOException {
		Process p = new ProcessBuilder(command).redirectErrorStream(false).start();
		p.getOutputStream().close();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (InputStream in = p.getInputStream()) {
			byte[] buf = new byte[4096];
			for (int n; (n = in.read(buf)) > 0;) out.write(buf, 0, n);
		}
		String s = new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8).trim();
		while (s.endsWith("|")) s = s.substring(0, s.length() - 1);
		return s.isEmpty() ? null : s;
	}
}
