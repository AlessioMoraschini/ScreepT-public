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
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchEvent.Kind;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import various.common.light.utility.log.SafeLogger;

/**
 * Watches the direct children of a root folder for changes, creations and deletions (each kind can be turned off with its
 * flag). {@link #checkForEverithing()} reports the events of the monitored files: the files of {@link #monitoredFileList}
 * and everything inside a monitored folder. {@link #checkForFile(File)} reports the events of one file. Each event is
 * reported once; events are collected between two checks.
 */
public class FileChangeMonitor {

	static SafeLogger logger = new SafeLogger(FileChangeMonitor.class);

	public boolean MOD_FLAG = true;
	public boolean DEL_FLAG = true;
	public boolean NEW_FLAG = true;

	public WatchService watchService;
	/** Null when the root cannot be watched (missing folder...): then no change is ever reported */
	public WatchKey watchKeyAll;
	public ArrayList<File> monitoredFileList = new ArrayList<File>();
	public File rootMonitorDir;
	private volatile boolean closed;

	/**
	 * @param rootMonitorFolder the folder whose children are watched
	 * @param monitoredInitialFiles files (and folders, with all their content) to monitor from the start; can be null
	 */
	public FileChangeMonitor(File rootMonitorFolder, ArrayList<File> monitoredInitialFiles) {
		this(rootMonitorFolder, monitoredInitialFiles, true, true, true);
	}

	/** As {@link #FileChangeMonitor(File, ArrayList)}, watching only the kinds of events asked */
	public FileChangeMonitor(File rootMonitorFolder, ArrayList<File> monitoredInitialFiles, boolean delete, boolean modded, boolean create) {
		logger.info("FileChangeMonitor() -> MOD: " + modded + " CREATE:" + create + " DELETE:" + delete + " [rootMonitorFolder:" + rootMonitorFolder + "]");
		this.DEL_FLAG = delete;
		this.MOD_FLAG = modded;
		this.NEW_FLAG = create;
		rootMonitorDir = rootMonitorFolder;
		if (monitoredInitialFiles != null) {
			monitoredFileList.addAll(monitoredInitialFiles);
			for (File file : monitoredInitialFiles) {
				addFolderContent(file);
			}
		}
		initialize();
	}

	/** Registers the root folder for the kinds of events whose flag is on (a failure is logged: nothing will be reported) */
	public void initialize() {
		List<Kind<?>> kinds = new ArrayList<Kind<?>>();
		if (DEL_FLAG) {
			kinds.add(StandardWatchEventKinds.ENTRY_DELETE);
		}
		if (MOD_FLAG) {
			kinds.add(StandardWatchEventKinds.ENTRY_MODIFY);
		}
		if (NEW_FLAG) {
			kinds.add(StandardWatchEventKinds.ENTRY_CREATE);
		}
		try {
			watchService = FileSystems.getDefault().newWatchService();
			watchKeyAll = rootMonitorDir.getAbsoluteFile().toPath().register(watchService, kinds.toArray(new Kind<?>[kinds.size()]));
		} catch (Exception e) {
			logger.error("Cannot watch " + rootMonitorDir, e);
		}
	}

	/** Gives back the thread and the folder handle of the system watch: after this no change is reported any more */
	public void close() {
		closed = true;
		try {
			if (watchService != null) {
				watchService.close();
			}
		} catch (IOException e) {
			logger.warn("Cannot close the watch of " + rootMonitorDir, e);
		}
	}

	public boolean isClosed() {
		return closed;
	}

	/** Adds the files and sub folders inside the folder, recursively (nothing for a file or an unreadable folder) */
	public void addFolderContent(File folder) {
		File[] children = folder == null ? null : folder.listFiles();
		if (children == null) {
			return;
		}
		for (File child : children) {
			addFolderContent(child);
			synchronized (monitoredFileList) {
				monitoredFileList.add(child);
			}
		}
	}

	/** Removes every occurrence of the file from the changes, and returns them */
	public static ChangeDTO cleanDtoFromFile(ChangeDTO changes, File target) {
		List<File> it = Collections.singletonList(target);
		changes.removedFiles.removeAll(it);
		changes.changedFiles.removeAll(it);
		changes.addedFiles.removeAll(it);
		return changes;
	}

	/**
	 * @return the events, since the last check, of the monitored files (a deleted file stops being monitored)
	 */
	public ChangeDTO checkForEverithing() throws Exception {
		ChangeDTO changes = new ChangeDTO();
		for (Event event : pollEvents()) {
			synchronized (monitoredFileList) {
				if (!isMonitored(event.file)) {
					continue;
				}
				if (record(changes, event) && event.kind == StandardWatchEventKinds.ENTRY_DELETE) {
					monitoredFileList.remove(event.file);
				}
			}
		}
		logger.debug("checkForEverithing() -> " + changes);
		return changes;
	}

	/** @return the events, since the last check, of the given file (null = no events, and none are consumed) */
	public ChangeDTO checkForFile(File target) throws Exception {
		ChangeDTO changes = new ChangeDTO();
		if (target == null) {
			return changes;
		}
		File wanted = canonical(target);
		for (Event event : pollEvents()) {
			if (canonical(event.file).equals(wanted)) {
				record(changes, event);
			}
		}
		return changes;
	}

	private static final class Event {
		final Kind<?> kind;
		final File file;

		Event(Kind<?> kind, File file) {
			this.kind = kind;
			this.file = file;
		}
	}

	/** The pending events with their file (OVERFLOW events, that have none, are skipped); the key is reset for the next ones */
	private List<Event> pollEvents() {
		List<Event> events = new ArrayList<Event>();
		if (watchKeyAll == null) {
			return events;
		}
		Path dir = (Path) watchKeyAll.watchable();
		for (WatchEvent<?> event : watchKeyAll.pollEvents()) {
			if (event.context() instanceof Path) {
				events.add(new Event(event.kind(), dir.resolve((Path) event.context()).toFile()));
			}
		}
		watchKeyAll.reset();
		return events;
	}

	/** Adds the file to the list of its kind if that kind is watched and it is not there yet; true if the kind is watched */
	private boolean record(ChangeDTO changes, Event event) {
		List<File> list;
		if (event.kind == StandardWatchEventKinds.ENTRY_MODIFY && MOD_FLAG) {
			list = changes.changedFiles;
		} else if (event.kind == StandardWatchEventKinds.ENTRY_CREATE && NEW_FLAG) {
			list = changes.addedFiles;
		} else if (event.kind == StandardWatchEventKinds.ENTRY_DELETE && DEL_FLAG) {
			list = changes.removedFiles;
		} else {
			return false;
		}
		if (!list.contains(event.file)) {
			list.add(event.file);
		}
		return true;
	}

	/** In the monitored list, or inside a monitored folder */
	private boolean isMonitored(File file) {
		String path = canonical(file).getPath();
		for (File monitored : monitoredFileList) {
			String m = canonical(monitored).getPath();
			if (path.equals(m) || path.startsWith(m.endsWith(File.separator) ? m : m + File.separator)) {
				return true;
			}
		}
		return false;
	}

	static File canonical(File file) {
		try {
			return file.getCanonicalFile();
		} catch (IOException e) {
			return file.getAbsoluteFile();
		}
	}

	/** Adds a file (or folder: its content counts too) to the monitored ones; false if null or already there */
	public boolean addFileToMonitorList(File fileToAdd) {
		if (fileToAdd == null) {
			return false;
		}
		synchronized (monitoredFileList) {
			if (monitoredFileList.contains(fileToAdd)) {
				return false;
			}
			return monitoredFileList.add(fileToAdd);
		}
	}

	/** Stops monitoring the file; false only for null */
	public boolean removeFromListener(File toRemove) {
		if (toRemove == null) {
			return false;
		}
		synchronized (monitoredFileList) {
			monitoredFileList.remove(toRemove);
		}
		return true;
	}

	public boolean removeAllFromListener() {
		synchronized (monitoredFileList) {
			monitoredFileList.clear();
		}
		return true;
	}

	/** Stops monitoring the files; false for null or empty */
	public boolean removeFromListener(Collection<File> toRemove) {
		if (toRemove == null || toRemove.isEmpty()) {
			return false;
		}
		synchronized (monitoredFileList) {
			monitoredFileList.removeAll(toRemove);
		}
		return true;
	}

	public boolean isMOD_FLAG() {
		return MOD_FLAG;
	}

	public void setMOD_FLAG(boolean mOD_FLAG) {
		MOD_FLAG = mOD_FLAG;
	}

	public boolean isDEL_FLAG() {
		return DEL_FLAG;
	}

	public void setDEL_FLAG(boolean dEL_FLAG) {
		DEL_FLAG = dEL_FLAG;
	}

	public boolean isNEW_FLAG() {
		return NEW_FLAG;
	}

	public void setNEW_FLAG(boolean nEW_FLAG) {
		NEW_FLAG = nEW_FLAG;
	}
}
