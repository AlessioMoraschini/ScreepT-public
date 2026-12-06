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
package various.common.light.files.search;

import java.io.File;
import java.io.FileFilter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import various.common.light.files.om.FileSearchDTO;
import various.common.light.utility.string.StringWorker;

/**
 * Search of files and folders by name in a folder tree. A name matches when it contains the text (or equals it, with exactMatch),
 * or, in wildcard mode, when it matches the * ? pattern. Two ways to walk the tree:
 * <ul>
 * <li>recursiveDeep: every level is searched; the search stops once more than stopAfterNResults entries are found
 * (checked after each sub folder)</li>
 * <li>not recursiveDeep: the matches of the first level that has any, depth first (the root, then the first sub folder
 * tree with a match...)</li>
 * </ul>
 * Folders that cannot be read are skipped.
 */
public class FileNameSearchAdvanced {

	public enum SearchType {
		FILE_ONLY,
		FOLDERS_ONLY,
		ALL;
	}

	public static List<File> findByMatch(FileSearchDTO dto) {
		return findByMatch(dto, Long.MAX_VALUE);
	}

	public static List<File> findByMatch(FileSearchDTO dto, long stopAfterNResults) {
		return findByMatch(dto.root, dto.matchNamePart, dto.exactMatch, dto.filter, dto.recursiveDeep, dto.ignoreCase, dto.wildCardMode, stopAfterNResults);
	}

	public static List<File> findByMatch(File root, String matchNamePart, boolean exactMatch, SearchType filter, boolean recursiveDeep,
			boolean ignoreCase, boolean wildcardMode) {
		return findByMatch(root, matchNamePart, exactMatch, filter, recursiveDeep, ignoreCase, wildcardMode, Long.MAX_VALUE);
	}

	/** @param filter null = {@link SearchType#ALL} */
	public static List<File> findByMatch(File root, String matchNamePart, boolean exactMatch, SearchType filter, boolean recursiveDeep,
			boolean ignoreCase, boolean wildcardMode, long stopAfterNResults) {
		SearchType type = filter == null ? SearchType.ALL : filter;
		return find(root, new Query(matchNamePart, exactMatch, ignoreCase, wildcardMode, type), recursiveDeep, stopAfterNResults);
	}

	/** Files and folders: see the class description */
	public static List<File> findAllByMatch(File root, String matchNamePart, boolean exactMatch, boolean recursiveDeep, boolean ignoreCase,
			boolean wildcardMode, long stopAfterNResults) {
		return findByMatch(root, matchNamePart, exactMatch, SearchType.ALL, recursiveDeep, ignoreCase, wildcardMode, stopAfterNResults);
	}

	/** Files only: see the class description */
	public static List<File> findOnlyFilesByMatch(File root, String matchNamePart, boolean exactMatch, boolean recursiveDeep, boolean ignoreCase,
			boolean wildcardMode, long stopAfterNResults) {
		return findByMatch(root, matchNamePart, exactMatch, SearchType.FILE_ONLY, recursiveDeep, ignoreCase, wildcardMode, stopAfterNResults);
	}

	/** Folders only: see the class description */
	public static List<File> findOnlyFoldersByMatch(File root, String matchNamePart, boolean exactMatch, boolean recursiveDeep, boolean ignoreCase,
			boolean wildcardMode, long stopAfterNResults) {
		return findByMatch(root, matchNamePart, exactMatch, SearchType.FOLDERS_ONLY, recursiveDeep, ignoreCase, wildcardMode, stopAfterNResults);
	}

	private static List<File> find(File root, Query query, boolean recursiveDeep, long stopAfterNResults) {
		List<File> found = new ArrayList<File>();
		if (root == null || !root.isDirectory() || query.text == null) {
			return found;
		}
		File[] entries = root.listFiles();
		if (entries == null) {
			return found; // not readable
		}
		for (File entry : entries) {
			if (query.accepts(entry)) {
				found.add(entry);
			}
		}
		if (!recursiveDeep && !found.isEmpty()) {
			return found;
		}
		for (File folder : entries) {
			if (!folder.isDirectory()) {
				continue;
			}
			List<File> inside = find(folder, query, recursiveDeep, stopAfterNResults);
			found.addAll(inside);
			if (recursiveDeep ? exceeds(found, stopAfterNResults) : !inside.isEmpty()) {
				return found;
			}
		}
		return found;
	}

	private static boolean exceeds(List<?> files, long maxSize) {
		return maxSize >= 0 && files.size() > maxSize;
	}

	/** What a name must be like */
	private static final class Query {
		final String text;
		final boolean exactMatch;
		final boolean ignoreCase;
		final boolean wildcardMode;
		final SearchType type;

		Query(String text, boolean exactMatch, boolean ignoreCase, boolean wildcardMode, SearchType type) {
			this.text = text == null ? null : ignoreCase ? text.toUpperCase(Locale.ROOT) : text;
			this.exactMatch = exactMatch;
			this.ignoreCase = ignoreCase;
			this.wildcardMode = wildcardMode;
			this.type = type;
		}

		boolean accepts(File entry) {
			if (type == SearchType.FILE_ONLY && !entry.isFile() || type == SearchType.FOLDERS_ONLY && !entry.isDirectory()) {
				return false;
			}
			String name = ignoreCase ? entry.getName().toUpperCase(Locale.ROOT) : entry.getName();
			return (wildcardMode && StringWorker.checkWildcardMatch(name, text, false)) || (exactMatch ? name.equals(text) : name.contains(text));
		}
	}

	public static FileFilter foldersOnly() {
		return File::isDirectory;
	}

	public static FileFilter filesOnly() {
		return File::isFile;
	}
}
