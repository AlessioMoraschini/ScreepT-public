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
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.PrivateKey;
import java.util.Collections;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import updater.signing.AppIntegrity.Status;

public class ReleaseSignerTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private File release, app, updates;
	private PrivateKey key;

	private static void put(File dir, String path, String content) throws Exception {
		File file = new File(dir, path);
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
	}

	@Before
	public void aBuild() throws Exception {
		TestKeys author = new TestKeys("author");
		key = SigningKeys.load(author.file);
		UpdateTrust.useKeysForTests(Collections.singletonList(author.publicKey));
		release = tmp.newFolder("ScreepT_V1.2.3");
		app = new File(release, "Application");
		put(app, "ScreepT_1.2.3.jar", "new app");
		put(app, "ScreepT_Launcher.jar", "new launcher");
		put(app, "Resources_ScreepT/lib/js/format.js", "new script");
		// like the real build: the update package carries the jars but not lib
		updates = tmp.newFolder("updates");
		put(updates, "ScreepT_1.2.3.jar", "new app");
		put(updates, "ScreepT_Launcher.jar", "new launcher");
	}

	@After
	public void realKeys() {
		UpdateTrust.useKeysForTests(null);
	}

	@Test
	public void aFreshDownloadIsAuthentic() throws Exception {
		ReleaseSigner.signRelease(release, updates, key);
		assertEquals(Status.AUTHENTIC, AppIntegrity.verify(app).status);
		assertEquals("1.2.3", AppIntegrity.verify(app).version);
	}

	@Test
	public void anUpdatedInstallationIsAuthentic() throws Exception {
		ReleaseSigner.signRelease(release, updates, key);
		File installed = tmp.newFolder("installed");
		put(installed, "ScreepT_Launcher.jar", "old launcher");
		put(installed, "Resources_ScreepT/lib/js/format.js", "old script");
		put(installed, "updater.jar", "left behind by the update");
		for (java.nio.file.Path from : (Iterable<java.nio.file.Path>) Files.walk(updates.toPath())::iterator) {
			if (Files.isRegularFile(from)) {
				File to = new File(installed, updates.toPath().relativize(from).toString());
				to.getParentFile().mkdirs();
				Files.copy(from, to.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
		}
		assertEquals(Status.AUTHENTIC, AppIntegrity.verify(installed).status);
	}

	@Test
	public void updatesThatWereNeverSignedAreNotSent() {
		try {
			ReleaseSigner.requireSigned(updates);
			fail();
		} catch (IOException expected) {
			// no upload
		}
	}

	@Test
	public void updatesRebuiltAfterTheSignatureAreNotSent() throws Exception {
		ReleaseSigner.signRelease(release, updates, key);
		put(updates, "ScreepT_Launcher.jar", "rebuilt");
		try {
			ReleaseSigner.requireSigned(updates);
			fail();
		} catch (IOException expected) {
			// no upload
		}
	}

	@Test
	public void aLeftoverJarInTheUpdatesStopsTheRelease() throws Exception {
		put(updates, "ScreepT_1.2.2.jar", "previous version");
		try {
			ReleaseSigner.signRelease(release, updates, key);
			fail();
		} catch (IOException expected) {
			// no upload
		}
	}

	@Test
	public void aZipCannotBeSigned() throws Exception {
		File zip = tmp.newFile("ScreepT_V1.2.3.zip");
		try {
			ReleaseSigner.signRelease(zip, updates, key);
			fail();
		} catch (IOException expected) {
			assertFalse(new File(updates, AppIntegrity.FILE_NAME).exists());
		}
	}
}
