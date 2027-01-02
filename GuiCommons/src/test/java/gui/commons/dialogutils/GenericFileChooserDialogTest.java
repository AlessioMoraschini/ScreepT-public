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
package gui.commons.dialogutils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Component;
import java.io.File;

import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import org.junit.Assume;
import org.junit.Test;

public class GenericFileChooserDialogTest {

	@Test
	public void theDestinationIsAskedOnTheEventThreadFromAnyThread() throws Exception {
		final File folder = new File("chosen");
		final boolean[] onEdt = new boolean[1];
		GenericFileChooserDialog dialog = new GenericFileChooserDialog(null) {
			@Override
			File chooseDestination(JFrame parent, File startDir, boolean remember) {
				onEdt[0] = SwingUtilities.isEventDispatchThread();
				return folder;
			}
		};
		assertEquals(folder, dialog.directoWrite(null, null, false));
		assertTrue(onEdt[0]);

		onEdt[0] = false;
		SwingUtilities.invokeAndWait(() -> dialog.directoWrite(null, null, false));
		assertTrue(onEdt[0]);
	}

	/** A disk as folder was an exception, and the shortcuts of the whole application stayed off */
	@Test
	public void aWholeDiskCanBeChosen() {
		File disk = File.listRoots()[0];
		GenericFileChooserDialog dialog = new GenericFileChooserDialog(null) {
			@Override
			JFileChooser newChooser() {
				return new JFileChooser() {
					@Override
					public int showDialog(Component parent, String approveButtonText) {
						return APPROVE_OPTION;
					}

					@Override
					public int showOpenDialog(Component parent) {
						return APPROVE_OPTION;
					}

					@Override
					public File getSelectedFile() {
						return disk;
					}
				};
			}
		};
		Assume.assumeTrue(disk.isDirectory());
		assertEquals(disk, dialog.directoRead(null));
		assertEquals(disk, dialog.directoRead(null, "title"));
		assertEquals(disk, dialog.fileAndDirRead((JFrame) null));
		assertEquals(disk, dialog.fileAndDirRead((JComponent) null));
		assertEquals(disk.getAbsolutePath(), dialog.currentConf.getFileOpt().getLastSrcFolderPath());
		assertFalse("the shortcuts work again", GenericFileChooserDialog.blockEventsModal.get());
	}
}
