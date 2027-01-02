package main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.Permission;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import updater.signing.StartupCheck;
import updater.signing.TestKeys;
import updater.signing.UpdateTrust;

/** The PC stops before every single thing the update does on the disk, one after the other: what is left must start */
public class InterruptedInstallTest {

	private static final String PROPERTIES = "resourcesFilePathsMappings.properties", LAUNCHER = "ScreepT_Launcher.jar";
	private static final String OLD = "1.0.0", NEW = "1.0.1";

	@Rule
	public final TemporaryFolder tmp = new TemporaryFolder();

	private TestKeys author;
	private SecurityManager before;
	private final long wait = MainStandAloneUpdater.FREE_FILES_MILLIS;

	@Before
	public void author() throws Exception {
		System.setProperty("screept.security.dir", tmp.newFolder("profile").getPath());
		MainStandAloneUpdater.FREE_FILES_MILLIS = 0; // the file that is refused is not worth waiting for
		author = new TestKeys("work");
		UpdateTrust.useKeysForTests(Collections.singletonList(author.publicKey));
		before = System.getSecurityManager();
		try {
			System.setSecurityManager(before);
		} catch (UnsupportedOperationException e) {
			Assume.assumeNoException("no security manager in this Java: it is what stops the update here", e);
		}
	}

	@After
	public void realKeys() {
		MainStandAloneUpdater.FREE_FILES_MILLIS = wait;
		UpdateTrust.useKeysForTests(null);
		System.clearProperty("screept.security.dir");
	}

	/** The power goes: not an exception, nothing of the update must run after it */
	private static final class PowerCut extends Error {
		private static final long serialVersionUID = 1L;
	}

	/** Called before every file that is written, moved or deleted. What is only copied beside is not counted: it changes nothing */
	private static final class CutAt extends SecurityManager {
		private final Thread installer = Thread.currentThread();
		private final int step;
		private final File refused;
		private int steps;
		private boolean off;

		CutAt(int step, File refused) {
			this.step = step;
			this.refused = refused;
		}

		private void next(String file) {
			if (Thread.currentThread() != installer || !off && file.contains("updates.install" + File.separator + "new")) {
				return;
			}
			if (off || steps++ == step) {
				off = true;
				throw new PowerCut();
			}
			try {
				if (refused != null && new File(file).equals(refused) && text(new File(refused.getParentFile(), LAUNCHER)).endsWith(NEW)) {
					throw new OutOfMemoryError("refused");
				}
			} catch (IOException e) {
				throw new IllegalStateException(e);
			}
		}

		@Override
		public void checkWrite(String file) {
			next(file);
		}

		@Override
		public void checkDelete(String file) {
			next(file);
		}

		@Override
		public void checkPermission(Permission permission) {
		}

		@Override
		public void checkPermission(Permission permission, Object context) {
		}
	}

	private static void write(File file, String content) throws IOException {
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
	}

	private static String text(File file) throws IOException {
		return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
	}

	private void version(File app, File root, String version) throws Exception {
		write(new File(app, "ScreepT_" + version + ".jar"), "application " + version);
		write(new File(app, LAUNCHER), "launcher " + version);
		write(new File(app, "Resources_ScreepT/lib/js/format.js"), "script " + version);
		write(new File(app, "Resources_ScreepT/lib/other.jar"), "library " + version);
		write(new File(app, "Resources_ScreepT/Icons/a.png"), "icon " + version);
		write(new File(app, PROPERTIES), "APP_VERSION=" + version);
		author.signProgramFiles(app, version);
		write(new File(root, "ScreepT.bat"), "starter " + version);
		write(new File(root, "ScreepT.sh"), "starter " + version);
		write(new File(root, "ScreepT.exe"), "exe " + version);
	}

	/** @return what stops the start after a cut at every step, "step: reason" */
	private List<String> cutEverywhere(boolean refused) throws Exception {
		List<String> stopped = new ArrayList<>();
		for (int step = 0;; step++) {
			assertTrue("it never ends", step < 2000);
			File folder = tmp.newFolder(), root = new File(folder, "ScreepT"), app = new File(root, "Application"), updates = new File(app, "UPDATES/updates");
			version(app, root, OLD);
			version(updates, new File(updates, "ROOT_DIR_APP_FILES"), NEW);
			CutAt cut = new CutAt(step, refused ? new File(app, PROPERTIES) : null);
			boolean done = false;
			System.setSecurityManager(cut);
			try {
				MainStandAloneUpdater.installAllOrNothing(updates, app);
				done = true;
			} catch (PowerCut expected) {
			} catch (OutOfMemoryError e) { // it fails at the last file, and not with an IOException: the others go back, and the cut can be there too
				done = true;
				assertTrue(e.toString(), refused);
				assertEquals("application " + OLD, text(new File(app, "ScreepT_" + OLD + ".jar")));
				assertEquals("library " + OLD, text(new File(app, "Resources_ScreepT/lib/other.jar")));
				assertEquals("starter " + OLD, text(new File(root, "ScreepT.bat")));
				assertEquals("APP_VERSION=" + OLD, text(new File(app, PROPERTIES)));
				assertTrue("the new jar goes away", !new File(app, "ScreepT_" + NEW + ".jar").exists());
			} finally {
				System.setSecurityManager(before);
			}
			String at = "cut at step " + step;
			// without these nothing starts, and half of one is as bad
			assertOneOfTheTwo(at, new File(app, PROPERTIES), "APP_VERSION=");
			assertOneOfTheTwo(at, new File(app, LAUNCHER), "launcher ");
			assertOneOfTheTwo(at, new File(app, "Resources_ScreepT/lib/other.jar"), "library ");
			assertOneOfTheTwo(at, new File(root, "ScreepT.exe"), "exe ");
			assertOneOfTheTwo(at, new File(root, "ScreepT.bat"), "starter ");
			assertOneOfTheTwo(at, new File(root, "ScreepT.sh"), "starter ");

			String jar = "ScreepT_" + OLD + ".jar"; // the settings of the launcher change only after the files
			String problem = StartupCheck.problem(app, OLD, false, jar);
			if (problem != null && StartupCheck.jarOfCutUpdate(app, jar) != null) {
				jar = StartupCheck.jarOfCutUpdate(app, jar);
				problem = StartupCheck.problem(app, OLD, false, jar);
			}
			assertTrue(at + ": " + jar, new File(app, jar).isFile());
			if (problem != null) {
				stopped.add(problem);
			}
			if (!refused && (done || step % 3 == 0)) { // and the update made again completes it
				MainStandAloneUpdater.installAllOrNothing(updates, app);
				assertEquals(at, "starter " + NEW, text(new File(root, "ScreepT.bat")));
				assertEquals(at, "icon " + NEW, text(new File(app, "Resources_ScreepT/Icons/a.png")));
				assertEquals(at, "APP_VERSION=" + NEW, text(new File(app, PROPERTIES)));
				assertEquals(at, null, StartupCheck.problem(app, NEW, false, "ScreepT_" + NEW + ".jar"));
				assertTrue(at, !new File(app, "UPDATES/updates.install").exists());
			}
			if (done) {
				assertTrue("the update was never stopped", step > 20);
				return stopped;
			}
		}
	}

	private static void assertOneOfTheTwo(String at, File file, String content) throws IOException {
		if (!file.isFile()) {
			fail(at + ": no " + file.getName());
		}
		String found = text(file);
		assertTrue(at + ": " + file.getName() + " is '" + found + "'", found.equals(content + OLD) || found.equals(content + NEW));
	}

	@Test
	public void theStartFindsItsFilesAfterACutAtAnyStep() throws Exception {
		List<String> stopped = cutEverywhere(false);
		// the files the author signs, and the signature, are three files: only between them the program is refused, with the way out written
		System.out.println("steps where the start is refused: " + stopped);
		for (String problem : stopped) {
			assertTrue(problem, problem.startsWith("modified: ") || problem.equals("the list of the program files is not signed by the author"));
		}
	}

	@Test
	public void alsoWhileTheOldFilesGoBack() throws Exception {
		List<String> stopped = cutEverywhere(true);
		System.out.println("going back, steps where the start is refused: " + stopped);
		assertTrue("the signed files went back too", stopped.size() > 3);
	}
}
