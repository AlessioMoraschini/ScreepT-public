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
package gui.commons.guistyle.scale;

import static org.junit.Assert.assertEquals;

import java.awt.Font;
import java.awt.GraphicsEnvironment;

import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.junit.Assume;
import org.junit.Test;

import com.formdev.flatlaf.FlatDarkLaf;

import gui.commons.frameutils.frame.arch.ToolStyle;
import initializer.configs.impl.om.GuiOption;

public class UiScaleZoomTest {

	private static GuiOption size(int percent) {
		GuiOption option = new GuiOption();
		option.setUiGeneralFontScale(percent);
		option.setUiMenuFontScale(percent);
		option.setUiToolbarFontScale(percent);
		option.setUiComponentScale(percent);
		return option;
	}

	/** The titles of the windows opened with a big interface were enlarged twice: 4 times at 200% */
	@Test
	public void aFontOfTheCommonStyleIsEnlargedOnce() throws Exception {
		Assume.assumeFalse(GraphicsEnvironment.isHeadless());
		LookAndFeel before = UIManager.getLookAndFeel();
		SwingUtilities.invokeAndWait(() -> FlatDarkLaf.setup());
		float[] normal = new float[3];
		SwingUtilities.invokeAndWait(() -> {
			Font[] fonts = fonts();
			for (int i = 0; i < fonts.length; i++) {
				normal[i] = fonts[i].getSize2D();
			}
		});
		JLabel[] labels = { new JLabel("title"), new JLabel("text"), new JLabel("code") };
		JFrame[] frame = new JFrame[1];
		try {
			SwingUtilities.invokeAndWait(() -> UiScaleManager.apply(size(200)));
			SwingUtilities.invokeAndWait(() -> {
				Font[] fonts = fonts();
				JPanel panel = new JPanel();
				for (int i = 0; i < labels.length; i++) {
					labels[i].setFont(fonts[i]);
					panel.add(labels[i]);
				}
				frame[0] = new JFrame("zoom");
				frame[0].add(panel);
				frame[0].pack();
				frame[0].setVisible(true);
			});
			SwingUtilities.invokeAndWait(() -> { });
			for (int i = 0; i < labels.length; i++) {
				// the difference from the size of the look and feel (title = + 8) is not zoomed: a little smaller than twice
				assertEquals(labels[i].getText(), normal[i] * 2, labels[i].getFont().getSize2D(), 9f);
			}
		} finally {
			SwingUtilities.invokeAndWait(() -> {
				if (frame[0] != null) {
					frame[0].dispose();
				}
				UiScaleManager.apply(size(100));
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				try {
					UIManager.setLookAndFeel(before);
				} catch (Exception e) {
					throw new IllegalStateException(e);
				}
			});
		}
	}

	private static Font[] fonts() {
		return new Font[] { ToolStyle.font(8f, Font.BOLD), ToolStyle.font(0f, Font.PLAIN), ToolStyle.mono(1f) };
	}
}
