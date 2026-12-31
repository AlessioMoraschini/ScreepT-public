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
import static org.junit.Assert.assertTrue;

import java.io.File;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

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
}
