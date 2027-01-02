/**
 *
 * =========================================================================================
 *  Copyright (C) 2019-2027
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
package markdown.viewer;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.awt.GraphicsEnvironment;
import java.io.File;
import java.io.IOException;

import javax.swing.SwingUtilities;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class MarkdownPanelTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	/** A file held by another program was shown empty, and the first save emptied it */
	@Test
	public void aFileThatCannotBeReadIsNotShownEmpty() throws Exception {
		Assume.assumeFalse(GraphicsEnvironment.isHeadless());
		File file = tmp.newFolder("notes.md"); // on every system a folder cannot be read as a file
		SwingUtilities.invokeAndWait(() -> {
			try {
				MarkdownPanel panel = new MarkdownPanel(file);
				panel.dispose();
				fail("it must say that it cannot be read");
			} catch (IOException expected) {
				assertTrue(file.exists());
			}
		});
	}

	/** The window opens all the same, but on a new document: a save asks for a name */
	@Test
	public void theWindowIsNotAttachedToAFileThatCannotBeRead() throws Exception {
		Assume.assumeFalse(GraphicsEnvironment.isHeadless());
		File file = tmp.newFolder("window.md");
		SwingUtilities.invokeAndWait(() -> {
			MarkdownViewerFrame frame = new MarkdownViewerFrame(null, file);
			try {
				java.lang.reflect.Field attached = MarkdownViewerFrame.class.getDeclaredField("markdownFile");
				attached.setAccessible(true);
				org.junit.Assert.assertNull(attached.get(frame));
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			} finally {
				frame.dispose();
			}
		});
	}
}
