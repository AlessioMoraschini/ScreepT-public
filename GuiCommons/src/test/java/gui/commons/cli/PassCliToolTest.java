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
 *	 http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the
 * License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language governing permissions
 * and limitations under the License.
 */
package gui.commons.cli;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import org.junit.Test;

/** {@code scpt pass}: the generated passwords and the exit codes (the check from the console/stdin is not run here) */
public class PassCliToolTest {

	private static final class Run {
		int code;
		String out;
		String err;
	}

	private static Run run(String... args) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ByteArrayOutputStream err = new ByteArrayOutputStream();
		Run r = new Run();
		r.code = new PassCliTool().run(args, out, new PrintStream(err, true));
		r.out = new String(out.toByteArray(), StandardCharsets.UTF_8).replace("\r\n", "\n");
		r.err = new String(err.toByteArray(), StandardCharsets.UTF_8);
		return r;
	}

	@Test
	public void defaultIsOnePasswordOfTwentyWithEveryKind() {
		for (int n = 0; n < 200; n++) {
			Run r = run();
			assertEquals(0, r.code);
			String p = r.out.trim();
			assertEquals(20, p.length());
			assertTrue(p.matches(".*[a-z].*") && p.matches(".*[A-Z].*") && p.matches(".*[0-9].*") && p.matches(".*[@&#$%].*"));
			assertTrue(p.matches("[A-Za-z0-9@&#$%]+"));
		}
	}

	@Test
	public void lengthCountAndLettersOnly() {
		Run r = run("-l", "12", "-n", "5", "--letters-only");
		String[] lines = r.out.split("\n");
		assertEquals(5, lines.length);
		for (String p : lines)
			assertTrue(p, p.matches("[A-Za-z]{12}"));
		assertNotEquals(lines[0], lines[1]);
	}

	@Test
	public void specialsExtendTheAlphabet() {
		boolean seen = false;
		for (int n = 0; n < 50 && !seen; n++)
			seen = run("--specials", "-l", "40").out.matches("(?s).*[^A-Za-z0-9@&#$%\\s].*");
		assertTrue(seen);
	}

	@Test
	public void strengthGoesToTheErrorStream() {
		Run r = run("-l", "24", "--strength");
		assertEquals(24, r.out.trim().length());
		assertTrue(r.err.contains("bits - "));
	}

	@Test
	public void wrongUsageIsExitCodeTwo() {
		assertEquals(2, run("-l", "3").code);
		assertEquals(2, run("-l", "many").code);
		assertEquals(2, run("-n", "0").code);
		assertEquals(2, run("-l").code);
		assertEquals(2, run("--bogus").code);
		assertEquals(2, run("--copy", "-n", "2").code);
		assertEquals(2, run("-l", "4", "--specials").code);
		assertEquals(0, run("--help").code);
	}

	@Test
	public void checkReadsTheEnvironmentNeverTheArguments() {
		assertEquals(2, run("--env", "SCPT_TEST_VARIABLE_THAT_IS_NOT_SET").code);
		String path = System.getenv("PATH") != null ? "PATH" : "Path";
		Run r = run("--env", path, "--min-bits", "0");
		assertEquals(0, r.code);
		assertTrue(r.out.contains("bits - "));
		assertEquals(1, run("--env", path, "--min-bits", "100000").code);
	}
}
