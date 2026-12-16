package updater.signing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import updater.signing.AppIntegrity.Report;
import updater.signing.AppIntegrity.Status;

public class AppIntegrityTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private File app;
	private TestKeys author;

	private File put(String path, String content) throws Exception {
		File file = new File(app, path);
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
		return file;
	}

	@Before
	public void signedApp() throws Exception {
		app = tmp.newFolder("Application");
		author = new TestKeys("author");
		UpdateTrust.useKeysForTests(Collections.singletonList(author.publicKey));
		put("ScreepT.jar", "code");
		put("Resources_ScreepT/lib/batch/run.bat", "echo hi");
		put("CONFIG.ini", "settings");
		AppIntegrity.write(app, "1.2.3", SigningKeys.load(author.file));
	}

	@After
	public void realKeys() {
		UpdateTrust.useKeysForTests(null);
	}

	@Test
	public void untouched() throws Exception {
		Report report = AppIntegrity.verify(app);
		assertEquals(Status.AUTHENTIC, report.status);
		assertEquals("1.2.3", report.version);
		assertEquals(2, report.files);
	}

	@Test
	public void settingsAndDataCanChange() throws Exception {
		put("CONFIG.ini", "other settings");
		put("LOG/trace.log", "lines");
		assertEquals(Status.AUTHENTIC, AppIntegrity.verify(app).status);
	}

	@Test
	public void aModifiedJar() throws Exception {
		put("ScreepT.jar", "c0de");
		Report report = AppIntegrity.verify(app);
		assertEquals(Status.ALTERED, report.status);
		assertEquals(Collections.singletonList("ScreepT.jar"), report.modified);
	}

	@Test
	public void aMissingScript() throws Exception {
		new File(app, "Resources_ScreepT/lib/batch/run.bat").delete();
		assertEquals(Collections.singletonList("Resources_ScreepT/lib/batch/run.bat"), AppIntegrity.verify(app).missing);
	}

	@Test
	public void aJarThatWasSlippedIn() throws Exception {
		put("evil.jar", "boo");
		Report report = AppIntegrity.verify(app);
		assertEquals(Status.ALTERED, report.status);
		assertEquals(Collections.singletonList("evil.jar"), report.added);
	}

	@Test
	public void librariesOfPluginsDoNotMakeTheAppAltered() throws Exception {
		put("Resources_ScreepT/lib/tess4j.jar", "plugin");
		put("Resources_ScreepT/lib/tessdata/win32-x86-64/libtesseract.dll", "plugin");
		Report report = AppIntegrity.verify(app);
		assertEquals(Status.AUTHENTIC, report.status);
		assertTrue(report.added.isEmpty());
		assertEquals(2, report.unchecked.size());
	}

	@Test
	public void aScriptSlippedIntoTheFoldersOfTheApp() throws Exception {
		put("Resources_ScreepT/lib/batch/evil.bat", "boo");
		put("Resources_ScreepT/lib/js/evil.js", "boo");
		put("Resources_ScreepT/lib/evil.exe", "boo");
		Report report = AppIntegrity.verify(app);
		assertEquals(Status.ALTERED, report.status);
		assertEquals(3, report.added.size());
		assertTrue(report.unchecked.isEmpty());
	}

	@Test
	public void noSignatureAtAll() throws Exception {
		new File(app, AppIntegrity.FILE_NAME + ".sig").delete();
		assertEquals(Status.UNSIGNED, AppIntegrity.verify(app).status);
	}

	@Test
	public void theListWasRewritten() throws Exception {
		File list = new File(app, AppIntegrity.FILE_NAME);
		String text = new String(Files.readAllBytes(list.toPath()), StandardCharsets.UTF_8);
		Files.write(list.toPath(), text.replace("1.2.3", "9.9.9").getBytes(StandardCharsets.UTF_8));
		assertEquals(Status.BAD_SIGNATURE, AppIntegrity.verify(app).status);
	}

	@Test
	public void signedBySomeoneElse() throws Exception {
		AppIntegrity.write(app, "1.2.3", SigningKeys.load(new TestKeys("stranger").file));
		assertEquals(Status.BAD_SIGNATURE, AppIntegrity.verify(app).status);
	}

	@Test
	public void aSignedFileThatIsNotAList() throws Exception {
		byte[] other = "version=1\nsomething else\nentirely\n".getBytes(StandardCharsets.UTF_8);
		Files.write(new File(app, AppIntegrity.FILE_NAME).toPath(), other);
		Files.write(new File(app, AppIntegrity.FILE_NAME + ".sig").toPath(), author.sign(other));
		assertTrue(AppIntegrity.verify(app).status == Status.BAD_SIGNATURE);
	}
}
