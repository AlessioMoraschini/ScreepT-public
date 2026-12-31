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

import java.awt.Font;

import javax.swing.text.StyleContext;

/** Fonts that show every text the system can show: Consolas or Segoe UI alone have no Chinese, no Japanese, only empty boxes */
public final class Fonts {

	/** Not the shared one of Swing: that is for the event thread only */
	private static final StyleContext CONTEXT = new StyleContext();

	private Fonts() {
	}

	/** Same font and same measures; the characters it does not have are taken from the other fonts of the system. Sizes and styles derived from it too */
	public static Font of(String family, int style, int size) {
		synchronized (CONTEXT) {
			Font font = CONTEXT.getFont(family, style, size);
			// a plain Font: one of the look and feel would be replaced at the next change of theme
			return font.deriveFont((float) size);
		}
	}
}
