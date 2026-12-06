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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import various.common.light.i18n.I18n;

/** The analysis behind the file properties window: checksums and text statistics in one pass, folder walk, metadata */
public class FileInspectorTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	////////// HELPERS ////////////////

	@Test
	public void agoPicksTheRightUnitAndIgnoresTheFuture() {
		long now = 10_000_000_000L;
		assertEquals(I18n.t("props.just_now"), FileInspector.ago(now - 59_000, now));
		assertEquals(I18n.fmt("props.minutes_ago", 1L), FileInspector.ago(now - 60_000, now));
		assertEquals(I18n.fmt("props.hours_ago", 2L), FileInspector.ago(now - 2 * 3_600_000L, now));
		assertEquals(I18n.fmt("props.days_ago", 3L), FileInspector.ago(now - 3 * 86_400_000L, now));
		assertEquals(I18n.fmt("props.days_ago", 729L), FileInspector.ago(now - 729 * 86_400_000L, now));
		assertEquals(I18n.fmt("props.years_ago", 2L), FileInspector.ago(now - 730 * 86_400_000L, now));
		assertEquals("", FileInspector.ago(now + 5_000, now));
	}

	@Test
	public void extensionOnlyForFilesWithARealOne() throws IOException {
		assertEquals("txt", FileInspector.extension(new File("a.TXT")));
		assertEquals("gz", FileInspector.extension(new File("a.tar.gz")));
		assertEquals("", FileInspector.extension(new File(".gitignore")));
		assertEquals("", FileInspector.extension(new File("name.")));
		assertEquals("", FileInspector.extension(new File("README")));
		assertEquals("", FileInspector.extension(tmp.newFolder("folder.d")));
	}

	@Test
	public void hexAndGrouping() {
		assertEquals("00ff7f80", FileInspector.hex(new byte[] { 0, (byte) 0xFF, 0x7F, (byte) 0x80 }));
		assertEquals("", FileInspector.hex(new byte[0]));
		assertEquals(new java.text.DecimalFormat("#,##0").format(1234567), FileInspector.grouped(1234567));
	}

	@Test
	public void encodingFromBomOrContent() {
		assertEquals("UTF-8 (BOM)", enc(new byte[] { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'a' }));
		assertEquals("UTF-16 LE (BOM)", enc(new byte[] { (byte) 0xFF, (byte) 0xFE, 'a', 0 }));
		assertEquals("UTF-16 BE (BOM)", enc(new byte[] { (byte) 0xFE, (byte) 0xFF, 0, 'a' }));
		assertEquals("ASCII", enc("plain text".getBytes(StandardCharsets.US_ASCII)));
		assertEquals("ASCII", enc(new byte[0]));
		assertEquals("UTF-8", enc("perché è così".getBytes(StandardCharsets.UTF_8)));
		assertEquals(I18n.t("props.encoding_ansi"), enc("perché".getBytes(StandardCharsets.ISO_8859_1)));
		// a short buffer that is only the BOM prefix is not a BOM
		assertEquals(I18n.t("props.encoding_ansi"), enc(new byte[] { (byte) 0xEF, (byte) 0xBB }));
	}

	@Test
	public void multiByteCharacterCutByTheSampleIsStillUtf8() {
		byte[] data = new byte[65536 + 10];
		Arrays.fill(data, (byte) 'a');
		byte[] euro = "€".getBytes(StandardCharsets.UTF_8); // 3 bytes across the 64 KB sample end
		System.arraycopy(euro, 0, data, 65535, 3);
		assertEquals("UTF-8", FileInspector.guessEncoding(data, data.length));
	}

	@Test
	public void lineEndingLabels() {
		assertEquals("-", FileInspector.endings(0, 0, 0));
		assertEquals("CRLF (Windows)", FileInspector.endings(0, 0, 4));
		assertEquals("LF (Unix)", FileInspector.endings(3, 0, 0));
		assertEquals("CR (old Mac)", FileInspector.endings(0, 2, 0));
		String mixed = FileInspector.endings(1, 2, 3);
		assertTrue(mixed, mixed.startsWith(I18n.t("props.eol_mixed")) && mixed.contains("CRLF 3") && mixed.contains("LF 1") && mixed.contains("CR 2"));
	}

	////////// CONTENT ////////////////

	@Test
	public void scanGivesTheSameChecksumsAsTheJdkAndCountsLines() throws Exception {
		byte[] data = "one\r\ntwo\nthree\rfour".getBytes(StandardCharsets.US_ASCII);
		List<Integer> progress = new ArrayList<>();
		FileInspector.Content c = FileInspector.scan(new ByteArrayInputStream(data), data.length, progress::add, () -> false);
		assertChecksums(data, c);
		assertFalse(c.binary);
		assertEquals("ASCII", c.encoding);
		assertEquals(4, c.lines);
		assertTrue(c.endings, c.endings.contains("CRLF 1") && c.endings.contains("LF 1") && c.endings.contains("CR 1"));
		assertEquals(Arrays.asList(1000), progress);
	}

	@Test
	public void lastLineEndingDoesNotAddALine() throws Exception {
		assertEquals(2, scan("a\nb\n").lines);
		assertEquals(2, scan("a\r\nb\r\n").lines);
		assertEquals("CRLF (Windows)", scan("a\r\nb\r\n").endings);
		assertEquals(1, scan("\n").lines);
		assertEquals(1, scan("x").lines);
		assertEquals("-", scan("x").endings);
	}

	@Test
	public void emptyStreamHasTheEmptyChecksumsAndNoLines() throws Exception {
		FileInspector.Content c = scan("");
		assertEquals("d41d8cd98f00b204e9800998ecf8427e", c.md5);
		assertEquals("00000000", c.crc32);
		assertEquals(0, c.lines);
		assertEquals("-", c.endings);
	}

	@Test
	public void crlfSplitBetweenTwoReadsIsOneCrlf() throws Exception {
		byte[] data = "ab\r\ncd\r\n".getBytes(StandardCharsets.US_ASCII);
		// the stream gives 3 bytes at a time, and sometimes nothing: "ab\r" | "\ncd" | "\r\n"
		InputStream chunks = new ByteArrayInputStream(data) {
			private boolean empty;

			@Override
			public synchronized int read(byte[] b, int off, int len) {
				empty = !empty;
				return empty && available() > 0 ? 0 : super.read(b, off, Math.min(3, len));
			}
		};
		FileInspector.Content c = FileInspector.scan(chunks, data.length, p -> {
		}, () -> false);
		assertEquals("CRLF (Windows)", c.endings);
		assertEquals(2, c.lines);
		assertChecksums(data, c);
	}

	@Test
	public void zeroByteAtTheStartMeansBinary() throws Exception {
		byte[] data = { 'P', 'K', 0, 3, '\n', '\n' };
		FileInspector.Content c = FileInspector.scan(new ByteArrayInputStream(data), data.length, p -> {
		}, () -> false);
		assertTrue(c.binary);
		assertEquals(0, c.lines);
		assertEquals("", c.endings);
		assertChecksums(data, c);
	}

	@Test
	public void cancelledScanGivesNothing() throws Exception {
		assertNull(FileInspector.scan(new ByteArrayInputStream(new byte[10]), 10, p -> {
		}, () -> true));
	}

	@Test
	public void scanOfAFileOverOneBuffer() throws Exception {
		File file = tmp.newFile("big.txt");
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		for (int i = 0; i < 200_000; i++) {
			out.write(("line " + i + "\n").getBytes(StandardCharsets.US_ASCII));
		}
		byte[] data = out.toByteArray();
		Files.write(file.toPath(), data);
		List<Integer> progress = new ArrayList<>();
		FileInspector.Content c = FileInspector.scan(file, progress::add, () -> false);
		assertEquals(200_000, c.lines);
		assertEquals("LF (Unix)", c.endings);
		assertChecksums(data, c);
		assertTrue(progress.stream().allMatch(p -> p >= 0 && p <= 1000));
	}

	////////// FOLDER ////////////////

	@Test
	public void walkCountsFilesFoldersAndBytes() throws Exception {
		File root = tmp.newFolder("root");
		write(new File(root, "a.txt"), 10);
		File sub = new File(root, "sub/deeper");
		assertTrue(sub.mkdirs());
		write(new File(sub, "b.bin"), 1000);
		write(new File(root, "sub/c"), 0);
		FileInspector.FolderStats s = FileInspector.walk(root.toPath(), x -> {
		}, () -> false);
		assertEquals(3, s.files);
		assertEquals(2, s.folders);
		assertEquals(1010, s.bytes);
		assertFalse(s.partial);

		FileInspector.FolderStats empty = FileInspector.walk(tmp.newFolder("empty").toPath(), x -> {
		}, () -> false);
		assertEquals(0, empty.files + empty.folders + empty.bytes);
	}

	@Test
	public void walkStopsAtTheLimitOrWhenCancelled() throws Exception {
		File root = tmp.newFolder("many");
		for (int i = 0; i < 10; i++) {
			write(new File(root, "f" + i), 1);
		}
		FileInspector.FolderStats partial = FileInspector.walk(root.toPath(), x -> {
		}, () -> false, 4);
		assertTrue(partial.partial);
		assertEquals(5, partial.files);
		FileInspector.FolderStats cancelled = FileInspector.walk(root.toPath(), x -> {
		}, () -> true);
		assertEquals(0, cancelled.files);
		assertFalse(cancelled.partial);
	}

	////////// METADATA ////////////////

	@Test
	public void metaOfATextFileAndOfAFolder() throws Exception {
		File file = tmp.newFile("notes.txt");
		write(file, 5);
		FileInspector.Meta m = FileInspector.meta(file);
		assertEquals(file.getCanonicalPath(), m.realPath);
		assertFalse("volume", m.volume.isEmpty());
		assertFalse("owner", m.owner.isEmpty());
		assertEquals("", m.dimensions);
		assertEquals("", m.linkTarget);
		assertNotNull(m.attributes);

		FileInspector.Meta dir = FileInspector.meta(tmp.getRoot());
		assertEquals("", dir.mime);
		assertEquals("", dir.dimensions);
	}

	@Test
	public void imageSizeComesFromTheHeader() throws Exception {
		File png = tmp.newFile("pic.png");
		ImageIO.write(new BufferedImage(3000, 2000, BufferedImage.TYPE_INT_RGB), "png", png);
		String size = FileInspector.meta(png).dimensions;
		assertTrue(size, size.startsWith("3000 × 2000 px") && size.contains("PNG") && size.endsWith("6.00 MP"));

		File broken = tmp.newFile("broken.png");
		Files.write(broken.toPath(), "not an image".getBytes(StandardCharsets.US_ASCII));
		assertEquals("", FileInspector.meta(broken).dimensions);
		assertEquals("", FileInspector.imageSize(new File(tmp.getRoot(), "missing.png")));
	}

	@Test
	public void attributesOfAMissingPathAreEmpty() {
		assertEquals("", FileInspector.attributes(new File(tmp.getRoot(), "missing").toPath()));
	}

	////////// UTILS ////////////////

	private static String enc(byte[] data) {
		return FileInspector.guessEncoding(data, data.length);
	}

	private static FileInspector.Content scan(String text) throws IOException {
		byte[] data = text.getBytes(StandardCharsets.US_ASCII);
		return FileInspector.scan(new ByteArrayInputStream(data), data.length, p -> {
		}, () -> false);
	}

	private static void write(File file, int bytes) throws IOException {
		Files.write(file.toPath(), new byte[bytes]);
	}

	private static void assertChecksums(byte[] data, FileInspector.Content c) throws Exception {
		assertEquals(FileInspector.hex(MessageDigest.getInstance("MD5").digest(data)), c.md5);
		assertEquals(FileInspector.hex(MessageDigest.getInstance("SHA-1").digest(data)), c.sha1);
		assertEquals(FileInspector.hex(MessageDigest.getInstance("SHA-256").digest(data)), c.sha256);
		CRC32 crc = new CRC32();
		crc.update(data);
		assertEquals(String.format("%08x", crc.getValue()), c.crc32);
	}
}
