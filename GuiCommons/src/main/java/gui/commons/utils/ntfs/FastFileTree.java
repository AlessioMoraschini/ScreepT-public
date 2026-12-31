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
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.FileVisitor;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@link Files#walkFileTree(Path, FileVisitor)} with a shortcut for the big trees: when ScreepT has administrator rights on
 * Windows and the walk lasts more than a moment, the names of the drive are read from its Master File Table in the
 * background, and as soon as they are there the walk goes on from them, with no more disk access. The folders already
 * visited stay visited: nothing is seen twice, the order is the same.
 * <p>
 * Everywhere else (no rights, not NTFS, network, Linux, Mac) it is exactly {@code walkFileTree}. Two differences with the
 * table: the folders that cannot be opened are visited too, and the files of the last moments may be missing.
 */
public final class FastFileTree {

	/** A walk that ends before this is faster than the table */
	private static final long PATIENCE_MS = Long.getLong("screept.mft.patienceMs", 700);

	private FastFileTree() {
	}

	/** False with {@code -Dscreept.mft=false}, or when the raw drives cannot be opened */
	public static boolean isAvailable() {
		return !"false".equals(System.getProperty("screept.mft")) && NtfsTable.canReadVolumes();
	}

	public static void walk(Path root, FileVisitor<? super Path> visitor) throws IOException {
		if (isAvailable() && Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
			walk(root, visitor, null, PATIENCE_MS);
		} else {
			Files.walkFileTree(root, visitorOf(visitor));
		}
	}

	/** @param device where the table is, null = the drive of the root */
	static void walk(Path root, FileVisitor<? super Path> visitor, String device, long patienceMs) throws IOException {
		Walk walk = new Walk(root, visitor, device, patienceMs);
		try {
			walk.folder(root, null, -1, true);
		} finally {
			walk.ended = true; // the table is not needed any more
		}
	}

	@SuppressWarnings("unchecked")
	private static FileVisitor<Path> visitorOf(FileVisitor<? super Path> visitor) {
		return (FileVisitor<Path>) visitor;
	}

	/** An entry of a folder, from the disk (attributes known) or from the table (record known) */
	private static final class Entry {
		final Path path;
		final BasicFileAttributes attributes;
		final int record;

		Entry(Path path, BasicFileAttributes attributes, int record) {
			this.path = path;
			this.attributes = attributes;
			this.record = record;
		}
	}

	private static final class Walk {
		private final Path root;
		private final FileVisitor<? super Path> visitor;
		private final String device;
		private final long patienceMs;
		private final long start = System.nanoTime();
		/** The root as the drive knows it: no links, no substituted drives */
		private Path realRoot;
		private boolean asked;
		private volatile boolean ended;
		private volatile NtfsNames names;
		/** Folders seen on the disk in the root (links excluded): the table has to know them, or it is the one of another drive */
		private Set<String> rootFolders;
		private boolean checked;

		Walk(Path root, FileVisitor<? super Path> visitor, String device, long patienceMs) {
			this.root = root;
			this.visitor = visitor;
			this.device = device;
			this.patienceMs = patienceMs;
		}

		/**
		 * @param record of the folder in the table, -1 if not known
		 * @param inTable false beyond a junction: what is there has another path in the table
		 */
		FileVisitResult folder(Path dir, BasicFileAttributes attributes, int record, boolean inTable) throws IOException {
			List<Entry> entries;
			if (record >= 0) {
				FileVisitResult before = visitor.preVisitDirectory(dir, attributes);
				if (before != FileVisitResult.CONTINUE) {
					return before;
				}
				entries = fromTable(dir, record);
			} else {
				entries = new ArrayList<Entry>();
				FileVisitResult before = fromDisk(dir, entries);
				if (before != FileVisitResult.CONTINUE) {
					return before;
				}
				if (rootFolders == null) {
					rootFolders = new HashSet<String>();
					for (Entry e : entries) {
						if (e.attributes.isDirectory() && !e.attributes.isOther()) {
							rootFolders.add(e.path.getFileName().toString());
						}
					}
				}
			}
			Map<String, Integer> records = null; // of the folders listed from the disk, once the table is there
			for (Entry e : entries) {
				FileVisitResult result;
				if (e.attributes.isDirectory()) {
					boolean known = inTable && !e.attributes.isOther();
					int child = e.record;
					if (known && child < 0) {
						if (records == null && tableReady()) {
							records = names.folders(recordOf(dir));
						}
						child = records == null ? -1 : records.getOrDefault(e.path.getFileName().toString(), -1);
					}
					result = folder(e.path, e.attributes, known ? child : -1, known);
				} else {
					result = visitor.visitFile(e.path, e.attributes);
				}
				if (result == FileVisitResult.TERMINATE) {
					return result;
				}
				if (result == FileVisitResult.SKIP_SIBLINGS) {
					break;
				}
			}
			return visitor.postVisitDirectory(dir, null);
		}

		private List<Entry> fromTable(Path dir, int record) {
			NtfsNames.Child[] children = names.children(record);
			List<Entry> entries = new ArrayList<Entry>(children.length);
			for (NtfsNames.Child c : children) {
				Path path = dir.resolve(c.name);
				entries.add(new Entry(path, new TableAttributes(path, c), c.record));
			}
			return entries;
		}

		/** One folder with the attributes that come with its listing. The visitor is asked before reading it. */
		private FileVisitResult fromDisk(Path dir, List<Entry> entries) throws IOException {
			FileVisitResult[] answer = { FileVisitResult.CONTINUE };
			Files.walkFileTree(dir, EnumSet.noneOf(FileVisitOption.class), 1, new SimpleFileVisitor<Path>() {
				@Override
				public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes attributes) throws IOException {
					answer[0] = visitor.preVisitDirectory(d, attributes);
					return answer[0] == FileVisitResult.CONTINUE ? answer[0] : FileVisitResult.TERMINATE;
				}

				@Override
				public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
					entries.add(new Entry(file, attributes, -1));
					return FileVisitResult.CONTINUE;
				}

				@Override
				public FileVisitResult visitFileFailed(Path file, IOException e) throws IOException {
					FileVisitResult result = visitor.visitFileFailed(file, e);
					if (result != FileVisitResult.CONTINUE) {
						answer[0] = result;
					} else if (file.equals(dir)) { // not opened: no visit before nor after
						answer[0] = FileVisitResult.SKIP_SUBTREE;
					}
					return result;
				}

				@Override
				public FileVisitResult postVisitDirectory(Path d, IOException e) {
					return FileVisitResult.CONTINUE; // a listing cut half way: what was read is good
				}
			});
			return answer[0];
		}

		/** Asks for the table when it is time; true when it is there and it is the one of this root */
		private boolean tableReady() {
			if (!asked) {
				ask();
			}
			if (names != null && !checked) {
				checked = true;
				if (!names.folders(recordOf(root)).keySet().containsAll(rootFolders)) {
					names = null;
				}
			}
			return names != null;
		}

		/** Record of a folder, -1 if the table does not know it */
		private int recordOf(Path dir) {
			int record = NtfsTable.ROOT;
			for (Path name : realRoot) {
				record = names.folderIn(record, name.toString());
			}
			if (!dir.equals(root)) {
				for (Path name : root.relativize(dir)) {
					record = names.folderIn(record, name.toString());
				}
			}
			return record;
		}

		/** Starts reading the table: at once for a whole drive, after a while for a folder */
		private void ask() {
			boolean drive = root.toAbsolutePath().normalize().getParent() == null;
			if (!drive && System.nanoTime() - start < patienceMs * 1_000_000) {
				return;
			}
			asked = true;
			try {
				realRoot = root.toRealPath();
			} catch (IOException e) {
				return;
			}
			String volume = String.valueOf(realRoot.getRoot());
			if (!volume.matches("[A-Za-z]:\\\\")) {
				return; // network
			}
			Thread reader = new Thread(() -> {
				try {
					names = NtfsNames.read(device != null ? device : NtfsTable.device(volume.substring(0, 2)), () -> ended);
				} catch (IOException | RuntimeException | OutOfMemoryError e) {
					// the walk goes on from the disk
				}
			}, "mft-names");
			reader.setDaemon(true);
			reader.start();
		}
	}

	/** Kind from the table; size and dates, that few ask, from the file: the table on the disk can be late on them */
	private static final class TableAttributes implements BasicFileAttributes {
		private final Path path;
		private final NtfsNames.Child child;
		private BasicFileAttributes real;

		TableAttributes(Path path, NtfsNames.Child child) {
			this.path = path;
			this.child = child;
		}

		private BasicFileAttributes real() {
			if (real == null) {
				try {
					real = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
				} catch (IOException | SecurityException e) {
					return null; // deleted meanwhile
				}
			}
			return real;
		}

		@Override
		public boolean isDirectory() {
			return child.isDirectory() && !isSymbolicLink();
		}

		@Override
		public boolean isSymbolicLink() {
			return (child.kind & NtfsNames.SYMLINK) != 0;
		}

		@Override
		public boolean isOther() {
			return (child.kind & NtfsNames.JUNCTION) != 0;
		}

		@Override
		public boolean isRegularFile() {
			return !child.isDirectory() && !isSymbolicLink() && !isOther();
		}

		@Override
		public long size() {
			return real() == null ? 0 : real.size();
		}

		@Override
		public FileTime lastModifiedTime() {
			return real() == null ? FileTime.fromMillis(0) : real.lastModifiedTime();
		}

		@Override
		public FileTime lastAccessTime() {
			return real() == null ? FileTime.fromMillis(0) : real.lastAccessTime();
		}

		@Override
		public FileTime creationTime() {
			return real() == null ? FileTime.fromMillis(0) : real.creationTime();
		}

		@Override
		public Object fileKey() {
			return null;
		}
	}
}
