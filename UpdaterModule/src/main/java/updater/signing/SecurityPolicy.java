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
package updater.signing;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.Properties;

import various.common.light.network.utils.DownloadUtils;

/**
 * How strict ScreepT is when the files on this computer do not match what the author signed. Every version that ships
 * signed files is strict: a failed check is a stop. The user can turn the stop back into a question, on their own
 * computer only; the author's own builds, unsigned, start with the environment variable SCREEPT_DEV. Signatures of
 * what is downloaded from the server are never affected.
 */
public final class SecurityPolicy {

	/** First version that ships signed files: from this one on, a failed check stops everything */
	public static final String FIRST_OFFICIAL_VERSION = "0.9.118";

	public static final String DOWNLOAD_PAGE = "https://www.am-design-development.com/ScreepT/Release/ScreepT_Download.html";

	/**
	 * The choice to skip the checks lives in the profile of the user, one entry per installation folder: kept in the
	 * folder itself, whoever alters the program files could switch the checks off too
	 */
	static final String DIR_PROPERTY = "screept.security.dir";
	static final String FILE_NAME = "security.properties";

	private SecurityPolicy() {
	}

	/** A version that cannot be read counts as official: in doubt, strict */
	public static boolean isOfficial(String version) {
		return version == null || !DownloadUtils.compareNewVersion(FIRST_OFFICIAL_VERSION, version);
	}

	/**
	 * Of two claims about the same version, the one to believe: official if either is. One comes from inside a jar, the
	 * other from a file or an argument that anybody can edit, so the second may make things stricter and never looser.
	 *
	 * @param compiled the version written in the jar at build time, null when running from classes
	 */
	public static String stricter(String compiled, String declared) {
		if (compiled == null) {
			return declared;
		}
		return isOfficial(compiled) || !isOfficial(declared) ? compiled : declared;
	}

	/** "ScreepT_1.2.3.jar" -> "1.2.3" */
	public static String versionOfJar(String jarName) {
		return jarName == null ? null : new File(jarName).getName().replaceAll("^ScreepT_|\\.jar$", "");
	}

	public static boolean mayContinueAnyway(String version, File appDir) {
		return !isOfficial(version) || isSkipped(appDir);
	}

	public static boolean isSkipped(File appDir) {
		try {
			return Boolean.parseBoolean(load().getProperty(keyOf(appDir), "false").trim());
		} catch (IOException | IllegalArgumentException e) {
			return false;
		}
	}

	public static void setSkipped(File appDir, boolean skip) throws IOException {
		Properties props = load();
		if (skip) {
			props.setProperty(keyOf(appDir), "true");
		} else {
			props.remove(keyOf(appDir));
		}
		File file = file();
		Files.createDirectories(file.getAbsoluteFile().getParentFile().toPath());
		try (OutputStream out = Files.newOutputStream(file.toPath())) {
			props.store(out, "ScreepT installations where the security checks of the program files are switched off");
		}
	}

	private static File file() {
		String dir = System.getProperty(DIR_PROPERTY);
		return new File(dir != null ? new File(dir) : new File(System.getProperty("user.home"), "ScreepT_temp_files"), FILE_NAME);
	}

	private static String keyOf(File appDir) throws IOException {
		return appDir.getCanonicalPath();
	}

	private static Properties load() throws IOException {
		Properties props = new Properties();
		File file = file();
		if (file.isFile()) {
			try (InputStream in = Files.newInputStream(file.toPath())) {
				props.load(in);
			}
		}
		return props;
	}
}
