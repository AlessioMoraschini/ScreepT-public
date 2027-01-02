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

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;

import org.apache.log4j.Logger;

import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinNT.HANDLE;

import os.commons.om.OSinfo;
import os.commons.utils.SysUtils;

/** What the console needs around a command: its script, its output as text, its end */
final class ShellCommands {

	private static final Logger logger = Logger.getLogger(ShellCommands.class.getName());
	private static final boolean WINDOWS = new OSinfo().isWindows();
	private static Charset consoleCharset;

	private ShellCommands() {
	}

	/** Encoding of cmd and of its commands (850 on an Italian Windows), UTF-8 elsewhere */
	static synchronized Charset consoleCharset() {
		if (consoleCharset == null) {
			consoleCharset = WINDOWS ? Charset.forName(SysUtils.consoleEncoding()) : StandardCharsets.UTF_8;
		}
		return consoleCharset;
	}

	/**
	 * Script with the commands, in the current folder. Its own name every time: two consoles can run together.
	 * Written as cmd reads it, otherwise "mkdir caff\u00E8" makes a folder with another name; UTF-8 for what that encoding does not have.
	 */
	static File writeScript(String commands) throws IOException {
		File script = File.createTempFile("TEMP_SHELL_", WINDOWS ? ".bat" : ".sh", new File("").getAbsoluteFile());
		script.deleteOnExit();
		Files.write(script.toPath(), encode(commands));
		return script;
	}

	private static byte[] encode(String text) {
		return text.getBytes(consoleCharset().newEncoder().canEncode(text) ? consoleCharset() : StandardCharsets.UTF_8);
	}

	/** Answers a running program with one line: most of them wait for its end. Empty text is Enter alone */
	static void answer(Process process, String text) throws IOException {
		String line = text.endsWith("\n") || text.endsWith("\r") ? text : text + System.lineSeparator();
		process.getOutputStream().write(encode(line));
		process.getOutputStream().flush();
	}

	/** Next line without its end, null when the output is over. Many programs write UTF-8, cmd and the system ones do not: every line is read as what it is */
	static String readLine(BufferedInputStream in) throws IOException {
		ByteArrayOutputStream line = new ByteArrayOutputStream();
		int b = in.read();
		if (b < 0) {
			return null;
		}
		while (b >= 0 && b != '\n' && b != '\r') {
			line.write(b);
			b = in.read();
		}
		if (b == '\r') {
			in.mark(1);
			if (in.read() != '\n') {
				in.reset();
			}
		}
		return decode(line.toByteArray(), consoleCharset());
	}

	static String decode(byte[] line, Charset console) {
		try {
			return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(line)).toString();
		} catch (CharacterCodingException notUtf8) {
			return new String(line, console);
		}
	}

	/** Stops the command and what it started: ending the shell alone leaves a long command running, with nobody seeing it */
	static void stop(Process process) throws InterruptedException {
		if (process.isAlive()) {
			long pid = pid(process);
			if (pid > 0) {
				try {
					new ProcessBuilder(WINDOWS ? new String[] { "taskkill", "/T", "/F", "/PID", String.valueOf(pid) }
							: new String[] { "pkill", "-KILL", "-P", String.valueOf(pid) }).start().waitFor(5, TimeUnit.SECONDS);
				} catch (IOException e) {
					logger.warn("Cannot stop what the command started", e);
				}
			}
		}
		process.destroyForcibly().waitFor();
	}

	/** -1 if unknown. Process.pid() is there from Java 9 on */
	static long pid(Process process) {
		try {
			return ((Number) Process.class.getMethod("pid").invoke(process)).longValue();
		} catch (ReflectiveOperationException java8) {
			try {
				Field field = process.getClass().getDeclaredField(WINDOWS ? "handle" : "pid");
				field.setAccessible(true);
				long value = field.getLong(process);
				return WINDOWS ? Kernel32.INSTANCE.GetProcessId(new HANDLE(Pointer.createConstant(value))) : value;
			} catch (Exception | LinkageError e) {
				logger.warn("Cannot know the id of the command", e);
				return -1;
			}
		}
	}
}
