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
package main;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeFalse;

import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.JDialog;
import javax.swing.SwingUtilities;

import org.junit.Test;

import various.common.light.gui.dialogs.msg.JOptionHelper;

/** The question asked before an update: narrow, with the text on several lines (as one line it filled the whole screen). */
public class BackupQuestionDialogTest {

	@Test(timeout = 30000)
	public void theQuestionIsNarrowAndWrapped() throws Exception {
		assumeFalse(GraphicsEnvironment.isHeadless());
		AtomicInteger shown = new AtomicInteger(-1);
		AtomicInteger height = new AtomicInteger();

		Thread asker = new Thread(() -> new JOptionHelper(null).yesNoOrCanc(MainStandAloneUpdater.backupQuestionHtml(), "Backup current Version files?"), "asker");
		asker.setDaemon(true);
		asker.start();

		for (int i = 0; i < 100 && shown.get() < 0; i++) {
			Thread.sleep(50);
			SwingUtilities.invokeAndWait(() -> {
				for (Window window : Window.getWindows()) {
					if (window instanceof JDialog && window.isShowing() && "Backup current Version files?".equals(((JDialog) window).getTitle())) {
						shown.set(window.getWidth());
						height.set(window.getHeight());
						window.dispose();
					}
				}
			});
		}
		asker.join(5000);

		assertTrue("the dialog was not shown", shown.get() > 0);
		assertTrue("too wide: " + shown.get() + " px", shown.get() < 560);
		assertTrue("the text is not on several lines: height " + height.get(), height.get() > 170);
	}
}
