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
package various.common.light.gui;

import static org.junit.Assert.assertEquals;

import java.awt.EventQueue;

import javax.swing.JTextArea;

import org.junit.Test;

/** What the shell panel runs: the block of lines of the caret, every time the same. */
public class RXTextUtilitiesTest {

	/** As the panel does: three runs without touching the text */
	private static void same(String expected, String text, int caret, String separator) throws Exception {
		JTextArea area = new JTextArea();
		area.setText(text);
		EventQueue.invokeAndWait(() -> area.setCaretPosition(caret));
		for (int run = 1; run <= 3; run++) {
			String[] got = new String[1];
			EventQueue.invokeAndWait(() -> {
				try {
					got[0] = RXTextUtilities.getSelectedOrBlockText(area, true, separator);
				} catch (Exception e) {
					got[0] = e.toString();
				}
			});
			EventQueue.invokeAndWait(() -> { }); // the selection comes later
			assertEquals("run " + run, expected, got[0]);
		}
	}

	private static void everywhere(String expected, String text, String separator) throws Exception {
		String first = expected.split("\\n| && ")[0];
		int from = text.indexOf(first);
		String last = expected.substring(Math.max(expected.lastIndexOf('\n') + 1, expected.lastIndexOf(" && ") < 0 ? 0 : expected.lastIndexOf(" && ") + 4));
		int to = text.indexOf(last, from) + last.length();
		for (int caret : new int[] { from, (from + to) / 2, to }) {
			same(expected, text, caret, separator);
		}
	}

	@Test
	public void everyRunGivesTheSameBlock() throws Exception {
		String text = "echo one\n\ncd src\ndel b.txt\n\n\ndel file10.txt";
		for (String t : new String[] { text, text + "\n", text + "\n\n", text.replace("\n", "\r\n"), text.replace("\n", "\r\n") + "\r\n", "\n\n" + text }) {
			everywhere("echo one", t, "\n");
			everywhere("cd src\ndel b.txt", t, "\n");
			everywhere("cd src && del b.txt", t, " && ");
			everywhere("del file10.txt", t, "\n");
			everywhere("del file10.txt", t, " && ");
		}
	}

	@Test
	public void onAnEmptyLineItIsTheBlockBelow() throws Exception {
		same("del b", "del a\n\ndel b\n", 6, "\n");
		same("del b", "del a\n  \ndel b", 7, "\n");
		same("", "del a\n\n\ndel b", 6, "\n");
		same("", "del a\n", 6, "\n");
		same("", " \n ", 0, "\n");
	}

	@Test
	public void theSelectionOfTheUserWins() throws Exception {
		for (String eol : new String[] { "\n", "\r\n" }) {
			JTextArea area = new JTextArea();
			area.setText("del a" + eol + eol + "del b" + eol + "del c");
			int from = area.getText().indexOf("b");
			EventQueue.invokeAndWait(() -> area.select(from, area.getText().length() - 2));
			for (int run = 0; run < 3; run++) {
				assertEquals("b && del", RXTextUtilities.getSelectedOrBlockText(area, true, " && "));
			}
		}
	}

	@Test
	public void oneLineIsTheOneOfTheCaret() throws Exception {
		for (String eol : new String[] { "\n", "\r\n" }) {
			JTextArea area = new JTextArea();
			area.setText("del a" + eol + "del b" + eol + "del c");
			for (String line : new String[] { "del a", "del b", "del c" }) {
				for (int at : new int[] { 0, 5 }) {
					EventQueue.invokeAndWait(() -> area.setCaretPosition(area.getText().indexOf(line) + at));
					for (int run = 0; run < 2; run++) {
						assertEquals(line, RXTextUtilities.getSelectedOrBlockText(area, false, "\n"));
						EventQueue.invokeAndWait(() -> { });
					}
				}
			}
		}
	}
}
