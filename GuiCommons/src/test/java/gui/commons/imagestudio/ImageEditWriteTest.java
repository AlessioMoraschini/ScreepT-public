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
package gui.commons.imagestudio;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.awt.Color;
import java.awt.Transparency;
import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.ColorModel;
import java.awt.image.ComponentColorModel;
import java.awt.image.DataBuffer;
import java.awt.image.WritableRaster;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Random;

import javax.imageio.ImageIO;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Saving over an image: nothing of the old picture stays in the file, and a failure leaves the old file whole */
public class ImageEditWriteTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private static BufferedImage noise(int size) {
		BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
		Random random = new Random(7);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				image.setRGB(x, y, random.nextInt());
			}
		}
		return image;
	}

	@Test
	public void aSmallerImageLeavesNothingOfTheOldOne() throws Exception {
		ImageSettings settings = new ImageSettings();
		settings.format = "png";
		File target = new File(tmp.getRoot(), "photo.png");
		ImageEdit.write(noise(300), target, settings);
		File clean = new File(tmp.getRoot(), "clean.png");
		ImageEdit.write(noise(20), clean, settings);
		assertTrue(target.length() > clean.length());
		ImageEdit.write(noise(20), target, settings);
		assertArrayEquals(Files.readAllBytes(clean.toPath()), Files.readAllBytes(target.toPath()));
		assertEquals("no temporary file left", 2, tmp.getRoot().list().length);
	}

	@Test
	public void grayWithTransparencyIsNotReadLighter() throws Exception {
		for (int bits : new int[] {8, 16}) {
			int dataType = bits == 8 ? DataBuffer.TYPE_BYTE : DataBuffer.TYPE_USHORT;
			ColorModel colors = new ComponentColorModel(ColorSpace.getInstance(ColorSpace.CS_GRAY), true, false, Transparency.TRANSLUCENT, dataType);
			WritableRaster raster = colors.createCompatibleWritableRaster(4, 3);
			raster.setPixel(1, 2, bits == 8 ? new int[] {100, 200} : new int[] {100 * 257, 200 * 257});
			File file = new File(tmp.getRoot(), "gray" + bits + ".png");
			ImageIO.write(new BufferedImage(colors, raster, false, null), "png", file);
			BufferedImage read = ImageEdit.read(file);
			assertEquals(new Color(100, 100, 100, 200), new Color(read.getRGB(1, 2), true));
			assertEquals(0, read.getRGB(0, 0) >>> 24);
		}
	}

	@Test
	public void aFailureKeepsTheOldFile() throws Exception {
		ImageSettings settings = new ImageSettings();
		settings.format = "png";
		File target = new File(tmp.getRoot(), "photo.png");
		ImageEdit.write(noise(30), target, settings);
		byte[] before = Files.readAllBytes(target.toPath());
		settings.format = "nothing";
		try {
			ImageEdit.write(noise(10), target, settings);
			fail("no writer for this format");
		} catch (IOException expected) {
			assertArrayEquals(before, Files.readAllBytes(target.toPath()));
		}
	}
}
