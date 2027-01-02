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
package gui.commons.panel.options;

import various.common.light.i18n.I18n;
import gui.commons.guistyle.scale.UiScaleManager;
import gui.commons.help.GuideHelp;
import various.common.light.gui.ShortcutKeys;
import java.awt.Font;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowEvent;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.RootPaneContainer;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import net.miginfocom.swing.MigLayout;

/**
 * Header of an options window: title on the left, search field on the right filtering an {@link OptionsPanel}.
 * Ctrl+F focuses the search; ESC in the search clears it first, then closes the window as its X button.
 */
public class OptionsHeader extends JPanel {

	private static final long serialVersionUID = -2286401436357436124L;

	private static final float TITLE_FONT_DELTA = 10f;

	private final JTextField searchField = new JTextField();

	/** Adds the "?" that opens the section of the guide about this window */
	public OptionsHeader withHelp(String guideAnchor) {
		add(GuideHelp.button(guideAnchor));
		return this;
	}

	public <W extends Window & RootPaneContainer> OptionsHeader(String title, OptionsPanel optionsPanel, W window) {

		super(new MigLayout("insets 14 18 10 18", "[]push[][]"));

		Font base = UiScaleManager.derived(UIManager.getFont("Label.font"));
		JLabel titleLabel = new JLabel(I18n.tr(title));
		titleLabel.setFont(base.deriveFont(Font.BOLD, base.getSize2D() + TITLE_FONT_DELTA));

		searchField.setFont(base.deriveFont(base.getSize2D() + OptionSection.OPTION_FONT_DELTA));
		searchField.putClientProperty("JTextField.placeholderText", I18n.t("gui.search_options_ctrl_f"));
		searchField.putClientProperty("JTextField.showClearButton", Boolean.TRUE);
		searchField.setToolTipText("Filters the shown options only: saving always saves all of them");
		searchField.getDocument().addDocumentListener(new DocumentListener() {
			@Override
			public void insertUpdate(DocumentEvent e) {
				optionsPanel.filter(searchField.getText());
			}
			@Override
			public void removeUpdate(DocumentEvent e) {
				optionsPanel.filter(searchField.getText());
			}
			@Override
			public void changedUpdate(DocumentEvent e) {
				optionsPanel.filter(searchField.getText());
			}
		});

		searchField.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "clearSearchOrClose");
		searchField.getActionMap().put("clearSearchOrClose", new AbstractAction() {
			private static final long serialVersionUID = 1L;
			@Override
			public void actionPerformed(ActionEvent e) {
				if (searchField.getText().isEmpty()) {
					window.dispatchEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSING));
				} else {
					searchField.setText("");
				}
			}
		});
		window.getRootPane().registerKeyboardAction(e -> searchField.requestFocusInWindow(),
				KeyStroke.getKeyStroke(KeyEvent.VK_F, ShortcutKeys.MENU_DOWN_MASK), JComponent.WHEN_IN_FOCUSED_WINDOW);

		add(titleLabel);
		add(searchField, "w 300!");
	}
}
