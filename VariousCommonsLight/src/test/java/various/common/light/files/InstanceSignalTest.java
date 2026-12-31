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
package various.common.light.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.concurrent.TimeUnit;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class InstanceSignalTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	/** Another process: holds the lock until it is killed */
	public static void main(String[] args) throws Exception {
		InstanceSignal.holdAlive(new File(args[0]));
		new File(args[0] + ".ready").createNewFile();
		Thread.sleep(60000);
	}

	@Test(timeout = 60000)
	public void aKilledApplicationIsNotRunningEvenIfItsSignalFileIsStillThere() throws Exception {
		File signal = tmp.newFile("signal");
		assertTrue("an older version has no lock: the signal file decides", InstanceSignal.isRunning(signal));
		Process app = new ProcessBuilder(System.getProperty("java.home") + File.separator + "bin" + File.separator + "java", "-cp",
				System.getProperty("surefire.test.class.path", System.getProperty("java.class.path")), InstanceSignalTest.class.getName(), signal.getPath())
						.redirectErrorStream(true).redirectOutput(tmp.newFile("out")).start();
		try {
			while (!new File(signal.getPath() + ".ready").exists()) {
				assertTrue("the other process ended", app.isAlive());
				Thread.sleep(50);
			}
			assertTrue(InstanceSignal.isRunning(signal));
		} finally {
			app.destroyForcibly().waitFor(20, TimeUnit.SECONDS);
		}
		assertTrue(signal.exists());
		// Windows frees the locks of a killed process a moment after its end
		for (int i = 0; i < 100 && InstanceSignal.isRunning(signal); i++) {
			Thread.sleep(50);
		}
		assertFalse("killed: nobody answers any more", InstanceSignal.isRunning(signal));
		assertTrue(signal.delete());
		assertFalse(InstanceSignal.isRunning(signal));
	}

	@Test
	public void filesSentTogetherArriveOnceEach() throws Exception {
		File signal = tmp.newFile("signal");
		Files.write(signal.toPath(), "running=true".getBytes("ISO-8859-1"));
		File a = tmp.newFile("perch\u00e9 100%.txt");
		File b = tmp.newFile("b.txt");
		File c = tmp.newFile("c.txt");
		InstanceSignal.sendFiles(signal, "FILE_", a, b);
		InstanceSignal.sendFiles(signal, "FILE_", c);
		assertEquals(new HashSet<>(Arrays.asList(a.getCanonicalFile(), b.getCanonicalFile(), c.getCanonicalFile())),
				new HashSet<>(InstanceSignal.takeFiles(signal, "FILE_")));
		assertEquals("taken once", Collections.emptyList(), InstanceSignal.takeFiles(signal, "FILE_"));
		assertTrue("the rest of the signal file stays", new String(Files.readAllBytes(signal.toPath()), "ISO-8859-1").contains("running=true"));
		InstanceSignal.sendFiles(signal, "FILE_", new File("bad\0name.txt"), b); // a name that cannot be does not lose the others
		assertEquals(Collections.singletonList(b.getCanonicalFile()), InstanceSignal.takeFiles(signal, "FILE_"));
	}

	@Test
	public void filesLeftForTheStartAreTakenOnce() throws Exception {
		File dir = java.nio.file.Files.createTempDirectory("signal").toFile();
		File signal = new File(dir, "not/yet/there.ScreepT");
		File odd = new File(dir, "a & \u00e8 100% \u4e2d.txt");
		assertFalse("the first one starts the application", InstanceSignal.leaveForStart(signal, "F_", odd));
		assertTrue("the second one leaves its file to it", InstanceSignal.leaveForStart(signal, "F_", new File(dir, "b.txt")));
		assertEquals(java.util.Arrays.asList(odd.getCanonicalFile(), new File(dir, "b.txt").getCanonicalFile()), InstanceSignal.takeForStart(signal, "F_"));
		assertTrue("only once", InstanceSignal.takeForStart(signal, "F_").isEmpty());
		assertTrue("the application is not running yet", !signal.exists());

		assertFalse("the files were taken: another application is needed", InstanceSignal.leaveForStart(signal, "F_", odd));
		assertTrue(new File(signal.getPath() + ".open").setLastModified(System.currentTimeMillis() - 10 * 60 * 1000L));
		assertTrue("left by a start that failed", InstanceSignal.takeForStart(signal, "F_").isEmpty());
	}
}
