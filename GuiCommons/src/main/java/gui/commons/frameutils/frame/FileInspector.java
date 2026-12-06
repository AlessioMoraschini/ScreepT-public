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
package gui.commons.frameutils.frame;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileStore;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.DosFileAttributes;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.swing.filechooser.FileSystemView;

import various.common.light.i18n.I18n;
import various.common.light.utility.manipulation.ConversionUtils;

/**
 * What {@link FilePropertiesFrame} shows, without Swing: the metadata of a file (type, owner, attributes, volume, image size),
 * the statistics of a folder and, in one single read, the checksums and the text statistics of a file.
 */
public final class FileInspector {

	/** A folder walk stops after this many elements (the result is then partial) */
	public static final int MAX_FOLDER_ELEMENTS = 300000;
	private static final int BUFFER = 1 << 20;

	private FileInspector() {
	}

	////////// RESULTS ////////////////

	/** Metadata that may take a while to read (network drives, image headers) */
	public static final class Meta {
		public String realPath = "";
		public String type = "";
		public String mime = "";
		public String owner = "";
		public String attributes = "";
		public String volume = "";
		public String linkTarget = "";
		public String dimensions = "";
	}

	/** Number of files, sub folders and bytes of a folder; partial when the walk stopped at {@link #MAX_FOLDER_ELEMENTS} */
	public static final class FolderStats {
		public long files;
		public long folders;
		public long bytes;
		public boolean partial;

		FolderStats copy() {
			FolderStats c = new FolderStats();
			c.files = files;
			c.folders = folders;
			c.bytes = bytes;
			c.partial = partial;
			return c;
		}
	}

	/** Checksums and, for text, encoding, lines and line endings */
	public static final class Content {
		public String md5 = "";
		public String sha1 = "";
		public String sha256 = "";
		public String crc32 = "";
		public boolean binary;
		public String encoding = "";
		public long lines;
		public String endings = "";
	}

	////////// SMALL HELPERS ////////////////

	public static String grouped(long value) {
		return new DecimalFormat("#,##0").format(value);
	}

	/** Lower case extension of a file name, empty for folders, dot files and names ending with a dot */
	public static String extension(File file) {
		String name = file.getName();
		int dot = name.lastIndexOf('.');
		return !file.isDirectory() && dot > 0 && dot < name.length() - 1 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
	}

	/** "just now", "5 minutes ago"...; empty for a time in the future */
	public static String ago(long millis, long now) {
		long seconds = (now - millis) / 1000;
		if (seconds < 0) {
			return "";
		} else if (seconds < 60) {
			return I18n.t("props.just_now");
		} else if (seconds < 3600) {
			return I18n.fmt("props.minutes_ago", seconds / 60);
		} else if (seconds < 86400) {
			return I18n.fmt("props.hours_ago", seconds / 3600);
		} else if (seconds < 86400L * 730) {
			return I18n.fmt("props.days_ago", seconds / 86400);
		}
		return I18n.fmt("props.years_ago", seconds / (86400L * 365));
	}

	public static String hex(byte[] bytes) {
		StringBuilder sb = new StringBuilder(bytes.length * 2);
		for (byte b : bytes) {
			sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
		}
		return sb.toString();
	}

	/** BOM, then whether the beginning is valid UTF-8 (ASCII when it has no byte over 127) */
	public static String guessEncoding(byte[] data, int length) {
		if (length >= 3 && (data[0] & 0xFF) == 0xEF && (data[1] & 0xFF) == 0xBB && (data[2] & 0xFF) == 0xBF) {
			return "UTF-8 (BOM)";
		}
		if (length >= 2 && (data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xFE) {
			return "UTF-16 LE (BOM)";
		}
		if (length >= 2 && (data[0] & 0xFF) == 0xFE && (data[1] & 0xFF) == 0xFF) {
			return "UTF-16 BE (BOM)";
		}
		int sample = Math.min(length, 65536);
		boolean ascii = true;
		for (int i = 0; i < sample; i++) {
			if (data[i] < 0) {
				ascii = false;
				break;
			}
		}
		if (ascii) {
			return "ASCII";
		}
		try {
			// a multi-byte character cut by the end of the sample is not an error
			int end = sample;
			while (end > 0 && end < length && (data[end] & 0xC0) == 0x80) {
				end--;
			}
			StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
					.decode(ByteBuffer.wrap(data, 0, end));
			return "UTF-8";
		} catch (CharacterCodingException e) {
			return I18n.t("props.encoding_ansi");
		}
	}

	/** Label of the line endings found: none, one kind, or mixed with the counts */
	public static String endings(long lf, long cr, long crlf) {
		int kinds = (lf > 0 ? 1 : 0) + (cr > 0 ? 1 : 0) + (crlf > 0 ? 1 : 0);
		if (kinds == 0) {
			return "-";
		} else if (kinds > 1) {
			return I18n.t("props.eol_mixed") + " (CRLF " + grouped(crlf) + ", LF " + grouped(lf) + ", CR " + grouped(cr) + ")";
		}
		return crlf > 0 ? "CRLF (Windows)" : lf > 0 ? "LF (Unix)" : "CR (old Mac)";
	}

	////////// CONTENT: ONE PASS ////////////////

	/**
	 * Reads the stream once: MD5, SHA-1, SHA-256, CRC-32 and, unless a zero byte appears in the first 8 KB, encoding, lines and
	 * line endings. Progress goes from 0 to 1000 over total bytes; returns null when cancelled.
	 */
	public static Content scan(InputStream in, long total, IntConsumer progress, BooleanSupplier cancelled) throws IOException {
		MessageDigest m5;
		MessageDigest s1;
		MessageDigest s256;
		try {
			m5 = MessageDigest.getInstance("MD5");
			s1 = MessageDigest.getInstance("SHA-1");
			s256 = MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
		Content result = new Content();
		CRC32 crc = new CRC32();
		byte[] buffer = new byte[BUFFER];
		long done = 0;
		long lf = 0;
		long cr = 0;
		long crlf = 0;
		int previous = -1;
		boolean sniffed = false;
		long lastPublish = 0;
		long size = Math.max(1, total);
		int read;
		while ((read = in.read(buffer)) >= 0) {
			if (cancelled.getAsBoolean()) {
				return null;
			}
			if (read == 0) {
				continue;
			}
			m5.update(buffer, 0, read);
			s1.update(buffer, 0, read);
			s256.update(buffer, 0, read);
			crc.update(buffer, 0, read);
			if (!sniffed) {
				sniffed = true;
				for (int i = 0, sniff = Math.min(read, 8192); i < sniff; i++) {
					if (buffer[i] == 0) {
						result.binary = true;
						break;
					}
				}
				result.encoding = guessEncoding(buffer, read);
			}
			if (!result.binary) {
				for (int i = 0; i < read; i++) {
					byte b = buffer[i];
					if (b == '\n') {
						if (previous == '\r') {
							crlf++;
							cr--;
						} else {
							lf++;
						}
					} else if (b == '\r') {
						cr++;
					}
					previous = b;
				}
			}
			done += read;
			long now = System.currentTimeMillis();
			if (now - lastPublish > 80) {
				lastPublish = now;
				progress.accept((int) Math.min(1000, done * 1000 / size));
			}
		}
		result.md5 = hex(m5.digest());
		result.sha1 = hex(s1.digest());
		result.sha256 = hex(s256.digest());
		result.crc32 = String.format("%08x", crc.getValue());
		if (!result.binary) {
			boolean endsWithEol = previous == '\n' || previous == '\r';
			result.lines = done == 0 ? 0 : lf + cr + crlf + (endsWithEol ? 0 : 1);
			result.endings = endings(lf, cr, crlf);
		}
		return result;
	}

	public static Content scan(File file, IntConsumer progress, BooleanSupplier cancelled) throws IOException {
		try (InputStream in = Files.newInputStream(file.toPath())) {
			return scan(in, file.length(), progress, cancelled);
		}
	}

	////////// FOLDER ////////////////

	/** Walks the folder (unreadable entries are skipped); every ~150 ms a copy of the counts goes to the progress consumer */
	public static FolderStats walk(Path dir, Consumer<FolderStats> progress, BooleanSupplier cancelled) throws IOException {
		return walk(dir, progress, cancelled, MAX_FOLDER_ELEMENTS);
	}

	static FolderStats walk(Path dir, Consumer<FolderStats> progress, BooleanSupplier cancelled, long maxElements) throws IOException {
		final FolderStats stats = new FolderStats();
		final long[] lastPublish = { System.currentTimeMillis() };
		Files.walkFileTree(dir, new SimpleFileVisitor<Path>() {
			@Override
			public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
				stats.files++;
				stats.bytes += attrs.size();
				return step();
			}

			@Override
			public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes attrs) {
				if (!d.equals(dir)) {
					stats.folders++;
				}
				return step();
			}

			@Override
			public FileVisitResult visitFileFailed(Path file, IOException exc) {
				return FileVisitResult.CONTINUE;
			}

			private FileVisitResult step() {
				if (cancelled.getAsBoolean()) {
					return FileVisitResult.TERMINATE;
				}
				if (stats.files + stats.folders > maxElements) {
					stats.partial = true;
					return FileVisitResult.TERMINATE;
				}
				long now = System.currentTimeMillis();
				if (now - lastPublish[0] > 150) {
					lastPublish[0] = now;
					progress.accept(stats.copy());
				}
				return FileVisitResult.CONTINUE;
			}
		});
		return stats;
	}

	////////// METADATA ////////////////

	/** Every value that cannot be read stays empty */
	public static Meta meta(File file) {
		Meta m = new Meta();
		Path p = file.toPath();
		boolean directory = file.isDirectory();
		try {
			m.realPath = file.getCanonicalPath();
		} catch (IOException e) {
			m.realPath = file.getAbsolutePath();
		}
		try {
			String type = FileSystemView.getFileSystemView().getSystemTypeDescription(file);
			m.type = type == null ? "" : type;
		} catch (Throwable e) {
			// no description on this system
		}
		try {
			String probed = directory ? null : Files.probeContentType(p);
			m.mime = probed == null ? "" : probed;
		} catch (Throwable e) {
			// unknown type
		}
		try {
			m.owner = String.valueOf(Files.getOwner(p));
		} catch (Throwable e) {
			// no owner on this file system
		}
		m.attributes = attributes(p);
		try {
			if (Files.isSymbolicLink(p)) {
				m.linkTarget = String.valueOf(Files.readSymbolicLink(p));
			}
		} catch (Throwable e) {
			// not a readable link
		}
		try {
			FileStore store = Files.getFileStore(p);
			m.volume = store.toString() + "   ·   " + I18n.fmt("props.free_of", ConversionUtils.coolFileSize(store.getUsableSpace()),
					ConversionUtils.coolFileSize(store.getTotalSpace()));
		} catch (Throwable e) {
			// volume not available
		}
		String ext = extension(file);
		if (!ext.isEmpty() && ImageIO.getImageReadersBySuffix(ext).hasNext()) {
			m.dimensions = imageSize(file);
		}
		return m;
	}

	/** DOS flags (read only, hidden, system, archive) or, on POSIX systems, the permissions */
	static String attributes(Path p) {
		try {
			List<String> flags = new ArrayList<String>();
			try {
				DosFileAttributes dos = Files.readAttributes(p, DosFileAttributes.class);
				if (dos.isReadOnly()) {
					flags.add(I18n.t("props.read_only"));
				}
				if (dos.isHidden()) {
					flags.add(I18n.t("gui.hidden_file"));
				}
				if (dos.isSystem()) {
					flags.add(I18n.t("props.system"));
				}
				if (dos.isArchive()) {
					flags.add(I18n.t("props.archive"));
				}
			} catch (UnsupportedOperationException e) {
				return PosixFilePermissions.toString(Files.getPosixFilePermissions(p));
			}
			return String.join(", ", flags);
		} catch (Throwable e) {
			return "";
		}
	}

	/** Size and format read from the image header (the image is not decoded); empty when it cannot be read */
	static String imageSize(File file) {
		try (ImageInputStream in = ImageIO.createImageInputStream(file)) {
			Iterator<ImageReader> readers = in == null ? null : ImageIO.getImageReaders(in);
			if (readers == null || !readers.hasNext()) {
				return "";
			}
			ImageReader reader = readers.next();
			try {
				reader.setInput(in);
				int w = reader.getWidth(0);
				int h = reader.getHeight(0);
				return w + " × " + h + " px   ·   " + reader.getFormatName().toUpperCase(Locale.ROOT) + "   ·   "
						+ String.format(Locale.ROOT, "%.2f", w * (double) h / 1000000.0) + " MP";
			} finally {
				reader.dispose();
			}
		} catch (Throwable e) {
			return "";
		}
	}
}
