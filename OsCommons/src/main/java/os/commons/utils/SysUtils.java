/**
 *
 * =========================================================================================
 *  Copyright (C) 2019-2020
 *
 *  AM-Design-Development - (Alessio Moraschini)
 * =========================================================================================
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file
 * except in compliance with the License. You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the
 * License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language governing permissions
 * and limitations under the License.
 */
package os.commons.utils;

import java.awt.Desktop;
import java.io.BufferedReader;
import java.io.File;
import java.io.FilenameFilter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.apache.commons.io.FileUtils;
import org.apache.commons.io.FilenameUtils;

import os.commons.om.OSinfo;
import os.commons.utils.linux.LinuxFindJvmVersions;
import various.common.light.gui.GuiUtils;
import various.common.light.utility.log.SafeLogger;
import various.common.light.utility.string.StringWorker;

/**
 * Operating system helpers: autostart links, Java and shell command lines, browsers, processes and Java homes.
 * The methods taking an {@link OSinfo} build the text of a command for that OS without running anything.
 */
public class SysUtils {

	static SafeLogger logger = new SafeLogger(SysUtils.class);

	public static final OSinfo OS_INFO_LAZY = new OSinfo();

	public static final String WIN_AUTOSTART_PATH = "C:/ProgramData/Microsoft/Windows/Start Menu/Programs/StartUp";
	public static final String UNIX_AUTOSTART_PATH = "/etc/init.d";

	public static final String winPath32 = "C:/Program Files (x86)/";
	public static final String winPath64 = "C:/Program Files/";

	public static final String winJavaExecutable = "java.exe";

	private static final String LINK_EXTENSION = ".lnk";

	public static OSinfo retrieveOS() {
		return new OSinfo();
	}

	public static OSinfo getOsInfoLazy() {
		return OS_INFO_LAZY;
	}

	// ------------------------------------------------------------------------------------ autostart

	/** @return element 0: output of the OS command, element 1: its error message (empty when it worked) */
	public static String[] addToAutostart(File executable) throws IOException {
		return addToAutostart(executable, "");
	}

	/** @return element 0: output of the OS command, element 1: its error message (empty when it worked) */
	public static String[] addToAutostart(File executable, String version) throws IOException {
		return createShortcut(executable, autostartLink(OS_INFO_LAZY, executable, version));
	}

	public static boolean removeFromAutostart(File executable) throws IOException {
		return removeFromAutostart(executable, "");
	}

	public static boolean removeFromAutostart(File executable, String version) throws IOException {
		return FileUtils.deleteQuietly(autostartLink(OS_INFO_LAZY, executable, version));
	}

	public static boolean isPresentInAutostart(File executable) {
		return isPresentInAutostart(executable, "");
	}

	public static boolean isPresentInAutostart(File executable, String version) {
		return autostartLink(OS_INFO_LAZY, executable, version).exists();
	}

	static File autostartDir(OSinfo os) {
		return new File(os.isWindows() ? WIN_AUTOSTART_PATH : UNIX_AUTOSTART_PATH);
	}

	static File autostartLink(OSinfo os, File executable, String version) {
		return new File(autostartDir(os), getVersionedFileName(executable, version, LINK_EXTENSION));
	}

	/** "ScreepT.exe" + "0.9.91" + ".lnk" = "ScreepT_0.9.91.lnk"; a blank or null version adds nothing */
	public static String getVersionedFileName(File executable, String version, String extension) {
		String versionStr = StringWorker.trimToEmpty(version);
		return FilenameUtils.removeExtension(executable.getName())
				+ (versionStr.isEmpty() ? "" : "_" + versionStr)
				+ StringWorker.trimToEmpty(extension);
	}

	public static void viewAutostartFolder(boolean openInShell) {
		File folder = autostartDir(OS_INFO_LAZY);
		if (openInShell) {
			cdIntoCommandLine(folder);
		} else {
			GuiUtils.openInFileSystem(folder);
		}
	}

	/** @return element 0: output of the OS command, element 1: its error message (empty when it worked) */
	public static String[] createShortcut(File target, File shortcutDestination) throws IOException {
		logger.info("Creating a shortcut on " + OS_INFO_LAZY.getOsName() + " " + OS_INFO_LAZY.getOsArch() + ": " + target + " -> " + shortcutDestination);
		return execNlogProcessOutput(Runtime.getRuntime().exec(shortcutCommand(OS_INFO_LAZY, target, shortcutDestination)));
	}

	/** One element for each argument: a single line would be cut at the spaces of the paths (and "ln" would keep the quotes in the name) */
	static String[] shortcutCommand(OSinfo os, File target, File link) throws IOException {
		String targetPath = target.getCanonicalPath();
		String linkPath = link.getCanonicalPath();
		return os.isWindows() ? new String[] { "cmd", "/c", "mklink", "\"" + linkPath + "\"", "\"" + targetPath + "\"" }
				: new String[] { "ln", "-s", targetPath, linkPath };
	}

	// ------------------------------------------------------------------------------------ java command lines

	/** Command starting a jar with the given files as arguments (filteredArgsFiles can be null); the other params must not be null */
	public static String startJarCommand(String jvmArgs, String jarPath, File[] filteredArgsFiles, boolean viewShell) {
		return startJarCommand(OS_INFO_LAZY, jvmArgs, jarPath, filteredArgsFiles, viewShell);
	}

	static String startJarCommand(OSinfo os, String jvmArgs, String jarPath, File[] filteredArgsFiles, boolean viewShell) {
		return javaCommand(os, viewShell, jarPath) + jvmArgs + " -jar " + jarPath + fileArguments(os, filteredArgsFiles);
	}

	/**
	 * Command starting a main class (full package and class name, Ex. java.lang.String) with the given files as arguments
	 * (filteredArgsFiles can be null); the other params must not be null
	 */
	public static String startClassCommand(String jvmArgs, String classPath, String mainClass, File[] filteredArgsFiles, boolean viewShell) {
		return startClassCommand(OS_INFO_LAZY, jvmArgs, classPath, mainClass, filteredArgsFiles, viewShell);
	}

	static String startClassCommand(OSinfo os, String jvmArgs, String classPath, String mainClass, File[] filteredArgsFiles, boolean viewShell) {
		return javaCommand(os, viewShell, mainClass) + jvmArgs + " -cp " + classPath + " " + mainClass + fileArguments(os, filteredArgsFiles);
	}

	private static String fileArguments(OSinfo os, File[] files) {
		StringBuilder builder = new StringBuilder();
		if (files != null) {
			for (File file : files) {
				builder.append(' ').append(quoteFileArgument(file.getAbsolutePath(), os.isWindows()));
			}
		}
		return builder.toString();
	}

	/**
	 * A file name as an argument of the generated start script. In a Unix shell double quotes still run "$(...)" and backticks, so
	 * a file with a crafted name could execute commands: single quotes take everything as it is.
	 */
	public static String quoteFileArgument(String path, boolean windows) {
		return windows ? "\"" + path.replace("%", "%%") + "\"" : "'" + path.replace("'", "'\\''") + "'";
	}

	public static String getJavaCommand(boolean viewShell, String shellTitle) {
		return javaCommand(OS_INFO_LAZY, viewShell, shellTitle);
	}

	/** "javaw" (no console window) exists only on Windows */
	static String javaCommand(OSinfo os, boolean viewShell, String shellTitle) {
		if (os.isWindows() && !viewShell) {
			return "start \"" + (shellTitle == null ? "" : shellTitle) + "\" \"javaw\" ";
		}
		return "java ";
	}

	// ------------------------------------------------------------------------------------ java homes

	public static File getCurrentJavaHome() {
		return new File(System.getProperty("java.home"));
	}

	/**
	 * According to given OS, search for installed JVM paths
	 * @return the list of JVMs home directory (EX. "jdk1.8.0_201"), the local "jre" folder first, the running one always present
	 */
	public static ArrayList<String> findJvmVersionsInstalled(OSinfo OS) {
		ArrayList<String> foundJVMS = new ArrayList<String>();

		if (OS.isLinux()) {
			try {
				foundJVMS.addAll(LinuxFindJvmVersions.CommandLineJavaAlternativesPaths());
			} catch (IOException e) {
				logger.error("Cannot retrieve linux java versions", e);
			}
		} else if (OS.isWindows()) {
			for (String javaRoot : findWindowsProgramPath("java")) {
				foundJVMS.addAll(getAllJavaWinVersionFromRoot(javaRoot));
			}
			for (String openJdkRoot : findWindowsProgramPathByNamePart("openjdk")) {
				foundJVMS.addAll(getAllDirsWithJavaExeInside(openJdkRoot, winJavaExecutable));
			}
		} // macOS: everything comes from JvmLocator

		// MULTI-PLATFORM extra locations: local "jre" folder (first), JAVA_HOME, PATH, other vendors and version managers
		String localJre = new File(JvmLocator.LOCAL_JRE_DIR).getAbsolutePath();
		for (String extraHome : JvmLocator.findExtraJvmHomes(OS)) {
			if (!containsSameHome(foundJVMS, extraHome)) {
				foundJVMS.add(extraHome.startsWith(localJre) ? 0 : foundJVMS.size(), extraHome);
			}
		}

		String current = getCurrentJavaHome().getAbsolutePath();
		logger.info("Current jvm is : " + current);
		if (!containsSameHome(foundJVMS, current) && !containsSameHome(foundJVMS, new File(current).getParentFile().getAbsolutePath())) {
			foundJVMS.add(current);
			logger.info(current + " not found in previously retrieved list -> added to JVM list");
		}

		return foundJVMS;
	}

	static boolean containsSameHome(List<String> homes, String candidate) {
		try {
			File canonicalCandidate = new File(candidate).getCanonicalFile();
			for (String home : homes) {
				if (new File(home).getCanonicalFile().equals(canonicalCandidate)) {
					return true;
				}
			}
		} catch (IOException e) {
			return homes.contains(candidate);
		}
		return false;
	}

	public static String getCurrentJVMversion() {
		return System.getProperty("java.version");
	}

	/**
	 * Version of the Java whose bin folder is given, from the JAVA_VERSION line of its release file (or the Linux package folder name)
	 * @throws IOException if no version can be found
	 */
	public static String getJavaVersionFromBin(String javaBinDirPath) throws IOException {
		File home = new File(javaBinDirPath).getAbsoluteFile().getParentFile();
		String declared = JvmLocator.versionOfHome(home);
		if (declared.isEmpty()) {
			throw new IOException("No Java version declared in " + new File(home, "release"));
		}
		return declared;
	}

	public static String getCurrentSystemEncoding() {
		return System.getProperty("file.encoding");
	}

	/** @return the max memory usable by Java software in MB */
	public static int getMaxMemoryAdmitted() {
		return is64arch() ? 4092 : 2048;
	}

	/** @return true if the current architecture is 64 bits */
	public static boolean is64arch() {
		return is64arch(System.getProperty("os.arch"));
	}

	static boolean is64arch(String arch) {
		return arch != null && arch.contains("64");
	}

	public static int findIf32or64() {
		return is64arch() ? 64 : 32;
	}

	public static String getShellOsBased() {
		return OS_INFO_LAZY.isWindows() ? "cmd" : "bash";
	}

	// ------------------------------------------------------------------------------------ browsers

	public static boolean openUrlWithSpecificBrowser(String URL, Browser targetBrowser) throws IOException, InterruptedException {
		try {
			return hasOpened(OS_INFO_LAZY, Runtime.getRuntime().exec(browserCommand(OS_INFO_LAZY, targetBrowser, URL)));
		} catch (Exception e) {
			return false;
		}
	}

	/** On macOS "open" always starts, and only its exit code (at once) tells that the browser is not there: elsewhere the process can be the browser itself */
	static boolean hasOpened(OSinfo os, Process started) throws InterruptedException {
		return !os.isMac() || !started.waitFor(5, java.util.concurrent.TimeUnit.SECONDS) || started.exitValue() == 0;
	}

	static String browserCommand(OSinfo os, Browser browser, String url) {
		if (os.isWindows()) {
			return "cmd /c " + browser.launchName(os) + "\"" + oneWord(url) + "\"";
		}
		return " " + browser.launchName(os) + oneWord(url);
	}

	/** Spaces and quotes as an address writes them: as they are they would end the address, and what follows would be read as a command */
	static String oneWord(String url) {
		return url.trim().replaceAll("\\s", "%20").replace("\"", "%22");
	}

	public static void openUrlInBrowserOrdered(String URL) {
		for (Browser browser : Browser.defaultBrowserOrder) {
			boolean opened = false;
			try {
				opened = openUrlWithSpecificBrowser(URL, browser);
			} catch (Exception e) {
				logger.warn("Cannot open " + URL + " with browser: " + browser, e);
			}
			if (opened) {
				logger.info(URL + " opened with " + browser);
				return;
			}
		}

		openUrlInBrowser(URL);
		logger.info(URL + " opened with system default bind application.");
	}

	/** Opens the URL with the desktop default browser, or with the native command of the OS when there is no desktop support */
	public static boolean openUrlInBrowser(String URL) {
		if (!Desktop.isDesktopSupported()) {
			return openUrlInBrowserNative(URL);
		}
		try {
			Desktop.getDesktop().browse(new URI(URL));
			return true;
		} catch (Exception e) {
			logger.error("Error opening multiplatform browser.\n\n", e);
			// on Linux the desktop support can be there without the one for the browser
			return OS_INFO_LAZY.isLinux() && openUrlInBrowserNative(URL);
		}
	}

	public static boolean openUrlInBrowserNative(String URL) {
		String command = nativeOpenCommand(retrieveOS(), URL);
		if (command == null) {
			return false;
		}
		try {
			Runtime.getRuntime().exec(command);
			return true;
		} catch (IOException e) {
			logger.error("Error opening URL with native command: " + command + "\n\n", e);
			return false;
		}
	}

	/** @return the native command opening the URL with the default application, null on an unknown OS */
	static String nativeOpenCommand(OSinfo os, String url) {
		if (os.isLinux()) {
			return "xdg-open " + oneWord(url);
		} else if (os.isMac()) {
			return "open " + oneWord(url);
		} else if (os.isWindows()) {
			return "rundll32 url.dll,FileProtocolHandler " + oneWord(url);
		}
		return null;
	}

	public enum Browser {
		CHROME("Google Chrome", "start chrome ", "google-chrome ", "open -b com.google.Chrome "),
		FIREFOX("Mozilla Firefox", "start firefox ", "firefox ", "open -a firefox "),
		SAFARI("Safari", "start safari ", "safari ", "open -a safari "),
		EDGE("Microsoft Edge", "start microsoft-edge ", "microsoft-edge ", "open -b com.microsoft.edgemac "),
		IE("Internet Explorer", "start iexplore ", "iexplore ", "open -a iexplore "),
		OPERA("Opera", "start opera ", "opera ", "open -a opera ");

		public static final Browser[] defaultBrowserOrder = new Browser[] {Browser.CHROME, Browser.FIREFOX, Browser.IE};

		public final String browserName;
		public final String winProgamName;
		public final String bashProgamName;
		public final String macProgamName;

		private Browser(String browserName, String winOsSwName, String bashOsSwName, String macProgamName) {
			this.browserName = browserName;
			this.winProgamName = winOsSwName;
			this.bashProgamName = bashOsSwName;
			this.macProgamName = macProgamName;
		}

		public String getOsLaunchSwName() {
			return launchName(OS_INFO_LAZY);
		}

		String launchName(OSinfo os) {
			return os.isWindows() ? winProgamName : os.isMac() ? macProgamName : bashProgamName;
		}
	}

	// ------------------------------------------------------------------------------------ processes

	public static Process launchCommand(String command) throws IOException {
		return new ProcessBuilder(shellCommand(OS_INFO_LAZY, command)).start();
	}

	static List<String> shellCommand(OSinfo os, String command) {
		List<String> commands = new ArrayList<>();
		if (os.isWindows()) {
			commands.add("cmd.exe");
			commands.add("/C");
		} else {
			// without a shell the whole line would be taken as the name of a program
			commands.add("sh");
			commands.add("-c");
		}
		commands.add(command);
		return commands;
	}

	/** Runs a .bat (in its own console window, minimized if asked) or a shell script (output in "script.out"); null if it cannot start */
	/**
	 * Encoding cmd.exe reads batch files with. A "chcp 65001" inside the batch is no alternative: after it cmd loses its place in a
	 * file with accents and runs pieces of commands.
	 */
	public static String consoleEncoding() {
		try {
			Process chcp = new ProcessBuilder("cmd", "/c", "chcp").redirectErrorStream(true).start();
			String page = readProcessOutput(chcp.getInputStream()).replaceAll("\\D+", "");
			String name = "65001".equals(page) ? "UTF-8" : "Cp" + page;
			if (java.nio.charset.Charset.isSupported(name)) {
				return name;
			}
		} catch (Exception e) {
			logger.warn("Cannot know the encoding of the console", e);
		}
		return System.getProperty("file.encoding");
	}

	public static Process launchBatchOrBash(String batchOrBashPath, boolean minimizedShell) {
		logger.info("Launching " + batchOrBashPath + " on " + OS_INFO_LAZY.getOsName() + " " + OS_INFO_LAZY.getOsArch());
		File script = new File(batchOrBashPath).getAbsoluteFile();
		script.setExecutable(true);
		try {
			if (OS_INFO_LAZY.isWindows()) {
				File here = new File("").getAbsoluteFile();
				if (minimizedShell && here.equals(script.getParentFile()) && script.getName().matches("[\\w.]+")) {
					// no console at all: nothing blinks on the taskbar and one shell less has to start
					ProcessBuilder hidden = new ProcessBuilder("cmd.exe", "/c", ".\\" + script.getName());
					hidden.redirectErrorStream(true);
					hidden.redirectOutput(new File("NUL"));
					return hidden.start();
				}
				return Runtime.getRuntime().exec(windowsStartCommand(batchOrBashPath, minimizedShell));
			}
			// no pipe towards this process: it can exit before the application, and a full pipe would block it.
			// No command line splitting either, so folders with spaces work. The output stays in a file.
			ProcessBuilder builder = new ProcessBuilder(script.getPath());
			builder.redirectErrorStream(true);
			builder.redirectOutput(new File(script.getPath() + ".out"));
			logger.info("Starting " + script + ", output in " + script.getName() + ".out");
			try {
				return builder.start();
			} catch (IOException e) {
				if (!script.isFile()) {
					throw e;
				}
				// no program can run from this drive (mounted "noexec", as some USB sticks): the shell only has to read it
				logger.warn("Cannot run the script directly, trying through the shell", e);
				return builder.command("bash", script.getPath()).start();
			}
		} catch (Exception e) {
			logger.error(" !!! Error launching generated commands file !!!\n\n", e);
			return null;
		}
	}

	static String windowsStartCommand(String batchPath, boolean minimized) {
		return "cmd /c start " + (minimized ? "/min " : "") + "\"\" \"" + batchPath + "\"";
	}

	/** Starts the executable with administrator rights: UAC prompt on Windows, "sudo -A" elsewhere */
	public static Process launchExeAsAdmin(String exePath, String exeLaunchCommand, String... args) throws IOException, InterruptedException {
		new File(exePath).setExecutable(true);
		return Runtime.getRuntime().exec(adminCommand(OS_INFO_LAZY, exeLaunchCommand, args));
	}

	static String adminCommand(OSinfo os, String exeLaunchCommand, String... args) {
		StringBuilder params = new StringBuilder();
		if (os.isWindows()) {
			if (args != null) {
				params.append(" -ArgumentList ");
				for (int i = 0; i < args.length; i++) {
					params.append(i > 0 ? "," : "").append('\'').append(args[i]).append('\'');
				}
			}
			return "powershell.exe Start-Process '" + exeLaunchCommand + "' " + params + " -verb RunAs";
		}
		if (args != null) {
			for (String arg : args) {
				params.append(' ').append(arg);
			}
		}
		return "sudo -A " + exeLaunchCommand + params;
	}

	/** Runs the script directly (no console window of its own); null if it cannot start */
	public static Process launchBatchOrBashSimple(String batchOrBashPath) {
		logger.info("Launching " + batchOrBashPath + " on " + OS_INFO_LAZY.getOsName() + " " + OS_INFO_LAZY.getOsArch());
		new File(batchOrBashPath).setExecutable(true);
		try {
			if (!new File(batchOrBashPath).isFile()) { // elsewhere "sh" starts anyway, and only then complains
				throw new java.io.FileNotFoundException(batchOrBashPath);
			}
			// the full path: without a folder Linux and macOS look for the script in the PATH only
			String script = new File(batchOrBashPath).getAbsolutePath();
			return (OS_INFO_LAZY.isWindows() ? new ProcessBuilder(script) : new ProcessBuilder("sh", script)).start();
		} catch (Exception e) {
			logger.error(" !!! Error launching generated commands file !!!\n\n", e);
			return null;
		}
	}

	/** Whole text of the stream, every line ended by the system line separator; closes the stream */
	public static String readProcessOutput(InputStream inputStream) {
		StringBuilder builder = new StringBuilder();
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream))) {
			String line;
			while ((line = reader.readLine()) != null) {
				builder.append(line).append(System.lineSeparator());
			}
		} catch (IOException e) {
			logger.error("Error reading process output:\n\n", e);
		}
		return builder.toString();
	}

	/** @return {"Process output: " + standard output, trimmed error output} */
	public static String[] execNlogProcessOutput(Process process) {
		String output = readProcessOutput(process.getInputStream());
		logger.info(output);
		String errorString = StringWorker.trimToEmpty(readProcessOutput(process.getErrorStream()));
		if (!errorString.isEmpty()) {
			logger.error(errorString);
		}
		return new String[] {"Process output: " + output, errorString};
	}

	/** Opens a console in the directory (or in the folder of the file); false if it does not exist or the console cannot start */
	public static boolean cdIntoCommandLine(File directory) {
		if (directory == null || !directory.exists()) {
			return false;
		}
		File folder = directory.isDirectory() ? directory : directory.getParentFile();
		try {
			if (retrieveOS().isWindows()) {
				String cmd = windowsShell();
				new ProcessBuilder(cmd, "/c", "start", cmd, "/k", "dir", "/p").directory(folder).start();
				return true;
			}
			return openTerminal(folder);
		} catch (IOException e) {
			logger.error("", e);
			return false;
		}
	}

	/** Full path of cmd.exe: by name, "start" would run a file called cmd.exe found in the folder that is being opened */
	static String windowsShell() {
		String root = System.getenv("SystemRoot");
		File cmd = new File(root == null ? "C:\\Windows" : root, "System32\\cmd.exe");
		return cmd.isFile() ? cmd.getPath() : "cmd.exe";
	}

	/** Opens the terminal of the system in the folder; false when none can be started */
	public static boolean openTerminal(File folder) {
		for (String[] command : terminalCommands(OS_INFO_LAZY, folder)) {
			try {
				new ProcessBuilder(command).directory(folder).start();
				return true;
			} catch (IOException e) {
				logger.warn("Cannot start " + command[0] + ": " + e.getMessage());
			}
		}
		return false;
	}

	static String[][] terminalCommands(OSinfo os, File folder) {
		if (os.isWindows()) {
			return new String[][] { { windowsShell(), "/c", "start", windowsShell() } };
		}
		return os.isMac() ? new String[][] { { "open", "-a", "Terminal", folder.getAbsolutePath() } }
				: new String[][] { { "x-terminal-emulator" }, { "gnome-terminal" }, { "konsole" }, { "xfce4-terminal" }, { "xterm" } };
	}

	// ------------------------------------------------------------------------------------ files

	/** First file (not folder) with that name in the tree, depth first; the name is trimmed. Null if none */
	public static File findFileInsideRoot(File parentDirectory, String fileToFind, boolean caseSensitive) {
		if (fileToFind == null) {
			return null;
		}
		File[] files = parentDirectory.listFiles();
		if (files == null) {
			return null;
		}
		String wanted = fileToFind.trim();
		for (File file : files) {
			if (file.isFile()) {
				if (caseSensitive ? file.getName().equals(wanted) : file.getName().equalsIgnoreCase(wanted)) {
					return file;
				}
			} else {
				// a sub-folder without the file must not end the search: the next siblings are still to be visited
				File inside = findFileInsideRoot(file, fileToFind, caseSensitive);
				if (inside != null) {
					return inside;
				}
			}
		}
		return null;
	}

	/** The folders "C:/Program Files/programName" and "C:/Program Files (x86)/programName" that exist, 64 bit first */
	public static ArrayList<String> findWindowsProgramPath(String programName) {
		ArrayList<String> foundList = new ArrayList<String>();
		if (programName == null) {
			return foundList;
		}
		for (String root : new String[] {winPath64, winPath32}) {
			File program = new File(root, programName);
			if (program.exists()) {
				foundList.add(program.getAbsolutePath());
			}
		}
		return foundList;
	}

	/** The entries of the program folders (64 bit first) whose name contains the text, ignoring case */
	public static List<String> findWindowsProgramPathByNamePart(String programNamePart) {
		return childrenContaining(programNamePart, new File(winPath64), new File(winPath32));
	}

	static List<String> childrenContaining(String namePart, File... roots) {
		List<String> found = new ArrayList<String>();
		if (namePart == null) {
			return found;
		}
		String part = namePart.toLowerCase(Locale.ROOT);
		for (File root : roots) {
			File[] children = root.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).contains(part));
			for (File child : children == null ? new File[0] : children) {
				found.add(child.getAbsolutePath());
			}
		}
		return found;
	}

	/** The entries of root having a file named fileToFind (case sensitive) somewhere inside */
	public static ArrayList<String> getAllDirsWithJavaExeInside(String root, String fileToFind) {
		ArrayList<String> found = new ArrayList<String>();
		File[] children = new File(root).listFiles();
		for (File child : children == null ? new File[0] : children) {
			if (findFileInsideRoot(child, fileToFind, true) != null) {
				found.add(child.getAbsolutePath());
			}
		}
		return found;
	}

	/** The folders of root whose name contains jdk or jre (any case) and that have bin/java.exe */
	public static ArrayList<String> getAllJavaWinVersionFromRoot(String root) {
		ArrayList<String> found = new ArrayList<String>();
		FilenameFilter javaFolder = (dir, name) -> {
			String lower = name.toLowerCase(Locale.ROOT);
			return (lower.contains("jdk") || lower.contains("jre")) && new File(dir, name + "/bin/" + winJavaExecutable).isFile();
		};
		String[] names = new File(root).list(javaFolder);
		for (String name : names == null ? new String[0] : names) {
			found.add(root + File.separator + name);
		}
		return found;
	}

	// ------------------------------------------------------------------------------------ registry commands (Windows)

	/** [REG ADD "HKEY_CLASSES_ROOT\*\shell\Open_with_ScreepT" /v "icon" /t REG_SZ /d "C:\...\ScreepT.exe" /f] */
	public static String getRegistryAddString(String path, String key, String val) {
		return "REG ADD \"" + path + "\" /v \"" + key + "\" /t REG_SZ /d \"" + val + "\" /f";
	}

	/** [REG ADD "HKEY_CLASSES_ROOT\*\shell\Open_with_ScreepT\command" /t REG_SZ /d "\"C:\...\ScreepT.exe\" \"%1\"" /f] */
	public static String getRegistryAddStringVal(String path, String val, String param) {
		return "REG ADD \"" + path + "\" /t REG_SZ /d \"\\\"" + val + "\\\" \\\"" + param + "\\\"\" /f";
	}

	/** [REG DELETE "path" /f] */
	public static String getPathRemoveString(String path) {
		return "REG DELETE \"" + path + "\" /f";
	}
}
