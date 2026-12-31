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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.BorderLayout;
import java.awt.GraphicsEnvironment;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

import org.junit.Assume;
import org.junit.Test;

public class DialogFitTest {

	private JFrame frame;

	/** The texts are translated while the window opens: no scroll bars for some pixels more */
	@Test
	public void aTextThatGetsLongerWhileOpeningStillFits() throws Exception {
		Assume.assumeFalse(GraphicsEnvironment.isHeadless());
		JLabel label = new JLabel("Short");
		try {
			SwingUtilities.invokeAndWait(() -> {
				frame = new JFrame();
				JPanel panel = new JPanel(new BorderLayout());
				panel.add(label);
				frame.setContentPane(panel);
				frame.addWindowListener(new WindowAdapter() {
					@Override
					public void windowOpened(WindowEvent e) {
						label.setText("<html>A text much longer than before, that needs a wider window and also<br>one more<br>line<br>or<br>two</html>");
					}
				});
				DialogFit.apply(frame, null, 0, 0);
				frame.setVisible(true);
			});
			for (int i = 0; i < 40 && !fits(); i++) {
				Thread.sleep(50);
			}
			assertTrue("scroll bars are not needed", fits());
			JScrollPane scroll = (JScrollPane) frame.getContentPane();
			assertEquals(false, scroll.getVerticalScrollBar().isVisible());
		} finally {
			SwingUtilities.invokeAndWait(() -> frame.dispose());
		}
	}

	private boolean fits() throws Exception {
		boolean[] result = new boolean[1];
		SwingUtilities.invokeAndWait(() -> {
			JScrollPane scroll = (JScrollPane) frame.getContentPane();
			result[0] = scroll.getViewport().getExtentSize().height >= scroll.getViewport().getView().getPreferredSize().height
					&& scroll.getViewport().getExtentSize().width >= scroll.getViewport().getView().getPreferredSize().width;
		});
		return result[0];
	}
}
