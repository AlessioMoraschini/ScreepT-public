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
package gui.commons.guistyle;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.junit.Assume;
import org.junit.Test;

import gui.commons.guistyle.laf.ScreepTDarkLaf;

public class LookChangeTest {

	/** After a try of Nimbus the texts of the buttons stayed tiny, and the numbers of the spinners could not be read in Nimbus */
	@Test
	public void nothingOfALookIsLeftInTheNextOne() throws Exception {
		Assume.assumeFalse("needs a display server (the window is never shown)", GraphicsEnvironment.isHeadless());
		SwingUtilities.invokeAndWait(() -> {
			LookAndFeel before = UIManager.getLookAndFeel();
			Font dialogFont = resources.GeneralConfig.DIALOG_BTN_FONT;
			JFrame frame = new JFrame();
			try {
				ScreepTDarkLaf.apply();
				JButton button = new JButton("Text"), own = new JButton("Own");
				own.setFont(new Font("Dialog", Font.BOLD, 17));
				JSpinner spinner = new JSpinner();
				JPanel panel = new JPanel();
				panel.add(button);
				panel.add(own);
				panel.add(spinner);
				JTextArea editor = new JTextArea() {
					@Override
					public void setFont(Font font) {
						super.setFont(java.util.Objects.requireNonNull(font)); // as RSyntaxTextArea
					}
				};
				panel.add(editor);
				frame.add(panel);
				frame.pack();
				Font start = button.getFont();

				resources.GeneralConfig.DIALOG_BTN_FONT = start; // the application takes it from its options
				GUIStyleSettingsExtended.setStyle("javax.swing.plaf.nimbus.NimbusLookAndFeel", 0);
				GUIStyleSettingsExtended.applyNimbusSize(null, 0);
				GUIStyleSettingsExtended.updateAllWindowsLaf();
				assertEquals("Nimbus", UIManager.getLookAndFeel().getName());
				assertTrue("mini in Nimbus: " + button.getFont(), button.getFont().getSize() < start.getSize());
				JTextField number = ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
				Color text = number.getForeground();
				assertTrue("number on a light field: " + text, text.getRed() + text.getGreen() + text.getBlue() < 300);

				ScreepTDarkLaf.apply();
				GUIStyleSettingsExtended.updateAllWindowsLaf();
				assertEquals(start.getSize(), button.getFont().getSize());
				assertEquals(17, own.getFont().getSize());
				assertTrue("" + editor.getUI(), editor.getUI().getClass().getName().contains("Flat"));
			} catch (Exception e) {
				throw new IllegalStateException(e);
			} finally {
				frame.dispose();
				resources.GeneralConfig.DIALOG_BTN_FONT = dialogFont;
				try {
					UIManager.setLookAndFeel(before);
				} catch (Exception e) {
					throw new IllegalStateException(e);
				}
			}
		});
	}
}
