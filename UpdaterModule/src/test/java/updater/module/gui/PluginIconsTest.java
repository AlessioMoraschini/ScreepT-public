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
package updater.module.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import javax.swing.Icon;
import javax.swing.JLabel;

import org.junit.Test;

/** Every icon is drawn (not empty), inside its square, in the requested color. */
public class PluginIconsTest {

	private static BufferedImage paint(Icon icon, java.awt.Component c) {
		BufferedImage img = new BufferedImage(48, 48, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		icon.paintIcon(c, g, 8, 8);
		g.dispose();
		return img;
	}

	private static int painted(BufferedImage img) {
		int n = 0;
		for (int y = 0; y < img.getHeight(); y++)
			for (int x = 0; x < img.getWidth(); x++)
				if ((img.getRGB(x, y) >>> 24) != 0)
					n++;
		return n;
	}

	@Test
	public void everyKindDrawsSomethingInsideItsSquare() {
		for (PluginIcons.Kind kind : PluginIcons.Kind.values()) {
			Icon icon = PluginIcons.of(kind, 16, Color.RED);
			assertEquals(16, icon.getIconWidth());
			assertEquals(16, icon.getIconHeight());

			BufferedImage img = paint(icon, new JLabel());
			assertTrue(kind + " is empty", painted(img) > 10);
			for (int y = 0; y < 48; y++)
				for (int x = 0; x < 48; x++)
					if ((x < 8 - 2 || x > 8 + 16 + 2 || y < 8 - 2 || y > 8 + 16 + 2) && (img.getRGB(x, y) >>> 24) != 0)
						throw new AssertionError(kind + " paints outside its square at " + x + "," + y);
		}
	}

	@Test
	public void withoutAFixedColorTheForegroundOfTheComponentIsUsed() {
		JLabel label = new JLabel();
		label.setForeground(new Color(10, 200, 30));
		BufferedImage img = paint(PluginIcons.of(PluginIcons.Kind.CHECK, 20), label);

		boolean green = false;
		for (int y = 0; y < 48 && !green; y++)
			for (int x = 0; x < 48; x++)
				if ((img.getRGB(x, y) >>> 24) > 200 && ((img.getRGB(x, y) >> 8) & 0xFF) > 150) {
					green = true;
					break;
				}
		assertTrue(green);
	}

	@Test
	public void avatarShowsTheInitialInAColorThatDependsOnTheName() {
		Icon a = PluginIcons.avatar("Markdown", 32);
		Icon b = PluginIcons.avatar("Tesseract", 32);
		assertEquals(32, a.getIconWidth());

		BufferedImage ia = paint(a, new JLabel());
		BufferedImage ib = paint(b, new JLabel());
		assertTrue(painted(ia) > 100);
		assertNotEquals(ia.getRGB(12, 12), ib.getRGB(12, 12));
		// empty or odd names must not break
		assertTrue(painted(paint(PluginIcons.avatar("", 32), new JLabel())) > 100);
		assertTrue(painted(paint(PluginIcons.avatar(null, 32), new JLabel())) > 100);
	}
}
