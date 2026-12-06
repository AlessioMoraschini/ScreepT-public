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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import os.commons.om.OSinfo;
import os.commons.utils.linux.LinuxFindJvmVersions;

/** Every place JvmLocator looks into, on a fake file system for each OS */
public class JvmLocatorBranchesTest {

	private static final OSinfo WIN = new OSinfo("Windows 11", "amd64", "10.0");
	private static final OSinfo LINUX = new OSinfo("Linux", "amd64", "6.1");
	private static final OSinfo MAC = new OSinfo("Mac OS X", "aarch64", "14");

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private File fs;
	private File user;
	private final Map<String, String> env = new HashMap<String, String>();

	@Before
	public void setUp() throws IOException {
		fs = tmp.newFolder("fs");
		user = tmp.newFolder("user");
	}

	/** a Java home: bin/java (+ release with the version, if given) */
	private File home(File dir, String version) throws IOException {
		new File(dir, "bin").mkdirs();
		assertTrue(new File(dir, "bin/java").createNewFile());
		if (version != null) {
			Files.write(new File(dir, "release").toPath(), ("JAVA_VERSION=\"" + version + "\"\n").getBytes(StandardCharsets.ISO_8859_1));
		}
		return dir.getCanonicalFile();
	}

	private List<String> find(OSinfo os) {
		return JvmLocator.findExtraJvmHomes(os, env, user.getPath(), fs);
	}

	private static List<String> paths(File... files) {
		List<String> list = new ArrayList<String>();
		for (File f : files) {
			list.add(f.getAbsolutePath());
		}
		return list;
	}

	@Test
	public void nothingInstalledFindsNothing() {
		assertTrue(find(WIN).isEmpty());
		assertTrue(find(LINUX).isEmpty());
		assertTrue(find(MAC).isEmpty());
		assertTrue("no user home", JvmLocator.findExtraJvmHomes(LINUX, env, null, fs).isEmpty());
	}

	@Test
	public void localJreComesFirstThenJavaHomeThenPath() throws IOException {
		File local = home(new File(fs, "jre"), "21");
		File javaHome = home(new File(tmp.getRoot(), "jh"), "17");
		File onPath = home(new File(tmp.getRoot(), "onpath"), "11");
		File shim = new File(tmp.getRoot(), "javapath");
		shim.mkdirs();
		env.put("JAVA_HOME", " " + javaHome.getPath() + " ");
		env.put("PATH", shim.getPath() + File.pathSeparator + " " + File.pathSeparator + new File(onPath, "bin").getPath()
				+ File.pathSeparator + new File(javaHome, "bin").getPath());
		assertEquals("duplicates are dropped, order kept", paths(local, javaHome, onPath), find(LINUX));
	}

	@Test
	public void pathEntriesNeedABinFolderWithAReleaseFileNextToIt() throws IOException {
		File noRelease = home(new File(tmp.getRoot(), "norelease"), null);
		File notBin = home(new File(tmp.getRoot(), "notbin"), "17");
		env.put("PATH", new File(noRelease, "bin").getPath() + File.pathSeparator + notBin.getPath());
		env.put("JAVA_HOME", "   ");
		assertTrue(find(LINUX).isEmpty());
	}

	@Test
	public void localJreCanHoldAMacBundleOrSeveralJavas() throws IOException {
		File bundle = home(new File(fs, "jre/Contents/Home"), "21");
		assertEquals(paths(bundle), find(MAC));
		File inside = home(new File(fs, "jre/temurin-17"), "17");
		assertEquals(paths(bundle, inside), find(MAC));
	}

	@Test
	public void windowsLooksIntoVendorFoldersOfProgramFilesAndUserFolders() throws IOException {
		File pf = new File(tmp.getRoot(), "Program Files");
		File adoptium = home(new File(pf, "Eclipse Adoptium/jdk-21.0.2"), "21.0.2");
		File oracle = home(new File(pf, "Java/jdk1.8.0_162"), "1.8.0_162");
		home(new File(pf, "Unrelated/jdk-x"), "1");
		File vendorIsHome = home(new File(pf, "zulu-jdk"), "17");
		assertTrue(new File(pf, "java-a-file.txt").createNewFile());
		File local = new File(tmp.getRoot(), "Local");
		File programs = home(new File(local, "Programs/Microsoft/jdk-17"), "17");
		File jdks = home(new File(tmp.getRoot(), "profile/.jdks/corretto-11"), "11");
		env.put("ProgramFiles", pf.getPath());
		env.put("ProgramFiles(x86)", "");
		env.put("LOCALAPPDATA", local.getPath());
		env.put("USERPROFILE", new File(tmp.getRoot(), "profile").getPath());
		List<String> found = find(WIN);
		assertTrue(found.toString(), found.containsAll(paths(adoptium, oracle, vendorIsHome, programs, jdks)));
		assertEquals(found.toString(), 5, found.size());
	}

	@Test
	public void linuxLooksIntoSystemFoldersOptAndVersionManagers() throws IOException {
		File usrLib = home(new File(fs, "usr/lib/jvm/java-17-openjdk-amd64"), "17");
		File debian8 = new File(fs, "usr/lib/jvm/java-8-openjdk-amd64");
		File debian8Jre = home(new File(debian8, "jre"), null);
		File opt = home(new File(fs, "opt/graalvm-21"), "21");
		File optVendor = home(new File(fs, "opt/java/jdk-11"), "11");
		home(new File(fs, "opt/postgres/bin-like"), "1");
		File sdkman = home(new File(user, ".sdkman/candidates/java/21-tem"), "21");
		File asdf = home(new File(user, ".asdf/installs/java/zulu-17"), "17");
		File idea = home(new File(user, ".jdks/openjdk-22"), "22");
		File archive = home(new File(fs, "usr/java/macbuild/Contents/Home"), "21");
		List<String> found = find(LINUX);
		assertTrue(found.toString(), found.containsAll(paths(usrLib, debian8Jre, opt, optVendor, sdkman, asdf, idea, archive)));
		assertFalse(found.toString(), found.contains(new File(fs, "opt/postgres/bin-like").getCanonicalPath()));
		assertEquals("1.8", JvmLocator.versionOfHome(debian8Jre));
	}

	@Test
	public void macLooksIntoBundlesHomebrewAndVersionManagers() throws IOException {
		File system = home(new File(fs, "Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home"), "21");
		File userBundle = home(new File(user, "Library/Java/JavaVirtualMachines/zulu-17.jdk/Contents/Home"), "17");
		File brew = home(new File(fs, "opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"), "21");
		File brewFlat = home(new File(fs, "usr/local/opt/openjdk-17"), "17");
		home(new File(fs, "usr/local/opt/python/libexec"), "3");
		File sdkman = home(new File(user, ".sdkman/candidates/java/11-amzn"), "11");
		File idea = home(new File(user, ".jdks/jbr-21"), "21");
		List<String> found = find(MAC);
		assertEquals(found.toString(), paths(system, userBundle, brew, brewFlat, sdkman, idea), found);
	}

	@Test
	public void versionOfAHomeComesFromReleaseOrThePackageFolder() throws IOException {
		assertEquals("", JvmLocator.versionOfHome(null));
		assertEquals("21.0.2", JvmLocator.versionOfHome(home(new File(tmp.getRoot(), "a"), "21.0.2")));
		assertEquals("no release, no package name", "", JvmLocator.versionOfHome(home(new File(tmp.getRoot(), "b"), null)));
		assertEquals("1.8", JvmLocator.versionOfHome(new File(tmp.getRoot(), "java-1.8.0-openjdk-1.8.0.392")));
		assertEquals("1.7", JvmLocator.versionOfHome(new File(tmp.getRoot(), "java-7-openjdk")));
		assertEquals("11", JvmLocator.versionOfHome(new File(tmp.getRoot(), "java-11-openjdk")));
		File withRelease = new File(tmp.getRoot(), "java-8-openjdk-amd64");
		home(withRelease, "1.8.0_392");
		File jre = home(new File(withRelease, "jre"), null);
		assertEquals("the release file one level up", "1.8.0_392", JvmLocator.versionOfHome(jre));
		File noVersionLine = new File(tmp.getRoot(), "c");
		noVersionLine.mkdirs();
		Files.write(new File(noVersionLine, "release").toPath(), "IMPLEMENTOR=\"X\"\n".getBytes(StandardCharsets.ISO_8859_1));
		assertEquals("", JvmLocator.versionOfHome(noVersionLine));
	}

	@Test
	public void aJavaHomeIsADirectoryWithTheLauncher() throws IOException {
		assertFalse(JvmLocator.isJavaHome(null));
		File f = tmp.newFile("plain");
		assertFalse(JvmLocator.isJavaHome(f));
		assertFalse(JvmLocator.isJavaHome(tmp.newFolder("empty")));
		File win = new File(tmp.getRoot(), "win");
		new File(win, "bin").mkdirs();
		assertTrue(new File(win, "bin/java.exe").createNewFile());
		assertTrue(JvmLocator.isJavaHome(win));
		assertTrue(JvmLocator.isJavaHome(home(new File(tmp.getRoot(), "unix"), null)));
	}

	@Test
	public void alternativesListKeepsOnlyJavaLaunchersWithoutDuplicates() {
		assertEquals(Arrays.asList("/usr/lib/jvm/java-17", "/usr/lib/jvm/java-8/jre"), LinuxFindJvmVersions.homesFromList(Arrays.asList(
				"/usr/lib/jvm/java-17/bin/java", "  /usr/lib/jvm/java-8/jre/bin/java  ", "/usr/lib/jvm/java-17/bin/java",
				"update-alternatives: error: no alternatives for java", "relative/bin/java", "/bin/java", "/usr/bin/javac", "")));
		assertTrue(LinuxFindJvmVersions.homesFromList(new ArrayList<String>()).isEmpty());
	}

	@Test
	public void alternativesCommandMissingIsAnErrorOrAnEmptyList() {
		// on Windows (and on systems without update-alternatives) the command does not exist
		try {
			assertTrue(LinuxFindJvmVersions.CommandLineJavaAlternativesPaths() != null);
		} catch (IOException expectedWithoutTheCommand) {
			assertTrue(expectedWithoutTheCommand.getMessage(), expectedWithoutTheCommand.getMessage().contains("update-alternatives"));
		}
	}
}
