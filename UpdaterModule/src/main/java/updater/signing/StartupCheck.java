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
import java.util.ArrayList;
import java.util.List;

/** What the launcher asks before it starts ScreepT: are the program files the ones the author signed? */
public final class StartupCheck {

	private static final int LISTED = 8;

	private StartupCheck() {
	}

	/**
	 * @param version the installed version
	 * @param developer true on the author's machine, where builds are signed only when they are published
	 * @return null if ScreepT can start, otherwise what is wrong
	 */
	public static String problem(File appDir, String version, boolean developer) {
		return problem(appDir, version, developer, null);
	}

	/**
	 * @param jarToLaunch the jar that is going to be started, as configured: with a signed list it must be one of the
	 *        signed files. Null to check the files only
	 */
	public static String problem(File appDir, String version, boolean developer, String jarToLaunch) {
		AppIntegrity.Report report;
		try {
			report = AppIntegrity.verify(appDir);
		} catch (IOException e) {
			return "the program files cannot be read (" + e + ")";
		}
		switch (report.status) {
		case AUTHENTIC:
			return launchProblem(appDir, jarToLaunch);
		case UNSIGNED:
			return developer || !SecurityPolicy.isOfficial(version) ? null : "the signature of the program files is missing";
		case BAD_SIGNATURE:
			return "the list of the program files is not signed by the author";
		default:
			List<String> found = new ArrayList<String>();
			for (String name : report.modified) {
				found.add("modified: " + name);
			}
			for (String name : report.missing) {
				found.add("missing: " + name);
			}
			for (String name : report.added) {
				// the jar of a previous version that an update could not delete: nothing starts it
				if (!name.matches("ScreepT_[0-9._]+\\.jar")) {
					found.add("added: " + name);
				}
			}
			if (found.isEmpty()) {
				return launchProblem(appDir, jarToLaunch);
			}
			StringBuilder out = new StringBuilder();
			for (int i = 0; i < found.size() && i < LISTED; i++) {
				out.append(i == 0 ? "" : "<br>").append(found.get(i).replace("<", "&lt;"));
			}
			return found.size() > LISTED ? out + "<br>... (+" + (found.size() - LISTED) + ")" : out.toString();
		}
	}

	/** Old jars left behind by an update are tolerated because nothing starts them: make sure that stays true */
	private static String launchProblem(File appDir, String jarToLaunch) {
		if (jarToLaunch == null) {
			return null;
		}
		File jar = new File(jarToLaunch);
		if (!jar.isAbsolute()) {
			jar = new File(appDir, jarToLaunch);
		}
		try {
			File real = jar.getCanonicalFile();
			if (appDir.getCanonicalFile().equals(real.getParentFile()) && AppIntegrity.listed(appDir).contains(real.getName())) {
				return null;
			}
		} catch (IOException e) {
			// reported below
		}
		return "set to start, but not a signed file: " + jarToLaunch.replace("<", "&lt;");
	}
}
