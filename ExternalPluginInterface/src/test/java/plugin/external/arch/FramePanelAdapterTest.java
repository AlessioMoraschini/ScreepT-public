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
package plugin.external.arch;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assume.assumeFalse;

import java.awt.BorderLayout;
import java.awt.GraphicsEnvironment;
import java.awt.event.ActionEvent;
import java.lang.ref.WeakReference;

import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

import org.junit.Test;

public class FramePanelAdapterTest {

	private static final KeyStroke KEY = KeyStroke.getKeyStroke("F9");
	private WeakReference<JFrame> window;

	/** The panel gets the content and the keys of the window, and the window does not stay in memory once the panel is closed */
	@Test
	public void theHiddenWindowIsNotKept() throws Exception {
		assumeFalse(GraphicsEnvironment.isHeadless());
		SwingUtilities.invokeAndWait(() -> {
			JFrame frame = new JFrame();
			JButton button = new JButton("content");
			bind(button);
			bind(frame.getRootPane());
			frame.getContentPane().add(button, BorderLayout.CENTER);
			bind(button); // again, now that it is in the window
			JComponent panel = FramePanelAdapter.wrap(frame);
			assertSame(panel, SwingUtilities.getAncestorOfClass(JComponent.class, button.getParent()));
			assertEquals("qa", panel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KEY));
			frame.dispose();
			window = new WeakReference<>(frame);
		});
		for (int i = 0; i < 50 && window.get() != null; i++) {
			System.gc();
			Thread.sleep(100);
		}
		assertNull("the window is still in memory", window.get());
	}

	private static void bind(JComponent component) {
		component.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KEY, "qa");
		component.getActionMap().put("qa", new AbstractAction() {
			private static final long serialVersionUID = 1L;

			@Override
			public void actionPerformed(ActionEvent e) {
				// only the binding matters
			}
		});
	}
}
