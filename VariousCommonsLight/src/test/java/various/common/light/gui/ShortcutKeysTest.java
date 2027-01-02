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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

import javax.swing.JPanel;
import javax.swing.JTextArea;

import org.junit.Test;

/** When a shortcut is a character of the keyboard instead. */
public class ShortcutKeysTest {

	private static final int CTRL_ALT = InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK;

	private static KeyEvent key(int modifiers, int code, char c) {
		return new KeyEvent(new JPanel(), KeyEvent.KEY_RELEASED, 0, modifiers, code, c);
	}

	@Test
	public void altGrIsCtrlAltOnlyOnWindows() {
		assertTrue(ShortcutKeys.isAltGrCharacter(key(CTRL_ALT, KeyEvent.VK_E, '\u20ac'), true));
		assertTrue(ShortcutKeys.isAltGrCharacter(key(CTRL_ALT | InputEvent.SHIFT_DOWN_MASK, KeyEvent.VK_L, '\u0141'), true));
		assertFalse("Linux puts the digit there too", ShortcutKeys.isAltGrCharacter(key(CTRL_ALT, KeyEvent.VK_MINUS, '-'), false));
		assertTrue(ShortcutKeys.isAltGrCharacter(key(InputEvent.ALT_GRAPH_DOWN_MASK, KeyEvent.VK_Q, '@'), false));
	}

	@Test
	public void ctrlAltThatWritesNothingIsAShortcut() {
		for (char c : new char[] { KeyEvent.CHAR_UNDEFINED, '\u000c', '\n', ' ', 127 }) {
			assertFalse(ShortcutKeys.isAltGrCharacter(key(CTRL_ALT, KeyEvent.VK_L, c), true));
		}
		assertFalse("only Ctrl", ShortcutKeys.isAltGrCharacter(key(InputEvent.CTRL_DOWN_MASK, KeyEvent.VK_5, '5'), true));
		assertFalse("only Alt", ShortcutKeys.isAltGrCharacter(key(InputEvent.ALT_DOWN_MASK, KeyEvent.VK_Q, 'q'), true));
	}

	/** Since Java 9 the right Alt has the AltGraph bit also on the keyboards (US) where it is an Alt as the other */
	@Test
	public void theRightAltOfAnUsKeyboardIsOnlyAlt() {
		int rightAlt = InputEvent.ALT_DOWN_MASK | InputEvent.ALT_GRAPH_DOWN_MASK;
		assertFalse(ShortcutKeys.isAltGrCharacter(key(rightAlt | InputEvent.SHIFT_DOWN_MASK, KeyEvent.VK_E, 'E'), true));
		assertFalse(ShortcutKeys.isAltGrCharacter(key(rightAlt, KeyEvent.VK_Q, 'q'), true));
		assertTrue("AltGr", ShortcutKeys.isAltGrCharacter(key(rightAlt | InputEvent.CTRL_DOWN_MASK, KeyEvent.VK_L, '\u0142'), true));
	}

	@Test
	public void optionWritesOnlyInAText() {
		int optionShift = InputEvent.ALT_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK;
		JTextArea text = new JTextArea();
		assertTrue(ShortcutKeys.isOptionCharacter(key(optionShift, KeyEvent.VK_7, '\\'), text));
		assertTrue("the right one", ShortcutKeys.isOptionCharacter(key(InputEvent.ALT_GRAPH_DOWN_MASK, KeyEvent.VK_7, '\\'), text));
		assertFalse("not a text", ShortcutKeys.isOptionCharacter(key(optionShift, KeyEvent.VK_7, '\\'), new JPanel()));
		assertFalse("Cmd writes nothing", ShortcutKeys.isOptionCharacter(key(optionShift | InputEvent.META_DOWN_MASK, KeyEvent.VK_S, 'S'), text));
		assertFalse("Enter", ShortcutKeys.isOptionCharacter(key(optionShift, KeyEvent.VK_ENTER, '\n'), text));
		text.setEditable(false);
		assertFalse("read only", ShortcutKeys.isOptionCharacter(key(optionShift, KeyEvent.VK_7, '\\'), text));
	}
}
