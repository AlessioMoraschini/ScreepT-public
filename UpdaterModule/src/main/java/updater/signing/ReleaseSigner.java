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
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Signs the program files of a release while it is being published, see {@link AppIntegrity} */
public final class ReleaseSigner {

	private static final Pattern APP_JAR = Pattern.compile("ScreepT_(\\d[\\d.]*)\\.jar");

	private ReleaseSigner() {
	}

	/**
	 * Signs {@code <releaseFolder>/Application}, then puts every signed file and the signature into {@code updatesDir}:
	 * after an automatic update the installation must be exactly what was signed, also for files that did not change.
	 */
	public static void signRelease(File releaseFolder, File updatesDir, PrivateKey key) throws IOException, GeneralSecurityException {
		File app = new File(releaseFolder, "Application");
		if (!app.isDirectory()) {
			throw new IOException("No Application folder in " + releaseFolder + " (a release is signed from its folder, not from a zip)");
		}
		if (!updatesDir.isDirectory()) {
			throw new IOException("Updates folder not found: " + updatesDir);
		}
		AppIntegrity.write(app, version(app), key);
		requireSigned(app);
		Map<String, File> files = AppIntegrity.covered(app);
		String signature = AppIntegrity.FILE_NAME + UpdateTrust.SIGNATURE_SUFFIX;
		files.put(AppIntegrity.FILE_NAME, new File(app, AppIntegrity.FILE_NAME));
		files.put(signature, new File(app, signature));
		for (Map.Entry<String, File> entry : files.entrySet()) {
			File target = new File(updatesDir, entry.getKey());
			Files.createDirectories(target.getParentFile().toPath());
			Files.copy(entry.getValue().toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
		}
		requireSigned(updatesDir);
	}

	/** @throws IOException naming the problem, if the program files in {@code dir} are not exactly the signed ones */
	public static void requireSigned(File dir) throws IOException {
		AppIntegrity.Report report = AppIntegrity.verify(dir);
		// stricter than the check of an installation: a release has no plugins, nothing unsigned may be published
		if (report.status != AppIntegrity.Status.AUTHENTIC || !report.unchecked.isEmpty()) {
			throw new IOException(dir + " is " + report.status + ", modified " + report.modified + ", missing " + report.missing + ", added " + report.added + ", not signed " + report.unchecked);
		}
	}

	static String version(File app) throws IOException {
		String found = null;
		File[] files = app.listFiles();
		for (File file : files == null ? new File[0] : files) {
			Matcher m = APP_JAR.matcher(file.getName());
			if (m.matches()) {
				if (found != null) {
					throw new IOException("More than one ScreepT_<version>.jar in " + app);
				}
				found = m.group(1);
			}
		}
		if (found == null) {
			throw new IOException("No ScreepT_<version>.jar in " + app);
		}
		return found;
	}
}
