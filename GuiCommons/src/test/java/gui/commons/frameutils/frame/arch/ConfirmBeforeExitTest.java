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
package gui.commons.frameutils.frame.arch;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Dimension;
import java.awt.GraphicsEnvironment;

import javax.swing.SwingUtilities;

import org.junit.Assume;
import org.junit.Test;

import gui.commons.frameutils.frame.ShellFrame;
import gui.commons.frameutils.frame.panels.ShellReadWritePanel;

public class ConfirmBeforeExitTest {

	private static final class Editor extends ParentFrame {
		private static final long serialVersionUID = 1L;

		@Override
		public Dimension getDefaultDimension() {
			return new Dimension(200, 100);
		}

		@Override
		public Dimension getMinimumDimension() {
			return new Dimension(100, 50);
		}
	}

	/** A window with unsaved text can keep the application open; one that fails cannot */
	@Test
	public void anOpenWindowIsAskedBeforeTheExit() throws Exception {
		Assume.assumeFalse(GraphicsEnvironment.isHeadless());
		SwingUtilities.invokeAndWait(() -> {
			Editor editor = new Editor();
			try {
				int[] asked = { 0 };
				editor.setCloseAction(() -> {
					asked[0]++;
					return false;
				});
				assertTrue("a window never shown has nothing to ask", ParentFrame.confirmOpenFrames());
				editor.setVisible(true);
				assertFalse(ParentFrame.confirmOpenFrames());
				assertEquals(1, asked[0]);
				editor.setCloseAction(() -> {
					throw new IllegalStateException("broken");
				});
				assertTrue(ParentFrame.confirmOpenFrames());
			} finally {
				editor.dispose();
			}
		});
	}

	/** The unsaved text of the system console was lost at the exit without a question */
	@Test
	public void theUnsavedTextOfTheConsoleIsAskedToo() throws Exception {
		Assume.assumeFalse(GraphicsEnvironment.isHeadless());
		SwingUtilities.invokeAndWait(() -> {
			Boolean[] answer = { null };
			int[] asked = { 0 };
			ShellFrame console = new ShellFrame(null, true) {
				private static final long serialVersionUID = 1L;
			};
			ShellReadWritePanel real = (ShellReadWritePanel) console.payloadPanel;
			try {
				console.payloadPanel = new ShellReadWritePanel(1000, console, null) {
					private static final long serialVersionUID = 1L;

					@Override
					public Boolean askSaveIfUnsaved() {
						asked[0]++;
						return fileUnsaved ? answer[0] : Boolean.FALSE;
					}
				};
				ShellReadWritePanel panel = (ShellReadWritePanel) console.payloadPanel;
				assertTrue("nothing to lose", ParentFrame.confirmOpenFrames());
				panel.fileUnsaved = true;
				assertFalse("cancel keeps the application open", ParentFrame.confirmOpenFrames());
				answer[0] = true;
				assertFalse("the choice of the file was cancelled", ParentFrame.confirmOpenFrames());
				answer[0] = false;
				assertTrue("not to be saved", ParentFrame.confirmOpenFrames());
				assertEquals("asked once each time", 4, asked[0]);
			} finally {
				real.shutdownTerminal();
				console.dispose();
			}
		});
	}
}
