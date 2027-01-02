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
package various.common.light.gui.dialogs.font;

import static org.junit.Assert.assertEquals;

import java.awt.Font;

import javax.swing.SwingUtilities;

import org.junit.Test;

/** The font chosen here is saved and used by the editor at every start */
public class JFontChooserExtendedTest {

	private static int chosen(String typed) throws Exception {
		int[] size = new int[1];
		SwingUtilities.invokeAndWait(() -> {
			JFontChooserExtended chooser = new JFontChooserExtended();
			chooser.setSelectedFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
			chooser.getFontSizeTextField().setText(typed);
			size[0] = chooser.getSelectedFont().getSize();
			assertEquals("what is used is what is shown", String.valueOf(size[0]), chooser.getFontSizeTextField().getText());
		});
		return size[0];
	}

	@Test
	public void aSizeThatCannotBeReadIsNotAccepted() throws Exception {
		assertEquals(13, chosen("13"));
		assertEquals(4, chosen("0"));
		assertEquals(4, chosen("-5"));
		assertEquals(100, chosen("99999"));
		assertEquals("not a number: the last one of the list", 14, chosen("abc"));
		assertEquals(14, chosen("99999999999999"));
		assertEquals(14, chosen(""));
	}

	@Test
	public void theFontGivenIsTheOneGivenBack() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			JFontChooserExtended chooser = new JFontChooserExtended();
			for (int style : new int[] { Font.PLAIN, Font.BOLD, Font.ITALIC, Font.BOLD | Font.ITALIC }) {
				Font font = new Font(Font.MONOSPACED, style, 17);
				chooser.setSelectedFont(font);
				assertEquals(font, chooser.getSelectedFont());
			}
			chooser.setSelectedFont(new Font("no such font here", Font.BOLD, 20)); // Java answers with the family Dialog
			assertEquals(20, chooser.getSelectedFont().getSize());
			assertEquals(Font.BOLD, chooser.getSelectedFont().getStyle());
		});
	}
}
