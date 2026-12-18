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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;

import org.junit.Test;

/** Shape and speed of the animations: the loop always closes and the graph and the frames agree */
public class AnimationStyleTest {

	private static BufferedImage picture() {
		BufferedImage image = new BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		g.setColor(Color.RED);
		g.fillRect(0, 0, 30, 40);
		g.setColor(Color.BLUE);
		g.fillRect(30, 0, 30, 20);
		g.dispose();
		return image;
	}

	private static int[] pixels(BufferedImage image) {
		return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
	}

	@Test
	public void everyShapeStartsAtZeroAndStaysInRange() {
		for (AnimationCurve curve : AnimationCurve.values()) {
			if (curve == AnimationCurve.CONSTANT) {
				continue; // only for what turns round
			}
			assertEquals(curve.name(), 0, curve.at(0), 1e-9);
			for (int i = 0; i <= 100; i++) {
				double k = curve.at(i / 100.0);
				assertTrue(curve.name() + " " + i, k >= -1e-9 && k <= 1 + 1e-9);
			}
			if (curve != AnimationCurve.SAWTOOTH) {
				assertEquals(curve.name() + " closes", 0, curve.at(1), 1e-9);
				assertEquals(curve.name() + " peaks", 1, curve.at(0.5), 1e-9);
			}
		}
	}

	@Test
	public void slowSectionsStretchTheLoopAndFastOnesRepeatInIt() {
		Map<Animation, AnimationStyle> styles = new EnumMap<Animation, AnimationStyle>(Animation.class);
		styles.put(Animation.EFFECTS, new AnimationStyle(AnimationCurve.COSINE, 0.25));
		styles.put(Animation.ADJUSTMENTS, new AnimationStyle(AnimationCurve.COSINE, 3));
		assertEquals(4, AnimationStyle.period(EnumSet.of(Animation.EFFECTS, Animation.ADJUSTMENTS), styles));
		assertEquals(1, AnimationStyle.period(EnumSet.of(Animation.ADJUSTMENTS), styles));
		// the slow one makes exactly one cycle in the stretched loop, the fast one twelve
		assertEquals(0.5, AnimationStyle.DEFAULT.phase(0.125, 4), 1e-9);
		assertEquals(0, styles.get(Animation.EFFECTS).phase(1, 4), 1e-9);
		assertEquals(0, styles.get(Animation.ADJUSTMENTS).phase(1, 4), 1e-9);
	}

	@Test
	public void theLoopClosesWhateverTheShapeAndSpeed() {
		ImageSettings settings = new ImageSettings();
		settings.brightness = 40;
		settings.vignette = 50;
		settings.psyMode = ImageSettings.PsyMode.VORTEX;
		BufferedImage source = picture();
		for (AnimationCurve curve : AnimationCurve.values()) {
			for (double speed : AnimationStyle.SPEEDS) {
				Map<Animation, AnimationStyle> styles = new EnumMap<Animation, AnimationStyle>(Animation.class);
				for (Animation animation : EnumSet.of(Animation.ADJUSTMENTS, Animation.EFFECTS, Animation.PSYCHEDELIA)) {
					styles.put(animation, new AnimationStyle(curve, speed));
				}
				AnimationRenderer renderer = new AnimationRenderer(source, settings,
						EnumSet.of(Animation.ADJUSTMENTS, Animation.EFFECTS, Animation.PSYCHEDELIA), 0, null, styles);
				// sawtooth does not return to zero by itself: the frame at 1 is the frame at 0 of the next loop
				assertArrayEquals(curve + " " + speed, pixels(renderer.frame(0)), pixels(renderer.frame(1)));
			}
		}
	}

	@Test
	public void aFasterSpeedRepeatsTheMovement() {
		ImageSettings settings = new ImageSettings();
		settings.brightness = 60;
		BufferedImage source = picture();
		Map<Animation, AnimationStyle> styles = new EnumMap<Animation, AnimationStyle>(Animation.class);
		styles.put(Animation.ADJUSTMENTS, new AnimationStyle(AnimationCurve.COSINE, 2));
		AnimationRenderer renderer = new AnimationRenderer(source, settings, EnumSet.of(Animation.ADJUSTMENTS), 0, null, styles);
		assertArrayEquals(pixels(renderer.frame(0.25)), pixels(renderer.frame(0.75)));
		assertFalse(java.util.Arrays.equals(pixels(renderer.frame(0.25)), pixels(renderer.frame(0.5))));
	}

	@Test
	public void theShapeChangesTheFrames() {
		ImageSettings settings = new ImageSettings();
		settings.brightness = 60;
		BufferedImage source = picture();
		Map<Animation, AnimationStyle> steps = new EnumMap<Animation, AnimationStyle>(Animation.class);
		steps.put(Animation.ADJUSTMENTS, new AnimationStyle(AnimationCurve.STEPS, 1));
		AnimationRenderer stepped = new AnimationRenderer(source, settings, EnumSet.of(Animation.ADJUSTMENTS), 0, null, steps);
		AnimationRenderer smooth = new AnimationRenderer(source, settings, EnumSet.of(Animation.ADJUSTMENTS), 0, null);
		assertArrayEquals(pixels(stepped.frame(0.5)), pixels(smooth.frame(0.5))); // same peak
		assertFalse(java.util.Arrays.equals(pixels(stepped.frame(0.3)), pixels(smooth.frame(0.3))));
	}

	@Test
	public void aTurnIsAlwaysOneFullTurnWhateverTheSpeedProfile() {
		for (AnimationCurve curve : AnimationCurve.values()) {
			assertEquals(curve.name(), 0, curve.progress(0), 1e-9);
			assertEquals(curve.name(), 1, curve.progress(1), 1e-9);
			double before = 0;
			for (int i = 1; i <= 50; i++) {
				double now = curve.progress(i / 50.0);
				assertTrue(curve.name() + " never goes back", now >= before - 1e-9);
				before = now;
			}
		}
		assertEquals(0.5, AnimationCurve.CONSTANT.progress(0.5), 1e-9);
		assertEquals(0.5, AnimationCurve.COSINE.progress(0.5), 1e-3); // slow-fast-slow is symmetric
	}
}
