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
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/**
 * Reads the records of the Master File Table of an NTFS drive: big reads of the table instead of one request per folder.
 * The pieces are read by several threads at once (one read at a time leaves an NVMe idle: measured 2.5 GB in 5.9 s
 * alone), each with its own handle, and parsed by the thread that read them. Needs the raw volume ({@code \\.\C:}), that
 * is administrator rights: without them {@link #read} throws and the caller lists the folders.
 */
public final class NtfsTable {

	/** Record of the root folder of every NTFS volume */
	public static final int ROOT = 5;
	/** Types of the attributes of a record */
	public static final int STANDARD_INFORMATION = 0x10, ATTRIBUTE_LIST = 0x20, FILE_NAME = 0x30, DATA = 0x80, REPARSE_POINT = 0xC0;
	public static final int NAMESPACE_DOS = 2;
	public static final long REFERENCE_MASK = 0xFFFFFFFFFFFFL;

	private static final int FILE_SIGNATURE = 0x454C4946; // "FILE"
	private static final int CHUNK = 8 << 20, READERS = 8;

	/** Receives the records, from several threads at once */
	public interface Visitor {
		/** Called once, before the records */
		void start(int count) throws IOException;

		/**
		 * One record in use.
		 *
		 * @param reader number of the calling thread, from 0 to {@link NtfsTable#maxReaders()} excluded
		 * @param base record of the file: another one than {@code record} for the records beyond the first one of a file
		 */
		void record(int reader, ByteBuffer b, int off, int recordSize, int record, int base) throws IOException;
	}

	private static volatile Boolean volumeAccess;

	private NtfsTable() {
	}

	public static int maxReaders() {
		return READERS;
	}

	/** True if raw volumes can be opened, that is Windows and administrator rights (tried once, on the system drive) */
	public static boolean canReadVolumes() {
		if (volumeAccess == null) {
			boolean ok = false;
			if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("win")) {
				String drive = System.getenv("SystemDrive");
				try (RandomAccessFile raw = new RandomAccessFile(device(drive == null ? "C:" : drive), "r")) {
					ok = true;
				} catch (IOException | SecurityException e) {
					// no administrator rights
				}
			}
			volumeAccess = ok;
		}
		return volumeAccess;
	}

	/** @param drive like {@code C:} */
	public static String device(String drive) {
		return "\\\\.\\" + drive;
	}

	/**
	 * @param device see {@link #device}; the image of a volume works too
	 * @throws IOException not NTFS, no administrator rights, unexpected table, stopped
	 */
	public static void read(String device, Visitor visitor, BooleanSupplier stopped) throws IOException {
		try (RandomAccessFile raw = new RandomAccessFile(device, "r"); FileChannel channel = raw.getChannel()) {
			ByteBuffer boot = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);
			readFully(channel, boot, 0);
			if (boot.getLong(3) != 0x202020205346544EL) { // "NTFS    "
				throw new IOException(device + " is not NTFS");
			}
			int bytesPerSector = boot.getShort(0x0B) & 0xFFFF;
			int sectorsPerCluster = boot.get(0x0D) & 0xFF;
			if (sectorsPerCluster > 0x80) {
				sectorsPerCluster = 1 << (256 - sectorsPerCluster);
			}
			long cluster = (long) bytesPerSector * sectorsPerCluster;
			int perRecord = boot.get(0x40);
			int recordSize = perRecord < 0 ? 1 << -perRecord : (int) (perRecord * cluster);
			long mftOffset = boot.getLong(0x30) * cluster;

			// record 0 is the table itself: its data runs say where the rest is
			ByteBuffer first = ByteBuffer.allocate((int) Math.max(cluster, recordSize)).order(ByteOrder.LITTLE_ENDIAN);
			readFully(channel, first, mftOffset);
			if (first.getInt(0) != FILE_SIGNATURE || !fixup(first, 0, recordSize)) {
				throw new IOException("Unexpected $MFT record on " + device);
			}
			long[] runs = mftRuns(first, recordSize);
			long tableSize = runs[0];
			int count = (int) Math.min(Integer.MAX_VALUE - 8, tableSize / recordSize);
			visitor.start(count);

			// pieces of the table: {position on the disk, bytes, first record}
			List<long[]> pieces = new ArrayList<long[]>();
			long done = 0;
			for (int i = 1; i + 1 < runs.length && done < tableSize; i += 2) {
				long position = runs[i] * cluster, left = Math.min(runs[i + 1] * cluster, tableSize - done);
				while (left > 0) {
					long n = Math.min(CHUNK, left);
					n -= n % recordSize;
					if (n == 0) {
						break;
					}
					pieces.add(new long[] { position, n, done / recordSize });
					position += n;
					left -= n;
					done += n;
				}
			}
			readPieces(device, pieces, recordSize, count, visitor, stopped);
		}
	}

	private static void readPieces(String device, List<long[]> pieces, int recordSize, int count, Visitor visitor, BooleanSupplier stopped)
			throws IOException {
		AtomicInteger next = new AtomicInteger();
		Throwable[] failure = new Throwable[1];
		Thread[] readers = new Thread[Math.min(READERS, Math.max(1, pieces.size()))];
		for (int t = 0; t < readers.length; t++) {
			final int reader = t;
			readers[t] = new Thread(() -> {
				try (RandomAccessFile raw = new RandomAccessFile(device, "r"); FileChannel channel = raw.getChannel()) {
					ByteBuffer chunk = ByteBuffer.allocateDirect(CHUNK).order(ByteOrder.LITTLE_ENDIAN);
					for (int p; (p = next.getAndIncrement()) < pieces.size();) {
						if (stopped.getAsBoolean() || failure[0] != null) {
							return;
						}
						long[] piece = pieces.get(p);
						int n = (int) piece[1];
						chunk.clear().limit(n);
						readFully(channel, chunk, piece[0]);
						for (int off = 0; off + recordSize <= n; off += recordSize) {
							long record = piece[2] + off / recordSize;
							if (record < count) {
								visit(chunk, off, recordSize, (int) record, count, reader, visitor);
							}
						}
					}
				} catch (IOException | RuntimeException | OutOfMemoryError e) {
					synchronized (failure) {
						failure[0] = e;
					}
				}
			}, "mft-reader");
			readers[t].setDaemon(true);
			readers[t].start();
		}
		for (Thread t : readers) {
			try {
				t.join();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IOException("interrupted", e);
			}
		}
		if (failure[0] != null) {
			throw failure[0] instanceof IOException ? (IOException) failure[0] : new IOException(failure[0]);
		}
		if (stopped.getAsBoolean()) {
			throw new IOException("stopped");
		}
	}

	private static void visit(ByteBuffer b, int off, int recordSize, int record, int count, int reader, Visitor visitor) throws IOException {
		if (b.getInt(off) != FILE_SIGNATURE || !fixup(b, off, recordSize) || (b.getShort(off + 0x16) & 1) == 0) {
			return; // not a record, or a free one: a deleted file
		}
		long baseReference = b.getLong(off + 0x20) & REFERENCE_MASK;
		long base = baseReference == 0 ? record : baseReference;
		if (base < count) {
			visitor.record(reader, b, off, recordSize, record, (int) base);
		}
	}

	/** Puts back the last two bytes of every sector, saved in the update sequence array; false if torn */
	private static boolean fixup(ByteBuffer b, int off, int recordSize) {
		int usaOffset = b.getShort(off + 4) & 0xFFFF;
		int usaCount = b.getShort(off + 6) & 0xFFFF;
		if (usaCount < 2 || usaOffset + usaCount * 2 > recordSize) {
			return false;
		}
		int stride = recordSize / (usaCount - 1);
		short check = b.getShort(off + usaOffset);
		for (int i = 1; i < usaCount; i++) {
			int at = off + i * stride - 2;
			if (b.getShort(at) != check) {
				return false;
			}
			b.putShort(at, b.getShort(off + usaOffset + i * 2));
		}
		return true;
	}

	/** {size of the table, lcn, clusters, lcn, clusters...} from the unnamed $DATA of record 0 */
	private static long[] mftRuns(ByteBuffer b, int recordSize) throws IOException {
		for (int a = b.getShort(0x14) & 0xFFFF; a + 16 <= recordSize;) {
			int type = b.getInt(a);
			int length = b.getInt(a + 4);
			if (type == -1 || length < 16) {
				break;
			}
			if (type == DATA && b.get(a + 8) != 0 && (b.get(a + 9) & 0xFF) == 0) {
				List<Long> runs = new ArrayList<Long>();
				runs.add(b.getLong(a + 0x30));
				long lcn = 0;
				for (int r = a + (b.getShort(a + 0x20) & 0xFFFF); r < a + length && b.get(r) != 0;) {
					int header = b.get(r) & 0xFF;
					int lengthBytes = header & 0x0F, offsetBytes = header >> 4;
					long clusters = little(b, r + 1, lengthBytes, false);
					if (offsetBytes == 0) {
						throw new IOException("Sparse $MFT"); // never seen: better the folder listing
					}
					lcn += little(b, r + 1 + lengthBytes, offsetBytes, true);
					runs.add(lcn);
					runs.add(clusters);
					r += 1 + lengthBytes + offsetBytes;
				}
				long[] out = new long[runs.size()];
				for (int i = 0; i < out.length; i++) {
					out[i] = runs.get(i);
				}
				return out;
			}
			a += length;
		}
		throw new IOException("No $DATA in the $MFT record");
	}

	private static long little(ByteBuffer b, int at, int bytes, boolean signed) {
		long value = 0;
		for (int i = bytes - 1; i >= 0; i--) {
			value = value << 8 | b.get(at + i) & 0xFF;
		}
		if (signed && bytes > 0 && bytes < 8 && (b.get(at + bytes - 1) & 0x80) != 0) {
			value -= 1L << (bytes * 8);
		}
		return value;
	}

	private static void readFully(FileChannel channel, ByteBuffer buffer, long position) throws IOException {
		while (buffer.hasRemaining()) {
			if (channel.read(buffer, position + buffer.position()) < 0) {
				throw new IOException("End of the volume");
			}
		}
	}
}
