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
package various.common.light.utility.log;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import various.common.light.utility.string.StringWorker.EOL;

/** Fallback logging (console + file) without log4j, file rotation, failures of log4j */
public class SafeLoggerTest {

	@Rule
	public TemporaryFolder folder = new TemporaryFolder();

	private final ByteArrayOutputStream console = new ByteArrayOutputStream();
	private PrintStream original;

	@Before
	public void captureConsole() {
		original = System.out;
		System.setOut(new PrintStream(console, true));
	}

	@After
	public void restoreConsole() {
		System.setOut(original);
	}

	private String console() {
		return new String(console.toByteArray(), StandardCharsets.UTF_8);
	}

	private static String read(File file) throws Exception {
		return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
	}

	private SafeLogger fileLogger(File file) {
		SafeLogger logger = new SafeLogger(SafeLoggerTest.class, true, file, true);
		logger.setLoggerAvailable(false);
		logger.setLogFileEol(EOL.LF);
		return logger;
	}

	@Test
	public void logFileIsCreatedAndWrittenOnlyWithTheFlag() throws Exception {
		File file = new File(folder.getRoot(), "app.log");
		SafeLogger logger = new SafeLogger(SafeLoggerTest.class, true, file, false);
		logger.setLoggerAvailable(false);
		assertTrue(file.isFile());
		assertTrue(logger.canWriteOnFile(false));
		assertFalse(logger.canWriteOnFile(true));
		logger.info("not on file");
		assertEquals("", read(file));
		logger.setFlagWriteOnFile(true);
		assertTrue(logger.canWriteOnFile(true));
		logger.setLogFileEol(EOL.LF);
		logger.info("i");
		logger.warn("w");
		logger.error("e");
		logger.debug("d");
		String name = SafeLoggerTest.class.getCanonicalName();
		assertEquals("\n [" + name + "] INFO: i\n [" + name + "] WARNING: w\n [" + name + "] ERROR: e\n [" + name + "] DEBUG: d", read(file));
		assertTrue(console().contains("INFO: not on file"));
	}

	@Test
	public void exceptionsArePlainInTheFileAndColouredOnTheConsole() throws Exception {
		File file = new File(folder.getRoot(), "ex.log");
		SafeLogger logger = fileLogger(file);
		logger.error("failed", new IllegalStateException("boom"));
		logger.warn("careful", new RuntimeException("w"));
		logger.error(new IllegalArgumentException("arg"));
		String text = read(file);
		assertTrue(text.contains("ERROR: failed: java.lang.IllegalStateException\n:boom\n"));
		assertTrue(text.contains("WARNING: careful: java.lang.RuntimeException"));
		assertTrue(text.contains("ERROR: java.lang.IllegalArgumentException: java.lang.IllegalArgumentException\n:arg"));
		assertTrue(text.contains(" : Line N°"));
		assertFalse("no colour codes in the file", text.contains("\u001b["));
		assertTrue(console().contains("\u001b["));
	}

	@Test
	public void nullsDoNotBreakLogging() throws Exception {
		SafeLogger logger = fileLogger(new File(folder.getRoot(), "n.log"));
		logger.debug((Object) null);
		logger.error("x", null);
		logger.error((Throwable) null);
		logger.warn("y", null);
		logger.setLogFile(null);
		assertNull(logger.getLogFile());
		assertFalse(logger.canWriteOnFile(false));
		logger.info("console only");
		assertTrue(console().contains("DEBUG: null"));
		assertTrue(console().contains("INFO: console only"));
	}

	@Test
	public void disabledLoggerIsSilent() throws Exception {
		File file = new File(folder.getRoot(), "off.log");
		SafeLogger logger = new SafeLogger(SafeLoggerTest.class, false, file, true);
		logger.setLoggerAvailable(false);
		assertFalse(logger.isLoggerEnabled());
		logger.error("hidden");
		assertEquals("", read(file));
		assertFalse(console().contains("hidden"));
		logger.setLoggerEnabled(true);
		logger.error("shown");
		assertTrue(console().contains("shown"));
	}

	@Test
	public void fullLogFileContinuesInANewOne() throws Exception {
		File file = new File(folder.getRoot(), "big.log");
		SafeLogger logger = fileLogger(file);
		logger.setMaxLogSizeBytes(10);
		logger.info("first message, long enough");
		logger.info("second");
		File next = new File(folder.getRoot(), "big(1).log");
		assertTrue(next.isFile());
		assertEquals(next.getAbsoluteFile(), logger.getLogFile());
		assertTrue(read(file).contains("first message"));
		assertFalse(read(file).contains("second"));
		assertTrue(read(next).contains("second"));
	}

	@Test
	public void log4jFailureFallsBackToTheConsole() {
		SafeLogger logger = new SafeLogger(SafeLoggerTest.class);
		if (logger.getLogger() == null) {
			assertFalse(logger.isLoggerAvailable()); // no log4j on this class path
			logger.info("plain");
			assertTrue(console().contains("INFO: plain"));
			return;
		}
		assertTrue(logger.invokeLoggerMethod("info", "via log4j"));
		assertFalse(logger.invokeLoggerMethod("noSuchMethod", "x"));
		assertFalse(logger.isLoggerAvailable());
		logger.setLoggerAvailable(true);
		assertFalse(logger.invokeLoggerMethod("noSuchMethod", "x", new Exception()));
		logger.info("after failure");
		assertTrue(console().contains("INFO: after failure"));
	}

	@Test
	public void stackTraceOneFramePerLine() {
		Exception e = new Exception("msg");
		String lined = SafeLogger.getLinedThrowable(e);
		assertTrue(lined.startsWith("\n:msg\n"));
		assertEquals(e.getStackTrace().length, lined.split("\n   ", -1).length - 1);
		assertNotEquals(-1, lined.indexOf("SafeLoggerTest : stackTraceOneFramePerLine"));
	}
}
