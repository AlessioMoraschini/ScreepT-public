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
package various.common.light.gui;

import javax.swing.JLabel;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.StyleSheet;

/**
 * HTML editor kit with a style sheet of its own. {@link HTMLEditorKit#setStyleSheet} does not set the style of one kit: it
 * replaces the default of the whole application, HTML labels included (a dark "body" rule then paints behind their text).
 */
public class IsolatedHtmlKit extends HTMLEditorKit {
	private static final long serialVersionUID = 1L;

	private final StyleSheet own = new StyleSheet();

	public IsolatedHtmlKit() {
		own.addStyleSheet(super.getStyleSheet());
	}

	@Override
	public StyleSheet getStyleSheet() {
		return own;
	}

	/**
	 * Swing copies the default style for its HTML labels once, at the first one: done at start, before any viewer (plugins
	 * included) can change that default.
	 */
	public static void primeSwingLabels() {
		BasicHTML.createHTMLView(new JLabel(), "<html></html>");
	}
}
