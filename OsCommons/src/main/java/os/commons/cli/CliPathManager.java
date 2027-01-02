/**
 *
 * =========================================================================================
 *  Copyright (C) 2019-2026
 *
 *  AM-Design-Development - (Alessio Moraschini)
 * =========================================================================================
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file
 * except in compliance with the License. You may obtain a copy of the License at
 *
 *	 http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the
 * License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language governing permissions
 * and limitations under the License.
 */
package os.commons.cli;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import various.common.light.files.FileWorker;
import various.common.light.cli.Scpt;

/**
 * Puts the {@code scpt} command in the PATH of the user, and takes it out again. No administrator rights, nothing outside the
 * profile of the user:
 * <ul>
 * <li><b>Windows</b>: the user variable {@code SCREEPT_CLI} holds the folder with scpt.bat and the user PATH holds one entry,
 * {@code %SCREEPT_CLI%}: if ScreepT moves, only the variable changes. The raw value of the PATH is read and written back with its
 * type, only our entry is touched, and the previous value is saved in the folder of the user.</li>
 * <li><b>Linux and macOS</b>: a small wrapper {@code ~/.local/bin/scpt} (marked as ours) that starts the script of ScreepT; when
 * {@code ~/.local/bin} is not in the PATH, a marked block is added to the startup file of the shell (zsh, bash, fish or .profile).</li>
 * </ul>
 * The terminals that are already open keep the old PATH: they must be reopened.
 */
public class CliPathManager {

	public enum State {
		NOT_INSTALLED, INSTALLED, OTHER_FOLDER, UNAVAILABLE,
		/** The PATH cannot be read (no PowerShell, blocked registry, company policy): see {@code detail} */
		ERROR
	}

	public enum Outcome {
		INSTALLED, UPDATED, ALREADY_INSTALLED, REMOVED, NOT_INSTALLED, FOREIGN_FILE, UNAVAILABLE, FAILED
	}

	/** State of the command: {@code folder} is where it points now (null when not installed) */
	public static final class Status {
		public final State state;
		public final String folder;
		/** The reason, for ERROR */
		public final String detail;

		Status(State state, String folder) {
			this(state, folder, null);
		}

		Status(State state, String folder, String detail) {
			this.state = state;
			this.folder = folder;
			this.detail = detail;
		}
	}

	/** Result of an action: {@code detail} is the error text or the startup file that was changed */
	public static final class Result {
		public final Outcome outcome;
		public final String detail;

		Result(Outcome outcome, String detail) {
			this.outcome = outcome;
			this.detail = detail;
		}

		public boolean isOk() {
			return outcome != Outcome.FAILED && outcome != Outcome.FOREIGN_FILE && outcome != Outcome.UNAVAILABLE;
		}
	}

	/** The registry of the user on Windows (replaced by a fake in the tests) */
	interface WindowsEnv {
		/** {type, raw value} of the user PATH, or null when there is none; type is REG_SZ or REG_EXPAND_SZ */
		String[] readPath() throws IOException;

		/** Raw value of a user variable, or null */
		String readVar(String name) throws IOException;

		/** Writes the PATH with its type and sets (or, when null, deletes) the variable, then tells the running programs */
		void write(String pathType, String pathValue, String varName, String varValue) throws IOException;
	}

	static final String VAR = "SCREEPT_CLI";
	static final String VAR_REF = "%" + VAR + "%";
	static final String WRAPPER_MARK = "# scpt-wrapper: managed by ScreepT";
	static final String BLOCK_START = "# >>> scpt (ScreepT) >>>";
	static final String BLOCK_END = "# <<< scpt (ScreepT) <<<";

	private final File binDir;
	private final boolean windows;
	private final boolean mac;
	private final WindowsEnv env;
	private final File home;
	private final String shell;
	private final String pathVar;

	/** For the real system: {@code binDir} is the folder of ScreepT with scpt.bat and scpt */
	public CliPathManager(File binDir) {
		this(binDir, isWindows(), isMac(), isWindows() ? new PowerShellEnv() : null, new File(System.getProperty("user.home")), System.getenv("SHELL"),
				System.getenv("PATH"));
	}

	CliPathManager(File binDir, boolean windows, boolean mac, WindowsEnv env, File home, String shell, String pathVar) {
		this.binDir = binDir == null ? null : binDir.getAbsoluteFile();
		this.windows = windows;
		this.mac = mac;
		this.env = env;
		this.home = home;
		this.shell = shell == null ? "" : shell;
		this.pathVar = pathVar == null ? "" : pathVar;
	}

	/** The folder with the launchers of the running ScreepT (next to the folder of the jar), or null when not run from an installation */
	public static File defaultBinDir() {
		try {
			File jar = new File(Scpt.class.getProtectionDomain().getCodeSource().getLocation().toURI());
			File bin = new File(jar.getParentFile().getParentFile(), "bin");
			return new File(bin, windowsLauncher()).isFile() ? bin : null;
		} catch (Exception e) {
			return null;
		}
	}

	private static String windowsLauncher() {
		return isWindows() ? "scpt.bat" : "scpt";
	}

	public static boolean isWindows() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
	}

	public static boolean isMac() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");
	}

	public File getBinDir() {
		return binDir;
	}

	// ====================================================================== STATUS

	public Status status() {
		if (binDir == null || !binDir.isDirectory())
			return new Status(State.UNAVAILABLE, null);
		try {
			return windows ? windowsStatus() : posixStatus();
		} catch (IOException e) {
			return new Status(State.ERROR, null, e.getMessage());
		}
	}

	private Status windowsStatus() throws IOException {
		String[] path = env.readPath();
		String var = env.readVar(VAR);
		boolean ref = false;
		String literal = null;
		if (path != null) {
			for (String entry : split(path[1])) {
				if (entry.equalsIgnoreCase(VAR_REF))
					ref = true;
				else if (sameFolder(entry, binDir.getPath()))
					literal = entry;
			}
		}
		if (ref) {
			if (var == null)
				return new Status(State.OTHER_FOLDER, null);
			return new Status(sameFolder(var, binDir.getPath()) ? State.INSTALLED : State.OTHER_FOLDER, var);
		}
		if (literal != null)
			return new Status(State.INSTALLED, literal);
		return new Status(State.NOT_INSTALLED, null);
	}

	private Status posixStatus() {
		File wrapper = wrapperFile();
		if (!wrapper.isFile())
			return new Status(State.NOT_INSTALLED, null);
		String target = wrapperTarget(wrapper);
		if (target == null)
			return new Status(State.NOT_INSTALLED, null);
		return new Status(sameFolder(target, binDir.getPath()) ? State.INSTALLED : State.OTHER_FOLDER, target);
	}

	// ====================================================================== INSTALL

	public Result install() {
		if (binDir == null || !binDir.isDirectory())
			return new Result(Outcome.UNAVAILABLE, null);
		try {
			return windows ? windowsInstall() : posixInstall();
		} catch (IOException e) {
			return new Result(Outcome.FAILED, e.getMessage());
		}
	}

	private Result windowsInstall() throws IOException {
		Status before = windowsStatus();
		if (before.state == State.INSTALLED)
			return new Result(Outcome.ALREADY_INSTALLED, null);
		String[] path = env.readPath();
		String type = path == null ? "REG_EXPAND_SZ" : path[0];
		String raw = path == null ? "" : path[1];
		saveBackup(raw);
		List<String> entries = split(raw);
		// a literal entry of ours goes away: with REG_EXPAND_SZ the variable is the one source
		entries.removeIf(e -> sameFolder(e, binDir.getPath()));
		// a value without any % cannot change by being expanded: it is safe to make it REG_EXPAND_SZ
		boolean useVar = "REG_EXPAND_SZ".equals(type) || raw.indexOf('%') < 0;
		if (useVar) {
			if (entries.stream().noneMatch(e -> e.equalsIgnoreCase(VAR_REF)))
				entries.add(VAR_REF);
		} else {
			// REG_SZ is not expanded: a stale reference of ours would stay literal, the folder goes in as it is
			entries.removeIf(e -> e.equalsIgnoreCase(VAR_REF));
			entries.add(binDir.getPath());
		}
		env.write(useVar ? "REG_EXPAND_SZ" : type, join(entries), useVar ? VAR : null, useVar ? binDir.getPath() : null);
		return new Result(before.state == State.OTHER_FOLDER ? Outcome.UPDATED : Outcome.INSTALLED, null);
	}

	private Result posixInstall() throws IOException {
		File wrapper = wrapperFile();
		Status before = posixStatus();
		if (wrapper.isFile() && wrapperTarget(wrapper) == null)
			return new Result(Outcome.FOREIGN_FILE, wrapper.getPath());
		if (before.state == State.INSTALLED && pathHasLocalBin())
			return new Result(Outcome.ALREADY_INSTALLED, null);
		File dir = wrapper.getParentFile();
		if (!dir.isDirectory() && !dir.mkdirs())
			throw new IOException("Cannot create " + dir);
		String text = "#!/bin/sh\n" + WRAPPER_MARK + " (Shell window, CLI). Remove it with: scpt path remove\n" + "exec sh '"
				+ new File(binDir, "scpt").getPath().replace("'", "'\\''") + "' \"$@\"\n";
		Files.write(wrapper.toPath(), text.getBytes(StandardCharsets.UTF_8));
		if (!wrapper.setExecutable(true, false))
			throw new IOException("Cannot make " + wrapper + " executable");
		String changed = null;
		if (!pathHasLocalBin())
			changed = addRcBlock();
		return new Result(before.state == State.OTHER_FOLDER ? Outcome.UPDATED : Outcome.INSTALLED, changed);
	}

	// ====================================================================== REMOVE

	public Result uninstall() {
		try {
			return windows ? windowsUninstall() : posixUninstall();
		} catch (IOException e) {
			return new Result(Outcome.FAILED, e.getMessage());
		}
	}

	private Result windowsUninstall() throws IOException {
		String[] path = env.readPath();
		String var = env.readVar(VAR);
		boolean ours = false;
		List<String> entries = path == null ? new ArrayList<String>() : split(path[1]);
		for (int i = entries.size() - 1; i >= 0; i--) {
			String e = entries.get(i);
			if (e.equalsIgnoreCase(VAR_REF) || binDir != null && sameFolder(e, binDir.getPath())) {
				entries.remove(i);
				ours = true;
			}
		}
		if (!ours && var == null)
			return new Result(Outcome.NOT_INSTALLED, null);
		if (path != null)
			saveBackup(path[1]);
		env.write(path == null ? "REG_EXPAND_SZ" : path[0], join(entries), null, null);
		return new Result(Outcome.REMOVED, null);
	}

	private Result posixUninstall() throws IOException {
		File wrapper = wrapperFile();
		boolean did = false;
		if (wrapper.isFile()) {
			if (wrapperTarget(wrapper) == null)
				return new Result(Outcome.FOREIGN_FILE, wrapper.getPath());
			did = wrapper.delete();
		}
		for (File rc : rcCandidates())
			did |= removeRcBlock(rc);
		return new Result(did ? Outcome.REMOVED : Outcome.NOT_INSTALLED, null);
	}

	// ====================================================================== POSIX helpers

	File wrapperFile() {
		return new File(new File(new File(home, ".local"), "bin"), "scpt");
	}

	/** Folder the wrapper starts, or null when the file is not a wrapper of ours */
	String wrapperTarget(File wrapper) {
		try {
			List<String> lines = Files.readAllLines(wrapper.toPath(), StandardCharsets.UTF_8);
			boolean ours = false;
			String target = null;
			for (String line : lines) {
				if (line.startsWith(WRAPPER_MARK))
					ours = true;
				if (line.startsWith("exec sh '")) {
					String t = line.substring("exec sh '".length());
					int end = t.indexOf("' \"$@\"");
					if (end > 0)
						target = new File(t.substring(0, end).replace("'\\''", "'")).getParent();
				}
			}
			return ours ? (target == null ? "" : target) : null;
		} catch (IOException e) {
			return null;
		}
	}

	boolean pathHasLocalBin() {
		File local = wrapperFile().getParentFile();
		for (String entry : pathVar.split(File.pathSeparator)) {
			if (sameFolder(entry.replace("$HOME", home.getPath()).replace("~", home.getPath()), local.getPath()))
				return true;
		}
		return false;
	}

	/** The startup files where the block can be, for the shell of the user and the common ones (to remove it) */
	List<File> rcCandidates() {
		List<File> files = new ArrayList<File>();
		files.add(rcFile());
		for (String name : Arrays.asList(".zshrc", ".bashrc", ".bash_profile", ".profile", ".config/fish/conf.d/scpt.fish")) {
			File f = new File(home, name);
			if (!files.contains(f))
				files.add(f);
		}
		return files;
	}

	/** The startup file of the shell of the user */
	File rcFile() {
		String name = new File(shell).getName();
		if (name.contains("zsh"))
			return new File(home, ".zshrc");
		if (name.contains("fish"))
			return new File(home, ".config/fish/conf.d/scpt.fish");
		if (name.contains("bash"))
			return new File(home, mac ? ".bash_profile" : ".bashrc");
		return new File(home, ".profile");
	}

	private String addRcBlock() throws IOException {
		File rc = rcFile();
		String existing = rc.isFile() ? new String(Files.readAllBytes(rc.toPath()), StandardCharsets.UTF_8) : "";
		if (existing.contains(BLOCK_START))
			return rc.getPath();
		boolean fish = rc.getName().endsWith(".fish");
		String body = fish ? "fish_add_path -g $HOME/.local/bin" : "export PATH=\"$HOME/.local/bin:$PATH\"";
		String block = (existing.isEmpty() || existing.endsWith("\n") ? "" : "\n") + BLOCK_START + "\n" + body + "\n" + BLOCK_END + "\n";
		if (rc.getParentFile() != null && !rc.getParentFile().isDirectory())
			rc.getParentFile().mkdirs();
		FileWorker.saveSafely(rc, out -> out.write((existing + block).getBytes(StandardCharsets.UTF_8)));
		return rc.getPath();
	}

	/** Removes our block (and nothing else) from a file; true if the file changed */
	static boolean removeRcBlock(File rc) throws IOException {
		if (!rc.isFile())
			return false;
		String text = new String(Files.readAllBytes(rc.toPath()), StandardCharsets.UTF_8);
		int start = text.indexOf(BLOCK_START);
		int end = text.indexOf(BLOCK_END);
		if (start < 0 || end < start)
			return false;
		end += BLOCK_END.length();
		if (end < text.length() && text.charAt(end) == '\n')
			end++;
		String rest = text.substring(0, start) + text.substring(end);
		if (rc.getName().endsWith(".fish") && rest.trim().isEmpty())
			return rc.delete();
		FileWorker.saveSafely(rc, out -> out.write(rest.getBytes(StandardCharsets.UTF_8)));
		return true;
	}

	// ====================================================================== common

	static List<String> split(String path) {
		List<String> entries = new ArrayList<String>();
		if (path == null)
			return entries;
		for (String e : path.split(";")) {
			if (!e.trim().isEmpty())
				entries.add(e.trim());
		}
		return entries;
	}

	static String join(List<String> entries) {
		StringBuilder sb = new StringBuilder();
		for (String e : entries)
			sb.append(sb.length() > 0 ? ";" : "").append(e);
		return sb.toString();
	}

	/** Same folder: case-insensitive on Windows paths, slashes and a final separator do not count */
	static boolean sameFolder(String a, String b) {
		return normalize(a).equals(normalize(b));
	}

	private static String normalize(String path) {
		String p = path.trim().replace('\\', '/');
		while (p.length() > 1 && p.endsWith("/"))
			p = p.substring(0, p.length() - 1);
		return p.toLowerCase(Locale.ROOT);
	}

	private void saveBackup(String rawPath) {
		try {
			File backup = new File(home, "ScreepT_user_PATH_backup.txt");
			Files.write(backup.toPath(), rawPath.getBytes(StandardCharsets.UTF_8));
		} catch (IOException e) {
			// the backup is a courtesy: the change is safe anyway (only our entry is touched)
		}
	}

	// ====================================================================== the registry through PowerShell

	/** HKCU\Environment through powershell.exe: values travel as base64, so no code page or quoting can change them */
	static final class PowerShellEnv implements WindowsEnv {

		@Override
		public String[] readPath() throws IOException {
			String script = "$ErrorActionPreference='Stop';$k=[Microsoft.Win32.Registry]::CurrentUser.OpenSubKey('Environment');"
					+ "$v=$k.GetValue('Path',$null,'DoNotExpandEnvironmentNames');"
					+ "if($v -eq $null){'" + ANSWER + NONE + "'}else{$t=$k.GetValueKind('Path').ToString();"
					+ "$t=if($t -eq 'ExpandString'){'REG_EXPAND_SZ'}else{'REG_SZ'};"
					+ "'" + ANSWER + "'+$t+':'+[Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($v))}";
			String out = answer(run(script));
			if (NONE.equals(out))
				return null;
			int colon = out.indexOf(':');
			return new String[] { out.substring(0, colon), decode(out.substring(colon + 1)) };
		}

		@Override
		public String readVar(String name) throws IOException {
			String script = "$ErrorActionPreference='Stop';$k=[Microsoft.Win32.Registry]::CurrentUser.OpenSubKey('Environment');"
					+ "$v=$k.GetValue('" + name + "',$null,'DoNotExpandEnvironmentNames');"
					+ "if($v -eq $null){'" + ANSWER + NONE + "'}else{'" + ANSWER + "'+[Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($v))}";
			String out = answer(run(script));
			return NONE.equals(out) ? null : decode(out);
		}

		private static final String ANSWER = "scpt>", NONE = "NONE";

		/**
		 * What the script answered, without what PowerShell can print around it (progress, warnings). No answer is never "there is no
		 * PATH": the PATH of the user would be written again with our entry only.
		 */
		static String answer(String output) throws IOException {
			for (String line : output.split("\n")) {
				if (line.startsWith(ANSWER))
					return line.substring(ANSWER.length()).trim();
			}
			throw new IOException("PowerShell failed: " + output);
		}

		@Override
		public void write(String pathType, String pathValue, String varName, String varValue) throws IOException {
			StringBuilder s = new StringBuilder("$ErrorActionPreference='Stop';"
					+ "$k=[Microsoft.Win32.Registry]::CurrentUser.OpenSubKey('Environment',$true);");
			s.append("$p=").append(b64(pathValue)).append(";");
			s.append("$k.SetValue('Path',$p,[Microsoft.Win32.RegistryValueKind]::")
					.append("REG_EXPAND_SZ".equals(pathType) ? "ExpandString" : "String").append(");");
			if (varValue != null)
				s.append("$k.SetValue('").append(VAR).append("',").append(b64(varValue)).append(",[Microsoft.Win32.RegistryValueKind]::String);");
			else
				s.append("$k.DeleteValue('").append(VAR).append("',$false);");
			s.append("$k.Close();");
			// a throwaway variable written and removed through .NET makes Windows tell the running programs
			s.append("[Environment]::SetEnvironmentVariable('SCREEPT_CLI_REFRESH','1','User');")
					.append("[Environment]::SetEnvironmentVariable('SCREEPT_CLI_REFRESH',$null,'User')");
			run(s.toString());
		}

		private static String b64(String value) {
			return "[Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('"
					+ java.util.Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8)) + "'))";
		}

		private static String decode(String base64) {
			return new String(java.util.Base64.getDecoder().decode(base64.trim()), StandardCharsets.UTF_8);
		}

		private static String run(String script) throws IOException {
			String encoded = java.util.Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
			ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand", encoded);
			pb.redirectErrorStream(true);
			Process p = pb.start();
			p.getOutputStream().close();
			StringBuilder out = new StringBuilder();
			try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
				String line;
				while ((line = r.readLine()) != null)
					out.append(line.trim()).append('\n');
			}
			try {
				if (!p.waitFor(30, TimeUnit.SECONDS)) {
					p.destroyForcibly();
					throw new IOException("PowerShell did not answer");
				}
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IOException("Interrupted");
			}
			if (p.exitValue() != 0)
				throw new IOException("PowerShell failed: " + out.toString().trim());
			return out.toString().trim();
		}
	}
}
