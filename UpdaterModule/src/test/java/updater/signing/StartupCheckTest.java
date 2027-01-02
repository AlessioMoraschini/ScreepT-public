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
package updater.signing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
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

public class StartupCheckTest {

	@Rule
	public final TemporaryFolder tmp = new TemporaryFolder();

	private File app;
	private TestKeys author;

	@Before
	public void signedInstallation() throws Exception {
		System.setProperty(SecurityPolicy.DIR_PROPERTY, tmp.newFolder("profile").getPath());
		author = new TestKeys("work");
		UpdateTrust.useKeysForTests(Collections.singletonList(author.publicKey));
		app = tmp.newFolder("Application");
		write("ScreepT_1.0.0.jar", "app");
		write("ScreepT_Launcher.jar", "launcher");
		AppIntegrity.write(app, "1.0.0", SigningKeys.load(author.file));
	}

	@After
	public void realKeys() {
		UpdateTrust.useKeysForTests(null);
		System.clearProperty(SecurityPolicy.DIR_PROPERTY);
	}

	private void write(String name, String content) throws Exception {
		Files.write(new File(app, name).toPath(), content.getBytes(StandardCharsets.UTF_8));
	}

	@Test
	public void anUntouchedInstallationStarts() {
		assertNull(StartupCheck.problem(app, "1.0.0", false));
	}

	@Test
	public void aModifiedFileStops() throws Exception {
		write("ScreepT_1.0.0.jar", "patched");
		assertEquals("modified: ScreepT_1.0.0.jar", StartupCheck.problem(app, "1.0.0", false));
	}

	@Test
	public void aMissingFileStops() {
		assertTrue(new File(app, "ScreepT_Launcher.jar").delete());
		assertEquals("missing: ScreepT_Launcher.jar", StartupCheck.problem(app, "1.0.0", false));
	}

	@Test
	public void aForeignJarStopsButALeftoverOfAnUpdateDoesNot() throws Exception {
		write("ScreepT_0.9.118.jar", "previous version, still locked when the update ran");
		assertNull(StartupCheck.problem(app, "1.0.0", false));
		write("helper.jar", "foreign");
		assertEquals("added: helper.jar", StartupCheck.problem(app, "1.0.0", false));
	}

	@Test
	public void aScriptDroppedByTheNewVersionIsRemovedByTheUpdateAndDoesNotStopIt() throws Exception {
		File batch = new File(app, "Resources_ScreepT/lib/batch");
		assertTrue(batch.mkdirs());
		write("Resources_ScreepT/lib/batch/old.bat", "used by 1.0.0");
		AppIntegrity.write(app, "1.0.0", SigningKeys.load(author.file));
		java.util.Set<String> before = AppIntegrity.listed(app);
		// the update: 1.0.1 has no old.bat, and copying files over never deletes anything
		assertTrue(new File(batch, "old.bat").renameTo(new File(tmp.getRoot(), "aside")));
		AppIntegrity.write(app, "1.0.1", SigningKeys.load(author.file));
		assertTrue(new File(tmp.getRoot(), "aside").renameTo(new File(batch, "old.bat")));
		assertNotNull(StartupCheck.problem(app, "1.0.1", false));
		AppIntegrity.removeLeftovers(app, before);
		assertFalse(new File(batch, "old.bat").exists());
		assertNull(StartupCheck.problem(app, "1.0.1", false));
	}

	/** The PC stopped after the new files and before the launcher settings: it still names the jar of before */
	@Test
	public void afterACutUpdateTheSignedJarIsTheOneToStart() throws Exception {
		write("ScreepT_0.9.136.jar", "previous version");
		assertNotNull(StartupCheck.problem(app, "1.0.0", false, "ScreepT_0.9.136.jar"));
		assertEquals("ScreepT_1.0.0.jar", StartupCheck.jarOfCutUpdate(app, "ScreepT_0.9.136.jar"));
		assertNull("already right", StartupCheck.jarOfCutUpdate(app, "ScreepT_1.0.0.jar"));
		assertNull("newer: not an update that was cut", StartupCheck.jarOfCutUpdate(app, "ScreepT_1.0.1.jar"));
		assertNull("somebody's jar", StartupCheck.jarOfCutUpdate(app, "other.jar"));
		assertNull("another folder", StartupCheck.jarOfCutUpdate(app, "../ScreepT_0.9.136.jar"));
		write("helper.jar", "foreign");
		assertNull("the files are not the signed ones", StartupCheck.jarOfCutUpdate(app, "ScreepT_0.9.136.jar"));
	}

	/** They would stay for ever: no later update knows them */
	@Test
	public void theJarsOfOlderVersionsAreLeftovers() throws Exception {
		write("ScreepT_0.9.136.jar", "previous version");
		write("ScreepT_1.0.1.jar", "newer");
		write("other.jar", "not of ScreepT");
		assertEquals(Collections.singletonList(new File(app, "ScreepT_0.9.136.jar")), StartupCheck.leftoverJars(app, "ScreepT_1.0.0.jar"));
		assertTrue("the one in use is not a signed file", StartupCheck.leftoverJars(app, "ScreepT_1.0.1.jar").isEmpty());
		assertTrue(StartupCheck.leftoverJars(app, "other.jar").isEmpty());
		assertTrue(new File(app, AppIntegrity.FILE_NAME).delete());
		assertTrue("no list: nothing is touched", StartupCheck.leftoverJars(app, "ScreepT_1.0.0.jar").isEmpty());
	}

	/** It chooses a jar: never one that the signature does not cover */
	@Test
	public void afterACutUpdateNothingElseIsEverStarted() throws Exception {
		String old = "ScreepT_0.9.136.jar", right = "ScreepT_1.0.0.jar";
		write(old, "previous version");
		write("ScreepT_9.9.9.jar", "not in the list");
		assertEquals(right, StartupCheck.jarOfCutUpdate(app, old));
		assertNull(StartupCheck.jarOfCutUpdate(app, "ScreepT_9.9.9.jar"));
		for (String name : new String[] { "", ".", "ScreepT_.jar", "ScreepT_..jar", "ScreepT_99999999999999999999.jar", "screept_0.9.136.jar", old + " ", old + "\n", "./" + old, old + ":x", "\u0000" }) {
			String jar = StartupCheck.jarOfCutUpdate(app, name);
			assertTrue(name, jar == null || jar.equals(right));
		}
		File sig = new File(app, AppIntegrity.FILE_NAME + UpdateTrust.SIGNATURE_SUFFIX);
		byte[] signature = Files.readAllBytes(sig.toPath());
		Files.write(sig.toPath(), new byte[64]);
		assertNull("not signed", StartupCheck.jarOfCutUpdate(app, old));
		Files.write(sig.toPath(), signature);
		write(right, "changed");
		assertNull("the new jar was changed", StartupCheck.jarOfCutUpdate(app, old));

		File outside = tmp.newFile("any.jar");
		Files.write(outside.toPath(), "app".getBytes(StandardCharsets.UTF_8));
		assertTrue(new File(app, right).delete());
		try {
			Files.createSymbolicLink(new File(app, right).toPath(), outside.toPath());
		} catch (java.io.IOException | UnsupportedOperationException e) {
			return; // Windows without the right to make links
		}
		assertNull("a link to another folder", StartupCheck.jarOfCutUpdate(app, old));
	}

	@Test
	public void deletingTheSignatureIsNotAWayIn() {
		assertTrue(new File(app, AppIntegrity.FILE_NAME + UpdateTrust.SIGNATURE_SUFFIX).delete());
		assertNotNull(StartupCheck.problem(app, "1.0.0", false));
		assertNull("versions before the signed ones", StartupCheck.problem(app, "0.9.117", false));
		assertNotNull("unsigned files of a signed version", StartupCheck.problem(app, "0.9.118", false));
		assertNull("the author's own builds", StartupCheck.problem(app, "1.0.0", true));
	}

	@Test
	public void aListSignedBySomebodyElseStopsEvenTheAuthor() throws Exception {
		AppIntegrity.write(app, "1.0.0", SigningKeys.load(new TestKeys("stranger").file));
		assertNotNull(StartupCheck.problem(app, "1.0.0", true));
	}

	@Test
	public void onlyASignedJarIsStarted() throws Exception {
		assertNull(StartupCheck.problem(app, "1.0.0", false, "ScreepT_1.0.0.jar"));
		write("ScreepT_0.9.1.jar", "named like a leftover of an update, but the ini points to it");
		assertNotNull(StartupCheck.problem(app, "1.0.0", false, "ScreepT_0.9.1.jar"));
		File outside = tmp.newFile("ScreepT_1.0.0.jar");
		assertNotNull(StartupCheck.problem(app, "1.0.0", false, outside.getPath()));
		assertNotNull(StartupCheck.problem(app, "1.0.0", false, "../ScreepT_1.0.0.jar"));
	}

	@Test
	public void anEditedVersionNumberDoesNotMakeAnOfficialReleaseABeta() {
		assertEquals("1.0.0", SecurityPolicy.stricter("1.0.0", "0.9.1"));
		assertEquals("9.9.9", SecurityPolicy.stricter("0.9.117", "9.9.9"));
		assertEquals("0.9.117", SecurityPolicy.stricter("0.9.117", "0.9.1"));
		assertEquals("0.9.1", SecurityPolicy.stricter(null, "0.9.1"));
	}

	@Test
	public void theInstallationFolderCannotSwitchTheChecksOff() throws Exception {
		File planted = new File(app, "Resources_ScreepT");
		assertTrue(planted.mkdirs());
		write("Resources_ScreepT/security.properties", "skipLocalSecurityChecks=true");
		assertFalse(SecurityPolicy.isSkipped(app));
		SecurityPolicy.setSkipped(app, true);
		assertTrue(SecurityPolicy.isSkipped(app));
		assertFalse("one choice per installation", SecurityPolicy.isSkipped(tmp.newFolder("another")));
	}

	@Test
	public void strictFromTheFirstOfficialReleaseUnlessTheUserSaysOtherwise() throws Exception {
		assertFalse(SecurityPolicy.isOfficial("0.9.117"));
		assertTrue(SecurityPolicy.isOfficial("0.9.118"));
		assertTrue(SecurityPolicy.isOfficial("1.0.0"));
		assertTrue(SecurityPolicy.isOfficial("1.2.3"));
		assertTrue(SecurityPolicy.mayContinueAnyway("0.9.117", app));
		assertFalse(SecurityPolicy.mayContinueAnyway("0.9.118", app));
		assertFalse(SecurityPolicy.mayContinueAnyway("1.0.0", app));
		SecurityPolicy.setSkipped(app, true);
		assertTrue(SecurityPolicy.mayContinueAnyway("1.0.0", app));
		SecurityPolicy.setSkipped(app, false);
		assertFalse(SecurityPolicy.mayContinueAnyway("1.0.0", app));
		assertEquals("1.0.0", SecurityPolicy.versionOfJar("ScreepT_1.0.0.jar"));
	}
}
