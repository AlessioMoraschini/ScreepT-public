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
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;

import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import javax.swing.JButton;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import various.common.light.gui.LightLicenseViewer.UserLicenseChoice;
import various.common.light.i18n.I18n;

/** The window is modal: it comes back from getInstance when a button has closed it */
public class LightLicenseViewerTest {

	@Rule
	public TemporaryFolder folder = new TemporaryFolder();

	private final boolean mandatory = LightLicenseViewer.mandatoryChoice;

	@Before
	public void needsAScreen() {
		Assume.assumeFalse(GraphicsEnvironment.isHeadless());
		LightLicenseViewer.instance = null;
	}

	@After
	public void restore() {
		LightLicenseViewer.mandatoryChoice = mandatory;
		LightLicenseViewer.instance = null;
	}

	@Test(timeout = 30000)
	public void theNextLicenseIsShownAfterAnAcceptedOne() throws Exception {
		LightLicenseViewer.mandatoryChoice = true;
		LightLicenseViewer first = openAndPress("old", "Accept");
		assertEquals(UserLicenseChoice.ACCEPTED, first.userChoice);
		assertNull(LightLicenseViewer.instance);
		LightLicenseViewer second = openAndPress("new", "Accept");
		assertNotSame("the answer given to the old license", first, second);
		assertEquals(UserLicenseChoice.ACCEPTED, second.userChoice);
	}

	@Test(timeout = 30000)
	public void itOpensAgainAfterTheCloseButton() throws Exception {
		LightLicenseViewer.mandatoryChoice = false;
		LightLicenseViewer first = openAndPress("text", I18n.t("common.close"));
		assertNotSame(first, openAndPress("text", I18n.t("common.close")));
	}

	private LightLicenseViewer openAndPress(String text, String button) throws Exception {
		File license = folder.newFile();
		Files.write(license.toPath(), ("<html><body>" + text + "</body></html>").getBytes(StandardCharsets.UTF_8));
		LightLicenseViewer[] shown = new LightLicenseViewer[1];
		SwingUtilities.invokeAndWait(() -> {
			Timer press = new Timer(50, null);
			press.addActionListener(e -> {
				LightLicenseViewer open = LightLicenseViewer.instance;
				if (open != null && open.isShowing()) {
					press.stop();
					find(open, button).doClick(0);
				}
			});
			press.start();
			shown[0] = LightLicenseViewer.getInstance(license, "header", "title", true, false, false, false);
			press.stop();
		});
		return shown[0];
	}

	private static JButton find(Container parent, String text) {
		for (Component c : parent.getComponents()) {
			if (c instanceof JButton && (text.equals(((JButton) c).getText()) || I18n.tr(text).equals(((JButton) c).getText()))) {
				return (JButton) c;
			}
			JButton inside = c instanceof Container ? find((Container) c, text) : null;
			if (inside != null) {
				return inside;
			}
		}
		return null;
	}
}
