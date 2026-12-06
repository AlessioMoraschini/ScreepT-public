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

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import os.commons.om.OSinfo;

/**
 * Finds Java homes (directories with a bin/java inside) in the usual places of each OS, on top of the ones
 * already found by {@link SysUtils}: the "jre" folder next to the application, JAVA_HOME, the PATH, the
 * folders of the most common vendors (Oracle, Eclipse Adoptium/Temurin, Amazon Corretto, Microsoft, Azul Zulu,
 * BellSoft Liberica, IBM Semeru, GraalVM, Red Hat...) and the managers' folders (SDKMAN, IntelliJ, asdf, Homebrew).
 */
public final class JvmLocator {

	/** Folder, relative to the application root, where ScreepT keeps the Java it downloads */
	public static final String LOCAL_JRE_DIR = "jre";

	private static final List<String> VENDOR_WORDS = Arrays.asList("java", "jdk", "jre", "openjdk", "adoptium", "adoptopenjdk",
			"temurin", "corretto", "zulu", "microsoft", "bellsoft", "liberica", "semeru", "graal", "redhat", "sapmachine", "dragonwell");

	private static final Pattern PACKAGE_FOLDER = Pattern.compile("^java-(1\\.\\d+|\\d{1,2})(?:\\.\\d+)*-");

	private JvmLocator() {
	}

	/** @return the Java homes found in the extra locations, without duplicates, the local "jre" folder first */
	public static List<String> findExtraJvmHomes(OSinfo os) {
		return findExtraJvmHomes(os, System.getenv(), System.getProperty("user.home"), null);
	}

	/**
	 * @param env       environment variables (JAVA_HOME, PATH, ProgramFiles...)
	 * @param userHome  user home folder, can be null
	 * @param fsRoot    folder the absolute Unix paths and the local "jre" folder are taken from; null = the real ones
	 */
	static List<String> findExtraJvmHomes(OSinfo os, Map<String, String> env, String userHome, File fsRoot) {
		Set<File> homes = new LinkedHashSet<File>();

		// 1) the Java shipped with (or downloaded for) this ScreepT installation: highest priority
		addHome(homes, at(fsRoot, LOCAL_JRE_DIR));
		addHome(homes, at(fsRoot, LOCAL_JRE_DIR + "/Contents/Home"));
		addHomesIn(homes, at(fsRoot, LOCAL_JRE_DIR));

		// 2) JAVA_HOME and the PATH
		String javaHome = env.get("JAVA_HOME");
		if (javaHome != null && !javaHome.trim().isEmpty()) {
			addHome(homes, new File(javaHome.trim()));
		}
		addHomesFromPath(homes, env.get("PATH"));

		// 3) well known folders of the current OS
		if (os.isWindows()) {
			for (String variable : new String[] { "ProgramFiles", "ProgramFiles(x86)", "ProgramW6432" }) {
				addVendorHomes(homes, envDir(env, variable, null));
			}
			addVendorHomes(homes, envDir(env, "LOCALAPPDATA", "Programs"));
			addHomesIn(homes, envDir(env, "USERPROFILE", ".jdks"));

		} else if (os.isMac()) {
			addHomesIn(homes, at(fsRoot, "/Library/Java/JavaVirtualMachines"));
			addHomesIn(homes, userDir(userHome, "Library/Java/JavaVirtualMachines"));
			for (String brewRoot : new String[] { "/opt/homebrew/opt", "/usr/local/opt" }) {
				File[] formulas = at(fsRoot, brewRoot).listFiles();
				for (File formula : formulas == null ? new File[0] : formulas) {
					if (formula.getName().toLowerCase(Locale.ROOT).startsWith("openjdk")) {
						addHome(homes, new File(formula, "libexec/openjdk.jdk/Contents/Home"));
						addHome(homes, formula);
					}
				}
			}
			addHomesIn(homes, userDir(userHome, ".sdkman/candidates/java"));
			addHomesIn(homes, userDir(userHome, ".jdks"));

		} else { // Linux and the others
			for (String root : new String[] { "/usr/lib/jvm", "/usr/java", "/opt/java", "/usr/lib64/jvm" }) {
				addHomesIn(homes, at(fsRoot, root));
			}
			addVendorHomes(homes, at(fsRoot, "/opt"));
			addHomesIn(homes, userDir(userHome, ".sdkman/candidates/java"));
			addHomesIn(homes, userDir(userHome, ".jdks"));
			addHomesIn(homes, userDir(userHome, ".asdf/installs/java"));
		}

		List<String> result = new ArrayList<String>();
		for (File home : homes) {
			result.add(home.getAbsolutePath());
		}
		return result;
	}

	/**
	 * @return the version declared by the "release" file of a Java home (JAVA_VERSION="..."), or an empty string if
	 *         the file is missing or has no version. It is far more reliable than the name of the folder.
	 */
	public static String versionOfHome(File home) {
		if (home == null) {
			return "";
		}
		// Debian family Java 8: the home can be the "jre" folder, with the release file or the version in the name one level up
		File parent = "jre".equals(home.getName()) ? home.getParentFile() : null;
		String version = releaseVersion(home);
		if (version.isEmpty() && parent != null) {
			version = releaseVersion(parent);
		}
		return version.isEmpty() ? packageFolderVersion((parent != null ? parent : home).getName()) : version;
	}

	/** Version from the folder name of the Linux packages (java-17-openjdk-amd64, java-1.8.0-openjdk-...), or an empty string */
	private static String packageFolderVersion(String folderName) {
		Matcher matcher = PACKAGE_FOLDER.matcher(folderName);
		if (!matcher.find()) {
			return "";
		}
		String version = matcher.group(1);
		return version.indexOf('.') < 0 && Integer.parseInt(version) <= 8 ? "1." + version : version;
	}

	private static String releaseVersion(File home) {
		File release = new File(home, "release");
		if (!release.isFile()) {
			return "";
		}
		try {
			for (String line : Files.readAllLines(release.toPath(), Charset.forName("ISO-8859-1"))) {
				if (line.startsWith("JAVA_VERSION=")) {
					return line.substring("JAVA_VERSION=".length()).replace("\"", "").trim();
				}
			}
		} catch (IOException | RuntimeException e) {
			// unreadable: caller falls back to the folder name
		}
		return "";
	}

	/** A Java home is a directory containing bin/java (or bin/java.exe) */
	public static boolean isJavaHome(File dir) {
		return dir != null && dir.isDirectory()
				&& (new File(dir, "bin/java.exe").isFile() || new File(dir, "bin/java").isFile());
	}

	// ---------------------------------------------------------------------------------------------

	private static void addHome(Set<File> homes, File dir) {
		if (!isJavaHome(dir)) {
			return;
		}
		try {
			dir = dir.getCanonicalFile();
		} catch (IOException e) {
			dir = dir.getAbsoluteFile();
		}
		homes.add(dir);
	}

	/** Adds the direct subfolders of root that are Java homes, or have the home inside Contents/Home (macOS bundles) */
	private static void addHomesIn(Set<File> homes, File root) {
		File[] children = root == null ? null : root.listFiles();
		if (children == null) {
			return;
		}
		for (File child : children) {
			addHome(homes, child);
			if (!isJavaHome(child)) {
				// Debian family Java 8 runtime: only jre/bin/java
				addHome(homes, new File(child, "jre"));
			}
			// archives of macOS builds keep the home one level deeper
			addHome(homes, new File(child, "Contents/Home"));
		}
	}

	/** root/<vendor folder>/<jdk folder>, where the vendor folder is recognized by its name (Program Files style) */
	private static void addVendorHomes(Set<File> homes, File root) {
		File[] vendors = root == null ? null : root.listFiles();
		if (vendors == null) {
			return;
		}
		for (File vendor : vendors) {
			String name = vendor.getName().toLowerCase(Locale.ROOT);
			boolean vendorFolder = false;
			for (String word : VENDOR_WORDS) {
				if (name.contains(word)) {
					vendorFolder = true;
					break;
				}
			}
			if (vendorFolder && vendor.isDirectory()) {
				addHome(homes, vendor);
				addHomesIn(homes, vendor);
			}
		}
	}

	private static void addHomesFromPath(Set<File> homes, String path) {
		if (path == null) {
			return;
		}
		for (String entry : path.split(File.pathSeparator)) {
			if (entry.trim().isEmpty()) {
				continue;
			}
			File bin = new File(entry.trim());
			File home = bin.getParentFile();
			// real homes have a release file: this skips launcher shims like ...\Oracle\Java\javapath
			if (home != null && "bin".equalsIgnoreCase(bin.getName()) && new File(home, "release").isFile()) {
				addHome(homes, home);
			}
		}
	}

	private static File envDir(Map<String, String> env, String variable, String child) {
		String value = env.get(variable);
		if (value == null || value.trim().isEmpty()) {
			return null;
		}
		return child == null ? new File(value) : new File(value, child);
	}

	private static File at(File fsRoot, String path) {
		return fsRoot == null ? new File(path) : new File(fsRoot, path);
	}

	private static File userDir(String home, String child) {
		return home == null ? null : new File(home, child);
	}
}
