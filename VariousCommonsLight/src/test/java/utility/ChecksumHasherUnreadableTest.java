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
package utility;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.junit.Assume.assumeTrue;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import various.common.light.utility.hash.ChecksumHasher;
import various.common.light.utility.hash.HashingFunction;
import various.common.light.utility.hash.UnreadableFileException;

/** The hash guards updates and plugins: a file that could not be read used to pass the check, whatever the expected hash */
public class ChecksumHasherUnreadableTest {

	private static final HashingFunction SHA = HashingFunction.SHA512;

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();
	private File file;
	private String right;

	@Before
	public void file() throws Exception {
		file = write("updates.zip", "signed content");
		right = ChecksumHasher.getFileHashBuffered(file, SHA, true);
		assertEquals(128, right.length());
	}

	private File write(String name, String content) throws Exception {
		File written = new File(tmp.getRoot(), name);
		Files.write(written.toPath(), content.getBytes(StandardCharsets.UTF_8));
		return written;
	}

	/** Another program that holds the file: only on Windows nobody else can read it */
	private static RandomAccessFile hold(File file) throws Exception {
		assumeTrue(System.getProperty("os.name").startsWith("Windows"));
		RandomAccessFile holder = new RandomAccessFile(file, "rw");
		holder.getChannel().lock();
		return holder;
	}

	private static boolean check(File file, String expected) throws Throwable {
		boolean answer = ChecksumHasher.checkFileHash(file, expected, SHA);
		assertEquals("by file and by path", answer, ChecksumHasher.checkFileHash(file.getPath(), expected, SHA));
		return answer;
	}

	@Test
	public void aMissingFileIsNotTheRightOne() throws Throwable {
		assertFalse(check(new File(tmp.getRoot(), "missing.zip"), right));
	}

	@Test
	public void whatCannotBeReadIsNotTheRightOne() throws Throwable {
		assertFalse(check(tmp.newFolder("a folder"), right));
	}

	@Test
	public void aHeldFileIsNotTheRightOne() throws Throwable {
		try (RandomAccessFile holder = hold(file)) {
			assertFalse(check(file, right));
		}
		assertTrue(check(file, right));
	}

	@Test
	public void theContentDecides() throws Throwable {
		assertTrue(check(file, right));
		assertTrue(check(file, right.toLowerCase()));
		assertTrue("line of sha512sum", check(file, right.toLowerCase() + "  updates.zip"));
		assertTrue("line of sha512sum, binary", check(file, right.toLowerCase() + " *updates.zip"));
		assertTrue("line of openssl", check(file, "SHA512(updates.zip)= " + right));
		assertFalse(check(write("other.zip", "other content"), right));
	}

	@Test
	public void anExpectedHashThatIsNotAWholeOneIsNeverRight() throws Throwable {
		File missing = new File(tmp.getRoot(), "missing.zip");
		for (String expected : new String[] { null, "", "   ", "00", right.substring(1), right.substring(0, 64), right + "0", "0" + right }) {
			assertFalse(expected, check(file, expected));
			assertFalse(expected, check(missing, expected));
		}
	}

	@Test
	public void emptyIsNeverTheExpectedHash() {
		assertFalse(ChecksumHasher.isExpectedHash("", ""));
		assertFalse(ChecksumHasher.isExpectedHash("", "  " + right));
		assertFalse(ChecksumHasher.isExpectedHash(null, right));
		assertTrue(ChecksumHasher.isExpectedHash(right, " " + right + "\t"));
	}

	@Test
	public void aFileHeldForAnInstantIsWaitedFor() throws Exception {
		RandomAccessFile holder = hold(file);
		Thread release = new Thread(() -> {
			try {
				Thread.sleep(800);
				holder.close();
			} catch (Exception e) {
				throw new IllegalStateException(e);
			}
		});
		release.start();
		assertEquals(right, ChecksumHasher.getReadableFileHash(file, SHA, 20000));
		release.join();
	}

	@Test
	public void aFileHeldForLongIsSaidNotReadable() throws Exception {
		try (RandomAccessFile holder = hold(file)) {
			notReadable(file, 600, 600);
			notReadable(file, 0, 0);
		}
	}

	@Test
	public void aMissingFileIsNotWaitedFor() throws Exception {
		long start = System.nanoTime();
		notReadable(new File(tmp.getRoot(), "missing.zip"), 60000, 0);
		notReadable(tmp.getRoot(), 60000, 0);
		assertTrue((System.nanoTime() - start) / 1000000 < 10000);
	}

	private static void notReadable(File file, long wait, long atLeast) throws Exception {
		long start = System.nanoTime();
		try {
			ChecksumHasher.getReadableFileHash(file, SHA, wait);
			fail("read: " + file);
		} catch (UnreadableFileException e) {
			assertTrue(e.getMessage(), e.getMessage().contains(file.getName()));
			assertTrue((System.nanoTime() - start) / 1000000 >= atLeast);
		}
	}

	@Test
	public void twoFilesThatCannotBeReadAreNotEqual() throws Throwable {
		File missing = new File(tmp.getRoot(), "missing.zip");
		assertFalse(ChecksumHasher.equalsFilesChecksum(missing, new File(tmp.getRoot(), "missing too.zip"), SHA));
		assertFalse(ChecksumHasher.equalsFilesChecksum(file, missing, SHA));
		assertFalse(ChecksumHasher.equalsFilesChecksum(missing, file, SHA));
		assertTrue(ChecksumHasher.equalsFilesChecksum(file, write("copy.zip", "signed content"), SHA));
		assertFalse(ChecksumHasher.equalsFilesChecksum(file, write("other.zip", "other content"), SHA));
	}
}
