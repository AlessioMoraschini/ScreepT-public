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
package gui.commons.imagestudio;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Collection;

/** The files of a batch: the result of one is never written over another of them, not even when the user chose to overwrite */
final class SourceFiles {

	private final Collection<File> files;

	SourceFiles(Collection<File> files) {
		this.files = files;
	}

	/** The same file can be reached by another path: a link to its folder, a network drive */
	boolean isAnother(File target, File source) throws IOException {
		for (File file : files) {
			if (file.getName().equalsIgnoreCase(target.getName()) && isSame(file, target)) {
				return !isSame(source, target);
			}
		}
		return false;
	}

	static boolean isSame(File one, File other) throws IOException {
		return one.exists() && other.exists() && Files.isSameFile(one.toPath(), other.toPath());
	}
}
