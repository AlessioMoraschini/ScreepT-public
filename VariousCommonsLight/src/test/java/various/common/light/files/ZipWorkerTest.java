package various.common.light.files;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** The updates and the releases travel in these zips: complete or refused */
public class ZipWorkerTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	@Test
	public void whatGoesInComesOut() throws Exception {
		File source = tmp.newFolder("source");
		byte[] data = new byte[200_001];
		new Random(1).nextBytes(data);
		Files.write(new File(source, "a.bin").toPath(), data);
		new File(source, "sub").mkdir();
		Files.write(new File(source, "sub/empty.txt").toPath(), new byte[0]);
		File zip = ZipWorker.zipFolderToFile(source.getPath(), new File(tmp.getRoot(), "out.zip"), true, true);
		assertNotNull(zip);
		File out = ZipWorker.unzipFile(zip.getPath(), tmp.newFolder("dest").getPath(), true);
		assertArrayEquals(data, Files.readAllBytes(new File(out, "a.bin").toPath()));
		assertEquals(0, new File(out, "sub/empty.txt").length());
	}

	/** On Windows a locked file cannot be read: it was skipped and the zip looked good */
	@Test
	public void aFileThatCannotBeReadMeansNoZip() throws Exception {
		Assume.assumeTrue(File.separatorChar == '\\');
		File source = tmp.newFolder("locked");
		File locked = new File(source, "a.txt");
		Files.write(locked.toPath(), new byte[10]);
		File zip = new File(tmp.getRoot(), "locked.zip");
		try (RandomAccessFile raf = new RandomAccessFile(locked, "rw"); FileLock lock = raf.getChannel().lock()) {
			assertNull(ZipWorker.zipFolderToFile(source.getPath(), zip, true, true));
		}
		assertFalse(zip.exists());
	}

	/** The target could not even be opened: what was there is still the file of the user */
	@Test
	public void aTargetThatCannotBeWrittenIsLeftAlone() throws Exception {
		File source = tmp.newFolder("src2");
		Files.write(new File(source, "a.txt").toPath(), new byte[3]);
		File target = tmp.newFile("mine.zip");
		byte[] mine = { 1, 2, 3, 4 };
		Files.write(target.toPath(), mine);
		Assume.assumeTrue(target.setReadOnly() && !Files.isWritable(target.toPath()));
		try {
			assertNull(ZipWorker.zipFolderToFile(source.getPath(), target, true, true));
			assertArrayEquals(mine, Files.readAllBytes(target.toPath()));
		} finally {
			target.setWritable(true);
		}
	}

	@Test
	public void entriesCannotLeaveTheDestination() throws Exception {
		File zip = tmp.newFile("evil.zip");
		try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
			out.putNextEntry(new ZipEntry("../../outside.txt"));
			out.write(1);
			out.closeEntry();
		}
		try {
			ZipWorker.unzipFile(zip.getPath(), tmp.newFolder("safe").getPath(), true);
			fail("the entry was written outside of the folder");
		} catch (IOException expected) {
			assertFalse(new File(tmp.getRoot(), "outside.txt").exists());
		}
	}

	/** The same name as an older zip, and one file that cannot be read: the older zip must still be there */
	@Test
	public void aZipThatFailsLeavesTheOneThatWasThere() throws Exception {
		Assume.assumeTrue(File.separatorChar == '\\');
		File source = tmp.newFolder("half"), zips = tmp.newFolder("zips");
		Files.write(new File(source, "a.txt").toPath(), new byte[10]);
		File locked = new File(source, "b.txt"), zip = new File(zips, "backup.zip");
		Files.write(locked.toPath(), new byte[10]);
		byte[] good = { 'P', 'K', 1, 2, 3 }; // enough to see that nobody touches it
		Files.write(zip.toPath(), good);
		try (RandomAccessFile raf = new RandomAccessFile(locked, "rw"); FileLock lock = raf.getChannel().lock()) {
			assertNull(ZipWorker.zipFolderToFile(source.getPath(), zip, true, true));
		}
		assertArrayEquals(new String[] { "backup.zip" }, zips.list());
		assertArrayEquals(good, Files.readAllBytes(zip.toPath()));
	}
}
