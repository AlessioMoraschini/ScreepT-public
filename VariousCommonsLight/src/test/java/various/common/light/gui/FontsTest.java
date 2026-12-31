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
package various.common.light.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.awt.Canvas;
import java.awt.Font;

import javax.swing.plaf.UIResource;

import org.junit.Assume;
import org.junit.Test;

import various.common.light.utility.manipulation.ConversionUtils;

public class FontsTest {

	private static final String CHINESE = "\u4F60\u597D";

	@Test
	public void charactersTheFontDoesNotHaveAreShown() {
		Assume.assumeTrue("this system has no Chinese font at all", new Font(Font.DIALOG, Font.PLAIN, 14).canDisplayUpTo(CHINESE) < 0);
		assertEquals(-1, Fonts.of("Consolas", Font.PLAIN, 20).canDisplayUpTo(CHINESE));
		assertEquals(-1, Fonts.of("Consolas", Font.PLAIN, 20).deriveFont(Font.BOLD, 14f).canDisplayUpTo(CHINESE));
		assertEquals("the font of the editor", -1, ConversionUtils.getFontFromString("Consolas-0-20").canDisplayUpTo(CHINESE));
	}

	@Test
	public void itIsStillTheSameFont() {
		Font font = Fonts.of("Consolas", Font.BOLD, 20), plain = new Font("Consolas", Font.BOLD, 20);
		assertEquals(plain.getName(), font.getName());
		assertEquals(plain.getStyle(), font.getStyle());
		assertEquals(plain.getSize(), font.getSize());
		assertEquals(new Canvas().getFontMetrics(plain).stringWidth("int i = 0;"), new Canvas().getFontMetrics(font).stringWidth("int i = 0;"));
		assertFalse("the look and feel must not replace it", font instanceof UIResource);
	}
}
