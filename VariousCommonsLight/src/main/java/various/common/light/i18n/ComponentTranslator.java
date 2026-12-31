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
package various.common.light.i18n;

import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dialog;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.HierarchyEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import javax.swing.AbstractButton;
import javax.swing.CellRendererPane;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JPopupMenu;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.border.CompoundBorder;
import javax.swing.border.TitledBorder;

/**
 * Translates the Swing components that still show plain English texts (label, button, menu, tooltip, placeholder,
 * tab title, titled border, window title). Every component keeps the English source of its texts in a client property,
 * so it can be translated again into another language; a text that the code sets later becomes the new source.
 * EDT only.
 */
final class ComponentTranslator {

	private static final String SOURCE_TEXT = "i18n.text";
	private static final String LAST_TEXT = "i18n.text.last";
	private static final String SOURCE_TIP = "i18n.tip";
	private static final String LAST_TIP = "i18n.tip.last";
	private static final String SOURCE_BORDER = "i18n.border";
	private static final String LAST_BORDER = "i18n.border.last";
	private static final String SOURCE_PLACEHOLDER = "i18n.placeholder";
	private static final String LAST_PLACEHOLDER = "i18n.placeholder.last";
	private static final String SOURCE_TABS = "i18n.tabs";
	private static final String HOOKED = "i18n.hooked";
	/** Set to TRUE on a component that shows content of the user (names, keys of a file): "name" must not become "nome". See {@link I18n#userContent} */
	private static final String CONTENT = "i18n.content";
	private static final String ORIGINAL_FONT = "i18n.font";
	private static final String PLACEHOLDER = "JTextField.placeholderText";
	private static final String[] CJK_FONTS = {"Microsoft YaHei UI", "Microsoft YaHei", "SimSun", "Noto Sans CJK SC", "PingFang SC", "WenQuanYi Micro Hei"};
	private static final String[][] OPTION_PANE_TEXTS = {
			{"OptionPane.yesButtonText", "Yes"}, {"OptionPane.noButtonText", "No"},
			{"OptionPane.okButtonText", "OK"}, {"OptionPane.cancelButtonText", "Cancel"},
			{"OptionPane.titleText", "Select an Option"}, {"OptionPane.messageDialogTitle", "Message"},
			{"OptionPane.inputDialogTitle", "Input"}};

	private static boolean installed = false;
	/** true while a component is being changed: its own property events must not translate it again */
	private static boolean applying = false;
	private static volatile String cjkFamily;
	/** window -> {English source, last title shown} */
	private static final Map<Window, String[]> WINDOW_TITLES = new WeakHashMap<Window, String[]>();

	private ComponentTranslator() {
	}

	static void translateOptionPaneTexts() {
		for (String[] pair : OPTION_PANE_TEXTS) {
			UIManager.put(pair[0], I18n.translate(pair[1]));
		}
	}

	/** Once: every component that appears (or is moved, shown) is translated */
	static synchronized void install() {
		if (installed) {
			return;
		}
		installed = true;
		Toolkit.getDefaultToolkit().addAWTEventListener(event -> {
			if (!I18n.isTranslating() || !(event instanceof HierarchyEvent)) {
				return;
			}
			HierarchyEvent h = (HierarchyEvent) event;
			if ((h.getChangeFlags() & (HierarchyEvent.PARENT_CHANGED | HierarchyEvent.SHOWING_CHANGED | HierarchyEvent.DISPLAYABILITY_CHANGED)) != 0) {
				translate(h.getComponent());
			}
		}, AWTEvent.HIERARCHY_EVENT_MASK);
	}

	static void retranslateOpenWindows() {
		for (Window window : Window.getWindows()) {
			translateTree(window);
		}
	}

	/** The component, its children, menu items and popup menus */
	static void translateTree(Component component) {
		translate(component);
		if (component instanceof JMenu) {
			for (Component item : ((JMenu) component).getMenuComponents()) {
				translateTree(item);
			}
		}
		if (component instanceof Container) {
			for (Component child : ((Container) component).getComponents()) {
				translateTree(child);
			}
		}
		if (component instanceof JComponent) {
			JPopupMenu popup = ((JComponent) component).getComponentPopupMenu();
			if (popup != null) {
				translateTree(popup);
			}
		}
	}

	static void translate(Component component) {
		if (component == null || applying) {
			return;
		}
		applying = true;
		try {
			if (component instanceof Window) {
				translateWindowTitle((Window) component);
			}
			if (component instanceof JComponent) {
				JComponent c = (JComponent) component;
				translateText(c);
				translateTip(c);
				Object placeholder = c.getClientProperty(PLACEHOLDER);
				if (placeholder instanceof String || c.getClientProperty(SOURCE_PLACEHOLDER) != null) {
					translateProperty(c, SOURCE_PLACEHOLDER, LAST_PLACEHOLDER, placeholder instanceof String ? (String) placeholder : null,
							value -> c.putClientProperty(PLACEHOLDER, value));
				}
				translateBorder(c);
				if (c instanceof JTabbedPane && !isContent(c)) {
					translateTabs((JTabbedPane) c);
				}
				hook(c);
			}
		} finally {
			applying = false;
		}
	}

	private static String getText(JComponent c) {
		if (c instanceof JLabel) {
			return ((JLabel) c).getText();
		}
		return c instanceof AbstractButton ? ((AbstractButton) c).getText() : null;
	}

	private static void setText(JComponent c, String text) {
		if (c instanceof JLabel) {
			((JLabel) c).setText(text);
		} else if (c instanceof AbstractButton) {
			((AbstractButton) c).setText(text);
		}
	}

	static void markContent(JComponent c) {
		c.putClientProperty(CONTENT, Boolean.TRUE);
	}

	/** Marked itself, or the renderer of a table, tree or list that is marked (its header is not: that is text of the interface) */
	private static boolean isContent(JComponent c) {
		if (Boolean.TRUE.equals(c.getClientProperty(CONTENT))) {
			return true;
		}
		Container pane = SwingUtilities.getAncestorOfClass(CellRendererPane.class, c);
		Container owner = pane == null ? null : pane.getParent();
		JPopupMenu popup = owner == null ? null : (JPopupMenu) SwingUtilities.getAncestorOfClass(JPopupMenu.class, owner);
		if (popup != null && popup.getInvoker() instanceof JComboBox) {
			owner = (Container) popup.getInvoker(); // the open list of a combo box
		}
		if (owner instanceof JComponent && Boolean.TRUE.equals(((JComponent) owner).getClientProperty(CONTENT))) {
			markContent(c); // the text of the next cell is set while the renderer is out of the table
			return true;
		}
		return false;
	}

	private static void translateTip(JComponent c) {
		String tip = c.getToolTipText();
		if (tip == null || !tip.equals(getText(c)) || !isContent(c)) {
			translateProperty(c, SOURCE_TIP, LAST_TIP, tip, c::setToolTipText);
		}
	}

	private static void translateText(JComponent c) {
		if (isContent(c)) {
			fixFont(c, getText(c));
			return;
		}
		translateProperty(c, SOURCE_TEXT, LAST_TEXT, getText(c), value -> setText(c, value));
		fixFont(c, getText(c));
	}

	/** The fonts of the interface have no Chinese characters: for those texts a font that has them is used, the original one comes back with the other languages */
	private static void fixFont(JComponent c, String shown) {
		Font now = c.getFont();
		if (now == null) {
			return;
		}
		Font original = (Font) c.getClientProperty(ORIGINAL_FONT);
		Font base = original != null ? original : now;
		if (shown != null && base.canDisplayUpTo(shown) != -1) {
			c.putClientProperty(ORIGINAL_FONT, base);
			c.setFont(new Font(cjkFamily(), base.getStyle(), base.getSize()));
		} else if (original != null) {
			c.setFont(original);
			c.putClientProperty(ORIGINAL_FONT, null);
		}
	}

	private static String cjkFamily() {
		if (cjkFamily == null) {
			Set<String> available = new HashSet<String>(Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
			String found = Font.DIALOG;
			for (String candidate : CJK_FONTS) {
				if (available.contains(candidate)) {
					found = candidate;
					break;
				}
			}
			cjkFamily = found;
		}
		return cjkFamily;
	}

	/** {source, last} of a text: the source is taken again when the text shown is not the last one we set (the code changed it) */
	private static String sourceFor(String source, String last, String now) {
		return source == null || !Objects.equals(now, last) ? I18n.sourceOf(now) : source;
	}

	private static void translateProperty(JComponent c, String sourceKey, String lastKey, String now, Consumer<String> setter) {
		if (now == null) {
			c.putClientProperty(sourceKey, null);
			c.putClientProperty(lastKey, null);
			return;
		}
		String source = sourceFor((String) c.getClientProperty(sourceKey), (String) c.getClientProperty(lastKey), now);
		String translated = I18n.translate(source);
		c.putClientProperty(sourceKey, source);
		if (!Objects.equals(translated, now)) {
			setter.accept(translated);
		}
		c.putClientProperty(lastKey, translated);
	}

	private static void translateBorder(JComponent c) {
		TitledBorder titled = findTitled(c.getBorder());
		if (titled == null) {
			return;
		}
		String now = titled.getTitle();
		translateProperty(c, SOURCE_BORDER, LAST_BORDER, now, value -> {
			titled.setTitle(value);
			c.repaint();
		});
	}

	static TitledBorder findTitled(Border border) {
		if (border instanceof TitledBorder) {
			return (TitledBorder) border;
		}
		if (border instanceof CompoundBorder) {
			TitledBorder outside = findTitled(((CompoundBorder) border).getOutsideBorder());
			return outside != null ? outside : findTitled(((CompoundBorder) border).getInsideBorder());
		}
		return null;
	}

	@SuppressWarnings("unchecked")
	private static void translateTabs(JTabbedPane tabs) {
		List<String[]> memory = (List<String[]>) tabs.getClientProperty(SOURCE_TABS);
		if (memory == null) {
			memory = new ArrayList<String[]>();
			tabs.putClientProperty(SOURCE_TABS, memory);
		}
		for (int i = 0; i < tabs.getTabCount(); i++) {
			if (i >= memory.size()) {
				memory.add(new String[2]);
			}
			String now = tabs.getTitleAt(i);
			if (now == null || tabs.getTabComponentAt(i) != null) {
				continue; // custom tab header: its labels are translated by themselves
			}
			String[] entry = memory.get(i);
			entry[0] = sourceFor(entry[0], entry[1], now);
			entry[1] = I18n.translate(entry[0]);
			if (!Objects.equals(entry[1], now)) {
				tabs.setTitleAt(i, entry[1]);
			}
		}
	}

	private static void translateWindowTitle(Window window) {
		String now = window instanceof Frame ? ((Frame) window).getTitle() : window instanceof Dialog ? ((Dialog) window).getTitle() : null;
		if (now == null) {
			return;
		}
		String[] entry = WINDOW_TITLES.computeIfAbsent(window, w -> new String[2]);
		entry[0] = sourceFor(entry[0], entry[1], now);
		entry[1] = I18n.translate(entry[0]);
		if (!Objects.equals(entry[1], now)) {
			if (window instanceof Frame) {
				((Frame) window).setTitle(entry[1]);
			} else {
				((Dialog) window).setTitle(entry[1]);
			}
		}
	}

	/** A text that the code sets after the component is shown is translated too */
	private static void hook(JComponent c) {
		if (Boolean.TRUE.equals(c.getClientProperty(HOOKED))) {
			return;
		}
		c.putClientProperty(HOOKED, Boolean.TRUE);
		PropertyChangeListener listener = event -> {
			if (applying || !I18n.isTranslating()) {
				return;
			}
			applying = true;
			try {
				if ("text".equals(event.getPropertyName())) {
					translateText(c);
				} else {
					translateTip(c);
				}
			} finally {
				applying = false;
			}
		};
		if (c instanceof JLabel || c instanceof AbstractButton) {
			c.addPropertyChangeListener("text", listener);
		}
		c.addPropertyChangeListener("ToolTipText", listener);
	}
}
