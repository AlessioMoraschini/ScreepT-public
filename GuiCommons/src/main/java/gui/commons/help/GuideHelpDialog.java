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
import java.awt.Rectangle;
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
	private String anchor;

	GuideHelpDialog(Window owner, Consumer<String> fullGuide, Runnable onClosed) {
		super(owner, I18n.t("help.title"), Dialog.ModalityType.MODELESS);

		JButton full = ToolStyle.button(I18n.t("help.full_guide"), null, null);
		JButton close = ToolStyle.button(I18n.t("common.close"), null, null);
		full.setVisible(fullGuide != null);
		full.addActionListener(e -> fullGuide.accept(anchor));
		close.addActionListener(e -> dispose()); // closed by user

		JPanel buttons = new JPanel(new MigLayout("insets 6 10 8 10, hidemode 3", "[]push[]", ""));
		buttons.add(full);
		buttons.add(close);
		add(viewer, BorderLayout.CENTER);
		add(buttons, BorderLayout.SOUTH);
		ToolStyle.bindKey(this, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "closeHelp", this::dispose);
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
		setSize(new Dimension(Math.min(820, screen.width - 80), Math.min(660, screen.height - 100)));
		setLocationRelativeTo(owner);
	}

	void showSection(String id, File[] guides) {
		anchor = id;
		viewer.loadSection(id, guides);
	}
}
