package updater.signing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.Collections;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.sun.nio.file.ExtendedOpenOption;

import various.common.light.utility.hash.ChecksumHasher;
import various.common.light.utility.hash.HashingFunction;

/** The check right before the copy: a wrong file is refused, one in use is waited for, one that cannot be read is not called a wrong one */
public class DownloadedUpdateTest {

	@Rule
	public final TemporaryFolder tmp = new TemporaryFolder();

	private File updater, zip, folder, extracted;

	@Before
	public void download() throws Exception {
		TestKeys author = new TestKeys("work");
		UpdateTrust.useKeysForTests(Collections.singletonList(author.publicKey));
		File dir = tmp.newFolder("UPDATES");
		folder = new File(dir, "updates");
		extracted = new File(folder, "lib/a.txt");
		assertTrue(extracted.getParentFile().mkdirs());
		write(extracted, "content");
		updater = tmp.newFile("updater.jar");
		write(updater, "updater");
		zip = new File(dir, "updates.zip");
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip.toPath()))) {
			out.putNextEntry(new ZipEntry("lib/a.txt"));
			out.write("content".getBytes(StandardCharsets.UTF_8));
		}
		byte[] manifest = ("updater.jar=" + hash(updater) + "\nupdates.zip=" + hash(zip) + "\n").getBytes(StandardCharsets.UTF_8);
		Files.write(new File(dir, "manifest.properties").toPath(), manifest);
		Files.write(new File(dir, "manifest.properties" + UpdateTrust.SIGNATURE_SUFFIX).toPath(), author.sign(manifest));
	}

	@After
	public void realKeys() {
		UpdateTrust.useKeysForTests(null);
	}

	private static void write(File file, String content) throws Exception {
		Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
	}

	private static String hash(File file) throws Exception {
		return ChecksumHasher.getFileHashBuffered(file, HashingFunction.SHA512, true);
	}

	private String problem() {
		return DownloadedUpdate.problem(updater, folder, true);
	}

	@Test
	public void whatTheAuthorSignedIsInstalled() {
		assertNull(problem());
	}

	@Test
	public void aWrongFileIsRefused() throws Exception {
		write(extracted, "changed");
		assertEquals("lib/a.txt was changed after the download", problem());
		write(extracted, "content");
		write(updater, "other");
		assertEquals("updater.jar is not the file signed by the author", problem());
	}

	@Test
	public void aFileThatIsNotThereIsNotAWrongOne() throws Exception {
		assertTrue(zip.delete());
		String problem = problem();
		assertTrue(problem, problem.startsWith("the update cannot be checked"));
		assertFalse(problem, problem.contains("signed by the author"));
	}

	/** An antivirus that reads what has just been downloaded */
	@Test
	public void aFileInUseIsWaitedFor() throws Exception {
		Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
		for (File file : new File[] { updater, zip, extracted }) {
			FileChannel other = FileChannel.open(file.toPath(), StandardOpenOption.READ, ExtendedOpenOption.NOSHARE_READ);
			Thread frees = new Thread(() -> {
				try {
					Thread.sleep(700);
					other.close();
				} catch (Exception e) {
					e.printStackTrace();
				}
			});
			frees.start();
			assertNull(file.getName(), problem());
			frees.join();
		}
	}
}
