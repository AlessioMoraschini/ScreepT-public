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

import java.awt.Component;
import java.awt.Cursor;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

import various.common.light.i18n.I18n;

/**
 * Contextual help: a "?" button (and F1) that shows only the section of the guide about the window it is in. The guide belongs
 * to the application, which says where it is with {@link #init}; until then the button does nothing.
 */
public final class GuideHelp {

	private static Supplier<File[]> guides;
	private static Consumer<String> fullGuide;
	/** One help window for each window that asked for it */
	private static final Map<Window, GuideHelpDialog> opened = new HashMap<>();

	private GuideHelp() {
	}

	/**
	 * @param guideFiles the files of the guide, the preferred one first: a section missing there is taken from the next
	 * @param fullGuideOpener shows the whole guide at an anchor
	 */
	public static void init(Supplier<File[]> guideFiles, Consumer<String> fullGuideOpener) {
		guides = guideFiles;
		fullGuide = fullGuideOpener;
	}

	/** The "?" button of a window; while it is showing, F1 anywhere in the window does the same */
	public static JButton button(String anchor) {
		JButton button = new JButton(new HelpIcon(20));
		button.setToolTipText(I18n.t("help.tooltip"));
		button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		button.setMargin(new Insets(1, 1, 1, 1));
		button.setContentAreaFilled(false);
		button.setBorderPainted(false);
		button.setFocusable(false);
		button.addActionListener(e -> open(button, anchor));
		button.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0), "guideHelp");
		button.getActionMap().put("guideHelp", new AbstractAction() {
			private static final long serialVersionUID = 1L;

			@Override
			public void actionPerformed(java.awt.event.ActionEvent e) {
				open(button, anchor);
			}
		});
		return button;
	}

	/** Shows the section of the guide in a window owned by the one of the component, so it works over a modal dialog too */
	public static void open(Component from, String anchor) {
		if (guides == null) {
			return;
		}
		Window owner = from == null || from instanceof Window ? (Window) from : SwingUtilities.getWindowAncestor(from);
		GuideHelpDialog dialog = opened.get(owner);
		if (dialog == null || !dialog.isDisplayable()) {
			dialog = new GuideHelpDialog(owner, fullGuide, () -> opened.remove(owner));
			opened.put(owner, dialog);
		}
		dialog.showSection(anchor, guides.get());
		dialog.setVisible(true);
		dialog.toFront();
	}
}
