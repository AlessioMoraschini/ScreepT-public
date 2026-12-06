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
package various.common.light.files;

import java.io.File;
import java.io.FileFilter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/** File filters by kind (files, folders, both) and visibility (any, hidden only "H", visible only "V"), optionally by extension */
public class CustomFileFilters {

	public static final String ALL_FOUND = "ALL";
	public static final String ALL_FOUND_HIDDEN = "ALLH";
	public static final String ALL_FOUND_VISIBLE = "ALLV";
	public static final String FILE_ONLY = "FILE_ONLY";
	public static final String FILE_ONLY_HIDDEN = "FILE_ONLYH";
	public static final String FILE_ONLY_VISIBLE = "FILE_ONLYV";
	public static final String DIR_ONLY = "DIR_ONLY";
	public static final String DIR_ONLY_HIDDEN = "DIR_ONLYH";
	public static final String DIR_ONLY_VISIBLE = "DIR_ONLYV";

	private static final Map<String, Predicate<File>> TYPES = new HashMap<String, Predicate<File>>();
	static {
		Predicate<File> any = f -> true;
		Predicate<File> file = File::isFile;
		Predicate<File> dir = File::isDirectory;
		Predicate<File> hidden = File::isHidden;
		TYPES.put(ALL_FOUND, any);
		TYPES.put(ALL_FOUND_HIDDEN, hidden);
		TYPES.put(ALL_FOUND_VISIBLE, hidden.negate());
		TYPES.put(FILE_ONLY, file);
		TYPES.put(FILE_ONLY_HIDDEN, file.and(hidden));
		TYPES.put(FILE_ONLY_VISIBLE, file.and(hidden.negate()));
		TYPES.put(DIR_ONLY, dir);
		TYPES.put(DIR_ONLY_HIDDEN, dir.and(hidden));
		TYPES.put(DIR_ONLY_VISIBLE, dir.and(hidden.negate()));
	}

	/** True for the types that can give files (FILE_* and ALL*) */
	public static boolean fileAccepted(String filter) {
		return filter != null && (filter.contains("FILE") || filter.contains("ALL"));
	}

	/** True for the types that can give folders (DIR_* and ALL*) */
	public static boolean dirAccepted(String filter) {
		return filter != null && (filter.contains("DIR") || filter.contains("ALL"));
	}

	/**
	 * Existing files of the given type (one of the constants of this class: anything else accepts nothing)
	 */
	public static FileFilter customTypeFilter(String filterType) {
		return customTypeFilter(filterType, null, true);
	}

	/**
	 * Existing files of the given type whose name ends with the extension
	 * @param filterType one of the constants of this class: anything else accepts nothing
	 * @param extension null = any name
	 * @param caseSensitive if false "asD.tXt" ends with ".txt"
	 */
	public static FileFilter customTypeFilter(String filterType, String extension, boolean caseSensitive) {
		Predicate<File> type = filterType == null ? null : TYPES.get(filterType);
		return file -> type != null && file.exists() && type.test(file) && hasExtension(file.getName(), extension, caseSensitive);
	}

	private static boolean hasExtension(String name, String extension, boolean caseSensitive) {
		if (extension == null) {
			return true;
		}
		return caseSensitive ? name.endsWith(extension) : name.toLowerCase(Locale.ROOT).endsWith(extension.toLowerCase(Locale.ROOT));
	}
}
