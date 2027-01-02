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
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;

import various.common.light.network.utils.DownloadUtils;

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
		return problem(appDir, version, developer, jarToLaunch, null);
	}

	/** Same, with the files already being read by {@link #verifyInBackground} (null: they are read now) */
	public static String problem(File appDir, String version, boolean developer, String jarToLaunch, Future<AppIntegrity.Report> started) {
		AppIntegrity.Report report;
		try {
			report = started == null ? AppIntegrity.verify(appDir) : result(started);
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
				if (!isMainJar(name)) {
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

	/** Reads and checks the program files on another thread, while the start goes on; nothing is launched without its result */
	public static Future<AppIntegrity.Report> verifyInBackground(File appDir) {
		FutureTask<AppIntegrity.Report> task = new FutureTask<AppIntegrity.Report>(() -> AppIntegrity.verify(appDir));
		Thread thread = new Thread(task, "program-files-check");
		thread.setDaemon(true);
		thread.start();
		return task;
	}

	private static AppIntegrity.Report result(Future<AppIntegrity.Report> started) throws IOException {
		try {
			return started.get();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException("interrupted", e);
		} catch (ExecutionException e) {
			if (e.getCause() instanceof IOException) {
				throw (IOException) e.getCause();
			}
			throw new IllegalStateException(e.getCause());
		}
	}

	/**
	 * An update that was cut after its files and before the launcher settings leaves everything in place, except that the settings
	 * name the jar of the previous version, which is not started any more.
	 *
	 * @return the jar to start instead, null if this is not the case
	 */
	public static String jarOfCutUpdate(File appDir, String jarToLaunch) {
		if (!isMainJar(jarToLaunch) || AppIntegrity.listed(appDir).contains(jarToLaunch) || problem(appDir, null, false) != null) {
			return null;
		}
		String signed = null;
		for (String name : AppIntegrity.listed(appDir)) {
			if (isMainJar(name)) {
				if (signed != null) {
					return null;
				}
				signed = name;
			}
		}
		boolean newer = signed != null && DownloadUtils.compareNewVersion(SecurityPolicy.versionOfJar(signed), SecurityPolicy.versionOfJar(jarToLaunch));
		return newer && problem(appDir, null, false, signed) == null ? signed : null; // asked again with the name: it can be a link
	}

	/** Main jars of previous versions beside the signed one that is started: an update was cut, or could not delete them */
	public static List<File> leftoverJars(File appDir, String jarToLaunch) {
		List<File> out = new ArrayList<File>();
		java.util.Set<String> listed = AppIntegrity.listed(appDir);
		String[] names = appDir.list();
		if (names == null || !isMainJar(jarToLaunch) || !listed.contains(jarToLaunch)) {
			return out;
		}
		for (String name : names) {
			if (isMainJar(name) && !listed.contains(name) && DownloadUtils.compareNewVersion(SecurityPolicy.versionOfJar(jarToLaunch), SecurityPolicy.versionOfJar(name))) {
				out.add(new File(appDir, name));
			}
		}
		return out;
	}

	private static boolean isMainJar(String name) {
		return name.matches("ScreepT_[0-9._]+\\.jar");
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
