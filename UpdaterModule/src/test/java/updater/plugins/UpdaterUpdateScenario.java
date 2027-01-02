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
package updater.plugins;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import main.MainStandAloneUpdater;
import main.om.PropertiesDTO;

/**
 * Run by {@link UpdaterUpdateTest} in a JVM of its own: the update of the application as the launcher starts it
 * (<i>updater.jar updater.jar UPDATES/updates ScreepT_new.jar</i>), with the working directory = the Application folder.
 * The updater always ends with System.exit, so the checks are made by the test on the files it leaves.
 * Argument: ok | badhash | missing | noini | fail; with the prefix "noexit:" System.exit is refused, so the code after the exit calls
 * (the error handling and the final steps of the updater) runs too and the scenario ends by itself, printing EXIT BLOCKED and RETURNED.
 */
public class UpdaterUpdateScenario {

	static void write(String path, String content) throws Exception {
		File f = new File(path);
		if (f.getParentFile() != null)
			f.getParentFile().mkdirs();
		Files.write(f.toPath(), content.getBytes(StandardCharsets.UTF_8));
	}

	@SuppressWarnings("unused")
	private static java.io.Closeable open;

	public static void main(String[] args) throws Exception {
		DialogAutoAnswer.configure(args.length > 1 ? args[1] : null, args.length > 2 ? args[2] : null);
		DialogAutoAnswer.start();
		String mode = args[0];
		final boolean exitBlocked = mode.startsWith("noexit:");
		if (exitBlocked) {
			mode = mode.substring("noexit:".length());
			System.setSecurityManager(new SecurityManager() {
				@Override
				public void checkExit(int status) {
					throw new SecurityException("exit " + status + " blocked");
				}

				@Override
				public void checkPermission(java.security.Permission perm) {
				}
			});
		}
		if ("fail".equals(mode)) {
			// a tool command without its arguments: the updater reports the failure and ends with exit code 1
			MainStandAloneUpdater.main(new String[] { "-generateHashes" });
			return;
		}
		write("resourcesFilePathsMappings.properties", PropertiesDTO.DEF_PROXY_CONFIG_KEY + "=proxy.example:8080\nOTHER=old\n");
		if (!"noini".equals(mode))
			write("LAUNCHER/Launcher_Configuration.ini", "[APPLICATION_OPTIONS]\njarToLaunch=ScreepT_old.jar\n");
		write("ScreepT_old.jar", "old");
		write("keep_me.txt", "personal file");
		if (mode.startsWith("locked")) {
			String held = "locked".equals(mode) ? "lib/dep.jar" : "../license.txt";
			write(held, "old dep");
			// as an antivirus can keep it: nobody else may read, write or rename it
			open = java.nio.channels.FileChannel.open(new File(held).toPath(), java.nio.file.StandardOpenOption.READ,
					com.sun.nio.file.ExtendedOpenOption.NOSHARE_READ, com.sun.nio.file.ExtendedOpenOption.NOSHARE_WRITE, com.sun.nio.file.ExtendedOpenOption.NOSHARE_DELETE);
		}
		if ("openlog".equals(mode)) {
			write("LOG/trace.log", "old log");
			open = new java.io.FileOutputStream("LOG/trace.log", true); // as log4j does: it cannot be renamed, but it can be written
		}
		if ("readonly".equals(mode)) {
			new File("LAUNCHER/Launcher_Configuration.ini").setReadOnly();
			write("lib/dep.jar", "old dep");
			new File("lib/dep.jar").setReadOnly();
		}
		write("updater.jar", "updater");
		write("../Libraries_licenses/Removed_License.html", "old");
		write("../Libraries_licenses/Kept_License.html", "old");
		write("../Libraries_licenses/detailedReport/plugins/removed.html", "old");
		write("../my_notes.html", "personal file");
		if (!"missing".equals(mode)) {
			java.util.Map<String, String> files = new java.util.LinkedHashMap<String, String>();
			files.put("ScreepT_new.jar", "new");
			files.put("resourcesFilePathsMappings.properties", PropertiesDTO.DEF_PROXY_CONFIG_KEY + "=\nOTHER=new\n");
			files.put("lib/dep.jar", "dep");
			if ("openlog".equals(mode))
				files.put("LOG/trace.log", "new log");
			files.put("ROOT_DIR_APP_FILES/license.txt", "license");
			if (!"noini".equals(mode)) {
				files.put("ROOT_DIR_APP_FILES/Libraries_licenses/Kept_License.html", "new");
				files.put("ROOT_DIR_APP_FILES/Libraries_licenses/detailedReport/added.html", "new");
			}
			new File("UPDATES").mkdirs();
			try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(new File("UPDATES/updates.zip").toPath()))) {
				for (java.util.Map.Entry<String, String> e : files.entrySet()) {
					zip.putNextEntry(new java.util.zip.ZipEntry(e.getKey()));
					zip.write(e.getValue().getBytes(StandardCharsets.UTF_8));
					zip.closeEntry();
					write("UPDATES/updates/" + e.getKey(), e.getValue());
				}
			}
			updater.signing.TestKeys keys = new updater.signing.TestKeys("work");
			updater.signing.UpdateTrust.useKeysForTests(java.util.Collections.singletonList(keys.publicKey));
			boolean older = mode.startsWith("older");
			if ("older".equals(mode)) {
				// the pack carries the signed list of the program files, as the release makes it
				keys.signProgramFiles(new File("UPDATES/updates"), "0.9.118");
				try (java.util.stream.Stream<java.nio.file.Path> all = Files.walk(new File("UPDATES/updates").toPath());
						java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(new File("UPDATES/updates.zip").toPath()))) {
					for (java.nio.file.Path path : (Iterable<java.nio.file.Path>) all.filter(Files::isRegularFile)::iterator) {
						zip.putNextEntry(new java.util.zip.ZipEntry(new File("UPDATES/updates").toPath().relativize(path).toString().replace('\\', '/')));
						zip.write(Files.readAllBytes(path));
						zip.closeEntry();
					}
				}
			}
			// as the application leaves them: manifest and its signature next to the zip, above the extracted folder
			String manifest = "updater.jar=" + PluginManagerScenario.sha512(new File("updater.jar")) + "\nupdates.zip=" + PluginManagerScenario.sha512(new File("UPDATES/updates.zip")) + "\n";
			// an application up to 0.9.117 leaves the manifest under another name and never keeps the signature
			write(older ? "UPDATES/tempManifest.properties" : "UPDATES/manifest.properties", manifest);
			if (!"unsigned".equals(mode) && !older)
				Files.write(new File("UPDATES/manifest.properties.sig").toPath(), keys.sign(manifest.getBytes(StandardCharsets.UTF_8)));
			if ("badhash".equals(mode))
				write("UPDATES/updates.zip", "not the signed zip");
			if ("edited".equals(mode))
				write("UPDATES/updates/lib/dep.jar", "changed while waiting on disk");
			if ("added".equals(mode))
				write("UPDATES/updates/lib/evil.jar", "slipped in");
		}
		try {
			MainStandAloneUpdater.main(new String[] { "updater.jar", "UPDATES/updates", "ScreepT_new.jar" });
		} catch (SecurityException e) {
			System.out.println("EXIT BLOCKED " + e.getMessage());
		}
		if (exitBlocked) {
			System.setSecurityManager(null);
			System.out.println("RETURNED");
			System.exit(0); // not halt(): the coverage agent writes its data in a shutdown hook
		}
		System.out.println("RETURNED"); // never: the updater always exits
	}
}
