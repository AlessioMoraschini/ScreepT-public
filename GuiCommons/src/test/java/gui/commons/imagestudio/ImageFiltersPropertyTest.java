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
package gui.commons.imagestudio;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

import org.junit.Test;

/** What every filter must respect on every kind of picture, whatever it draws */
public class ImageFiltersPropertyTest {

	private static final int[][] SIZES = { { 1, 1 }, { 1, 40 }, { 40, 1 }, { 2, 2 }, { 3, 3 }, { 4, 9 }, { 61, 47 } };

	private static BufferedImage filled(BufferedImage image, boolean opaque) {
		Random random = new Random(7);
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				int alpha = opaque ? 255 : new int[] { 0, 90, 255 }[(x / 3 + y / 3) % 3];
				image.setRGB(x, y, alpha << 24 | random.nextInt(0x1000000));
			}
		}
		return image;
	}

	private static IndexColorModel palette() {
		byte[] r = new byte[16], g = new byte[16], b = new byte[16];
		for (int i = 0; i < 16; i++) {
			r[i] = (byte) (i * 16);
			g[i] = (byte) (255 - i * 16);
			b[i] = (byte) (i * 7);
		}
		return new IndexColorModel(4, 16, r, g, b, 3);
	}

	private static Map<String, BufferedImage> pictures(int w, int h) {
		Map<String, BufferedImage> all = new LinkedHashMap<>();
		all.put("rgb", filled(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), true));
		all.put("bgr", filled(new BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR), true));
		all.put("gray", filled(new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY), true));
		all.put("gray 16 bit", filled(new BufferedImage(w, h, BufferedImage.TYPE_USHORT_GRAY), true));
		all.put("black and white", filled(new BufferedImage(w, h, BufferedImage.TYPE_BYTE_BINARY), true));
		all.put("indexed", filled(new BufferedImage(w, h, BufferedImage.TYPE_BYTE_BINARY, palette()), false));
		all.put("argb", filled(new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB), false));
		all.put("premultiplied", filled(new BufferedImage(w, h, BufferedImage.TYPE_4BYTE_ABGR_PRE), false));
		all.put("invisible", new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB));
		return all;
	}

	/** Drawn, as the studio does: getRGB takes the gray values as linear light */
	private static int[] argb(BufferedImage picture) {
		BufferedImage image = ImageEdit.argb(picture);
		int[] pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
		for (int i = 0; i < pixels.length; i++) {
			pixels[i] = pixels[i] >>> 24 == 0 ? 0 : pixels[i]; // the color of what is not seen does not matter
		}
		return pixels;
	}

	@Test
	public void everyFilterKeepsTheSizeAndTheTransparency() {
		for (int[] size : SIZES) {
			for (Map.Entry<String, BufferedImage> picture : pictures(size[0], size[1]).entrySet()) {
				int[] before = argb(picture.getValue());
				boolean opaque = true, invisible = true;
				for (int p : before) {
					opaque &= p >>> 24 == 255;
					invisible &= p >>> 24 == 0;
				}
				for (ImageEdit.Filter filter : ImageEdit.Filter.values()) {
					String where = filter + " on " + picture.getKey() + " " + size[0] + "x" + size[1];
					BufferedImage result = ImageEdit.filter(picture.getValue(), filter);
					assertEquals(where, size[0], result.getWidth());
					assertEquals(where, size[1], result.getHeight());
					for (int p : argb(result)) {
						assertTrue(where + " became transparent", !opaque || p >>> 24 == 255);
						assertTrue(where + " became visible", !invisible || p >>> 24 == 0);
					}
					assertArrayEquals(where + " changed the original", before, argb(picture.getValue()));
				}
			}
		}
	}

	@Test
	public void atStrengthZeroAndWithNeutralSettingsNothingChanges() {
		for (Map.Entry<String, BufferedImage> picture : pictures(23, 17).entrySet()) {
			int[] before = argb(picture.getValue());
			assertArrayEquals(picture.getKey(), before, argb(ImageEdit.apply(picture.getValue(), new ImageSettings())));
			assertArrayEquals(picture.getKey() + " adjusted", before, argb(ImageEdit.adjust(picture.getValue(), new ImageSettings())));
			for (ImageEdit.Filter filter : ImageEdit.Filter.values()) {
				ImageSettings settings = new ImageSettings();
				settings.filters.add(filter);
				settings.filterStrength = 0;
				assertArrayEquals(filter + " on " + picture.getKey(), before, argb(ImageEdit.apply(picture.getValue(), settings)));
			}
		}
	}

	/** A white logo on nothing: what cannot be seen is black inside the file, and must not darken the edges */
	@Test
	public void invisiblePixelsDoNotDarkenTheVisibleOnes() {
		BufferedImage logo = new BufferedImage(60, 60, BufferedImage.TYPE_INT_ARGB);
		for (int y = 20; y < 40; y++) {
			for (int x = 20; x < 40; x++) {
				logo.setRGB(x, y, 0xffffffff);
			}
		}
		for (ImageEdit.Filter filter : new ImageEdit.Filter[] { ImageEdit.Filter.BLUR, ImageEdit.Filter.BLUR_STRONG, ImageEdit.Filter.PIXELATE,
				ImageEdit.Filter.SOFT_FOCUS, ImageEdit.Filter.GLOW }) {
			for (int p : argb(ImageEdit.filter(logo, filter))) {
				assertTrue(filter + " " + Integer.toHexString(p), p >>> 24 == 0 || (p & 0xff) >= 253);
			}
		}
		ImageSettings blur = new ImageSettings();
		blur.blur = 5;
		for (int p : argb(ImageEdit.apply(logo, blur))) {
			assertTrue("blur " + Integer.toHexString(p), p >>> 24 == 0 || (p & 0xff) >= 253);
		}
	}

	@Test
	public void theAutomaticContrastLooksOnlyAtWhatIsVisible() {
		BufferedImage pale = new BufferedImage(60, 60, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 60; y++) {
			for (int x = 0; x < 30; x++) {
				pale.setRGB(x, y, 0xff000000 | (100 + x) * 0x10101);
			}
		}
		BufferedImage result = ImageEdit.filter(pale, ImageEdit.Filter.AUTO_CONTRAST);
		assertTrue((result.getRGB(0, 5) & 0xff) < 10);
		assertTrue((result.getRGB(29, 5) & 0xff) > 245);
	}

	/** A white shape on nothing stays white to its edge: the black of the transparent pixels was mixed in */
	@Test
	public void theFiltersThatMoveThePixelsMakeNoDarkEdge() {
		BufferedImage shape = new BufferedImage(60, 60, BufferedImage.TYPE_INT_ARGB);
		for (int i = 0; i < 30 * 30; i++) {
			shape.setRGB(15 + i % 30, 15 + i / 30, 0xffffffff);
		}
		for (ImageEdit.Filter filter : new ImageEdit.Filter[] { ImageEdit.Filter.SWIRL, ImageEdit.Filter.RIPPLE, ImageEdit.Filter.BULGE, ImageEdit.Filter.MELT, ImageEdit.Filter.KALEIDOSCOPE }) {
			BufferedImage result = ImageEdit.filter(shape, filter);
			for (int i = 0; i < 3600; i++) {
				int rgb = result.getRGB(i % 60, i / 60);
				assertTrue(filter + " " + Integer.toHexString(rgb), (rgb >>> 24) < 8 || (rgb >> 8 & 0xff) > 250);
			}
		}
	}
}
