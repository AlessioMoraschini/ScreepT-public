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
package multimedia.conversion.media.ui;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The files waiting to be played and which of them is on. No Swing in here. */
final class Playlist {

	enum Repeat {
		OFF, ONE, ALL;

		Repeat following() {
			return values()[(ordinal() + 1) % values().length];
		}
	}

	/** Entries are compared by identity: the same file may be queued twice */
	static final class Entry {
		final File file;

		Entry(File file) {
			this.file = file;
		}

		@Override
		public String toString() {
			return file.getName();
		}
	}

	private final List<Entry> entries = new ArrayList<Entry>();
	private Entry current;
	/** Where to go on from when the current entry has been removed */
	private int resumeAt;
	private Repeat repeat = Repeat.OFF;

	List<Entry> entries() {
		return Collections.unmodifiableList(entries);
	}

	int size() {
		return entries.size();
	}

	Entry current() {
		return current;
	}

	int currentIndex() {
		return current == null ? -1 : entries.indexOf(current);
	}

	Repeat repeat() {
		return repeat;
	}

	void setRepeat(Repeat value) {
		repeat = value;
	}

	/** @return the index of the first file added */
	int add(List<File> files) {
		int first = entries.size();
		for (File file : files) {
			entries.add(new Entry(file));
		}
		return first;
	}

	File select(int index) {
		current = entries.get(index);
		return current.file;
	}

	void clear() {
		entries.clear();
		current = null;
		resumeAt = 0;
	}

	void remove(int[] indices) {
		List<Entry> gone = new ArrayList<Entry>();
		int before = 0;
		int at = currentIndex();
		for (int i : indices) {
			gone.add(entries.get(i));
			if (i < at) {
				before++;
			}
		}
		if (current != null && gone.contains(current)) {
			resumeAt = at - before;
			current = null;
		}
		entries.removeAll(gone);
	}

	/**
	 * Moves the entries at {@code indices} (ascending), together and in their order, so that they start where the entry
	 * {@code target} is now ({@code size()} = at the end).
	 *
	 * @return the index of the first one after the move
	 */
	int move(int[] indices, int target) {
		List<Entry> moving = new ArrayList<Entry>();
		int insert = target;
		for (int i : indices) {
			moving.add(entries.get(i));
			if (i < target) {
				insert--;
			}
		}
		entries.removeAll(moving);
		entries.addAll(insert, moving);
		return insert;
	}

	/** What plays when the current file reaches its end by itself; -1 = nothing */
	int afterEnd() {
		if (repeat == Repeat.ONE && current != null) {
			return currentIndex();
		}
		return next();
	}

	/** The "next" button; -1 = nothing */
	int next() {
		if (entries.isEmpty()) {
			return -1;
		}
		int index = current == null ? resumeAt : currentIndex() + 1;
		if (index < entries.size()) {
			return index;
		}
		return repeat == Repeat.ALL ? 0 : -1;
	}

	/** The "previous" button; -1 = nothing */
	int previous() {
		if (entries.isEmpty()) {
			return -1;
		}
		int index = (current == null ? resumeAt : currentIndex()) - 1;
		if (index >= 0) {
			return index;
		}
		return repeat == Repeat.ALL ? entries.size() - 1 : -1;
	}
}
