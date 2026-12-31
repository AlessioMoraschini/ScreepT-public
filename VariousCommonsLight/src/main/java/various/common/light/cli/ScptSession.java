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
package various.common.light.cli;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;

/**
 * The {@code scpt} command for the terminals that ScreepT opens itself: a temporary folder of this run with a launcher that starts
 * the JVM of ScreepT on the class path of ScreepT (so it works with or without {@code scpt} in the system PATH, on any folder
 * the application is installed in). {@code win} holds scpt.cmd (cmd, PowerShell), {@code sh} holds scpt (POSIX shells, Git Bash).
 */
public final class ScptSession {

	private static File sessionDir;

	private ScptSession() {
	}

	/** Folder of this run (created once, removed when ScreepT exits) */
	public static synchronized File dir() throws IOException {
		if (sessionDir != null && sessionDir.isDirectory())
			return sessionDir;
		// a new folder that only this user can write: in a shared temporary folder a known name could be prepared by somebody else
		File dir = Files.createTempDirectory("ScreepT-cli-").toFile();
		File win = new File(dir, "win"), sh = new File(dir, "sh");
		if (!win.isDirectory() && !win.mkdirs() || !sh.isDirectory() && !sh.mkdirs())
			throw new IOException("Cannot create " + dir);
		dir.deleteOnExit();
		win.deleteOnExit();
		sh.deleteOnExit();

		String java = new File(System.getProperty("java.home"), "bin" + File.separator + (File.separatorChar == '\\' ? "java.exe" : "java")).getAbsolutePath();
		String cp = absoluteClassPath();
		String main = Scpt.class.getName();

		File cmd = new File(win, "scpt.cmd");
		String nl = "\r\n";
		String cmdText = "@echo off" + nl
				+ "setlocal" + nl
				+ "set \"SS_OLDCP=\"" + nl
				+ "for /f \"tokens=2 delims=:.\" %%c in ('chcp') do set \"SS_OLDCP=%%c\"" + nl
				+ "chcp 65001 >nul" + nl
				+ "\"" + java + "\" -Dfile.encoding=UTF-8 -XX:+UseParallelGC -XX:TieredStopAtLevel=1 -cp \"" + cp + "\" " + main + " %*" + nl
				+ "set \"SS_RC=%ERRORLEVEL%\"" + nl
				+ "if defined SS_OLDCP chcp %SS_OLDCP% >nul" + nl
				+ "exit /b %SS_RC%" + nl;
		Files.write(cmd.toPath(), cmdText.getBytes(StandardCharsets.UTF_8));
		cmd.deleteOnExit();

		File script = new File(sh, "scpt");
		String shText = "#!/bin/sh\n"
				// Git Bash in a console of Windows (the terminal of ScreepT): without it the accents are printed wrong
				+ "command -v chcp.com >/dev/null 2>&1 && chcp.com 65001 >/dev/null 2>&1\n"
				+ "MSYS2_ARG_CONV_EXCL='*' exec '" + java.replace('\\', '/').replace("'", "'\\''") + "' -Dfile.encoding=UTF-8 -XX:+UseParallelGC -XX:TieredStopAtLevel=1 -cp '"
				+ cp.replace("'", "'\\''") + "' " + main + " \"$@\"\n";
		Files.write(script.toPath(), shText.getBytes(StandardCharsets.UTF_8));
		script.setExecutable(true, false);
		script.deleteOnExit();

		sessionDir = dir;
		return dir;
	}

	/** The folder to put first in the PATH of a terminal: the POSIX one for sh/bash/zsh/Git Bash, the other for cmd and PowerShell */
	public static File binFor(boolean posixShell) throws IOException {
		return new File(dir(), posixShell ? "sh" : "win");
	}

	/** The environment variable PATH (its real name on this OS) with {@link #binFor} in front of the current value */
	public static void putPath(Map<String, String> env, boolean posixShell) throws IOException {
		String pathKey = "PATH";
		for (String key : System.getenv().keySet()) {
			if (key.equalsIgnoreCase("PATH"))
				pathKey = key;
		}
		String path = System.getenv(pathKey);
		String bin = binFor(posixShell).getAbsolutePath();
		// cmd or PowerShell started from Git Bash find their own launcher first (Git Bash never sees scpt.cmd when it looks for scpt)
		if (posixShell && File.separatorChar == '\\')
			bin = binFor(false).getAbsolutePath() + File.pathSeparator + bin;
		env.put(pathKey, bin + (path == null || path.isEmpty() ? "" : File.pathSeparator + path));
	}

	/** The class path of this JVM with absolute entries: the tools run in their own process, from another folder */
	public static String absoluteClassPath() {
		String base = System.getProperty("user.dir");
		StringBuilder sb = new StringBuilder();
		for (String entry : System.getProperty("java.class.path", "").split(File.pathSeparator)) {
			if (entry.trim().isEmpty())
				continue;
			boolean wildcard = entry.endsWith("*");
			String path = wildcard ? entry.substring(0, entry.length() - 1) : entry;
			File f = new File(path.isEmpty() ? "." : path);
			String abs = (f.isAbsolute() ? f : new File(base, f.getPath())).toPath().toAbsolutePath().normalize().toString();
			if (wildcard)
				abs = abs.endsWith(File.separator) ? abs + "*" : abs + File.separator + "*";
			if (sb.length() > 0)
				sb.append(File.pathSeparator);
			sb.append(abs);
		}
		return sb.toString();
	}
}
