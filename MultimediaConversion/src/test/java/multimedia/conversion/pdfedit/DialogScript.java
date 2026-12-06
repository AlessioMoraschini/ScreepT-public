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
package multimedia.conversion.pdfedit;

import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.Container;
import java.awt.Toolkit;
import java.awt.event.AWTEventListener;
import java.awt.event.WindowEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import javax.swing.AbstractButton;
import javax.swing.JColorChooser;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.junit.rules.ExternalResource;

/**
 * Answers the modal dialogs of a test in the order they open: no waiting, no polling (the answer is queued on the event
 * thread when the dialog opens). A dialog nobody expected is closed and makes the test fail, so nothing ever blocks.
 */
final class DialogScript extends ExternalResource {

	private final Queue<Consumer<JDialog>> expected = new ConcurrentLinkedQueue<>();
	private final List<String> seen = new CopyOnWriteArrayList<>();
	private final List<String> unexpected = new CopyOnWriteArrayList<>();
	private final List<Throwable> failures = new CopyOnWriteArrayList<>();
	private final AWTEventListener listener = this::onEvent;

	@Override
	protected void before() {
		System.setProperty("screept.nativeFileDialog", "false");
		pauseCloser();
		Toolkit.getDefaultToolkit().addAWTEventListener(listener, AWTEvent.WINDOW_EVENT_MASK);
	}

	/**
	 * The safety net of the other tests (AutoDialogCloser) disposes any dialog open for more than a third of a second,
	 * which a scripted dialog with nested choosers may be: it sleeps while a script runs. The thread is only stopped while
	 * it sleeps, so it can never hold a lock of the interface.
	 */
	@SuppressWarnings("deprecation")
	private static void pauseCloser() {
		Thread closer = closer();
		for (int attempt = 0; closer != null && attempt < 50; attempt++) {
			try {
				closer.suspend();
			} catch (UnsupportedOperationException newerJava) {
				return;
			}
			if (closer.getState() == Thread.State.TIMED_WAITING) {
				return;
			}
			closer.resume();
			Thread.yield();
		}
	}

	@SuppressWarnings("deprecation")
	private static void resumeCloser() {
		Thread closer = closer();
		if (closer != null) {
			try {
				closer.resume();
			} catch (UnsupportedOperationException newerJava) {
				// never suspended
			}
		}
	}

	private static Thread closer() {
		for (Thread thread : Thread.getAllStackTraces().keySet()) {
			if ("AutoDialogCloser".equals(thread.getName())) {
				return thread;
			}
		}
		return null;
	}

	@Override
	protected void after() {
		Toolkit.getDefaultToolkit().removeAWTEventListener(listener);
		resumeCloser();
		if (!failures.isEmpty()) {
			throw new AssertionError("A dialog answer failed: " + failures.get(0), failures.get(0));
		}
		if (!unexpected.isEmpty() || !expected.isEmpty()) {
			throw new AssertionError("Dialogs: unexpected " + unexpected + ", never opened " + expected.size() + ", seen " + seen);
		}
	}

	/** The next dialogs to open, answered in this order */
	@SafeVarargs
	final DialogScript expect(Consumer<JDialog>... answers) {
		for (Consumer<JDialog> answer : answers) {
			expected.add(answer);
		}
		return this;
	}

	/** "title | message" of every modal dialog opened so far */
	List<String> seen() {
		return seen;
	}

	String lastSeen() {
		return seen.isEmpty() ? "" : seen.get(seen.size() - 1);
	}

	int pending() {
		return expected.size();
	}

	private void onEvent(AWTEvent event) {
		if (event.getID() != WindowEvent.WINDOW_OPENED || !(event.getSource() instanceof JDialog)) {
			return;
		}
		final JDialog dialog = (JDialog) event.getSource();
		if (!dialog.isModal()) {
			return;
		}
		seen.add(dialog.getTitle() + " | " + message(dialog));
		final Consumer<JDialog> answer = expected.poll();
		if (answer == null) {
			unexpected.add(dialog.getTitle());
		}
		SwingUtilities.invokeLater(() -> {
			try {
				if (answer != null) {
					answer.accept(dialog);
				}
			} catch (Throwable problem) {
				failures.add(problem);
			} finally {
				if (dialog.isShowing()) {
					dialog.dispose();
				}
			}
		});
	}

	////////////////////////////////// ANSWERS //////////////////////////////////

	/** Clicks the first enabled button with one of the texts (case insensitive) */
	static Consumer<JDialog> click(String... texts) {
		return dialog -> {
			if (!clickButton(dialog, texts)) {
				throw new AssertionError("No button " + java.util.Arrays.toString(texts) + " in dialog " + dialog.getTitle());
			}
		};
	}

	/** Counts the latch down, then clicks the button: lets a test wait for a dialog opened by a background task */
	static Consumer<JDialog> signal(java.util.concurrent.CountDownLatch latch, String button) {
		return dialog -> {
			latch.countDown();
			clickButton(dialog, button);
		};
	}

	/** Writes the text in the text area (or field) of the dialog and clicks the button */
	static Consumer<JDialog> type(String text, String button) {
		return dialog -> {
			JTextArea area = find(dialog, JTextArea.class);
			if (area != null) {
				area.setText(text);
			} else {
				JTextField field = find(dialog, JTextField.class);
				field.setText(text);
			}
			clickButton(dialog, button);
		};
	}

	/** Selects the files in the file chooser of the dialog and approves */
	static Consumer<JDialog> choose(File... files) {
		return dialog -> {
			JFileChooser chooser = find(dialog, JFileChooser.class);
			if (chooser == null) {
				throw new AssertionError("no chooser in '" + dialog.getTitle() + "' showing=" + dialog.isShowing() + " content=" + dialog.getContentPane().getComponentCount() + " " + java.util.Arrays.toString(dialog.getContentPane().getComponents()));
			}
			if (chooser.isMultiSelectionEnabled()) {
				chooser.setSelectedFiles(files);
			} else {
				chooser.setSelectedFile(files[0]);
			}
			chooser.approveSelection();
		};
	}

	static Consumer<JDialog> cancelChooser() {
		return dialog -> find(dialog, JFileChooser.class).cancelSelection();
	}

	/** Closes the dialog with its X: for a question it is neither yes nor ok */
	static Consumer<JDialog> close() {
		return JDialog::dispose;
	}

	static Consumer<JDialog> pickColor(java.awt.Color color) {
		return dialog -> {
			find(dialog, JColorChooser.class).setColor(color);
			clickButton(dialog, "OK");
		};
	}

	static boolean clickButton(Container root, String... texts) {
		List<AbstractButton> buttons = new ArrayList<>();
		collect(root, AbstractButton.class, buttons);
		for (String text : texts) {
			for (AbstractButton button : buttons) {
				if (button.isEnabled() && button.getText() != null && matches(button.getText().trim(), text)) {
					button.doClick(0);
					return true;
				}
			}
		}
		return false;
	}

	/** The text as the look and feel writes it: "Yes" is "Si" on an Italian system */
	private static boolean matches(String shown, String wanted) {
		if (shown.equalsIgnoreCase(wanted)) {
			return true;
		}
		String key = "yes".equalsIgnoreCase(wanted) ? "OptionPane.yesButtonText" : "no".equalsIgnoreCase(wanted) ? "OptionPane.noButtonText"
				: "ok".equalsIgnoreCase(wanted) ? "OptionPane.okButtonText" : "cancel".equalsIgnoreCase(wanted) ? "OptionPane.cancelButtonText" : null;
		return key != null && shown.equalsIgnoreCase(UIManager.getString(key));
	}

	static <T> T find(Container root, Class<T> type) {
		List<T> found = new ArrayList<>();
		collect(root, type, found);
		return found.isEmpty() ? null : found.get(0);
	}

	private static <T> void collect(Container root, Class<T> type, List<T> out) {
		for (Component child : root.getComponents()) {
			if (type.isInstance(child)) {
				out.add(type.cast(child));
			}
			if (child instanceof Container) {
				collect((Container) child, type, out);
			}
		}
	}

	private static String message(Container dialog) {
		JOptionPane pane = find(dialog, JOptionPane.class);
		return pane == null ? "" : String.valueOf(pane.getMessage()).replace('\n', ' ');
	}
}
