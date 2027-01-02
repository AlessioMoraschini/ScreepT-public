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
package gui.commons.frameutils.frame;

import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.GraphicsEnvironment;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import javax.swing.JTextField;
import javax.swing.SwingUtilities;

import org.junit.Assume;
import org.junit.Test;

/** The longest values of every format are readable: the HSB one was cut */
public class ColorPickerFrameTest {

	@Test
	public void noValueIsCut() throws Exception {
		Assume.assumeFalse(GraphicsEnvironment.isHeadless());
		SwingUtilities.invokeAndWait(() -> {
			try {
				ColorPickerFrame frame = new ColorPickerFrame(null);
				try {
					Method show = ColorPickerFrame.class.getDeclaredMethod("showColor", Color.class, JTextField.class);
					show.setAccessible(true);
					show.invoke(frame, new Color(217, 198, 219), null);
					frame.pack();
					frame.validate();
					for (String name : new String[] {"txtRgb", "txtHex", "txtHsb", "txtHsl"}) {
						Field member = ColorPickerFrame.class.getDeclaredField(name);
						member.setAccessible(true);
						JTextField field = (JTextField) member.get(frame);
						int room = field.getWidth() - field.getInsets().left - field.getInsets().right;
						int text = field.getFontMetrics(field.getFont()).stringWidth(field.getText());
						assertTrue(name + " " + field.getText() + ": " + text + " px in " + room, text <= room);
					}
				} finally {
					frame.dispose();
				}
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
	}
}
