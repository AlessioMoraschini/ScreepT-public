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
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import various.common.light.utility.log.SafeLogger;

/**
 * The signal file of a running application: it says that the application is open, and brings it the files another start asks to open.
 * Beside it a lock file, held while the process lives (the system frees it also after a crash): a signal file left behind by an
 * application that was killed does not look like a running one.
 */
public final class InstanceSignal {

	private static final SafeLogger logger = new SafeLogger(InstanceSignal.class);

	private static final String ALIVE = ".alive";
	private static final String TURN = ".turn";
	private static final String AT_START = ".open";
	/** Left by a start that failed long ago: nobody is waiting for those files any more */
	private static final long AT_START_MAX_AGE_MS = 2 * 60 * 1000L;
	/** When the first launcher left its files: for this time its application is surely about to take also the ones of the others */
	private static final String SINCE = "since";
	private static final long STARTING_MS = 5 * 1000L;

	/** Never closed: the lock lasts as long as the process */
	private static RandomAccessFile heldFile;

	private InstanceSignal() {
	}

	/** The application calls it at start, after writing the signal file */
	public static synchronized void holdAlive(File signal) {
		if (heldFile != null) {
			return;
		}
		File alive = new File(signal.getPath() + ALIVE);
		RandomAccessFile file = null;
		try {
			file = new RandomAccessFile(alive, "rw");
			if (file.getChannel().tryLock() != null) {
				heldFile = file;
				return;
			}
			file.close(); // another instance holds it
		} catch (IOException | OverlappingFileLockException e) {
			logger.warn("No lock on " + alive + ", the signal file alone tells that the application is running", e);
			closeQuietly(file);
			alive.delete();
		}
	}

	/** True if the signal file is there and its application is alive (or it cannot be known) */
	public static boolean isRunning(File signal) {
		if (!signal.exists()) {
			return false;
		}
		File alive = new File(signal.getPath() + ALIVE);
		if (!alive.exists()) {
			return true;
		}
		try (RandomAccessFile file = new RandomAccessFile(alive, "rw"); FileLock lock = file.getChannel().tryLock()) {
			return lock == null;
		} catch (IOException | OverlappingFileLockException e) {
			return true;
		}
	}

	/** Adds the files to the ones not taken yet: several starts together (a selection opened from the file manager) lose nothing */
	public static void sendFiles(File signal, String keyPrefix, File... files) throws IOException {
		try (RandomAccessFile turn = new RandomAccessFile(signal.getPath() + TURN, "rw"); FileLock lock = turn.getChannel().lock()) {
			Properties content = read(signal);
			add(content, keyPrefix, files);
			write(content, signal);
		}
	}

	private static void add(Properties content, String keyPrefix, File... files) throws IOException {
		int free = 0;
		for (File file : files) {
			String path;
			try {
				path = file.getCanonicalPath();
			} catch (IOException e) {
				logger.error("Not a valid path, the other files are opened: " + file, e);
				continue;
			}
			while (content.getProperty(keyPrefix + free) != null) {
				free++;
			}
			content.setProperty(keyPrefix + free, path);
		}
	}

	/** The files to open, removed from the signal file; empty if there are none */
	public static List<File> takeFiles(File signal, String keyPrefix) throws IOException {
		List<File> files;
		try (RandomAccessFile turn = new RandomAccessFile(signal.getPath() + TURN, "rw"); FileLock lock = turn.getChannel().lock()) {
			Properties content = read(signal);
			files = take(content, keyPrefix);
			if (!files.isEmpty()) {
				write(content, signal);
			}
		}
		return files;
	}

	private static List<File> take(Properties content, String keyPrefix) {
		List<File> files = new ArrayList<>();
		for (int i = 0; content.getProperty(keyPrefix + i) != null; i++) {
			String path = content.getProperty(keyPrefix + i).trim();
			content.remove(keyPrefix + i);
			if (!path.isEmpty()) {
				files.add(new File(path));
			}
		}
		return files;
	}

	/**
	 * The launcher leaves here the files for the application it is starting: no command line, so any name is fine and the starter stays the same.
	 * True if another launcher left its own a moment ago (a selection opened from the file manager): its application takes these too, no need for a second one.
	 */
	public static boolean leaveForStart(File signal, String keyPrefix, File... files) throws IOException {
		File parent = signal.getAbsoluteFile().getParentFile();
		if (parent != null) {
			parent.mkdirs();
		}
		File left = new File(signal.getPath() + AT_START);
		try (RandomAccessFile turn = new RandomAccessFile(left.getPath() + TURN, "rw"); FileLock lock = turn.getChannel().lock()) {
			dropIfOld(left);
			long now = System.currentTimeMillis();
			Properties content = read(left);
			boolean starting = now - Long.parseLong(content.getProperty(SINCE, "0")) < STARTING_MS;
			if (!starting) {
				content.setProperty(SINCE, String.valueOf(now));
			}
			add(content, keyPrefix, files);
			write(content, left);
			return starting;
		}
	}

	/** The files left by the launchers for this start, only once; empty if there are none */
	public static List<File> takeForStart(File signal, String keyPrefix) throws IOException {
		File left = new File(signal.getPath() + AT_START);
		if (!left.exists()) {
			return new ArrayList<>();
		}
		// removed before leaving the turn: a file added in the meantime would be lost
		try (RandomAccessFile turn = new RandomAccessFile(left.getPath() + TURN, "rw"); FileLock lock = turn.getChannel().lock()) {
			dropIfOld(left);
			List<File> files = take(read(left), keyPrefix);
			left.delete();
			return files;
		}
	}

	private static void dropIfOld(File left) {
		if (left.exists() && System.currentTimeMillis() - left.lastModified() > AT_START_MAX_AGE_MS) {
			left.delete();
		}
	}

	private static Properties read(File signal) throws IOException {
		Properties content = new Properties();
		if (signal.exists()) {
			try (InputStream in = Files.newInputStream(signal.toPath())) {
				content.load(in);
			}
		}
		return content;
	}

	private static void write(Properties content, File signal) throws IOException {
		try (OutputStream out = Files.newOutputStream(signal.toPath())) {
			content.store(out, null);
		}
	}

	private static void closeQuietly(RandomAccessFile file) {
		try {
			if (file != null) {
				file.close();
			}
		} catch (IOException e) {
			logger.debug("Cannot close the lock file");
		}
	}
}
