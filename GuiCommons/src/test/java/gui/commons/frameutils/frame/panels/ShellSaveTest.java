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
package gui.commons.frameutils.frame.panels;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import gui.commons.dialogutils.ExtensionFileFilter;
import gui.commons.dialogutils.GenericFileChooserDialog;
import gui.commons.dialogutils.JOptionHelperExtended;

/** Saving the text of the system console: what is not wanted any more is neither told as an error nor lost */
public class ShellSaveTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private final List<String> errors = new ArrayList<String>();
	private ShellReadWritePanel panel;
	private boolean overwrite;
	private File chosen;
	private File other;

	@Before
	public void open() throws Exception {
		chosen = tmp.newFile("mine.txt");
		other = tmp.newFile("other.txt");
		Files.write(other.toPath(), "other".getBytes(StandardCharsets.UTF_8));
		SwingUtilities.invokeAndWait(() -> {
			JOptionHelperExtended answers = new JOptionHelperExtended((JFrame) null) {
				@Override
				public boolean yesOrNo(String msg, String title) {
					return overwrite;
				}

				@Override
				public int yesNoOrCanc(String msg, String title) {
					return OK; // save it first
				}

				@Override
				public void error(String msg) {
					errors.add(msg);
				}

				@Override
				public void info(String msg, String title) {
				}
			};
			panel = new ShellReadWritePanel() {
				private static final long serialVersionUID = 1L;

				{
					dialogHelper = answers;
				}
			};
			panel.fileChooser = new GenericFileChooserDialog(null) {
				@Override
				public File fileWrite(JFrame parent, String defaultName, File defaultDir, ExtensionFileFilter[] filters) {
					return chosen;
				}

				@Override
				public File fileRead(java.awt.Component parent) {
					return other;
				}
			};
			panel.commandTextArea.setText("typed");
		});
	}

	@Test
	public void noToTheOverwriteIsNotAnError() throws Exception {
		SwingUtilities.invokeAndWait(() -> panel.saveAsAction().run());
		assertEquals(new ArrayList<String>(), errors);
		assertEquals("untouched", 0, chosen.length());
		assertEquals("still to be saved", true, panel.fileUnsaved);
	}

	@Test
	public void theTextToBeSavedBeforeAnotherFileIsSaved() throws Exception {
		overwrite = true;
		SwingUtilities.invokeAndWait(() -> panel.loadNewSavePanel.getLoadButton().doClick(0));
		assertEquals("typed", new String(Files.readAllBytes(chosen.toPath()), StandardCharsets.UTF_8));
		assertEquals("other", panel.commandTextArea.getText().trim());
	}

	@Test
	public void theTextStaysWhenItWasToBeSavedAndWasNot() throws Exception {
		Boolean[] answer = { false };
		SwingUtilities.invokeAndWait(() -> {
			answer[0] = panel.askSaveIfUnsaved();
			panel.loadNewSavePanel.getLoadButton().doClick(0);
		});
		assertNull("the window stays open", answer[0]);
		assertEquals("typed", panel.commandTextArea.getText());
		chosen = null; // cancelled in the choice of the file
		SwingUtilities.invokeAndWait(() -> panel.loadNewSavePanel.getLoadButton().doClick(0));
		assertEquals("typed", panel.commandTextArea.getText());
		assertEquals(new ArrayList<String>(), errors);
		assertFalse("nothing was loaded", other.equals(panel.loadedFile));
	}
}
