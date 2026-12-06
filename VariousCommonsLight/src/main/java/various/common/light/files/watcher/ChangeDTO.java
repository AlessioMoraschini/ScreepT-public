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
package various.common.light.files.watcher;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Files changed, created and deleted, as seen by a {@link FileChangeMonitor}; files are compared by canonical path */
public class ChangeDTO {

	public ArrayList<File> changedFiles = new ArrayList<File>();
	public ArrayList<File> addedFiles = new ArrayList<File>();
	public ArrayList<File> removedFiles = new ArrayList<File>();

	@Override
	public String toString() {
		return "ChangeDTO [changedFiles=" + changedFiles + ", addedFiles=" + addedFiles + ", removedFiles=" + removedFiles + "]";
	}

	/** Adds the changes of the other object that are not here yet */
	public void update(ChangeDTO changeDto) {
		addAllAbsent(changedFiles, changeDto.changedFiles);
		addAllAbsent(removedFiles, changeDto.removedFiles);
		addAllAbsent(addedFiles, changeDto.addedFiles);
	}

	private static void addAllAbsent(List<File> target, List<File> source) {
		for (File file : source) {
			if (!target.contains(file)) {
				target.add(file);
			}
		}
	}

	public File findChangedFile(File target) throws IOException {
		return find(changedFiles, target);
	}

	public File findAddeddFile(File target) throws IOException {
		return find(addedFiles, target);
	}

	public File findRemovedFile(File target) throws IOException {
		return find(removedFiles, target);
	}

	public boolean isChanged(File target) throws IOException {
		return find(changedFiles, target) != null;
	}

	public boolean isAdded(File target) throws IOException {
		return find(addedFiles, target) != null;
	}

	public boolean isRemoved(File target) throws IOException {
		return find(removedFiles, target) != null;
	}

	public boolean isAnyChangeType(File target) throws IOException {
		return isAdded(target) || isRemoved(target) || isChanged(target);
	}

	/** The element of the list that is the same file as the target (null if none, or if the target is null) */
	private static File find(List<File> files, File target) throws IOException {
		if (target == null) {
			return null;
		}
		File wanted = target.getCanonicalFile();
		for (File file : files) {
			if (file.getCanonicalFile().equals(wanted)) {
				return file;
			}
		}
		return null;
	}
}
