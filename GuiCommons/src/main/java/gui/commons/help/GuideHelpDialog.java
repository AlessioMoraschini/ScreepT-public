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
package gui.commons.help;

import java.awt.BorderLayout;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.KeyStroke;

import gui.commons.frameutils.frame.arch.ToolStyle;
import gui.commons.frameutils.html.HtmlViewerPanel;
import net.miginfocom.swing.MigLayout;
import various.common.light.i18n.I18n;

/** The window of {@link GuideHelp}: one section of the guide, and the way to the whole of it */
public class GuideHelpDialog extends JDialog {
	private static final long serialVersionUID = 1L;

	private final HtmlViewerPanel viewer = new HtmlViewerPanel(true);
	private final JButton maximize = ToolStyle.button("", null, null);
	private String anchor;
	/** Where the window was before it was maximized; null while it is not */
	private Rectangle normalBounds;

	GuideHelpDialog(Window owner, Consumer<String> fullGuide, Runnable onClosed) {
		super(owner, I18n.t("help.title"), Dialog.ModalityType.MODELESS);

		JButton full = ToolStyle.button(I18n.t("help.full_guide"), null, null);
		JButton close = ToolStyle.button(I18n.t("common.close"), null, null);
		full.setVisible(fullGuide != null);
		full.addActionListener(e -> fullGuide.accept(anchor));
		close.addActionListener(e -> dispose()); // closed by user
		maximize.setName("maximize");
		maximize.addActionListener(e -> toggleMaximized());
		describeMaximize();

		JPanel buttons = new JPanel(new MigLayout("insets 6 10 8 10, hidemode 3", "[][]push[]", ""));
		buttons.add(full);
		buttons.add(maximize, full.isVisible() ? "" : "span 2");
		buttons.add(close);
		add(viewer, BorderLayout.CENTER);
		add(buttons, BorderLayout.SOUTH);
		ToolStyle.bindKey(this, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "closeHelp", this::dispose);
		ToolStyle.bindKey(this, KeyStroke.getKeyStroke(KeyEvent.VK_F11, 0), "maximizeHelp", this::toggleMaximized);
		viewer.setOnEscape(this::dispose); // closed by user
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosed(WindowEvent e) {
				onClosed.run();
			}
		});

		// not pack(): the page is laid out later and has no useful preferred size
		Rectangle screen = (owner != null ? owner.getGraphicsConfiguration() : getGraphicsConfiguration()).getBounds();
		setSize(new Dimension(Math.min(1060, screen.width - 80), Math.min(800, screen.height - 100)));
		setLocationRelativeTo(owner);
	}

	/** A dialog has no maximize button of its own; it stays a dialog because it must work over a modal one too */
	private void toggleMaximized() {
		if (normalBounds == null) {
			normalBounds = getBounds();
			Rectangle screen = getGraphicsConfiguration().getBounds();
			Insets taskBar = Toolkit.getDefaultToolkit().getScreenInsets(getGraphicsConfiguration());
			setBounds(screen.x + taskBar.left, screen.y + taskBar.top, screen.width - taskBar.left - taskBar.right,
					screen.height - taskBar.top - taskBar.bottom);
		} else {
			setBounds(normalBounds);
			normalBounds = null;
		}
		describeMaximize();
	}

	private void describeMaximize() {
		maximize.setText(I18n.t(normalBounds == null ? "help.maximize" : "help.restore"));
		maximize.setToolTipText("F11");
	}

	void showSection(String id, File[] guides) {
		anchor = id;
		viewer.loadSection(id, guides);
	}
}
