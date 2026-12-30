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
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the
 * License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language governing permissions
 * and limitations under the License.
 */
package various.common.light.files;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds again a saved path whose disk moved or is not there yet. Google Drive is a disk that is mounted some time after the
 * login, may get another letter, names its main folder in the language of the user, and shows the folders shared by others
 * under an internal code: a path saved yesterday can be missing today although the file is where it was.
 */
public final class DriveFinder {

	/** Hidden folder of the Google Drive disk: it tells that disk from the others, and holds the folders shared by others */
	static final String SHARED = ".shortcut-targets-by-id";
	private static final Pattern WINDOWS_ROOT = Pattern.compile("^[A-Za-z]:[\\\\/]");
	/** Folders where Linux and macOS attach the disks */
	private static final Pattern MOUNTS = Pattern.compile("^(/media/|/mnt/|/run/media/|/run/user/|/Volumes/)");

	private DriveFinder() {}

	/** @return the file itself when it exists, the same file where its disk is now, or null when it is not reachable */
	public static File find(File saved) {
		return saved == null ? null : saved.exists() ? saved : find(saved, File.listRoots());
	}

	static File find(File saved, File[] roots) {
		String path = saved.getAbsolutePath();
		Matcher root = WINDOWS_ROOT.matcher(path);
		if (roots == null || !root.find()) {
			return null; // elsewhere the disk of a cloud has a fixed place
		}
		return findBelow(path.substring(root.end()), roots);
	}

	/** Only the disks of Google Drive are tried: the same path on another disk would be another file */
	static File findBelow(String rest, File[] roots) {
		String[] parts = rest.replace('\\', '/').split("/");
		for (File disk : roots) {
			File shared = new File(disk, SHARED);
			if (!shared.isDirectory()) {
				continue;
			}
			List<File> places = new ArrayList<File>();
			places.add(join(disk, parts, 0));
			boolean inShared = SHARED.equals(parts[0]) && parts.length > 2;
			addBelow(places, disk, parts, inShared ? 2 : 1);
			addBelow(places, shared, parts, inShared ? 2 : 1);
			for (File place : places) {
				if (place.exists()) {
					return place;
				}
			}
		}
		return null;
	}

	/** The last parts of the path, looked for in each folder of the parent */
	private static void addBelow(List<File> places, File parent, String[] parts, int from) {
		File[] folders = parts.length > from ? parent.listFiles() : null;
		if (folders == null) {
			return;
		}
		for (File folder : folders) {
			if (!SHARED.equals(folder.getName()) && !folder.getName().startsWith("$")) {
				places.add(join(folder, parts, from));
			}
		}
	}

	private static File join(File start, String[] parts, int from) {
		File file = start;
		for (int i = from; i < parts.length; i++) {
			file = new File(file, parts[i]);
		}
		return file;
	}

	/**
	 * True when the file is missing because its disk is (not mounted yet, unplugged, network down): it may come back, so what
	 * was saved about it must be kept. False when it exists, or when it was deleted or moved.
	 */
	public static boolean isAway(File file) {
		return file != null && !file.exists() && isAway(file.getAbsolutePath(), System.getProperty("user.home", ""));
	}

	static boolean isAway(String path, String home) {
		if (WINDOWS_ROOT.matcher(path).find()) {
			if (path.regionMatches(true, 0, home, 0, 3)) {
				return false; // the disk of the user is always there
			}
		} else if (!path.startsWith("\\\\") && !MOUNTS.matcher(path).find()) {
			return false;
		}
		File parent = new File(path).getParentFile();
		return parent == null || !parent.exists();
	}
}
