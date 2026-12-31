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
package various.common.light.gui.dialogs.msg;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeFalse;

import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.Point;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.AbstractButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

import org.junit.After;
import org.junit.Test;

import various.common.light.gui.dialogs.msg.JOptionHelper.Choice;
import various.common.light.utility.log.SafeLogger;

/**
 * {@link JOptionHelper}: what every dialog asks and how each answer is read. Most tests answer through
 * {@link Recorder} without any window; the last ones open real dialogs (skipped when headless).
 */
public class JOptionHelperTest {

	@Test
	public void aMessageKeepsItsLines() {
		assertEquals("one line", JOptionHelper.withLineBreaks("one line"));
		assertEquals("<html>a &lt;b&gt; &amp; c<br>second</html>", JOptionHelper.withLineBreaks("a <b> & c\r\nsecond"));
		assertEquals("<html>already<br>\nhtml</html>", JOptionHelper.withLineBreaks("<html>already<br>\nhtml</html>"));
		assertNull(JOptionHelper.withLineBreaks(null));
	}

	/** Answers {@link JOptionHelper#showPaneDialog} without a window and remembers what was shown */
	private static final class Recorder extends JOptionHelper {
		JOptionPane pane;
		String title;
		int shown;
		Object answer = JOptionPane.UNINITIALIZED_VALUE;
		Object typed;

		Recorder() {
			super(null);
		}

		@Override
		protected Object showPaneDialog(JOptionPane pane, String title, Image windowIcon) {
			this.pane = pane;
			this.title = title;
			shown++;
			if (typed != null) {
				pane.setInputValue(typed);
			}
			return answer;
		}

		String text() {
			return ((JLabel) pane.getMessage()).getText();
		}
	}

	private final Recorder dialogs = new Recorder();

	// ------------------------------------------------------------------ messages

	@Test
	public void infoWithLoggerShowsAnInformationNotAnError() {
		dialogs.info("Theme imported", new SafeLogger(JOptionHelperTest.class));
		assertEquals(JOptionHelper.INFO, dialogs.pane.getMessageType());
		assertEquals("Theme imported", dialogs.text());
	}

	@Test
	public void blankMessagesGetADefaultText() {
		dialogs.error("", (String) null);
		assertEquals(JOptionHelper.DEF_ERR_MSG, dialogs.title);
		assertEquals(JOptionHelper.DEF_ERR_MSG, dialogs.text());

		dialogs.warn(null);
		assertEquals(JOptionHelper.WARN, dialogs.pane.getMessageType());
		assertEquals(JOptionHelper.DEF_WARN_MSG, dialogs.title);
	}

	@Test
	public void messagesAreSilentWhileAdvicesAreDisabledButQuestionsAreAsked() {
		dialogs.setAdvicesEnabled(false);
		dialogs.error("e");
		dialogs.warn("w", "t");
		dialogs.info("i");
		dialogs.infoScroll("long", "t");
		assertEquals(0, dialogs.shown);

		dialogs.yesOrNo("sure?");
		assertEquals(1, dialogs.shown);
	}

	/** Enter pressed by habit on "Delete the key image?" lost the key */
	@Test
	public void aDeletionIsConfirmedOnlyByChoosingYes() {
		assertFalse(dialogs.confirmDelete("delete?", "t"));
		assertEquals(JOptionHelper.WARN, dialogs.pane.getMessageType());
		assertEquals(dialogs.pane.getOptions()[1], dialogs.pane.getInitialValue());
		dialogs.answer = dialogs.pane.getOptions()[0];
		assertTrue(dialogs.confirmDelete("delete?", "t"));
	}

	@Test
	public void longWarningsKeepTheWarningTypeAndShowTheWholeStackTrace() {
		dialogs.answer = "Retry";
		Exception cause = new IllegalStateException("outer", new IllegalArgumentException("inner"));

		Object chosen = dialogs.warnScroll("Something failed", "t", cause, new Object[] {"Retry", "Quit"}, JOptionPane.DEFAULT_OPTION);

		assertEquals("Retry", chosen);
		assertEquals(JOptionHelper.WARN, dialogs.pane.getMessageType());
		String shown = ((JTextArea) ((JScrollPane) dialogs.pane.getMessage()).getViewport().getView()).getText();
		assertTrue(shown.startsWith("Something failed\n\n"));
		assertTrue(shown.contains("IllegalStateException: outer"));
		assertTrue("the cause is shown too", shown.contains("Caused by: java.lang.IllegalArgumentException: inner"));
	}

	@Test
	public void longErrorClosedWithoutAChoiceReturnsNull() {
		assertNull(dialogs.errorScroll("x", "t", new RuntimeException(), new Object[] {"OK"}, JOptionPane.DEFAULT_OPTION));
		dialogs.answer = JOptionPane.CLOSED_OPTION;
		assertNull(dialogs.errorScroll("x", "t", new RuntimeException(), new Object[] {"OK"}, JOptionPane.DEFAULT_OPTION));
	}

	@Test
	public void stackTraceIsAddedOnlyWithACause() {
		assertEquals("msg", JOptionHelper.withStackTrace("msg", null));
	}

	// ------------------------------------------------------------------ questions

	@Test
	public void yesNoOrCancelMapsEveryAnswer() {
		assertEquals(JOptionHelper.OK, answer("Yes"));
		assertEquals(JOptionHelper.NO, answer("No"));
		assertEquals(JOptionHelper.CANC, answer("Cancel"));
		assertEquals("X or Esc", JOptionHelper.CANC, answer(JOptionPane.UNINITIALIZED_VALUE));
		assertEquals(JOptionHelper.CANC, answer(JOptionPane.CLOSED_OPTION));
		assertEquals(JOptionHelper.CANC, answer(null));
	}

	private int answer(Object answer) {
		dialogs.answer = answer;
		return dialogs.yesNoOrCanc("Save?", "t");
	}

	@Test
	public void closingAYesNoQuestionIsNoOrNull() {
		assertFalse(dialogs.yesOrNo("q", "t"));
		assertNull(dialogs.showYNOrNullDialogWarn("q", "t"));
		assertEquals("the safe answer is the default button", "No", dialogs.pane.getInitialValue());
	}

	@Test
	public void questionWithoutPreconditionIsNotAsked() {
		assertEquals(Boolean.FALSE, dialogs.askYorNPrecond("t", "q", null, false));
		assertEquals(0, dialogs.shown);

		dialogs.answer = "Cancel";
		assertNull(dialogs.askYorNPrecond("t", "q", null, true));
		dialogs.answer = "Yes";
		assertEquals(Boolean.TRUE, dialogs.askYorNPrecond("t", "q", null, true));
	}

	@Test
	public void customButtonsReturnTheChosenOne() {
		dialogs.answer = "Merge";
		assertEquals("Merge", dialogs.showYNMessageCommon("q", "t", JOptionHelper.QUESTION, false, new String[] {"Keep", "Merge"}, 1));
		assertEquals("Merge", dialogs.pane.getInitialValue());
		dialogs.answer = JOptionPane.UNINITIALIZED_VALUE;
		assertNull(dialogs.showYNMessageCommon("q", "t", JOptionHelper.QUESTION, false, new String[] {"Keep", "Merge"}, 0));
	}

	// ------------------------------------------------------------------ input

	@Test
	public void askForStringReturnsTheTypedTextEmptyOrNullWhenClosed() {
		dialogs.typed = "abc";
		assertEquals("abc", dialogs.askForString("Name?", "t", "New"));
		assertTrue(dialogs.pane.getWantsInput());
		assertEquals("New", dialogs.pane.getInitialSelectionValue());

		dialogs.typed = null;
		assertEquals("", dialogs.askForString("Name?"));
		assertNull(dialogs.askForStringNullable("Name?", "t"));
	}

	@Test
	public void askForPasswordReturnsTheButtonPressed() {
		dialogs.answer = "Decrypt";
		Choice<char[]> choice = dialogs.askForPasswordNullable("Password", "t", 10, new Object[] {"Encrypt", "Decrypt"});
		assertNotNull(choice);
		assertEquals(1, choice.option);
		assertArrayEquals(new char[0], choice.value);

		dialogs.answer = null;
		assertNull(dialogs.askForPasswordNullable("Password", "t", 10, "OK"));
	}

	@Test
	public void lastKnownLocationDoesNotChangeTheCallerPoint() {
		Point caller = new Point(100, 200);
		dialogs.setLastKnownLocation(caller);
		assertEquals(new Point(100, 200), caller);
		assertEquals(new Point(110, 210), dialogs.lastKnownLocation);
	}

	// ------------------------------------------------------------------ real dialogs

	private static final String REAL_TITLE = "JOptionHelperTest question";

	@After
	public void closeLeftDialogs() {
		for (Window window : Window.getWindows()) {
			if (window instanceof JDialog && REAL_TITLE.equals(((JDialog) window).getTitle())) {
				window.dispose();
			}
		}
	}

	@Test(timeout = 15000)
	public void escClosesARealQuestionWithoutAnAnswer() throws Exception {
		assumeFalse(GraphicsEnvironment.isHeadless());
		AtomicReference<Integer> result = askOnEdt();
		JDialog dialog = waitForDialog();

		SwingUtilities.invokeAndWait(() -> dialog.getRootPane()
				.getActionForKeyStroke(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0))
				.actionPerformed(new ActionEvent(dialog, ActionEvent.ACTION_PERFORMED, "esc")));

		assertEquals(Integer.valueOf(JOptionHelper.CANC), waitFor(result));
	}

	@Test(timeout = 15000)
	public void yesButtonOfARealQuestionAnswersYes() throws Exception {
		assumeFalse(GraphicsEnvironment.isHeadless());
		AtomicReference<Integer> result = askOnEdt();
		JDialog dialog = waitForDialog();

		SwingUtilities.invokeAndWait(() -> button(dialog, "Yes").doClick());

		assertEquals(Integer.valueOf(JOptionHelper.OK), waitFor(result));
		assertFalse(dialog.isDisplayable());
	}

	private static AtomicReference<Integer> askOnEdt() {
		AtomicReference<Integer> result = new AtomicReference<Integer>();
		SwingUtilities.invokeLater(() -> result.set(new JOptionHelper(null).yesNoOrCanc("Save?", REAL_TITLE)));
		return result;
	}

	private static JDialog waitForDialog() throws InterruptedException {
		while (true) {
			for (Window window : Window.getWindows()) {
				if (window instanceof JDialog && window.isShowing() && REAL_TITLE.equals(((JDialog) window).getTitle())) {
					return (JDialog) window;
				}
			}
			Thread.sleep(50);
		}
	}

	private static Integer waitFor(AtomicReference<Integer> result) throws InterruptedException {
		while (result.get() == null) {
			Thread.sleep(50);
		}
		return result.get();
	}

	private static AbstractButton button(Container root, String text) {
		for (Component child : root.getComponents()) {
			if (child instanceof AbstractButton && text.equals(((AbstractButton) child).getText())) {
				return (AbstractButton) child;
			}
			if (child instanceof Container) {
				AbstractButton found = button((Container) child, text);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}
}
