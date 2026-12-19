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
package gui.commons.treeutils.om;

import various.common.light.files.om.FileTreeSort;
import java.util.IdentityHashMap;
import java.io.File;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import gui.commons.treeutils.FileNameIndex;
import javax.swing.event.TreeModelEvent;
import javax.swing.event.TreeModelListener;
import javax.swing.tree.TreeModel;
import javax.swing.tree.TreePath;

import various.common.light.files.om.FileNamed;

/**
 * File tree model. The content of every folder is read from disk once and kept, in the order of a {@link FileTreeSort}:
 * the tree asks for children, count and leaf status on every paint, and reading the folder each time made big folders very
 * slow. The cache is renewed by creating a new model, or by {@link #hasChangedOnDisk()} followed by a new model.
 * It can also show only the result of a filter ({@link #setFilterView}): the matching entries and their folders, taken from memory
 * (the result is prepared off the interface thread, showing it never touches the disk).
 */
public class FileTreeNamedModel implements TreeModel {

	private static final FileNamed[] NONE = new FileNamed[0];

	private static final Comparator<FileNamed> FOLDERS_FIRST = new Comparator<FileNamed>() {
		@Override
		public int compare(FileNamed a, FileNamed b) {
			boolean da = a.isDirectory();
			boolean db = b.isDirectory();
			if (da != db) {
				return da ? -1 : 1;
			}
			return a.getFileName().compareToIgnoreCase(b.getFileName());
		}
	};

	private static final Comparator<FileNamed> BY_NAME = new Comparator<FileNamed>() {
		@Override
		public int compare(FileNamed a, FileNamed b) {
			return a.getFileName().compareToIgnoreCase(b.getFileName());
		}
	};

	private static final class Entry {
		FileNamed[] all;
		long modified;
	}

	private final FileNamed mFile;
	private final Map<File, Entry> cache = new HashMap<File, Entry>();
	private final List<TreeModelListener> listeners = new CopyOnWriteArrayList<TreeModelListener>();
	private FileNameIndex.View filterView;

	private final FileTreeSort sort;

	public FileTreeNamedModel(final FileNamed root) {
		this(root, FileTreeSort.FOLDERS_FIRST);
	}

	public FileTreeNamedModel(final FileNamed root, FileTreeSort sort) {
		mFile = root;
		this.sort = sort;
	}

	private void sort(FileNamed[] sons) {
		if (sort != FileTreeSort.MODIFIED) {
			Arrays.sort(sons, sort == FileTreeSort.NAME ? BY_NAME : FOLDERS_FIRST);
			return;
		}
		// each time is read once: a file written while sorting would break the order contract
		final Map<FileNamed, Long> times = new IdentityHashMap<FileNamed, Long>();
		for (FileNamed son : sons) {
			times.put(son, son.mFile.lastModified());
		}
		Arrays.sort(sons, (a, b) -> {
			int newestFirst = Long.compare(times.get(b), times.get(a));
			return newestFirst != 0 ? newestFirst : BY_NAME.compare(a, b);
		});
	}

	private synchronized Entry entry(FileNamed parent) {
		File dir = parent.mFile;
		Entry e = cache.get(dir);
		if (e == null) {
			e = new Entry();
			e.modified = dir.lastModified();
			FileNamed[] sons = parent.listFiles();
			if (sons == null || sons.length == 0) {
				e.all = NONE;
			} else {
				sort(sons);
				e.all = sons;
			}
			cache.put(dir, e);
		}
		return e;
	}

	private FileNamed[] children(Object parent) {
		if (parent == null) {
			return NONE;
		}
		FileNamed f = (FileNamed) parent;
		if (!f.isDirectory()) {
			return NONE;
		}
		FileNameIndex.View view;
		synchronized (this) {
			view = filterView;
		}
		if (view != null) {
			FileNamed[] sons = view.children.get(f.getFileAbsPath());
			return sons == null ? NONE : sons;
		}
		return entry(f).all;
	}

	/** True when a folder that was read changed on disk (an entry added, removed or renamed) after it was read */
	public synchronized boolean hasChangedOnDisk() {
		// asked at every tab switch, on the interface thread, and it touches every folder read: not more than once in a while
		long now = System.nanoTime() / 1000000L;
		if (now - lastDiskCheckMs < DISK_CHECK_EVERY_MS) {
			return lastDiskResult;
		}
		lastDiskCheckMs = now;
		lastDiskResult = false;
		for (Map.Entry<File, Entry> e : cache.entrySet()) {
			if (e.getKey().lastModified() != e.getValue().modified) {
				lastDiskResult = true;
				break;
			}
		}
		return lastDiskResult;
	}

	/** The next {@link #hasChangedOnDisk()} looks at the disk again: used when somebody asks for a refresh on purpose */
	public synchronized void checkDiskAgain() {
		lastDiskCheckMs = Long.MIN_VALUE / 2;
	}

	private static final long DISK_CHECK_EVERY_MS = 1500;
	private long lastDiskCheckMs = Long.MIN_VALUE / 2;
	private boolean lastDiskResult;

	/** Shows only the entries of the view (null shows everything) and tells the tree to rebuild */
	public void setFilterView(FileNameIndex.View view) {
		synchronized (this) {
			filterView = view;
		}
		fireStructureChanged();
	}

	public synchronized boolean isFiltered() {
		return filterView != null;
	}

	private void fireStructureChanged() {
		TreeModelEvent event = new TreeModelEvent(this, new Object[] { mFile });
		for (TreeModelListener l : listeners) {
			l.treeStructureChanged(event);
		}
	}

	@Override
	public void addTreeModelListener(TreeModelListener l) {
		listeners.add(l);
	}

	@Override
	public Object getChild(Object parent, int index) {
		FileNamed[] sons = children(parent);
		if (index < 0 || index >= sons.length) {
			return new FileNamed("");
		}
		return sons[index];
	}

	@Override
	public int getChildCount(Object parent) {
		return children(parent).length;
	}

	@Override
	public int getIndexOfChild(Object parent, Object child) {
		if (parent == null || child == null) {
			return -1;
		}
		FileNamed[] sons = children(parent);
		for (int i = 0; i < sons.length; i++) {
			if (sons[i].equals(child)) {
				return i;
			}
		}
		return -1;
	}

	@Override
	public Object getRoot() {
		return this.mFile;
	}

	@Override
	public boolean isLeaf(Object node) {
		FileNamed f = (FileNamed) node;
		if (node == null) {
			return false;
		}
		FileNameIndex.View view;
		synchronized (this) {
			view = filterView;
		}
		if (view != null) {
			// filtered: a folder is open-able only when something of the result is inside it
			return !f.isDirectory() || !view.children.containsKey(f.getFileAbsPath());
		}
		return !f.isDirectory();
	}

	@Override
	public void removeTreeModelListener(TreeModelListener l) {
		listeners.remove(l);
	}

	@Override
	public void valueForPathChanged(TreePath path, Object newValue) {
		// do nothing
	}

	public static TreePath getPath(FileNamed file) {
		return new TreePath(file.getFile().getName());
	}

}
