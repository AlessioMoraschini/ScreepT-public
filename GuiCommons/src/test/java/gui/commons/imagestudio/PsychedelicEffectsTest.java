/*
 * =============================================================================
 *
 *   Copyright (c) 2019, AM-Design-Development (Alessio Moraschini)
 *
 * =============================================================================
 */
package gui.commons.imagestudio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Properties;
import java.util.Random;

import org.junit.Test;

public class PsychedelicEffectsTest {

	private static BufferedImage noise(int w, int h) {
		BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Random random = new Random(7);
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				image.setRGB(x, y, 0xFF000000 | random.nextInt(0x1000000));
			}
		}
		return image;
	}

	private static int[] pixels(BufferedImage image) {
		return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
	}

	@Test
	public void offByDefaultAndWithoutStrength() {
		ImageSettings settings = new ImageSettings();
		assertFalse(settings.hasPsychedelia());
		settings.psyMode = ImageSettings.PsyMode.VORTEX;
		assertTrue(settings.hasPsychedelia());
		assertFalse(settings.isIdentity());
		settings.psyAmount = 0;
		assertFalse(settings.hasPsychedelia());
	}

	@Test
	public void everyShapeKeepsSizeAndOpacity() {
		for (ImageSettings.PsyMode mode : ImageSettings.PsyMode.values()) {
			for (int[] size : new int[][] { { 1, 1 }, { 3, 5 }, { 64, 40 } }) {
				ImageSettings settings = new ImageSettings();
				settings.psyMode = mode;
				settings.psyTwist = 30;
				settings.psyCurve = -40;
				settings.psyWave = 50;
				settings.psySplit = 20;
				settings.psyColor = 60;
				settings.psyZoom = 40;
				BufferedImage out = PsychedelicEffects.apply(noise(size[0], size[1]), settings);
				assertEquals(size[0], out.getWidth());
				assertEquals(size[1], out.getHeight());
				for (int pixel : pixels(out)) {
					assertEquals(mode.name(), 0xFF, pixel >>> 24);
				}
			}
		}
	}

	@Test
	public void kaleidoscopeIsMirrored() {
		ImageSettings settings = new ImageSettings();
		settings.psyMode = ImageSettings.PsyMode.KALEIDOSCOPE;
		settings.psySegments = 4;
		BufferedImage out = PsychedelicEffects.apply(noise(81, 81), settings);
		for (int[] p : new int[][] { { 60, 50 }, { 75, 44 }, { 52, 70 } }) {
			assertClose(out.getRGB(p[0], p[1]), out.getRGB(80 - p[0], p[1]));
			assertClose(out.getRGB(p[0], p[1]), out.getRGB(p[0], 80 - p[1]));
		}
	}

	private static void assertClose(int a, int b) {
		for (int shift = 0; shift < 24; shift += 8) {
			assertTrue(Math.abs(((a >> shift) & 0xff) - ((b >> shift) & 0xff)) <= 3);
		}
	}

	@Test
	public void changesThePictureAndTheResetBringsItBack() {
		BufferedImage source = noise(50, 30);
		ImageSettings settings = new ImageSettings();
		settings.psyMode = ImageSettings.PsyMode.LIQUID;
		assertNotEquals(Arrays.hashCode(pixels(source)), Arrays.hashCode(pixels(ImageEdit.apply(source, settings))));
		settings.resetPsychedelia();
		assertTrue(Arrays.equals(pixels(source), pixels(ImageEdit.apply(source, settings))));
	}

	@Test
	public void savedAndCopiedWithTheOtherSettings() {
		ImageSettings settings = new ImageSettings();
		settings.psyMode = ImageSettings.PsyMode.FRACTAL;
		settings.psyAmount = 70;
		settings.psyDistortion = 35;
		settings.psySegments = 9;
		settings.psyTwist = -12;
		settings.psyCurve = 34;
		settings.psyWave = 56;
		settings.psyFrequency = 21;
		settings.psyZoom = 150;
		settings.psyPhase = 200;
		settings.psyColor = 44;
		settings.psySplit = 11;
		settings.psyX = -20;
		settings.psyY = 15;
		Properties saved = ImageSettingsStore.toProperties(settings);
		ImageSettings loaded = new ImageSettings();
		// by name: a field forgotten by both save and load would still compare equal
		assertEquals("FRACTAL", saved.getProperty("psyMode"));
		assertEquals("-20", saved.getProperty("psyX"));
		assertEquals("15", saved.getProperty("psyY"));
		assertEquals("11", saved.getProperty("psySplit"));
		assertEquals("35", saved.getProperty("psyDistortion"));
		ImageSettingsStore.read(saved, loaded, false);
		assertEquals(saved, ImageSettingsStore.toProperties(loaded));
		assertEquals(saved, ImageSettingsStore.toProperties(settings.copy()));
	}

	@Test
	public void distortionScalesEveryWarpFromItsMaximum() {
		BufferedImage source = noise(50, 30);
		ImageSettings settings = new ImageSettings();
		settings.psyMode = ImageSettings.PsyMode.VORTEX;
		settings.psyCurve = 40;
		settings.psyTwist = 30;
		settings.psyWave = 40;
		settings.psyZoom = 150;
		settings.psySplit = 10;
		int[] full = pixels(ImageEdit.apply(source, settings));
		settings.psyDistortion = 50;
		int[] half = pixels(ImageEdit.apply(source, settings));
		settings.psyDistortion = 0;
		int[] none = pixels(ImageEdit.apply(source, settings));
		assertFalse(Arrays.equals(full, half));
		assertFalse(Arrays.equals(half, none));
		// nothing is left of the warp: the picture is the one that came in (sampling may differ by a level)
		int[] plain = pixels(source);
		for (int i = 0; i < plain.length; i++) {
			for (int shift = 0; shift <= 16; shift += 8) {
				assertTrue(Math.abs(((plain[i] >> shift) & 0xff) - ((none[i] >> shift) & 0xff)) <= 2);
			}
		}
	}
}
