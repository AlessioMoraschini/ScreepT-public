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
package various.common.light.sounds;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;

import org.junit.Test;

public class StartupJingleTest {

	private static int sample(byte[] pcm, int i) {
		return (short) ((pcm[2 * i] & 0xFF) | (pcm[2 * i + 1] << 8));
	}

	@Test
	public void everyThemeLastsFourSecondsIsLoudNeverClipsAndFadesToSilence() {
		for (long seed = 0; seed < 8; seed++) {
			byte[] pcm = StartupJingle.render(1f, seed * 7919);
			assertEquals((int) (StartupJingle.SAMPLE_RATE * 4) * 2, pcm.length);
			int n = pcm.length / 2;
			assertEquals(0, sample(pcm, n - 1));
			assertEquals(0, sample(pcm, 0));
			int peak = 0;
			for (int i = 0; i < n; i++) {
				peak = Math.max(peak, Math.abs(sample(pcm, i)));
			}
			assertTrue("seed " + seed + " peak " + peak, peak > 20_000 && peak <= (int) (0.9 * Short.MAX_VALUE) + 1);
		}
	}

	@Test
	public void aNewThemeAtEveryStartTheSameForTheSameSeed() {
		assertArrayEquals(StartupJingle.render(0.5f, 42), StartupJingle.render(0.5f, 42));
		java.util.Set<String> themes = new java.util.HashSet<String>();
		for (long seed = 1; seed <= 5; seed++) {
			themes.add(java.util.Arrays.toString(java.util.Arrays.copyOf(StartupJingle.render(1f, seed), 40000)));
		}
		assertEquals("five starts, five themes", 5, themes.size());
		assertFalse(java.util.Arrays.equals(StartupJingle.render(1f), StartupJingle.render(1f)));
	}

	@Test
	public void volumeScales() {
		byte[] half = StartupJingle.render(0.5f, 3);
		byte[] full = StartupJingle.render(1f, 3);
		int i = (int) (StartupJingle.SAMPLE_RATE * 3.1);
		assertEquals(sample(full, i) / 2.0, sample(half, i), 1.0);
		for (byte b : StartupJingle.render(0f, 3)) {
			assertEquals(0, b);
		}
		StartupJingle.play(0f); // silent: no thread, no line
	}

	@Test
	public void missingEffectsAndNoPathStaySilent() {
		SoundsManager.playSound(null, 0.5f);
		SoundsManager.playSound(new File("no/such/sound.wav").getPath(), null);
		SoundsManager manager = new SoundsManager();
		manager.loop("no/such/theme.wav", null);
		manager.pause();
		manager.resumeLoop();
		manager.applyVolume();
		manager.stop();
		assertEquals(null, manager.clip);
		assertEquals(1f, SoundsManager.adaptVolume(2f), 0f);
		assertEquals(0f, SoundsManager.adaptVolume(-1f), 0f);
	}
}
