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
package gui.commons.guistyle.laf;

import gui.commons.guistyle.PreShow;
import java.awt.AWTEvent;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.WindowEvent;

import javax.swing.UIManager;

import org.apache.log4j.Logger;

import com.sun.jna.Function;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;

/**
 * Dark native title bar (Windows 10 20H1+, caption/border colors on Windows 11) for every window while
 * {@link ScreepTDarkLaf} is the current LAF; restored to the system default when another LAF is set.
 * Native frames are kept, so resizing, snapping and always-on-top behave exactly as before.
 */
final class DarkTitleBar {

	static Logger logger = Logger.getLogger(DarkTitleBar.class);

	private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase().startsWith("windows");

	private static final int DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1 = 19;
	private static final int DWMWA_USE_IMMERSIVE_DARK_MODE = 20;
	private static final int DWMWA_BORDER_COLOR = 34;
	private static final int DWMWA_CAPTION_COLOR = 35;
	private static final int DWMWA_COLOR_DEFAULT = 0xFFFFFFFF;

	// COLORREF is 0x00BBGGRR: #2B2D30 caption, #393B40 border, when the theme does not say
	private static final int CAPTION_COLOR = 0x00302D2B;
	private static final int BORDER_COLOR = 0x00403B39;

	private static boolean installed;

	private DarkTitleBar() {
	}

	/** Loads the native access used by {@link #apply}: about 170 ms the first time */
	static void loadNativeAccess() {
		if (WINDOWS) {
			Function.getFunction("dwmapi", "DwmSetWindowAttribute", Function.ALT_CONVENTION);
		}
	}

	static synchronized void install() {

		if (installed || !WINDOWS) {
			return;
		}
		installed = true;

		// new windows: only darkened, light LAFs keep the untouched system default
		Toolkit.getDefaultToolkit().addAWTEventListener(event -> {
			if (!isDarkLafActive()) {
				return;
			}
			if (event.getID() == WindowEvent.WINDOW_OPENED) {
				apply(((WindowEvent) event).getWindow(), true);
			} else if (PreShow.windowOf(event) != null) {
				// the native window exists but is not on screen yet: no light title bar flashing first
				apply(PreShow.windowOf(event), true);
			}
		}, AWTEvent.WINDOW_EVENT_MASK | PreShow.MASK);

		// opened windows: updated on every LAF switch
		UIManager.addPropertyChangeListener(event -> {
			if ("lookAndFeel".equals(event.getPropertyName())) {
				boolean dark = isDarkLafActive();
				for (Window window : Window.getWindows()) {
					apply(window, dark);
				}
			}
		});
	}

	private static boolean isDarkLafActive() {
		return UIManager.getLookAndFeel() instanceof ScreepTDarkLaf;
	}

	private static void apply(Window window, boolean dark) {

		if (window == null || !window.isDisplayable()) {
			return;
		}

		try {
			Pointer hwnd = Native.getWindowPointer(window);
			if (hwnd == null) {
				return;
			}
			if (setAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE, dark ? 1 : 0) != 0) {
				setAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1, dark ? 1 : 0);
			}
			// not supported before Windows 11: the call just fails
			setAttribute(hwnd, DWMWA_CAPTION_COLOR, dark ? themeColor("MenuBar.background", CAPTION_COLOR) : DWMWA_COLOR_DEFAULT);
			setAttribute(hwnd, DWMWA_BORDER_COLOR, dark ? themeColor("Separator.foreground", BORDER_COLOR) : DWMWA_COLOR_DEFAULT);
		} catch (Throwable e) {
			logger.debug("Cannot update title bar of " + window.getName(), e);
		}
	}

	private static int themeColor(String key, int fallback) {
		java.awt.Color color = UIManager.getColor(key);
		return color == null ? fallback : color.getBlue() << 16 | color.getGreen() << 8 | color.getRed();
	}

	private static int setAttribute(Pointer hwnd, int attribute, int value) {
		return Function.getFunction("dwmapi", "DwmSetWindowAttribute", Function.ALT_CONVENTION)
				.invokeInt(new Object[] { hwnd, attribute, new IntByReference(value), 4 });
	}
}
