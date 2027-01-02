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
package main;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.attribute.PosixFilePermissions;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** The copy of an update over the installed files */
public class InstallAllOrNothingTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private static File write(File file, String text) throws IOException {
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), text.getBytes("UTF-8"));
		return file;
	}

	private static String text(File file) throws IOException {
		return new String(Files.readAllBytes(file.toPath()), "UTF-8");
	}

	/** Linux and Mac: a ScreepT.sh that is not executable any more does not start after the update */
	@Test
	public void theStarterIsStillExecutable() throws Exception {
		Assume.assumeTrue(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"));
		File updates = tmp.newFolder("UPDATES"), root = tmp.newFolder("ScreepT");
		write(new File(updates, "ScreepT.sh"), "new");
		File starter = write(new File(root, "ScreepT.sh"), "old");
		Files.setPosixFilePermissions(starter.toPath(), PosixFilePermissions.fromString("rwxr-xr-x"));

		MainStandAloneUpdater.installAllOrNothing(updates, root);

		assertEquals("new", text(starter));
		assertEquals("rwxr-xr-x", PosixFilePermissions.toString(Files.getPosixFilePermissions(starter.toPath())));
	}

	@Test
	public void newFilesArriveAndTheOthersStay() throws Exception {
		File updates = tmp.newFolder("UPDATES"), root = tmp.newFolder("ScreepT");
		write(new File(updates, "lib/a.jar"), "new");
		write(new File(updates, "b.jar"), "b");
		write(new File(root, "lib/a.jar"), "old");
		write(new File(root, "mine.txt"), "mine");

		MainStandAloneUpdater.installAllOrNothing(updates, root);

		assertEquals("new", text(new File(root, "lib/a.jar")));
		assertEquals("b", text(new File(root, "b.jar")));
		assertEquals("mine", text(new File(root, "mine.txt")));
		assertFalse("nothing left beside", new File(tmp.getRoot(), "UPDATES.install").exists());
	}

	@Test
	public void oneThatCannotBeWrittenPutsTheOthersBack() throws Exception {
		File updates = tmp.newFolder("UPDATES"), root = tmp.newFolder("ScreepT");
		write(new File(updates, "a.jar"), "new");
		write(new File(updates, "z/file"), "new");
		write(new File(root, "a.jar"), "old");
		write(new File(root, "z"), "a file where the update has a folder");
		try {
			MainStandAloneUpdater.installAllOrNothing(updates, root);
			assertTrue("should fail", false);
		} catch (IOException expected) {
			assertEquals("old", text(new File(root, "a.jar")));
			assertArrayEquals(new String[] { "a.jar", "z" }, sorted(root.list()));
			assertFalse("nothing left beside", new File(tmp.getRoot(), "UPDATES.install").exists());
		}
	}

	@Test
	public void aReadOnlyFileOfTheStartIsReplaced() throws Exception {
		File updates = tmp.newFolder("UPDATES"), root = tmp.newFolder("ScreepT"), jar = new File(root, "ScreepT_Launcher.jar");
		write(jar, "old");
		assertTrue(jar.setReadOnly());
		write(new File(updates, jar.getName()), "new");

		MainStandAloneUpdater.installAllOrNothing(updates, root);

		assertEquals("new", text(jar));
	}

	/** Written in place, a jar in use breaks the program that is reading it: the user must be asked instead */
	@Test
	public void aJarInUseIsNotTouched() throws Exception {
		Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
		File updates = tmp.newFolder("UPDATES"), root = tmp.newFolder("ScreepT"), jar = new File(root, "a.jar");
		try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(Files.newOutputStream(jar.toPath()))) {
			out.putNextEntry(new java.util.zip.ZipEntry("x"));
			out.write(new byte[1000]);
		}
		byte[] old = Files.readAllBytes(jar.toPath());
		write(new File(updates, "a.jar"), "new");
		long wait = MainStandAloneUpdater.FREE_FILES_MILLIS;
		MainStandAloneUpdater.FREE_FILES_MILLIS = 300;
		try (java.util.zip.ZipFile other = new java.util.zip.ZipFile(jar)) {
			MainStandAloneUpdater.installAllOrNothing(updates, root);
			org.junit.Assert.fail();
		} catch (IOException expected) {
			assertArrayEquals(old, Files.readAllBytes(jar.toPath()));
		} finally {
			MainStandAloneUpdater.FREE_FILES_MILLIS = wait;
		}
	}

	/** The PC stopped with a file put aside and the new one not there yet, and the second try fails too */
	@Test
	public void theOnlyCopyLeftByAnInterruptedTryGoesBack() throws Exception {
		File updates = tmp.newFolder("UPDATES"), root = tmp.newFolder("ScreepT");
		write(new File(tmp.getRoot(), "UPDATES.install/previous/lib/a.jar"), "old");
		write(new File(updates, "lib/a.jar"), "new");
		write(new File(updates, "z/file"), "new");
		write(new File(root, "z"), "a file where the update has a folder");
		try {
			MainStandAloneUpdater.installAllOrNothing(updates, root);
			org.junit.Assert.fail();
		} catch (IOException expected) {
			assertEquals("old", text(new File(root, "lib/a.jar")));
		}
	}

	/** The starters beside the application and the application are one version: if one cannot be replaced, none is */
	@Test
	public void theStartersAndTheApplicationChangeTogetherOrNotAtAll() throws Exception {
		for (String blocked : new String[] { "ROOT_DIR_APP_FILES/z/file", "z/file" }) {
			File base = tmp.newFolder(), updates = new File(base, "UPDATES/updates"), root = new File(base, "ScreepT"), app = new File(root, "Application");
			write(new File(updates, "a.jar"), "new");
			write(new File(updates, "ROOT_DIR_APP_FILES/ScreepT.bat"), "new");
			write(new File(updates, blocked), "new");
			write(new File(app, "a.jar"), "old");
			write(new File(root, "ScreepT.bat"), "old");
			write(new File(root, "z"), "a file where the update has a folder");
			write(new File(app, "z"), "a file where the update has a folder");
			try {
				MainStandAloneUpdater.installAllOrNothing(updates, app);
				org.junit.Assert.fail(blocked);
			} catch (IOException expected) {
				assertEquals(blocked, "old", text(new File(root, "ScreepT.bat")));
				assertEquals(blocked, "old", text(new File(app, "a.jar")));
				assertArrayEquals(new String[] { "a.jar", "z" }, sorted(app.list()));
			}
		}
	}

	@Test
	public void theFilesOfTheFolderAboveGoThere() throws Exception {
		File base = tmp.newFolder(), updates = new File(base, "UPDATES/updates"), app = new File(base, "ScreepT/Application");
		write(new File(updates, "a.jar"), "new");
		write(new File(updates, "ROOT_DIR_APP_FILES/bin/scpt"), "new");
		app.mkdirs();

		MainStandAloneUpdater.installAllOrNothing(updates, app);

		assertEquals("new", text(new File(app.getParentFile(), "bin/scpt")));
		assertArrayEquals(new String[] { "a.jar" }, app.list());
	}

	/** An antivirus holds one file after the other: each has its own time */
	@Test
	public void everyFileInUseIsWaitedFor() throws Exception {
		Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
		File updates = tmp.newFolder("UPDATES"), root = tmp.newFolder("ScreepT");
		long wait = MainStandAloneUpdater.FREE_FILES_MILLIS;
		MainStandAloneUpdater.FREE_FILES_MILLIS = 2000;
		try {
			for (int i = 0; i < 2; i++) {
				File jar = new File(root, "jar" + i + ".jar");
				try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(Files.newOutputStream(jar.toPath()))) {
					out.putNextEntry(new java.util.zip.ZipEntry("x"));
				}
				write(new File(updates, jar.getName()), "new");
				java.util.zip.ZipFile other = new java.util.zip.ZipFile(jar);
				long millis = 1500 * (i + 1);
				new Thread(() -> {
					try {
						Thread.sleep(millis);
						other.close();
					} catch (Exception e) {
						e.printStackTrace();
					}
				}).start();
			}
			MainStandAloneUpdater.installAllOrNothing(updates, root);
			assertEquals("new", text(new File(root, "jar0.jar")));
			assertEquals("new", text(new File(root, "jar1.jar")));
		} finally {
			MainStandAloneUpdater.FREE_FILES_MILLIS = wait;
		}
	}

	/** Two files in use: one already new cannot go back, the other never changes. The second try must not take that new one for installed */
	@Test
	public void whatCouldNotGoBackGoesBackAtTheNextTry() throws Exception {
		Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
		File updates = tmp.newFolder("UPDATES"), root = tmp.newFolder("ScreepT"), a = new File(root, "a.jar"), b = new File(root, "b.jar");
		for (File jar : new File[] { a, b }) {
			write(new File(updates, jar.getName()), "new");
			write(jar, "old");
		}
		long wait = MainStandAloneUpdater.FREE_FILES_MILLIS;
		MainStandAloneUpdater.FREE_FILES_MILLIS = 1500;
		java.io.RandomAccessFile[] usesA = new java.io.RandomAccessFile[1];
		try (java.io.RandomAccessFile usesB = new java.io.RandomAccessFile(b, "r")) {
			Thread opens = new Thread(() -> {
				try {
					while (!"new".equals(text(a))) {
						Thread.sleep(20);
					}
					usesA[0] = new java.io.RandomAccessFile(a, "r");
				} catch (Exception e) {
					e.printStackTrace();
				}
			});
			opens.start();
			failsToInstall(updates, root);
			opens.join();
			assertEquals("in use: it could not go back", "new", text(a));
			failsToInstall(updates, root); // still in use
			assertEquals("the only old copy is kept", "old", text(new File(tmp.getRoot(), "UPDATES.install/previous/a.jar")));
			usesA[0].close();
			failsToInstall(updates, root); // and now only b
			assertEquals("old", text(a));
			assertEquals("old", text(b));
		} finally {
			MainStandAloneUpdater.FREE_FILES_MILLIS = wait;
			if (usesA[0] != null) {
				usesA[0].close();
			}
		}
		MainStandAloneUpdater.installAllOrNothing(updates, root);
		assertEquals("new", text(a));
		assertEquals("new", text(b));
	}

	private static void failsToInstall(File updates, File root) {
		try {
			MainStandAloneUpdater.installAllOrNothing(updates, root);
		} catch (IOException expected) {
			return;
		}
		org.junit.Assert.fail("should fail");
	}

	/** Held so that nobody can even read it: it is waited for like the others */
	@Test
	public void aFileThatCannotEvenBeReadIsWaitedFor() throws Exception {
		Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
		File updates = tmp.newFolder("UPDATES"), root = tmp.newFolder("ScreepT");
		write(new File(updates, "a.jar"), "new");
		File jar = write(new File(root, "a.jar"), "old");
		java.nio.channels.FileChannel other = java.nio.channels.FileChannel.open(jar.toPath(), java.nio.file.StandardOpenOption.READ,
				com.sun.nio.file.ExtendedOpenOption.NOSHARE_READ, com.sun.nio.file.ExtendedOpenOption.NOSHARE_WRITE, com.sun.nio.file.ExtendedOpenOption.NOSHARE_DELETE);
		new Thread(() -> {
			try {
				Thread.sleep(1000);
				other.close();
			} catch (Exception e) {
				e.printStackTrace();
			}
		}).start();
		MainStandAloneUpdater.installAllOrNothing(updates, root);
		assertEquals("new", text(jar));
	}

	/** The old application reads its version there: new before the rest, after a cut it would never offer the update again */
	@Test
	public void theFileWithTheVersionIsTheLastToChange() throws Exception {
		Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
		File updates = tmp.newFolder("UPDATES"), root = tmp.newFolder("ScreepT");
		for (String name : new String[] { "ScreepT_Launcher.jar", "resourcesFilePathsMappings.properties", "Resources/a", "zz" }) {
			write(new File(updates, name), "new");
			write(new File(root, name), "old");
		}
		java.nio.channels.FileChannel other = java.nio.channels.FileChannel.open(new File(root, "ScreepT_Launcher.jar").toPath(), java.nio.file.StandardOpenOption.READ,
				com.sun.nio.file.ExtendedOpenOption.NOSHARE_READ, com.sun.nio.file.ExtendedOpenOption.NOSHARE_WRITE, com.sun.nio.file.ExtendedOpenOption.NOSHARE_DELETE);
		String[] seen = new String[3];
		Thread cut = new Thread(() -> {
			try {
				Thread.sleep(1500);
				seen[0] = text(new File(root, "resourcesFilePathsMappings.properties"));
				seen[1] = text(new File(root, "Resources/a"));
				seen[2] = text(new File(root, "zz"));
				other.close();
			} catch (Exception e) {
				e.printStackTrace();
			}
		});
		cut.start();
		MainStandAloneUpdater.installAllOrNothing(updates, root);
		cut.join();
		assertArrayEquals(new String[] { "old", "new", "new" }, seen);
		assertEquals("new", text(new File(root, "resourcesFilePathsMappings.properties")));
	}

	/** With an empty hash in the manifest everybody would refuse the update: the release must stop */
	@Test(expected = various.common.light.utility.hash.UnreadableFileException.class)
	public void aFileThatCannotBeReadIsNotPublished() throws Exception {
		MainStandAloneUpdater.publishedHash(new File(tmp.getRoot(), "updates.zip"));
	}

	private static String[] sorted(String[] names) {
		java.util.Arrays.sort(names);
		return names;
	}
}
