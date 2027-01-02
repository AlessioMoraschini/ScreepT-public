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
package various.common.light.cli;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ScptCliTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private static class Out {
		int code;
		String out, err;
	}

	private static Out scpt(String... args) {
		ByteArrayOutputStream o = new ByteArrayOutputStream(), e = new ByteArrayOutputStream();
		Out r = new Out();
		r.code = Scpt.run(args, o, new PrintStream(e, true));
		r.out = new String(o.toByteArray(), StandardCharsets.UTF_8).replace("\r\n", "\n");
		r.err = new String(e.toByteArray(), StandardCharsets.UTF_8).replace("\r\n", "\n");
		return r;
	}

	@Test
	public void helpListsTheToolsOfThisClassPath() {
		Out r = scpt("--help");
		assertEquals(0, r.code);
		assertTrue(r.out.startsWith("scpt - the command line of ScreepT"));
		assertTrue(r.out.contains("\n  hash "));
		assertTrue(r.out.contains("\n  text "));
		assertEquals(r.out, scpt("-h").out);
		assertTrue(scpt("help", "hash").out.startsWith("scpt hash - checksum"));
	}

	@Test
	public void checkReadsSumFilesWrittenByPowerShell() throws Exception {
		File f = tmp.newFile("abc.txt");
		Files.write(f.toPath(), "abc".getBytes(StandardCharsets.UTF_8));
		String line = scpt("hash", f.getPath()).out;
		File sums = tmp.newFile("sums.txt");
		for (byte[] content : new byte[][] { ("\uFEFF" + line).getBytes(StandardCharsets.UTF_16LE),
				("\uFEFF" + line).getBytes(StandardCharsets.UTF_16BE), ("\uFEFF" + line).getBytes(StandardCharsets.UTF_8) }) {
			Files.write(sums.toPath(), content);
			assertEquals(0, scpt("hash", "-c", sums.getPath()).code);
		}
	}

	@Test
	public void noArgumentsAndUnknownToolAreErrors() {
		Out none = scpt();
		assertEquals(2, none.code);
		assertTrue(none.err.contains("USAGE"));
		Out unknown = scpt("frobnicate");
		assertEquals(2, unknown.code);
		assertTrue(unknown.err.contains("unknown tool \"frobnicate\""));
	}

	@Test
	public void hashMatchesKnownVectorsAndChecks() throws Exception {
		File f = tmp.newFile("abc.txt");
		Files.write(f.toPath(), "abc".getBytes(StandardCharsets.UTF_8));
		assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad  " + f.getPath() + "\n", scpt("hash", f.getPath()).out);
		assertEquals("900150983cd24fb0d6963f7d28e17f72  " + f.getPath() + "\n", scpt("hash", "-a", "md5", f.getPath()).out);
		assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d  " + f.getPath() + "\n", scpt("hash", "-a", "SHA-1", f.getPath()).out);
		assertEquals(128 + 2 + f.getPath().length() + 1, scpt("hash", "-a", "sha512", f.getPath()).out.length());

		File sums = tmp.newFile("sums.txt");
		Files.write(sums.toPath(), scpt("hash", f.getPath()).out.getBytes(StandardCharsets.UTF_8));
		Out ok = scpt("hash", "-c", sums.getPath());
		assertEquals(0, ok.code);
		assertEquals(f.getPath() + ": OK\n", ok.out);
		assertEquals("", scpt("hash", "-c", "-q", sums.getPath()).out);
		assertEquals(0, scpt("hash", "-c", "-q", sums.getPath()).code);

		Files.write(f.toPath(), "abd".getBytes(StandardCharsets.UTF_8));
		Out bad = scpt("hash", "-c", sums.getPath());
		assertEquals(1, bad.code);
		assertEquals(f.getPath() + ": FAILED\n", bad.out);
		assertTrue(f.delete());
		assertEquals(f.getPath() + ": MISSING\n", scpt("hash", "-c", sums.getPath()).out);
	}

	@Test
	public void hashRejectsWrongUsage() {
		assertEquals(2, scpt("hash", "-a", "crc32", "x").code);
		assertEquals(2, scpt("hash", "--nope").code);
		assertEquals(2, scpt("hash", new File(tmp.getRoot(), "missing").getPath()).code);
		assertEquals(2, scpt("hash", "-c", new File(tmp.getRoot(), "missing").getPath()).code);
	}

	@Test
	public void textOperationsOnArguments() {
		assertEquals("payment_gateway_timeout\n", scpt("text", "snake", "Payment", "Gateway", "Timeout").out);
		assertEquals("PaymentGateway\n", scpt("text", "pascal", "payment gateway").out);
		assertEquals("PAYMENT_GATEWAY\n", scpt("text", "constant", "paymentGateway").out);
		assertEquals("payment-gateway\n", scpt("text", "kebab", "PaymentGateway").out);
		assertEquals("ABC\n", scpt("text", "upper", "abc").out);
		assertEquals("Zm9vIOKCrA==\n", scpt("text", "base64", "foo €").out);
		assertEquals("foo €\n", scpt("text", "unbase64", "Zm9vIOKCrA==").out);
	}

	/** A check that checked nothing is not a good check */
	@Test
	public void checkOfAnEmptySumFileIsAnError() throws Exception {
		Out r = scpt("hash", "-c", tmp.newFile("empty.txt").getPath());
		assertEquals(2, r.code);
		assertTrue(r.err.contains("nothing was checked"));
		assertEquals(2, scpt("hash", "-c").code);
	}

	@Test
	public void hashLinesAreReadableBySha256sum() throws Exception {
		ByteArrayOutputStream o = new ByteArrayOutputStream();
		assertEquals(0, Scpt.run(new String[] { "hash", tmp.newFile("a.txt").getPath() }, o, System.err));
		assertEquals(-1, o.toString("UTF-8").indexOf('\r'));
	}

	/** Output on a full disk: every tool prints through a PrintStream, that does not tell */
	@Test
	public void anOutputThatCannotBeWrittenIsAnError() throws Exception {
		for (final String reason : new String[] { "No space left on device", "Broken pipe" }) {
			java.io.OutputStream full = new java.io.OutputStream() {
				@Override
				public void write(int b) throws java.io.IOException {
					throw new java.io.IOException(reason);
				}
			};
			for (String[] args : new String[][] { { "hash", tmp.newFile().getPath() }, { "text", "upper", "a" } }) {
				ByteArrayOutputStream e = new ByteArrayOutputStream();
				assertEquals(2, Scpt.run(args, full, new PrintStream(e, true)));
				if ("hash".equals(args[0]))
					assertEquals(!reason.contains("pipe"), e.toString().contains("not complete"));
			}
		}
	}

	private static byte[] piped(int code, byte[] input, String... args) throws Exception {
		java.io.InputStream before = System.in;
		ByteArrayOutputStream o = new ByteArrayOutputStream();
		try {
			System.setIn(new java.io.ByteArrayInputStream(input));
			assertEquals(code, Scpt.run(args, o, new PrintStream(new ByteArrayOutputStream())));
		} finally {
			System.setIn(before);
		}
		return o.toByteArray();
	}

	@Test
	public void base64OfAnyFileComesBackIdentical() throws Exception {
		byte[] any = new byte[256 * 3 + 1];
		for (int i = 0; i < any.length; i++)
			any[i] = (byte) i;
		byte[] code = piped(0, any, "text", "base64");
		org.junit.Assert.assertArrayEquals(java.util.Base64.getEncoder().encode(any), code);
		org.junit.Assert.assertArrayEquals(any, piped(0, code, "text", "unbase64"));
		org.junit.Assert.assertArrayEquals(any, piped(0, java.util.Base64.getMimeEncoder().encode(any), "text", "unbase64"));
		org.junit.Assert.assertArrayEquals(any, piped(0, java.util.Base64.getUrlEncoder().encode(any), "text", "unbase64"));
	}

	@Test
	public void whatCannotBeReadIsAnErrorNotAChangedText() throws Exception {
		assertEquals(0, piped(2, new byte[] { 'p', 'e', 'r', (byte) 0xF2 }, "text", "upper").length);
		assertEquals(2, scpt("text", "unbase64", "%%%").code);
		assertEquals(2, scpt("text", "unbase64", "Zm9v!IOKCrA==").code);
	}

	@Test
	public void textErrors() {
		assertEquals(2, scpt("text", "nope", "x").code);
		assertEquals(2, scpt("text", "unbase64", "***not base64***").code);
		assertEquals(2, scpt("text").code);
		assertEquals(0, scpt("text", "--help").code);
	}
}
