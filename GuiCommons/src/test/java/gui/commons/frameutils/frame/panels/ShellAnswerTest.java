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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import javax.swing.JFrame;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import org.junit.After;
import org.junit.Test;

import gui.commons.dialogutils.JOptionHelperExtended;
import os.commons.om.OSinfo;

/** A program started by the shell panel asks something: real programs, without a window */
public class ShellAnswerTest {

	private static final boolean WINDOWS = new OSinfo().isWindows();
	private static final String ASK = WINDOWS ? "@echo off\nset /p x=Sure?\necho got [%x%]" : "read x\necho \"got [$x]\"";
	private static final String ASK_TWICE = WINDOWS ? "@echo off\nset /p x=\nset /p y=\necho got [%x%][%y%]" : "read x\nread y\necho \"got [$x][$y]\"";
	/** Long enough for a program that had its answer to end */
	private static final int WHILE = 1500;

	private Process process;
	private File script;
	private ShellReadWritePanel panel;
	private volatile String error;

	@After
	public void stop() throws Exception {
		if (panel != null) {
			process = running();
		}
		if (process != null) {
			ShellCommands.stop(process);
		}
		if (script != null) {
			script.delete();
		}
	}

	private void start(String commands) throws IOException {
		script = ShellCommands.writeScript(commands);
		process = (WINDOWS ? new ProcessBuilder(script.getPath()) : new ProcessBuilder("sh", script.getPath())).start();
	}

	private String lastLine() throws Exception {
		assertTrue("still waiting for the end of the line", process.waitFor(10, TimeUnit.SECONDS));
		BufferedInputStream out = new BufferedInputStream(process.getInputStream());
		String last = "";
		for (String line = ShellCommands.readLine(out); line != null; line = ShellCommands.readLine(out)) {
			last = line;
		}
		return last.replace("Sure?", "");
	}

	@Test(timeout = 30000)
	public void theProgramGetsTheWholeLine() throws Exception {
		start(ASK);
		ShellCommands.answer(process, "y");
		assertEquals("got [y]", lastLine());
	}

	/** "set /p" takes also half a line: most programs do not */
	public static final class Asks {
		public static void main(String[] args) throws IOException {
			System.out.println("got [" + new BufferedReader(new InputStreamReader(System.in)).readLine() + "]");
		}
	}

	@Test(timeout = 30000)
	public void aProgramThatReadsLinesGoesOn() throws Exception {
		File classes = new File(Asks.class.getProtectionDomain().getCodeSource().getLocation().toURI());
		process = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-Xmx16m", "-cp", classes.getPath(), Asks.class.getName()).start();
		ShellCommands.answer(process, "y");
		assertEquals("got [y]", lastLine());
	}

	@Test(timeout = 30000)
	public void accentsArriveAsTheyWere() throws Exception {
		start(ASK);
		ShellCommands.answer(process, "perch\u00E9" + System.lineSeparator());
		assertEquals("got [perch\u00E9]", lastLine());
	}

	@Test(timeout = 30000)
	public void oneAnswerIsOneLine() throws Exception {
		start(ASK_TWICE);
		ShellCommands.answer(process, "y" + System.lineSeparator());
		assertFalse("the second question is not answered", process.waitFor(WHILE, TimeUnit.MILLISECONDS));
		ShellCommands.answer(process, "");
		assertEquals("got [y][]", lastLine());
	}

	// ------------------------------------------------------------------------------------------- the panel

	private void open(String commands) throws Exception {
		open(commands, 1);
	}

	private void open(String commands, int clicks) throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			panel = new ShellReadWritePanel() {
				private static final long serialVersionUID = 1L;

				{
					dialogHelper = new JOptionHelperExtended((JFrame) null) {
						@Override
						public void error(String msg) {
							error = msg;
						}
					};
				}
			};
			panel.checkBoxConcatenation.setSelected(false);
			panel.commandTextArea.setText(commands);
		});
		for (int i = 0; i < clicks; i++) {
			SwingUtilities.invokeAndWait(() -> panel.playStopPausePanel.getPlayButton().doClick(0));
			while (i + 1 < clicks && !panel.playStopPausePanel.getPlayButton().isEnabled()) {
				Thread.yield(); // the next click as soon as it is possible
			}
		}
		waitFor("the program", () -> running() != null);
	}

	private Object field(String name) throws Exception {
		Field field = ShellReadWritePanel.class.getDeclaredField(name);
		field.setAccessible(true);
		return field.get(panel);
	}

	private Process running() throws Exception {
		return (Process) field("process");
	}

	private String output() throws Exception {
		JTextArea area = (JTextArea) field("outputTextArea");
		String[] text = new String[1];
		SwingUtilities.invokeAndWait(() -> text[0] = area.getText());
		return text[0];
	}

	private static void waitFor(String what, Callable<Boolean> condition) throws Exception {
		for (long end = System.currentTimeMillis() + 10000; !condition.call();) {
			assertTrue("waiting for " + what, System.currentTimeMillis() < end);
			Thread.sleep(30);
		}
	}

	private void enter(int... events) throws Exception {
		key(KeyEvent.VK_ENTER, events);
	}

	private void type(String text) throws Exception {
		SwingUtilities.invokeAndWait(() -> panel.interactiveInputField.setText(text));
	}

	private String typed() throws Exception {
		String[] text = new String[1];
		SwingUtilities.invokeAndWait(() -> text[0] = panel.interactiveInputField.getText());
		return text[0];
	}

	private void key(int code, int... events) throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			for (int id : events) {
				for (KeyListener l : panel.interactiveInputField.getKeyListeners()) {
					KeyEvent e = new KeyEvent(panel.interactiveInputField, id, 0, 0, code, code == KeyEvent.VK_ENTER ? '\n' : KeyEvent.CHAR_UNDEFINED);
					if (id == KeyEvent.KEY_PRESSED) {
						l.keyPressed(e);
					} else {
						l.keyReleased(e);
					}
				}
			}
		});
	}

	private void ended(String answer) throws Exception {
		waitFor("the answer: " + output(), () -> running() == null && output().contains(answer));
		waitFor("the buttons", () -> panel.playStopPausePanel.getPlayButton().isEnabled() && !panel.playStopPausePanel.getStopButton().isEnabled());
		assertNull(error);
	}

	@Test(timeout = 40000)
	public void whatIsTypedIsAnswered() throws Exception {
		open(ASK);
		SwingUtilities.invokeAndWait(() -> panel.interactiveInputField.setText("y"));
		enter(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED);
		ended("got [y]");
	}

	@Test(timeout = 40000)
	public void enterAloneIsAnAnswerButNotTheOneThatStartedTheProgram() throws Exception {
		open(ASK);
		enter(KeyEvent.KEY_RELEASED);
		Thread.sleep(WHILE);
		assertTrue("answered by itself", running() != null && running().isAlive());
		enter(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED);
		ended("got []");
	}

	@Test(timeout = 40000)
	public void enterAfterTheEndDoesNothing() throws Exception {
		open(WINDOWS ? "@echo off\necho got" : "echo got");
		ended("got");
		String before = output();
		enter(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED);
		Thread.sleep(WHILE);
		assertEquals("not started again", before, output());
		ended("got");
	}

	@Test(timeout = 40000)
	public void thePlayButtonAnswersOnlyWithAText() throws Exception {
		open(ASK);
		waitFor("the button", () -> panel.playStopPausePanel.getPlayButton().isEnabled());
		SwingUtilities.invokeAndWait(() -> panel.playStopPausePanel.getPlayButton().doClick(0));
		Thread.sleep(WHILE);
		assertTrue("answered without a text", running() != null && running().isAlive());
		SwingUtilities.invokeAndWait(() -> {
			panel.interactiveInputField.setText("y");
			panel.playStopPausePanel.getPlayButton().doClick(0);
		});
		ended("got [y]");
	}

	/** It ended while the answer was on its way: the panel still has it */
	@Test(timeout = 40000)
	public void aProgramJustEndedGivesNoError() throws Exception {
		open(ASK);
		Process asked = running();
		ShellCommands.stop(asked);
		Method answer = ShellReadWritePanel.class.getDeclaredMethod("answer", Process.class, String.class);
		answer.setAccessible(true);
		answer.invoke(panel, asked, "y");
		ended("USER INPUT >> y");
	}

	/** "Delete everything? [y/N]" must not get the "y" of the question before */
	@Test(timeout = 40000)
	public void anAnswerIsGivenOnce() throws Exception {
		open(ASK_TWICE);
		type("y");
		enter(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED);
		assertEquals("", typed());
		waitFor("the first answer", () -> output().contains("USER INPUT >> y"));
		Thread.sleep(WHILE); // "set /p" throws away what comes before its question
		enter(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED);
		ended("got [y][]");
	}

	@Test(timeout = 40000)
	public void whatIsTypedForTheNextQuestionStays() throws Exception {
		open(ASK_TWICE);
		type("y");
		enter(KeyEvent.KEY_PRESSED);
		type("yn"); // the next key comes before Enter is released
		enter(KeyEvent.KEY_RELEASED);
		assertEquals("n", typed());
		waitFor("the first answer", () -> output().contains("USER INPUT >> y"));
		Thread.sleep(WHILE); // "set /p" throws away what comes before its question
		enter(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED);
		ended("got [y][n]");
	}

	@Test(timeout = 40000)
	public void theNextProgramDoesNotGetTheOldText() throws Exception {
		open(ASK);
		type("y");
		ShellCommands.stop(running());
		waitFor("the end", () -> running() == null && !panel.playStopPausePanel.getStopButton().isEnabled());
		SwingUtilities.invokeAndWait(() -> panel.playStopPausePanel.getPlayButton().doClick(0));
		waitFor("the second program", () -> running() != null);
		enter(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED);
		ended("got []");
	}

	@Test(timeout = 40000)
	public void upBringsBackTheAnswersTheLastFirst() throws Exception {
		open(ASK_TWICE + (WINDOWS ? "\nset /p z=" : "\nread z"));
		for (String text : new String[] { "one", "two" }) {
			type(text);
			enter(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED);
			waitFor(text, () -> output().contains("USER INPUT >> " + text));
		}
		int[] keys = { KeyEvent.VK_UP, KeyEvent.VK_UP, KeyEvent.VK_UP, KeyEvent.VK_DOWN, KeyEvent.VK_DOWN, KeyEvent.VK_UP };
		String[] texts = { "two", "one", "one", "two", "", "two" };
		for (int i = 0; i < keys.length; i++) {
			key(keys[i], KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED);
			assertEquals("key " + i, texts[i], typed());
		}
	}

	private int launched() throws Exception {
		return output().split("Temp file launched", -1).length - 1;
	}

	@Test(timeout = 40000)
	public void twoClicksStartOnce() throws Exception {
		open(ASK, 2);
		Thread.sleep(WHILE);
		assertEquals(1, launched());
		assertTrue(running() != null && running().isAlive());
		enter(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED);
		ended("got []");
	}

	/** The end of the first one must not stop the second, nor turn its buttons off */
	@Test(timeout = 40000)
	public void aProgramStartedJustAfterTheStopGoesOn() throws Exception {
		open(ASK);
		Process first = running();
		Method stop = ShellReadWritePanel.class.getDeclaredMethod("stopProcess");
		stop.setAccessible(true);
		stop.invoke(panel);
		SwingUtilities.invokeAndWait(() -> panel.playStopPausePanel.getPlayButton().doClick(0));
		waitFor("the second program", () -> running() != null && running() != first);
		Thread.sleep(WHILE);
		assertTrue(running() != null && running().isAlive());
		assertTrue(panel.playStopPausePanel.getStopButton().isEnabled());
		enter(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED);
		ended("got []");
	}
}
