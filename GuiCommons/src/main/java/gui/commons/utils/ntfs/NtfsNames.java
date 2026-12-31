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
package gui.commons.utils.ntfs;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Every name of an NTFS drive with its folder, from the Master File Table: a picture of the whole tree in a few seconds.
 * A file with several hard links is in all its folders, the 8.3 names are left out, and so are the system files of NTFS.
 * <p>
 * Compact: the names are in char arrays (one per reading thread), the children of a folder are a slice of one int array.
 */
final class NtfsNames implements NtfsTable.Visitor {

	static final byte USED = 1, DIRECTORY = 2, SYMLINK = 4, JUNCTION = 8;

	/** Records reserved to NTFS ($MFT, $LogFile, $Extend...), but for the root */
	private static final int SYSTEM_RECORDS = 24;
	private static final int TAG_MOUNT_POINT = 0xA0000003, TAG_SYMLINK = 0xA000000C, ATTRIBUTE_REPARSE_POINT = 0x400;
	/** Memory asked per record while reading, rounded up: with less free heap than this the folders are listed instead */
	private static final long BYTES_PER_RECORD = 120;

	/** What one thread found: name i belongs to the file record[i], is in the folder parent[i] and starts at start[i] */
	private static final class Part {
		char[] names = new char[1 << 16];
		int length, size;
		int[] start = new int[1 << 12], record = new int[1 << 12], parent = new int[1 << 12];

		void add(ByteBuffer b, int at, int chars, int rec, int folder) {
			if (size + 1 >= start.length) {
				start = Arrays.copyOf(start, size * 2);
				record = Arrays.copyOf(record, size * 2);
				parent = Arrays.copyOf(parent, size * 2);
			}
			if (length + chars > names.length) {
				names = Arrays.copyOf(names, Math.max(length + chars, names.length * 2));
			}
			for (int i = 0; i < chars; i++) {
				names[length + i] = b.getChar(at + i * 2);
			}
			record[size] = rec;
			parent[size] = folder;
			length += chars;
			start[++size] = length;
		}
	}

	private final Part[] parts = new Part[NtfsTable.maxReaders()];
	/** First name of each part in the numbering of all the names */
	private final int[] offset = new int[parts.length + 1];
	private byte[] kind;
	/** Links described beyond the first record of their file: {record, kind} */
	private final List<int[]> lateLinks = new ArrayList<int[]>();
	/** The names in folder f are children[childStart[f]] ... children[childStart[f + 1] - 1] */
	private int[] childStart, children;

	private NtfsNames() {
	}

	static NtfsNames read(String device, BooleanSupplier stopped) throws IOException {
		NtfsNames names = new NtfsNames();
		NtfsTable.read(device, names, stopped);
		names.link();
		return names;
	}

	@Override
	public void start(int count) throws IOException {
		Runtime vm = Runtime.getRuntime();
		if (count * BYTES_PER_RECORD > vm.maxMemory() - vm.totalMemory() + vm.freeMemory()) {
			throw new IOException("Not enough memory for " + count + " records");
		}
		kind = new byte[count];
		for (int i = 0; i < parts.length; i++) {
			parts[i] = new Part();
		}
	}

	@Override
	public void record(int reader, ByteBuffer b, int off, int recordSize, int record, int base) {
		if (base < SYSTEM_RECORDS && base != NtfsTable.ROOT) {
			return;
		}
		int end = off + recordSize, tag = 0;
		for (int a = off + (b.getShort(off + 0x14) & 0xFFFF); a + 16 <= end;) {
			int type = b.getInt(a);
			int length = b.getInt(a + 4);
			if (type == -1 || length < 16 || a + length > end) {
				break;
			}
			int value = a + (b.getShort(a + 0x14) & 0xFFFF);
			if (b.get(a + 8) == 0) { // resident
				if (type == NtfsTable.FILE_NAME) {
					if (b.get(value + 0x41) != NtfsTable.NAMESPACE_DOS) {
						long folder = b.getLong(value) & NtfsTable.REFERENCE_MASK;
						// the root is the only one in itself; the files of $Extend are not files of the user
						if (base != NtfsTable.ROOT && folder < kind.length && (folder == NtfsTable.ROOT || folder >= SYSTEM_RECORDS)) {
							parts[reader].add(b, value + 0x42, b.get(value + 0x40) & 0xFF, base, (int) folder);
						}
						if (tag == 0 && (b.getInt(value + 0x38) & ATTRIBUTE_REPARSE_POINT) != 0) {
							tag = b.getInt(value + 0x3C);
						}
					}
				} else if (type == NtfsTable.REPARSE_POINT) {
					tag = b.getInt(value);
				}
			}
			a += length;
		}
		int link = tag == TAG_SYMLINK ? SYMLINK : tag == TAG_MOUNT_POINT ? JUNCTION : 0;
		if (record == base) {
			kind[base] = (byte) (USED | link | ((b.getShort(off + 0x16) & 2) != 0 ? DIRECTORY : 0));
		} else if (link != 0) {
			synchronized (lateLinks) { // the first record can be in the hands of another thread
				lateLinks.add(new int[] { base, link });
			}
		}
	}

	/** Groups the names by folder (counting sort) */
	private void link() {
		for (int[] late : lateLinks) {
			kind[late[0]] |= late[1];
		}
		int total = 0;
		int[] first = new int[kind.length + 1];
		for (int p = 0; p < parts.length; p++) {
			offset[p] = total;
			total += parts[p].size;
			for (int i = 0; i < parts[p].size; i++) {
				first[parts[p].parent[i] + 1]++;
			}
		}
		offset[parts.length] = total;
		for (int f = 0; f < kind.length; f++) {
			first[f + 1] += first[f];
		}
		int[] next = Arrays.copyOf(first, kind.length);
		children = new int[total];
		for (int p = 0; p < parts.length; p++) {
			for (int i = 0; i < parts[p].size; i++) {
				children[next[parts[p].parent[i]]++] = offset[p] + i;
			}
			parts[p].parent = null; // not needed any more
		}
		childStart = first;
	}

	/** An entry of a folder */
	static final class Child {
		final String name;
		final int record;
		final byte kind;

		Child(String name, int record, byte kind) {
			this.name = name;
			this.record = record;
			this.kind = kind;
		}

		boolean isDirectory() {
			return (kind & DIRECTORY) != 0;
		}
	}

	/** What is in a folder, in the order in which NTFS lists it */
	Child[] children(int folder) {
		int from = childStart[folder], n = 0;
		Child[] out = new Child[childStart[folder + 1] - from];
		for (int i = 0; i < out.length; i++) {
			int name = children[from + i], p = 0;
			while (offset[p + 1] <= name) {
				p++;
			}
			Part part = parts[p];
			int k = name - offset[p], record = part.record[k];
			if ((kind[record] & USED) != 0) {
				out[n++] = new Child(new String(part.names, part.start[k], part.start[k + 1] - part.start[k]), record, kind[record]);
			}
		}
		Child[] found = n == out.length ? out : Arrays.copyOf(out, n);
		Arrays.sort(found, (a, b) -> compare(a.name, b.name));
		return found;
	}

	/** Records of the folders inside another one, by name; links excluded */
	Map<String, Integer> folders(int folder) {
		Map<String, Integer> found = new HashMap<String, Integer>();
		if (folder >= 0) {
			for (Child c : children(folder)) {
				if (c.isDirectory() && (c.kind & (SYMLINK | JUNCTION)) == 0) {
					found.put(c.name, c.record);
				}
			}
		}
		return found;
	}

	/** Record of the folder with this name inside another one, -1 if there is none */
	int folderIn(int folder, String name) {
		return folders(folder).getOrDefault(name, -1);
	}

	private static int compare(String a, String b) {
		int n = Math.min(a.length(), b.length());
		for (int i = 0; i < n; i++) {
			char x = a.charAt(i), y = b.charAt(i);
			if (x != y) {
				x = Character.toUpperCase(x);
				y = Character.toUpperCase(y);
				if (x != y) {
					return x - y;
				}
			}
		}
		return a.length() - b.length();
	}
}
