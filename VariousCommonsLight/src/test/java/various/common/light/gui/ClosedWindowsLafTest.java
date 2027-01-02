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
package various.common.light.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assume.assumeFalse;

import java.awt.GraphicsEnvironment;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.lang.ref.WeakReference;

import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

import org.junit.Test;

public class ClosedWindowsLafTest {

	private int pressed;

	private JFrame closedWindow() {
		JFrame frame = new JFrame();
		JButton button = new JButton("x");
		button.setMnemonic('X'); // a look registers it again each time it is applied
		button.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("F7"), "test");
		button.getActionMap().put("test", new AbstractAction() {
			@Override
			public void actionPerformed(ActionEvent e) {
				pressed++;
			}
		});
		frame.add(button);
		frame.pack();
		frame.dispose();
		return frame;
	}

	/** Swing keeps the windows with registered keys: every change of theme held the windows closed just before, with all their content */
	@Test
	public void aChangeOfThemeDoesNotHoldTheClosedWindows() throws Exception {
		assumeFalse(GraphicsEnvironment.isHeadless());
		final WeakReference<?>[] closed = new WeakReference<?>[1];
		SwingUtilities.invokeAndWait(() -> {
			closed[0] = new WeakReference<JFrame>(closedWindow());
			GUIStyleSettings.updateAllWindowsLaf();
		});
		for (int i = 0; i < 50 && closed[0].get() != null; i++) {
			System.gc();
			System.runFinalization();
			Thread.sleep(50);
		}
		assertNull("the closed window is still in memory", closed[0].get());
	}

	@Test
	public void aWindowOpenedAgainStillHasItsKeys() throws Exception {
		assumeFalse(GraphicsEnvironment.isHeadless());
		SwingUtilities.invokeAndWait(() -> {
			JFrame frame = closedWindow();
			GUIStyleSettings.updateAllWindowsLaf();
			frame.setAutoRequestFocus(false);
			frame.setLocation(-5000, -5000);
			frame.setVisible(true);
			try {
				SwingUtilities.processKeyBindings(new KeyEvent(frame.getRootPane(), KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_F7, KeyEvent.CHAR_UNDEFINED));
			} finally {
				frame.dispose();
			}
		});
		assertEquals(1, pressed);
	}
}
