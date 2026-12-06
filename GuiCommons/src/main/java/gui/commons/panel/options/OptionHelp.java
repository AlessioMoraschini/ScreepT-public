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
package gui.commons.panel.options;

import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GraphicsConfiguration;
import java.awt.KeyboardFocusManager;
import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.PointerInfo;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

import javax.swing.JComponent;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import gui.commons.panel.options.OptionHelpCard.Entry;

/**
 * Description popup of an option: a small card with a title and a scrollable text that appears when the mouse rests
 * on the option. It closes with ESC, with a click outside it, or when the mouse moves away from both the option and
 * the card. The card can be resized by dragging its edges; its default size is about a quarter of the width and of
 * the height of the monitor of the window that owns the option. It takes the keyboard focus when the mouse enters it,
 * so the text scrolls with the wheel and with the keys. Geometry in {@link OptionHelpGeometry}, the card in
 * {@link OptionHelpCard}.
 */
public final class OptionHelp {

	private static final int SHOW_DELAY_MS = 450;
	private static final int WATCH_PERIOD_MS = 120;

	/** Components that show a description (the deepest hovered component is searched upwards in this map) */
	private static final Map<Component, Entry> ENTRIES = new WeakHashMap<Component, Entry>();

	private static boolean installed;
	private static Entry hovered;
	private static Component hoveredAnchor;
	private static Entry shown;
	/** Option whose popup the user closed: it does not come back until the mouse has been on another option */
	private static Entry dismissed;
	private static Component shownAnchor;
	private static JWindow window;
	private static Timer showTimer;
	private static Timer watchTimer;

	private OptionHelp() {
	}

	/** Shows the description when the mouse rests on any of the components (the plain tooltip of those is removed) */
	public static void attach(String title, String text, JComponent... components) {
		if (text == null || text.trim().isEmpty()) {
			return;
		}
		register(new Entry(title, text, null, false), components);
	}

	/**
	 * Like {@link #attach}, for a text that changes (resource usage): the card is a bit taller and its text is refreshed every
	 * second while it is shown, without moving the scroll position.
	 */
	public static void attachLive(String title, Supplier<String> text, JComponent... components) {
		attachLive(title, text, false, components);
	}

	/**
	 * Like {@link #attachLive}, with a little formatting: text between ** ** is bold (the labels), the rest plain (the values); a
	 * line that starts with two spaces per level is indented, also when it wraps.
	 */
	public static void attachLiveRich(String title, Supplier<String> text, JComponent... components) {
		attachLive(title, text, true, components);
	}

	private static void attachLive(String title, Supplier<String> text, boolean rich, JComponent... components) {
		if (text != null) {
			register(new Entry(title, "", text, rich), components);
		}
	}

	private static void register(Entry entry, JComponent... components) {
		for (JComponent component : components) {
			if (component != null) {
				component.setToolTipText(null);
				ENTRIES.put(component, entry);
			}
		}
		install();
	}

	private static synchronized void install() {
		if (installed) {
			return;
		}
		installed = true;
		Toolkit.getDefaultToolkit().addAWTEventListener(event -> {
			if (event instanceof MouseEvent) {
				onMouse((MouseEvent) event);
			}
		}, AWTEvent.MOUSE_EVENT_MASK | AWTEvent.MOUSE_MOTION_EVENT_MASK);

		KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(e -> {
			if (isShowing() && e.getID() == KeyEvent.KEY_PRESSED && e.getKeyCode() == KeyEvent.VK_ESCAPE) {
				dismiss();
				e.consume();
				return true;
			}
			return false;
		});

		showTimer = new Timer(SHOW_DELAY_MS, e -> {
			if (hovered != null && hoveredAnchor != null && hoveredAnchor.isShowing()) {
				showPopup(hovered, hoveredAnchor);
			}
		});
		showTimer.setRepeats(false);
		watchTimer = new Timer(WATCH_PERIOD_MS, e -> watch());
	}

	////////// EVENTS ////////////////

	/** The registered entry of the component or of its nearest registered parent, or null */
	static Entry entryOf(Component component) {
		for (Component c = component; c != null; c = c.getParent()) {
			Entry entry = ENTRIES.get(c);
			if (entry != null) {
				return entry;
			}
		}
		return null;
	}

	private static Component anchorOf(Component component) {
		for (Component c = component; c != null; c = c.getParent()) {
			if (ENTRIES.containsKey(c)) {
				return c;
			}
		}
		return null;
	}

	private static boolean isOnCard(Component component) {
		return window != null && (component == window || SwingUtilities.getWindowAncestor(component) == window);
	}

	static void onMouse(MouseEvent e) {
		Object source = e.getSource();
		if (!(source instanceof Component)) {
			return;
		}
		Component component = (Component) source;

		// events can name the window as source: look for the real component under the pointer
		Window eventWindow = component instanceof Window ? (Window) component : SwingUtilities.getWindowAncestor(component);
		if (eventWindow != null && eventWindow.isShowing() && e.getID() != MouseEvent.MOUSE_EXITED) {
			Point point = e.getLocationOnScreen();
			SwingUtilities.convertPointFromScreen(point, eventWindow);
			Component deepest = SwingUtilities.getDeepestComponentAt(eventWindow, point.x, point.y);
			if (deepest != null) {
				component = deepest;
			}
		}

		if (e.getID() == MouseEvent.MOUSE_PRESSED) {
			if (isShowing() && !isOnCard(component)) {
				dismiss();
			}
			showTimer.stop();
			return;
		}
		if (e.getID() != MouseEvent.MOUSE_MOVED && e.getID() != MouseEvent.MOUSE_ENTERED || isOnCard(component)) {
			return;
		}

		Component anchor = anchorOf(component);
		Entry entry = anchor != null ? ENTRIES.get(anchor) : null;
		if (entry != dismissed) {
			dismissed = null;
		}
		if (entry != null && entry == dismissed || entry == hovered && anchor == hoveredAnchor) {
			return;
		}
		showTimer.stop();
		if (entry != null && shown != entry && isShowing()) {
			// a popup of another option is closed as soon as the mouse is on a new one (before remembering the new one: closing forgets it)
			hidePopup();
		}
		hovered = entry;
		hoveredAnchor = anchor;
		if (entry != null && shown != entry) {
			showTimer.restart();
		}
	}

	/** Keeps the popup while the mouse is on the option or on the card (and in the gap between them) */
	static void watch() {
		if (!isShowing()) {
			watchTimer.stop();
			return;
		}
		if (shownAnchor == null || !shownAnchor.isShowing()) {
			hidePopup();
			return;
		}
		PointerInfo info = MouseInfo.getPointerInfo();
		if (info != null && !keepsCard(info.getLocation())) {
			hidePopup();
		}
	}

	/** The pointer is on the option, on the card or in the gap between them */
	static boolean keepsCard(Point pointer) {
		Rectangle zone = new Rectangle(shownAnchor.getLocationOnScreen(), shownAnchor.getSize()).union(window.getBounds());
		zone.grow(2, 2);
		return zone.contains(pointer);
	}

	////////// POPUP ////////////////

	static boolean isShowing() {
		return window != null && window.isVisible();
	}

	static JWindow popup() {
		return window;
	}

	/** Closes the popup by the user's choice: the same option does not open it again until the mouse leaves it */
	static void dismiss() {
		dismissed = shown;
		hidePopup();
	}

	static void hidePopup() {
		if (showTimer != null) {
			showTimer.stop();
		}
		if (watchTimer != null) {
			watchTimer.stop();
		}
		if (window != null) {
			window.setVisible(false);
			window.dispose();
			window = null;
		}
		shown = null;
		shownAnchor = null;
		hovered = null;
		hoveredAnchor = null;
	}

	static void showPopup(Entry entry, Component anchor) {
		hidePopup();
		hovered = entry;
		hoveredAnchor = anchor;

		Window owner = SwingUtilities.getWindowAncestor(anchor);
		GraphicsConfiguration configuration = owner != null ? owner.getGraphicsConfiguration() : null;
		Rectangle screen = configuration != null
				? OptionHelpGeometry.usable(configuration.getBounds(), Toolkit.getDefaultToolkit().getScreenInsets(configuration))
				: new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
		Dimension size = OptionHelpGeometry.cardSize(screen, entry.live != null);

		JWindow popup = new JWindow(owner);
		popup.setAlwaysOnTop(owner != null && owner.isAlwaysOnTop());
		try {
			popup.setBackground(new java.awt.Color(0, 0, 0, 0));
		} catch (UnsupportedOperationException e) {
			// no per-pixel translucency: the card is painted on an opaque window
		}
		popup.setContentPane(new OptionHelpCard(entry, popup));
		popup.setSize(size);
		PointerInfo pointer = MouseInfo.getPointerInfo();
		popup.setLocation(OptionHelpGeometry.place(screen, new Rectangle(anchor.getLocationOnScreen(), anchor.getSize()),
				pointer != null ? pointer.getLocation() : null, size));

		window = popup;
		shown = entry;
		shownAnchor = anchor;
		popup.setVisible(true);
		if (watchTimer != null) {
			watchTimer.restart();
		}
	}
}
