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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import os.commons.om.OSinfo;
import os.commons.utils.SysUtils.Browser;

public class SysUtilsTest {

	private static final OSinfo WIN = new OSinfo("Windows 11", "amd64", "10.0");
	private static final OSinfo LINUX = new OSinfo("Linux", "amd64", "6.1");
	private static final OSinfo MAC = new OSinfo("Mac OS X", "aarch64", "14");
	private static final OSinfo OTHER = new OSinfo("SunOS", "sparc", "5");

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private static boolean windows() {
		return System.getProperty("os.name").toLowerCase().contains("win");
	}

	private File file(File parent, String path) throws IOException {
		File f = new File(parent, path);
		f.getParentFile().mkdirs();
		assertTrue(f.createNewFile());
		return f;
	}

	// ------------------------------------------------------------------ OS and JVM

	@Test
	public void theRunningOsIsSharedAndAgreesWithTheJvm() {
		assertSame(SysUtils.OS_INFO_LAZY, SysUtils.getOsInfoLazy());
		assertEquals(windows(), SysUtils.retrieveOS().isWindows());
		assertEquals(SysUtils.OS_INFO_LAZY.isWindows() ? "cmd" : "bash", SysUtils.getShellOsBased());
		assertEquals(System.getProperty("java.version"), SysUtils.getCurrentJVMversion());
		assertEquals(System.getProperty("file.encoding"), SysUtils.getCurrentSystemEncoding());
		assertEquals(new File(System.getProperty("java.home")), SysUtils.getCurrentJavaHome());
	}

	@Test
	public void architectureIs64OnlyWhenTheNameSaysSo() {
		assertTrue(SysUtils.is64arch("amd64"));
		assertTrue(SysUtils.is64arch("x86_64"));
		assertTrue(SysUtils.is64arch("aarch64"));
		assertFalse(SysUtils.is64arch("x86"));
		assertFalse(SysUtils.is64arch("i386"));
		assertFalse(SysUtils.is64arch(""));
		assertFalse(SysUtils.is64arch(null));
		assertEquals(SysUtils.is64arch(System.getProperty("os.arch")), SysUtils.is64arch());
		assertEquals(SysUtils.is64arch() ? 64 : 32, SysUtils.findIf32or64());
		assertEquals(SysUtils.is64arch() ? 4092 : 2048, SysUtils.getMaxMemoryAdmitted());
	}

	// ------------------------------------------------------------------ autostart

	@Test
	public void versionedNamesIgnoreBlankVersionsAndKeepTheExtension() {
		File exe = new File("C:/apps/ScreepT.exe");
		assertEquals("ScreepT_0.9.91.lnk", SysUtils.getVersionedFileName(exe, "0.9.91", ".lnk"));
		assertEquals("ScreepT_0.9.91.lnk", SysUtils.getVersionedFileName(exe, "  0.9.91 ", ".lnk"));
		assertEquals("ScreepT.lnk", SysUtils.getVersionedFileName(exe, "", ".lnk"));
		assertEquals("a blank version adds no separator", "ScreepT.lnk", SysUtils.getVersionedFileName(exe, "   ", ".lnk"));
		assertEquals("ScreepT.lnk", SysUtils.getVersionedFileName(exe, null, ".lnk"));
		assertEquals("ScreepT_2.desktop", SysUtils.getVersionedFileName(exe, "2", ".desktop"));
		assertEquals("ScreepT_2", SysUtils.getVersionedFileName(exe, "2", null));
		assertEquals("only the last extension goes", "my.tool_2.lnk", SysUtils.getVersionedFileName(new File("/x/my.tool.jar"), "2", ".lnk"));
		assertEquals("noext_1.lnk", SysUtils.getVersionedFileName(new File("noext"), "1", ".lnk"));
	}

	@Test
	public void autostartLinksLiveInTheFolderOfTheOs() {
		File exe = new File("ScreepT.exe");
		assertEquals(new File(SysUtils.WIN_AUTOSTART_PATH), SysUtils.autostartDir(WIN));
		assertEquals(new File(SysUtils.UNIX_AUTOSTART_PATH), SysUtils.autostartDir(LINUX));
		assertEquals(new File(SysUtils.UNIX_AUTOSTART_PATH), SysUtils.autostartDir(MAC));
		assertEquals(new File(SysUtils.WIN_AUTOSTART_PATH, "ScreepT_1.0.lnk"), SysUtils.autostartLink(WIN, exe, "1.0"));
		assertEquals(new File(SysUtils.UNIX_AUTOSTART_PATH, "ScreepT.lnk"), SysUtils.autostartLink(LINUX, exe, ""));
	}

	@Test
	public void anApplicationNeverRegisteredIsNotInAutostartAndRemovingItDoesNothing() throws IOException {
		File exe = new File("NoSuchApp-" + System.nanoTime() + ".exe");
		assertFalse(SysUtils.isPresentInAutostart(exe));
		assertFalse(SysUtils.isPresentInAutostart(exe, "9.9"));
		assertFalse(SysUtils.removeFromAutostart(exe));
		assertFalse(SysUtils.removeFromAutostart(exe, "9.9"));
	}

	@Test
	public void shortcutCommandsUseMklinkOnWindowsAndLnElsewhere() throws IOException {
		File target = new File(tmp.getRoot(), "app.exe");
		File link = new File(tmp.getRoot(), "app.lnk");
		String t = target.getCanonicalPath();
		String l = link.getCanonicalPath();
		assertArrayEquals(new String[] {"cmd", "/c", "mklink", "\"" + l + "\"", "\"" + t + "\""}, SysUtils.shortcutCommand(WIN, target, link));
		assertArrayEquals(new String[] {"ln", "-s", t, l}, SysUtils.shortcutCommand(LINUX, target, link));
	}

	@Test
	public void creatingAShortcutReturnsTheOutputAndTheError() throws IOException {
		File target = file(tmp.getRoot(), "target.txt");
		String[] result = SysUtils.createShortcut(target, new File(tmp.getRoot(), "link.lnk"));
		assertEquals(2, result.length);
		assertTrue(result[0], result[0].startsWith("Process output: "));
		assertEquals(result[1], result[1].trim());
	}

	// ------------------------------------------------------------------ java command lines

	@Test
	public void javaCommandUsesJavawOnlyOnWindowsWithoutShell() {
		assertEquals("java ", SysUtils.javaCommand(WIN, true, "anything"));
		assertEquals("start \"My App\" \"javaw\" ", SysUtils.javaCommand(WIN, false, "My App"));
		assertEquals("start \"\" \"javaw\" ", SysUtils.javaCommand(WIN, false, null));
		assertEquals("java ", SysUtils.javaCommand(LINUX, false, "x"));
		assertEquals("java ", SysUtils.javaCommand(LINUX, true, "x"));
		assertEquals("java ", SysUtils.javaCommand(MAC, false, null));
		assertEquals(SysUtils.javaCommand(SysUtils.OS_INFO_LAZY, false, "t"), SysUtils.getJavaCommand(false, "t"));
	}

	@Test
	public void jarCommandCarriesArgumentsJarAndQuotedFilesInOrder() throws IOException {
		File a = file(tmp.getRoot(), "my file.txt");
		File b = file(tmp.getRoot(), "other.txt");
		String cmd = SysUtils.startJarCommand(WIN, "-Xmx1536m", "ScreepT.jar", new File[] {a, b}, true);
		assertEquals("java -Xmx1536m -jar ScreepT.jar \"" + a.getAbsolutePath() + "\" \"" + b.getAbsolutePath() + "\"", cmd);
		assertEquals("java -X -jar s.jar", SysUtils.startJarCommand(WIN, "-X", "s.jar", null, true));
		assertEquals("java -X -jar s.jar", SysUtils.startJarCommand(WIN, "-X", "s.jar", new File[0], true));
		assertEquals("start \"s.jar\" \"javaw\" -X -jar s.jar", SysUtils.startJarCommand(WIN, "-X", "s.jar", null, false));
		assertEquals("java -X -jar s.jar '" + a.getAbsolutePath() + "'", SysUtils.startJarCommand(LINUX, "-X", "s.jar", new File[] {a}, false));
		assertEquals(SysUtils.startJarCommand(SysUtils.OS_INFO_LAZY, "-X", "s.jar", new File[] {a}, true),
				SysUtils.startJarCommand("-X", "s.jar", new File[] {a}, true));
	}

	@Test
	public void classCommandPutsTheClassPathBeforeTheMainClass() throws IOException {
		File f = file(tmp.getRoot(), "arg.txt");
		assertEquals("java -Xms64m -cp lib/* pkg.Main \"" + f.getAbsolutePath() + "\"",
				SysUtils.startClassCommand(WIN, "-Xms64m", "lib/*", "pkg.Main", new File[] {f}, true));
		assertEquals("start \"pkg.Main\" \"javaw\" -X -cp a.jar pkg.Main", SysUtils.startClassCommand(WIN, "-X", "a.jar", "pkg.Main", null, false));
		assertEquals("java -X -cp a.jar pkg.Main", SysUtils.startClassCommand(LINUX, "-X", "a.jar", "pkg.Main", new File[0], false));
		assertEquals(SysUtils.startClassCommand(SysUtils.OS_INFO_LAZY, "-X", "a", "M", null, true), SysUtils.startClassCommand("-X", "a", "M", null, true));
	}

	@Test
	public void unixFileArgumentsCannotRunCommands() {
		assertEquals("\"C:\\a b\\c.txt\"", SysUtils.quoteFileArgument("C:\\a b\\c.txt", true));
		assertEquals("in a batch file a single % disappears", "\"C:\\100%% a.txt\"", SysUtils.quoteFileArgument("C:\\100% a.txt", true));
		assertEquals("'/tmp/a b'", SysUtils.quoteFileArgument("/tmp/a b", false));
		assertEquals("'/tmp/$(rm -rf ~)`x`'", SysUtils.quoteFileArgument("/tmp/$(rm -rf ~)`x`", false));
		assertEquals("'/tmp/it'\\''s'", SysUtils.quoteFileArgument("/tmp/it's", false));
		assertEquals("''", SysUtils.quoteFileArgument("", false));
	}

	// ------------------------------------------------------------------ java homes

	@Test
	public void theRunningJavaIsAlwaysAmongTheInstalledOnes() {
		String current = SysUtils.getCurrentJavaHome().getAbsolutePath();
		for (OSinfo os : new OSinfo[] {SysUtils.OS_INFO_LAZY, LINUX, MAC, OTHER}) {
			List<String> found = SysUtils.findJvmVersionsInstalled(os);
			assertTrue(os.getOsName() + ": " + found, SysUtils.containsSameHome(found, current)
					|| SysUtils.containsSameHome(found, new File(current).getParent()));
			assertEquals("no duplicates: " + found, found.size(), found.stream().map(h -> new File(h).getAbsoluteFile()).distinct().count());
		}
	}

	@Test
	public void sameHomeComparesCanonicalPaths() throws IOException {
		File home = tmp.newFolder("home");
		List<String> homes = Collections.singletonList(home.getAbsolutePath());
		assertTrue(SysUtils.containsSameHome(homes, home.getAbsolutePath()));
		assertTrue(SysUtils.containsSameHome(homes, new File(home, "../home").getPath()));
		assertFalse(SysUtils.containsSameHome(homes, tmp.getRoot().getAbsolutePath()));
		assertFalse(SysUtils.containsSameHome(Collections.<String> emptyList(), home.getPath()));
	}

	@Test
	public void anInvalidPathFallsBackToTheTextComparison() {
		// a NUL character makes the canonical path fail on every OS
		String invalid = "bad\u0000path";
		assertTrue(SysUtils.containsSameHome(Arrays.asList("x", invalid), invalid));
		assertFalse(SysUtils.containsSameHome(Arrays.asList("x"), invalid));
	}

	@Test
	public void javaVersionComesFromTheReleaseFileNextToBin() throws IOException {
		File home = tmp.newFolder("jdk-21");
		new File(home, "bin").mkdirs();
		Files.write(new File(home, "release").toPath(), "IMPLEMENTOR=\"X\"\nJAVA_VERSION=\"21.0.2\"\n".getBytes(StandardCharsets.ISO_8859_1));
		assertEquals("21.0.2", SysUtils.getJavaVersionFromBin(new File(home, "bin").getAbsolutePath()));
	}

	@Test
	public void javaVersionOfALinuxPackageFolderComesFromItsName() throws IOException {
		File home = tmp.newFolder("java-17-openjdk-amd64");
		assertEquals("17", SysUtils.getJavaVersionFromBin(new File(home, "bin").getPath()));
	}

	@Test
	public void aFolderWithoutVersionIsAnError() throws IOException {
		File home = tmp.newFolder("mystery");
		Files.write(new File(home, "release").toPath(), "IMPLEMENTOR=\"X\"\n".getBytes(StandardCharsets.ISO_8859_1));
		try {
			SysUtils.getJavaVersionFromBin(new File(home, "bin").getPath());
			fail("no version: IOException expected");
		} catch (IOException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains("release"));
		}
	}

	@Test
	public void programFoldersAreSearchedByNamePartIgnoringCase() throws IOException {
		File p64 = tmp.newFolder("pf64");
		File p32 = tmp.newFolder("pf32");
		new File(p64, "OpenJDK").mkdirs();
		new File(p64, "Other").mkdirs();
		new File(p32, "my-openjdk-8").mkdirs();
		List<String> found = SysUtils.childrenContaining("OPENjdk", p64, p32, new File(tmp.getRoot(), "missing"));
		assertEquals(Arrays.asList(new File(p64, "OpenJDK").getAbsolutePath(), new File(p32, "my-openjdk-8").getAbsolutePath()), found);
		assertTrue(SysUtils.childrenContaining(null, p64).isEmpty());
		assertTrue(SysUtils.childrenContaining("zzz", p64).isEmpty());
		assertTrue(SysUtils.findWindowsProgramPathByNamePart(null).isEmpty());
		assertTrue(SysUtils.findWindowsProgramPath(null).isEmpty());
		assertTrue(SysUtils.findWindowsProgramPath("NoSuchProgram-" + System.nanoTime()).isEmpty());
		SysUtils.findWindowsProgramPathByNamePart("no-such-program-" + System.nanoTime()); // missing roots do not break it
	}

	@Test
	public void programFolderOfAnInstalledProgramIsFound() {
		Assume.assumeTrue(windows() && new File(SysUtils.winPath64, "Common Files").exists());
		assertEquals(new File(SysUtils.winPath64, "Common Files").getAbsolutePath(), SysUtils.findWindowsProgramPath("Common Files").get(0));
	}

	@Test
	public void javaFoldersNeedJdkOrJreInTheNameAndTheLauncher() throws IOException {
		File root = tmp.newFolder("Java");
		file(root, "jdk1.8.0_162/bin/java.exe");
		file(root, "JRE-11/bin/java.exe");
		file(root, "tools/bin/java.exe");
		new File(root, "jdk-empty/bin").mkdirs();
		new File(root, "jdk-dir-as-exe/bin/java.exe").mkdirs();
		List<String> found = SysUtils.getAllJavaWinVersionFromRoot(root.getPath());
		Collections.sort(found);
		assertEquals(Arrays.asList(root.getPath() + File.separator + "JRE-11", root.getPath() + File.separator + "jdk1.8.0_162"), found);
		assertTrue(SysUtils.getAllJavaWinVersionFromRoot(new File(root, "missing").getPath()).isEmpty());
	}

	@Test
	public void dirsWithTheExecutableAnywhereInsideAreFound() throws IOException {
		File root = tmp.newFolder("openjdk");
		file(root, "jdk-17/bin/java.exe");
		file(root, "deep/a/b/java.exe");
		file(root, "no/bin/javaw.exe");
		file(root, "java.exe");
		List<String> found = SysUtils.getAllDirsWithJavaExeInside(root.getPath(), "java.exe");
		Collections.sort(found);
		assertEquals(Arrays.asList(new File(root, "deep").getAbsolutePath(), new File(root, "jdk-17").getAbsolutePath()), found);
		assertTrue(SysUtils.getAllDirsWithJavaExeInside(new File(root, "missing").getPath(), "java.exe").isEmpty());
	}

	// ------------------------------------------------------------------ searching a tree

	@Test
	public void findsAFileDepthFirstWithOrWithoutCase() throws IOException {
		File root = tmp.newFolder("root");
		new File(root, "a-empty").mkdirs();
		File target = file(root, "docs/deep/Needle.TXT");
		File atRoot = file(root, "z-rootfile.txt");
		new File(root, "folder.txt").mkdirs();
		assertEquals(target, SysUtils.findFileInsideRoot(root, "needle.txt", false));
		assertNull("case sensitive", SysUtils.findFileInsideRoot(root, "needle.txt", true));
		assertEquals("the name is trimmed", target, SysUtils.findFileInsideRoot(root, " Needle.TXT ", true));
		assertEquals(atRoot, SysUtils.findFileInsideRoot(root, "z-rootfile.txt", true));
		assertNull("folders are not files", SysUtils.findFileInsideRoot(root, "folder.txt", false));
		assertNull(SysUtils.findFileInsideRoot(root, null, false));
		assertNull(SysUtils.findFileInsideRoot(root, "absent.txt", false));
		assertNull("a file is not a root", SysUtils.findFileInsideRoot(atRoot, "z-rootfile.txt", true));
		assertNull("missing root", SysUtils.findFileInsideRoot(new File(root, "missing"), "x", true));
	}

	// ------------------------------------------------------------------ browsers

	/** "open" starts also for a browser that is not installed: without its exit code the next browser was never tried */
	@Test
	public void aMissingBrowserIsNoticedOnMacOnly() throws Exception {
		assertFalse(SysUtils.hasOpened(MAC, ended(1)));
		assertTrue(SysUtils.hasOpened(MAC, ended(0)));
		assertTrue(SysUtils.hasOpened(LINUX, ended(1)));
		assertTrue(SysUtils.hasOpened(WIN, ended(1)));
	}

	private static Process ended(final int code) {
		return new Process() {
			@Override
			public java.io.OutputStream getOutputStream() {
				return null;
			}

			@Override
			public java.io.InputStream getInputStream() {
				return null;
			}

			@Override
			public java.io.InputStream getErrorStream() {
				return null;
			}

			@Override
			public int waitFor() {
				return code;
			}

			@Override
			public int exitValue() {
				return code;
			}

			@Override
			public void destroy() {
				// already ended
			}
		};
	}

	@Test
	public void browserCommandsDependOnTheOs() {
		assertEquals("cmd /c start chrome \"http://x\"", SysUtils.browserCommand(WIN, Browser.CHROME, "http://x"));
		assertEquals(" open -a firefox http://x", SysUtils.browserCommand(MAC, Browser.FIREFOX, "http://x"));
		// the names of these two have a space on macOS, the identifier has not
		assertEquals(" open -b com.google.Chrome http://x", SysUtils.browserCommand(MAC, Browser.CHROME, "http://x"));
		assertEquals(" open -b com.microsoft.edgemac http://x", SysUtils.browserCommand(MAC, Browser.EDGE, "http://x"));
		assertEquals(" opera http://x", SysUtils.browserCommand(LINUX, Browser.OPERA, "http://x"));
		for (Browser b : Browser.values()) {
			assertEquals(b.winProgamName, b.launchName(WIN));
			assertEquals(b.macProgamName, b.launchName(MAC));
			assertEquals(b.bashProgamName, b.launchName(LINUX));
			assertEquals(b.bashProgamName, b.launchName(OTHER));
			assertEquals(b.launchName(SysUtils.OS_INFO_LAZY), b.getOsLaunchSwName());
			assertFalse(b.browserName.isEmpty());
		}
		assertArrayEquals(new Browser[] {Browser.CHROME, Browser.FIREFOX, Browser.IE}, Browser.defaultBrowserOrder);
	}

	@Test
	public void anAddressCannotAddACommand() {
		assertEquals("cmd /c start chrome \"http://x/%22&calc&%22\"", SysUtils.browserCommand(WIN, Browser.CHROME, "http://x/\"&calc&\""));
		assertEquals("xdg-open http://x/a%20--b", SysUtils.nativeOpenCommand(LINUX, "http://x/a --b"));
	}

	@Test
	public void nativeOpenCommandsDependOnTheOs() {
		assertEquals("xdg-open u", SysUtils.nativeOpenCommand(LINUX, "u"));
		assertEquals("open u", SysUtils.nativeOpenCommand(MAC, "u"));
		assertEquals("rundll32 url.dll,FileProtocolHandler u", SysUtils.nativeOpenCommand(WIN, "u"));
		assertNull(SysUtils.nativeOpenCommand(OTHER, "u"));
	}

	// ------------------------------------------------------------------ processes

	@Test
	public void shellCommandsGoThroughCmdOnlyOnWindows() {
		assertEquals(Arrays.asList("cmd.exe", "/C", "dir"), SysUtils.shellCommand(WIN, "dir"));
		assertEquals(Arrays.asList("sh", "-c", "ls -l"), SysUtils.shellCommand(LINUX, "ls -l"));
		assertEquals("cmd /c start /min \"\" \"C:\\a b.bat\"", SysUtils.windowsStartCommand("C:\\a b.bat", true));
		assertEquals("cmd /c start \"\" \"x.bat\"", SysUtils.windowsStartCommand("x.bat", false));
	}

	@Test
	public void adminCommandsElevateWithUacOrSudo() {
		assertEquals("powershell.exe Start-Process 'app.exe'  -ArgumentList 'a','b c' -verb RunAs", SysUtils.adminCommand(WIN, "app.exe", "a", "b c"));
		assertEquals("powershell.exe Start-Process 'app.exe'  -ArgumentList 'a' -verb RunAs", SysUtils.adminCommand(WIN, "app.exe", "a"));
		assertEquals("powershell.exe Start-Process 'app.exe'  -ArgumentList  -verb RunAs", SysUtils.adminCommand(WIN, "app.exe"));
		assertEquals("powershell.exe Start-Process 'app.exe'  -verb RunAs", SysUtils.adminCommand(WIN, "app.exe", (String[]) null));
		assertEquals("sudo -A ./app a b", SysUtils.adminCommand(LINUX, "./app", "a", "b"));
		assertEquals("sudo -A ./app", SysUtils.adminCommand(LINUX, "./app"));
		assertEquals("sudo -A ./app", SysUtils.adminCommand(MAC, "./app", (String[]) null));
	}

	@Test
	public void processOutputIsReadLineByLineWithTheSystemSeparator() {
		byte[] data = "first\nsecond\r\nthird".getBytes(StandardCharsets.UTF_8);
		String sep = System.lineSeparator();
		assertEquals("first" + sep + "second" + sep + "third" + sep, SysUtils.readProcessOutput(new ByteArrayInputStream(data)));
		assertEquals("", SysUtils.readProcessOutput(new ByteArrayInputStream(new byte[0])));
	}

	@Test
	public void aBrokenStreamGivesWhatWasReadBeforeTheError() {
		InputStream broken = new InputStream() {
			@Override
			public int read() throws IOException {
				throw new IOException("broken pipe");
			}
		};
		assertEquals("", SysUtils.readProcessOutput(broken));
	}

	@Test
	public void processOutputAndTrimmedErrorAreReturned() {
		assertArrayEquals(new String[] {"Process output: ok" + System.lineSeparator(), "bad"}, SysUtils.execNlogProcessOutput(new FakeProcess("ok\n", "  bad \n")));
		assertArrayEquals(new String[] {"Process output: ", ""}, SysUtils.execNlogProcessOutput(new FakeProcess("", "")));
	}

	@Test
	public void aCommandIsLaunchedThroughTheShellAndItsOutputCanBeRead() throws Exception {
		Process p = SysUtils.launchCommand("echo hello-from-the-shell");
		String out = SysUtils.readProcessOutput(p.getInputStream());
		assertEquals(0, p.waitFor());
		assertEquals("hello-from-the-shell", out.trim());
		assertEquals(3, SysUtils.launchCommand("exit 3").waitFor());
	}

	@Test
	public void aMissingScriptCannotBeLaunched() {
		assertNull(SysUtils.launchBatchOrBashSimple(new File(tmp.getRoot(), "missing-" + System.nanoTime() + ".bat").getAbsolutePath()));
	}

	@Test
	public void aProgramOfTheOpenedFolderIsNotTakenForTheShell() {
		File folder = tmp.getRoot();
		if (SysUtils.OS_INFO_LAZY.isWindows()) {
			assertTrue(new File(SysUtils.windowsShell()).isAbsolute());
		}
		assertEquals(SysUtils.windowsShell(), SysUtils.terminalCommands(WIN, folder)[0][3]);
		assertEquals(folder.getAbsolutePath(), SysUtils.terminalCommands(MAC, folder)[0][3]);
		assertTrue(SysUtils.terminalCommands(LINUX, folder).length > 1);
	}

	@Test
	public void aScriptGivenByNameRunsAlsoInAFolderWithSpaces() throws Exception {
		boolean windows = SysUtils.OS_INFO_LAZY.isWindows();
		File script = new File(tmp.newFolder("a b  c"), windows ? "x.bat" : "x.sh");
		java.nio.file.Files.write(script.toPath(), "echo hello".getBytes("US-ASCII"));
		assertTrue(SysUtils.readProcessOutput(SysUtils.launchBatchOrBashSimple(script.getPath()).getInputStream()).contains("hello"));
	}

	@Test
	public void aConsoleIsNotOpenedOnAMissingFolder() {
		assertFalse(SysUtils.cdIntoCommandLine(null));
		assertFalse(SysUtils.cdIntoCommandLine(new File(tmp.getRoot(), "missing")));
	}

	// ------------------------------------------------------------------ registry commands

	@Test
	public void registryCommandsQuoteEveryPart() {
		assertEquals("REG ADD \"HKCR\\*\\shell\\Open\" /v \"icon\" /t REG_SZ /d \"C:\\a.exe\" /f", SysUtils.getRegistryAddString("HKCR\\*\\shell\\Open", "icon", "C:\\a.exe"));
		assertEquals("REG ADD \"HKCR\\x\\command\" /t REG_SZ /d \"\\\"C:\\a.exe\\\" \\\"%1\\\"\" /f", SysUtils.getRegistryAddStringVal("HKCR\\x\\command", "C:\\a.exe", "%1"));
		assertEquals("REG DELETE \"HKCR\\x\" /f", SysUtils.getPathRemoveString("HKCR\\x"));
	}

	private static final class FakeProcess extends Process {
		private final String out;
		private final String err;

		FakeProcess(String out, String err) {
			this.out = out;
			this.err = err;
		}

		@Override
		public OutputStream getOutputStream() {
			return new ByteArrayOutputStream();
		}

		@Override
		public InputStream getInputStream() {
			return new ByteArrayInputStream(out.getBytes(StandardCharsets.UTF_8));
		}

		@Override
		public InputStream getErrorStream() {
			return new ByteArrayInputStream(err.getBytes(StandardCharsets.UTF_8));
		}

		@Override
		public int waitFor() {
			return 0;
		}

		@Override
		public int exitValue() {
			return 0;
		}

		@Override
		public void destroy() {
		}
	}
}
