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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import javax.swing.text.html.CSS;
import javax.swing.text.html.HTMLEditorKit;

import org.junit.Test;

public class IsolatedHtmlKitTest {

	private static String bodyBackground(HTMLEditorKit kit) {
		return String.valueOf(kit.getStyleSheet().getRule("body").getAttribute(CSS.Attribute.BACKGROUND_COLOR));
	}

	@Test
	public void itsRulesStayOutOfTheDefaultStyleOfTheApplication() {
		String before = bodyBackground(new HTMLEditorKit());
		IsolatedHtmlKit kit = new IsolatedHtmlKit();

		kit.getStyleSheet().addRule("body {background-color:#010203;}");

		assertNotNull(kit.getStyleSheet().getRule("body"));
		assertEquals("#010203", bodyBackground(kit));
		assertEquals(before, bodyBackground(new HTMLEditorKit()));
	}
}
