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
package gui.commons.frameutils.frame.panels;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import org.junit.Assume;
import org.junit.Test;

import os.commons.om.OSinfo;

public class ShellCommandsTest {

	private static final String ACCENTS = "caff\u00E8 perch\u00E9";

	@Test
	public void everyLineIsReadInItsOwnEncoding() {
		Charset dos = Charset.forName("Cp850");
		assertEquals(ACCENTS, ShellCommands.decode(ACCENTS.getBytes(dos), dos));
		assertEquals(ACCENTS, ShellCommands.decode(ACCENTS.getBytes(StandardCharsets.UTF_8), dos));
	}

	@Test
	public void linesEndAsOnEverySystem() throws Exception {
		BufferedInputStream in = new BufferedInputStream(new ByteArrayInputStream("a\r\n\nb\rc".getBytes(StandardCharsets.US_ASCII)));
		assertEquals("a", ShellCommands.readLine(in));
		assertEquals("", ShellCommands.readLine(in));
		assertEquals("b", ShellCommands.readLine(in));
		assertEquals("c", ShellCommands.readLine(in));
		assertNull(ShellCommands.readLine(in));
	}

	@Test
	public void twoConsolesDoNotShareTheScript() throws Exception {
		File one = ShellCommands.writeScript("echo 1"), two = ShellCommands.writeScript("echo 2");
		try {
			assertNotEquals(one, two);
		} finally {
			assertTrue(one.delete() & two.delete());
		}
	}

	@Test(timeout = 20000)
	public void accentsReachTheCommandAndStopEndsWhatItStarted() throws Exception {
		boolean windows = new OSinfo().isWindows();
		File script = ShellCommands.writeScript((windows ? "@echo off\n" : "") + "echo " + ACCENTS + "\n" + (windows ? "ping -n 60 127.0.0.1" : "sleep 60\necho end"));
		File folder = new File(script.getPath() + "_" + ACCENTS);
		Process process = (windows ? new ProcessBuilder(script.getPath()) : new ProcessBuilder("sh", script.getPath())).start();
		try {
			BufferedInputStream out = new BufferedInputStream(process.getInputStream());
			assertEquals(ACCENTS, ShellCommands.readLine(out));
			assertTrue(ShellCommands.pid(process) > 0);
			ShellCommands.stop(process);
			assertFalse(process.isAlive());
			// the pipe closes only when the child is gone too: with the ping alive this would wait a minute
			while (ShellCommands.readLine(out) != null) {
				// what was already written
			}
		} finally {
			process.destroyForcibly();
			script.delete();
		}
		Assume.assumeTrue(windows);
		File mkdir = ShellCommands.writeScript("@mkdir \"" + folder.getPath() + "\"");
		try {
			new ProcessBuilder(mkdir.getPath()).start().waitFor();
			assertTrue(folder.isDirectory());
		} finally {
			mkdir.delete();
			folder.delete();
		}
	}
}
