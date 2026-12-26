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
package gui.commons.frameutils.frame.arch;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Color;

import org.junit.Test;

public class ToolStyleContrastTest {

	@Test
	public void secondaryTextIsReadableOnDarkAndLight() {
		Color dark = new Color(43, 45, 48), light = new Color(242, 242, 242);
		assertTrue(ToolStyle.contrast(ToolStyle.readable(new Color(110, 112, 117), new Color(220, 220, 220), dark), dark) >= ToolStyle.MIN_CONTRAST);
		assertTrue(ToolStyle.contrast(ToolStyle.readable(new Color(160, 160, 160), Color.BLACK, light), light) >= ToolStyle.MIN_CONTRAST);
	}

	@Test
	public void aReadableColorIsNotTouched() {
		assertEquals(Color.LIGHT_GRAY, ToolStyle.readable(Color.LIGHT_GRAY, Color.WHITE, Color.BLACK));
		assertEquals(Color.GRAY, ToolStyle.readable(Color.GRAY, null, null));
	}
}
