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
package updater.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.ClassRule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * The application update: new files over the old ones, old jar replaced, launcher ini updated, personal files kept.
 * Every scenario is a JVM of its own (the updater always ends with System.exit and takes seconds on its pauses): they
 * all run at the same time, in a folder each, and the tests check what each one left behind.
 */
public class UpdaterUpdateTest {

	@ClassRule
	public static TemporaryFolder tmp = new TemporaryFolder();

	private static final class Run {
		final File root, app;
		final String[] args;
		ChildJvm result;

		Run(String name, String... args) throws Exception {
			root = tmp.newFolder("ScreepT_V0_" + name);
			app = new File(root, "Application");
			assertTrue(app.mkdirs());
			this.args = args;
		}
	}

	private static final Map<String, Run> runs = new HashMap<String, Run>();

	@BeforeClass
	public static void runAllScenarios() throws Exception {
		Assume.assumeFalse(java.awt.GraphicsEnvironment.isHeadless());
		runs.put("ok", new Run("ok", "ok"));
		runs.put("badhash", new Run("badhash", "badhash"));
		runs.put("missing", new Run("missing", "missing"));
		runs.put("unsigned", new Run("unsigned", "unsigned"));
		runs.put("older", new Run("older", "older"));
		runs.put("olderUnlisted", new Run("olderUnlisted", "olderUnlisted"));
		runs.put("edited", new Run("edited", "edited"));
		runs.put("added", new Run("added", "added"));
		runs.put("destRefused", new Run("destRefused", "ok", "back up the current=Yes;not valid=No", "cancel"));
		runs.put("askAgain", new Run("askAgain", "ok", "back up the current=Cancel;exit the update=No;back up the current=No"));
		runs.put("cancelConfirmed", new Run("cancelConfirmed", "ok", "back up the current=Cancel;exit the update=Yes"));
		runs.put("noini", new Run("noini", "noini"));
		runs.put("locked", new Run("locked", "locked", "back up the current=No;lib=No"));
		runs.put("lockedroot", new Run("lockedroot", "lockedroot", "back up the current=No;license.txt=No"));
		runs.put("readonly", new Run("readonly", "readonly"));
		runs.put("openlog", new Run("openlog", "openlog"));
		runs.put("fail", new Run("fail", "fail"));
		runs.put("noexitOk", new Run("noexitOk", "noexit:ok"));
		runs.put("noexitBadhash", new Run("noexitBadhash", "noexit:badhash"));
		ExecutorService pool = Executors.newFixedThreadPool(4);
		try {
			List<Future<?>> done = new ArrayList<Future<?>>();
			for (final Run r : runs.values()) {
				done.add(pool.submit(new Callable<Void>() {
					@Override
					public Void call() throws Exception {
						r.result = ChildJvm.run(UpdaterUpdateScenario.class, r.app, 120, r.args);
						return null;
					}
				}));
			}
			for (Future<?> f : done)
				f.get();
		} finally {
			pool.shutdown();
		}
	}

	private static String text(File f) throws Exception {
		return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
	}

	private static ChildJvm ended(String name, int exitCode) {
		ChildJvm r = runs.get(name).result;
		assertEquals(r.output, exitCode, r.exitCode);
		return r;
	}

	@Test
	public void updatesFilesAndLauncherReference() throws Exception {
		ChildJvm r = ended("ok", 0);
		Run run = runs.get("ok");
		assertFalse(r.output, r.output.contains("RETURNED"));
		assertTrue(r.output, r.output.contains("back up the current installation")); // asked, answered "No"
		assertEquals("new", text(new File(run.app, "ScreepT_new.jar")));
		assertEquals("dep", text(new File(run.app, "lib/dep.jar")));
		assertFalse("the old jar is deleted", new File(run.app, "ScreepT_old.jar").exists());
		assertEquals("personal file", text(new File(run.app, "keep_me.txt")));
		String ini = text(new File(run.app, "LAUNCHER/Launcher_Configuration.ini")).replace(" ", "");
		assertTrue(ini, ini.contains("jarToLaunch=ScreepT_new.jar"));
		String props = text(new File(run.app, "resourcesFilePathsMappings.properties"));
		assertTrue("new properties from the update: " + props, props.contains("OTHER=new"));
		assertTrue("the proxy setting of the user survives the update: " + props, props.contains("proxy.example"));
		assertEquals("files for the parent folder (licenses, launcher) go one level up", "license", text(new File(run.root, "license.txt")));
	}

	@Test
	public void licensesAreThoseOfTheInstalledVersion() throws Exception {
		ended("ok", 0);
		File root = runs.get("ok").root;
		File licenses = new File(root, "Libraries_licenses");
		assertFalse(new File(licenses, "Removed_License.html").exists());
		assertFalse(new File(licenses, "detailedReport/plugins/removed.html").exists());
		assertEquals("new", text(new File(licenses, "Kept_License.html")));
		assertEquals("new", text(new File(licenses, "detailedReport/added.html")));
		assertEquals("only the licenses are aligned", "personal file", text(new File(root, "my_notes.html")));
	}

	@Test
	public void licensesStayWhenTheUpdateHasNoneOrIsRefused() throws Exception {
		for (String name : new String[] { "noini", "badhash" }) {
			ended(name, 0);
			assertEquals(name, "old", text(new File(runs.get(name).root, "Libraries_licenses/Removed_License.html")));
			assertEquals(name, "old", text(new File(runs.get(name).root, "Libraries_licenses/Kept_License.html")));
		}
	}

	@Test
	public void refusedWhenTheHashDoesNotMatch() throws Exception {
		ChildJvm r = ended("badhash", 0);
		Run run = runs.get("badhash");
		assertTrue(r.output, r.output.contains("DIALOG:"));
		assertTrue("nothing is touched", new File(run.app, "ScreepT_old.jar").exists());
		assertFalse(new File(run.app, "ScreepT_new.jar").exists());
		assertFalse(new File(run.app, "lib/dep.jar").exists());
	}

	private static void assertNotInstalled(String name, String reason) {
		ChildJvm r = ended(name, 0);
		Run run = runs.get(name);
		assertTrue(r.output, r.output.contains(reason));
		assertTrue("nothing is touched", new File(run.app, "ScreepT_old.jar").exists());
		assertFalse(new File(run.app, "ScreepT_new.jar").exists());
		assertFalse(new File(run.app, "lib/dep.jar").exists());
	}

	@Test
	public void refusedWhenTheManifestIsNotSigned() {
		assertNotInstalled("unsigned", "the signature of the manifest is missing");
	}

	@Test
	public void updateFromAnApplicationUpTo117IsAcceptedWhenTheProgramFilesAreSigned() throws Exception {
		ended("older", 0);
		assertEquals("new", text(new File(runs.get("older").app, "ScreepT_new.jar")));
	}

	@Test
	public void updateFromAnApplicationUpTo117IsRefusedWithoutTheSignedList() {
		assertNotInstalled("olderUnlisted", "the program files of the update are not the ones signed by the author");
	}

	@Test
	public void refusedWhenAnExtractedFileWasChangedAfterTheDownload() {
		assertNotInstalled("edited", "lib/dep.jar was changed after the download");
	}

	@Test
	public void refusedWhenAFileWasAddedToTheExtractedUpdate() {
		assertNotInstalled("added", "lib/evil.jar was added after the download");
	}

	@Test
	public void missingUpdatesAreReportedAndNothingChanges() throws Exception {
		ChildJvm r = ended("missing", 0);
		Run run = runs.get("missing");
		assertTrue(r.output, r.output.contains("DIALOG:"));
		assertTrue(new File(run.app, "ScreepT_old.jar").exists());
		assertFalse(new File(run.app, "ScreepT_new.jar").exists());
	}

	@Test
	public void backupDestinationRefusedThenUpdateGoesOn() throws Exception {
		ChildJvm r = ended("destRefused", 0);
		assertTrue(r.output, r.output.contains("not valid"));
		assertEquals("new", text(new File(runs.get("destRefused").app, "ScreepT_new.jar")));
	}

	@Test
	public void cancelledQuestionAsksAgainBeforeUpdating() throws Exception {
		ChildJvm r = ended("askAgain", 0);
		assertTrue(r.output, r.output.contains("Exit the update procedure"));
		assertEquals("new", text(new File(runs.get("askAgain").app, "ScreepT_new.jar")));
	}

	@Test
	public void cancelAndConfirmLeavesTheOldVersion() throws Exception {
		ended("cancelConfirmed", 0);
		Run run = runs.get("cancelConfirmed");
		assertTrue("nothing is updated", new File(run.app, "ScreepT_old.jar").exists());
		assertFalse(new File(run.app, "ScreepT_new.jar").exists());
	}

	/** A file in use, and the user gives up: the previous version is all there and the launcher starts it */
	@Test
	public void anUpdateThatCannotBeCompletedPutsTheOldFilesBack() throws Exception {
		Assume.assumeTrue(File.separatorChar == '\\');
		ChildJvm r = ended("locked", 0);
		File app = runs.get("locked").app;
		assertTrue(r.output, r.output.contains("dep.jar"));
		assertEquals("old dep", text(new File(app, "lib/dep.jar")));
		assertEquals("old", text(new File(app, "ScreepT_old.jar")));
		assertFalse(new File(app, "ScreepT_new.jar").exists());
		assertTrue(text(new File(app, "resourcesFilePathsMappings.properties")).contains("OTHER=old"));
		assertTrue(text(new File(app, "LAUNCHER/Launcher_Configuration.ini")).contains("ScreepT_old.jar"));
	}

	/** The same when the file is one of the folder above: the application must not go on alone to the new version */
	@Test
	public void aStarterThatCannotBeReplacedStopsTheWholeUpdate() throws Exception {
		Assume.assumeTrue(File.separatorChar == '\\');
		ChildJvm r = ended("lockedroot", 0);
		File app = runs.get("lockedroot").app, root = app.getParentFile();
		assertTrue(r.output, r.output.contains("license.txt"));
		assertEquals("old dep", text(new File(root, "license.txt")));
		assertEquals("old", text(new File(root, "Libraries_licenses/Kept_License.html")));
		assertTrue(new File(root, "Libraries_licenses/Removed_License.html").exists());
		assertEquals("old", text(new File(app, "ScreepT_old.jar")));
		assertFalse(new File(app, "ScreepT_new.jar").exists());
		assertFalse(new File(app, "ROOT_DIR_APP_FILES").exists());
		assertTrue(text(new File(app, "LAUNCHER/Launcher_Configuration.ini")).contains("ScreepT_old.jar"));
	}

	/** The logs of the pack are often open in another window: this must not stop the update */
	@Test
	public void aLogOpenInAnotherProgramDoesNotStopTheUpdate() throws Exception {
		ended("openlog", 0);
		File app = runs.get("openlog").app;
		assertEquals("new", text(new File(app, "ScreepT_new.jar")));
		assertEquals("new log", text(new File(app, "LOG/trace.log")));
	}

	@Test
	public void readOnlyFilesAreUpdatedToo() throws Exception {
		ended("readonly", 0);
		File app = runs.get("readonly").app;
		assertEquals("dep", text(new File(app, "lib/dep.jar")));
		assertTrue(text(new File(app, "LAUNCHER/Launcher_Configuration.ini")).contains("ScreepT_new.jar"));
		assertFalse(new File(app, "ScreepT_old.jar").exists());
	}

	@Test
	public void updateWorksWithoutLauncherIni() throws Exception {
		ended("noini", 0);
		Run run = runs.get("noini");
		assertEquals("new", text(new File(run.app, "ScreepT_new.jar")));
		assertTrue("without a reference the old jar cannot be removed", new File(run.app, "ScreepT_old.jar").exists());
	}

	@Test
	public void updateThatCannotExitStillCompletesAndRunsItsFinalSteps() throws Exception {
		ChildJvm r = ended("noexitOk", 0);
		Run run = runs.get("noexitOk");
		assertEquals("new", text(new File(run.app, "ScreepT_new.jar")));
		assertFalse("the old jar is deleted", new File(run.app, "ScreepT_old.jar").exists());
		assertTrue("the exit is asked and refused: " + r.output, r.output.contains("EXIT BLOCKED"));
		assertTrue(r.output, r.output.contains("RETURNED"));
	}

	@Test
	public void refusedUpdateThatCannotExitReportsTheErrorAndStillCloses() throws Exception {
		ChildJvm r = ended("noexitBadhash", 0);
		Run run = runs.get("noexitBadhash");
		assertTrue(r.output, r.output.contains("EXIT BLOCKED"));
		assertTrue("nothing is touched", new File(run.app, "ScreepT_old.jar").exists());
		assertFalse(new File(run.app, "ScreepT_new.jar").exists());
	}

	@Test
	public void brokenToolCommandEndsWithFailureCode() throws Exception {
		ChildJvm r = ended("fail", 1);
		assertTrue(r.output, r.output.contains("PROCESS FAILED"));
	}
}
