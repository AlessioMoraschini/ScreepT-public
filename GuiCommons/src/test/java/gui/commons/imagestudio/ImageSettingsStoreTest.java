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

import java.io.File;
import java.nio.file.Files;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ImageSettingsStoreTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	/** A crash while writing must not leave a cut preset: the new one takes the place of the old one when it is complete */
	@Test
	public void aPresetIsReplacedNotRewrittenInPlace() throws Exception {
		File preset = new File(tmp.getRoot(), "web.properties");
		ImageSettings settings = new ImageSettings();
		settings.brightness = 10;
		ImageSettingsStore.write(preset, settings);
		byte[] old = Files.readAllBytes(preset.toPath());
		File sameFile = new File(tmp.getRoot(), "link");
		Files.createLink(sameFile.toPath(), preset.toPath());

		settings.brightness = 20;
		ImageSettingsStore.write(preset, settings);

		assertArrayEquals("the old file was not touched", old, Files.readAllBytes(sameFile.toPath()));
		ImageSettings read = new ImageSettings();
		ImageSettingsStore.load(preset, read, false);
		assertEquals(20, read.brightness);
		assertEquals("nothing left beside", 2, tmp.getRoot().list().length);
	}

	@Test(expected = java.io.IOException.class)
	public void aBrokenPresetIsToldLikeTheOthers() throws Exception {
		File preset = new File(tmp.getRoot(), "broken.properties");
		Files.write(preset.toPath(), "format=jpg\nwatermark=\\u12".getBytes("UTF-8"));
		ImageSettingsStore.load(preset, new ImageSettings(), false);
	}

	/** The size shown for a picture turned on its side was the one of the picture as it was */
	@Test
	public void theSizeShownFollowsTheRotation() throws Exception {
		String home = System.getProperty("user.home");
		System.setProperty("user.home", tmp.getRoot().getPath());
		try {
			javax.swing.SwingUtilities.invokeAndWait(() -> {
				ImageSettings settings = new ImageSettings();
				ImageSettingsPanel panel = new ImageSettingsPanel(settings, () -> { });
				settings.rotation = 90;
				settings.resizeMode = ImageSettings.ResizeMode.PERCENT;
				settings.percent = 50;
				panel.setBaseSize(400, 200);
				java.awt.image.BufferedImage result = ImageEdit.apply(new java.awt.image.BufferedImage(400, 200, java.awt.image.BufferedImage.TYPE_INT_RGB), settings);
				try {
					java.lang.reflect.Field label = ImageSettingsPanel.class.getDeclaredField("lblResizeResult");
					label.setAccessible(true);
					assertEquals("200 x 400  ->  " + result.getWidth() + " x " + result.getHeight() + " px", ((javax.swing.JLabel) label.get(panel)).getText());
				} catch (ReflectiveOperationException e) {
					throw new AssertionError(e);
				}
			});
		} finally {
			System.setProperty("user.home", home);
		}
	}
}
