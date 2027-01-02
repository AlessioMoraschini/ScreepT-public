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
package gui;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeFalse;

import java.awt.Dialog.ModalityType;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;

import javax.swing.SwingUtilities;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import test.util.gui.AutoDialogCloser;
import various.common.light.gui.UpdateProgressPanel;

/** Showing the progress window again (as the downloads do) must neither stop the caller nor leave the window open. */
public class UpdateProgressPanelShowTest {

	private static final Dimension SIZE = new Dimension(400, 120);

	private UpdateProgressPanel panel;

	@Before
	public void needsAScreen() {
		assumeFalse(GraphicsEnvironment.isHeadless());
	}

	@After
	public void close() throws Exception {
		if (panel != null) {
			SwingUtilities.invokeAndWait(() -> panel.dialog.dispose());
		}
	}

	@Test(timeout = 30000)
	public void aModalWindowDoesNotStopTheWorkerThatShowsIt() throws Exception {
		panel = new UpdateProgressPanel(true);
		settle();
		// what the download of a single plugin finds: bar already full, window closed but still application modal
		panel.update(100, "download", true);
		settle();
		SwingUtilities.invokeAndWait(() -> panel.dialog.setModalityType(ModalityType.APPLICATION_MODAL));

		AutoDialogCloser.clearHistory();
		Thread worker = new Thread(() -> UpdateProgressPanel.fastCheckedInstance(panel, "download", SIZE), "download");
		worker.setDaemon(true);
		worker.start();
		worker.join(5000);

		// the test runner closes modal windows left open, as a person would: the worker must not have needed it
		assertFalse("the worker is stopped until somebody closes the window", worker.isAlive() || closedByTheRunner());
		assertTrue("the window is shown", visible());
		panel.forceClose();
		settle();
		assertFalse("the window is closed", visible());
	}

	@Test(timeout = 30000)
	public void theCloseButtonOfAProcessThatCannotBeStoppedDoesNotHideTheWindow() throws Exception {
		panel = new UpdateProgressPanel(true);
		settle();
		panel.closable.set(false);
		boolean[] shown = new boolean[2];
		SwingUtilities.invokeAndWait(() -> {
			shown[0] = panel.dialog.isVisible();
			panel.dialog.dispatchEvent(new java.awt.event.WindowEvent(panel.dialog, java.awt.event.WindowEvent.WINDOW_CLOSING));
			shown[1] = panel.dialog.isVisible();
		});
		assertTrue("the window is open", shown[0]);
		assertTrue("the window went away and came back", shown[1]);
		panel.stopProcess.set(true);
		SwingUtilities.invokeAndWait(() -> panel.dialog
				.dispatchEvent(new java.awt.event.WindowEvent(panel.dialog, java.awt.event.WindowEvent.WINDOW_CLOSING)));
		settle();
		assertFalse("once stopped it can be closed", visible());
	}

	@Test(timeout = 30000)
	public void closedOnTheScreenThreadItStaysClosed() throws Exception {
		AutoDialogCloser.clearHistory();
		SwingUtilities.invokeAndWait(() -> {
			panel = new UpdateProgressPanel(true);
			UpdateProgressPanel.fastCheckedInstance(panel, "download", SIZE);
			panel.forceClose();
		});
		settle();

		assertFalse("the window came back after being closed", visible() || closedByTheRunner());
	}

	private static boolean closedByTheRunner() {
		return AutoDialogCloser.closedDialogs().stream().anyMatch(closed -> closed.startsWith("download |"));
	}

	private boolean visible() throws Exception {
		boolean[] result = new boolean[1];
		SwingUtilities.invokeAndWait(() -> result[0] = panel.dialog.isVisible());
		return result[0];
	}

	/** Lets the screen thread and the short lived threads that change the modality finish */
	private static void settle() throws Exception {
		Thread.sleep(700);
		SwingUtilities.invokeAndWait(() -> {
		});
	}
}
