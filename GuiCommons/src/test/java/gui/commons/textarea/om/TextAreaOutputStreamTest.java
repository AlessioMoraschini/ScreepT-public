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
package gui.commons.textarea.om;

import static org.junit.Assert.assertEquals;

import java.awt.EventQueue;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import javax.swing.JTextArea;

import org.junit.Test;

/** Text written in pieces: a letter can be split between two of them */
public class TextAreaOutputStreamTest {

	private static final String TEXT = "caff\u00E8 \u20AC \uD83D\uDE00 perch\u00E9\n";

	private final JTextArea area = new JTextArea();
	private final TextAreaOutputStream out = new TextAreaOutputStream(area);

	private String shown() throws Exception {
		EventQueue.invokeAndWait(() -> { });
		return area.getText();
	}

	@Test
	public void piecesOfEveryLengthGiveTheSameText() throws Exception {
		byte[] bytes = TEXT.getBytes(StandardCharsets.UTF_8);
		for (int piece = 1; piece <= bytes.length; piece++) {
			area.setText("");
			for (int from = 0; from < bytes.length; from += piece) {
				out.write(bytes, from, Math.min(piece, bytes.length - from));
				shown();
			}
			assertEquals("pieces of " + piece, TEXT, shown());
		}
	}

	@Test
	public void oneByteAtATime() throws Exception {
		for (byte b : TEXT.getBytes(StandardCharsets.UTF_8)) {
			out.write(b);
		}
		assertEquals(TEXT, shown());
	}

	@Test
	public void aLongTextPrinted() throws Exception {
		StringBuilder text = new StringBuilder("x");
		for (int i = 0; i < 20000; i++) {
			text.append('\u00E8');
		}
		PrintStream print = new PrintStream(out, false, "UTF-8");
		print.print(text);
		print.flush();
		assertEquals(text.toString(), shown());
	}

	@Test
	public void whatIsNotUtf8DoesNotStopTheRest() throws IOException, Exception {
		out.write(new byte[] { 'a', (byte) 0xE8, 'b', (byte) 0xC3 });
		out.write(new byte[] { 'c', '\n' });
		assertEquals("a\uFFFDb\uFFFDc\n", shown());
	}

	@Test
	public void halfALetterAtTheEndIsSeen() throws Exception {
		out.write(new byte[] { 'a', (byte) 0xC3 });
		out.close();
		assertEquals("a\uFFFD", shown());
	}
}
