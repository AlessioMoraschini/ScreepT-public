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
package various.common.light.gui.dialogs.msg;

import java.awt.Color;
import java.awt.Component;
import java.awt.ComponentOrientation;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.Insets;
import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Locale;
import java.util.Arrays;

import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.AncestorEvent;
import javax.swing.event.AncestorListener;

import various.common.light.gui.GuiUtils;
import various.common.light.gui.ScreenMemory;
import various.common.light.utility.log.SafeLogger;
import various.common.light.utility.string.StringWorker;
import various.common.light.gui.Fonts;

/**
 * Message, question and input dialogs of the application.
 * <p>
 * Every dialog is built by {@link #showPaneDialog(JOptionPane, String, Image)}: modal, always on top, centered on
 * the monitor in use, closed by Esc like by the X (no answer), and for the first seconds it takes the focus back
 * from windows opened meanwhile (e.g. while the application starts). Subclasses change the look through
 * {@link #messageIcon(int)} and {@link #windowIcon(int)}; test fakes override the {@code show...Common} methods.
 * <p>
 * Messages are shown only while advices are enabled ({@link #setAdvicesEnabled(boolean)}); questions always.
 */
public class JOptionHelper {

	public enum DefaultSysIcons {
		ERR("OptionPane.errorIcon"),
		WARN("OptionPane.warningIcon"),
		INFO("OptionPane.informationIcon"),
		QUESTION("OptionPane.questionIcon");

		public String key;

		private DefaultSysIcons(String key) {
			this.key = key;
		}

		public Icon getIcon() {
			return UIManager.getIcon(key);
		}
	}

	// MESSAGE TYPES
	public static final int ERR = JOptionPane.ERROR_MESSAGE;
	public static final int WARN = JOptionPane.WARNING_MESSAGE;
	public static final int INFO = JOptionPane.INFORMATION_MESSAGE;
	public static final int QUESTION = JOptionPane.QUESTION_MESSAGE;
	public static final int PLAIN = JOptionPane.PLAIN_MESSAGE;

	public static final int OK = JOptionPane.OK_OPTION;
	public static final int YES = JOptionPane.YES_OPTION;
	public static final int NO = JOptionPane.NO_OPTION;
	public static final int CANC = JOptionPane.CANCEL_OPTION;

	// QUESTION UTILS
	public static final int YES_OR_NO = JOptionPane.YES_NO_OPTION;
	public static final int YES_OR_NO_CANC = JOptionPane.YES_NO_CANCEL_OPTION;

	protected static final String DEF_ERR_MSG = "An error occurred!";
	protected static final String DEF_WARN_MSG = "Warning!";
	protected static final String DEF_INFO_MSG = "Info";

	public static final Object[] defaultOptionsExtended = new Object[]{"Yes", "No", "Cancel"};
	public static final Object[] defaultOptions = new Object[]{"Yes", "No"};
	public static final Object[] okOnlyOptions = new Object[]{"OK"};

	/** For this long after it opens, a dialog takes the focus back from other windows */
	private static final long FOCUS_GUARD_MILLIS = 4000;

	// LAZY ICON INITIALIZERS
	public static Icon ICON_ERR_REF;
	public static Icon ICON_WARN_REF;
	public static Icon ICON_INFO_REF;
	public static Icon ICON_QUESTION_REF;

	public Dimension IF_SCROLLABLE_DEF_DIMENSION = new Dimension(500, 500);

	public static Font DEFAULT_FONT = new Font(Font.SANS_SERIF, Font.PLAIN, 16);

	public boolean enabledAdvices = true;

	/** Component the dialogs refer to (see {@link #getDialogParent()}) */
	protected Component parentComponent;
	/** Point on the monitor to use when no window is visible */
	protected Point lastKnownLocation;

	public static void init() {
		ICON_ERR_REF = UIManager.getIcon("OptionPane.errorIcon");
		ICON_WARN_REF = UIManager.getIcon("OptionPane.warningIcon");
		ICON_INFO_REF = UIManager.getIcon("OptionPane.informationIcon");
		ICON_QUESTION_REF = UIManager.getIcon("OptionPane.questionIcon");
		DEFAULT_FONT = new Font(Font.SANS_SERIF, Font.PLAIN, 16);
	}

	public JOptionHelper(Component parentComponent) {
		this(parentComponent, true);
	}

	public JOptionHelper(Component parentComponent, boolean enableAdvices) {
		this.parentComponent = parentComponent;
		this.enabledAdvices = enableAdvices;
	}

	public void setParentComponent(Component parent) {
		this.parentComponent = parent;
	}

	public void setAdvicesEnabled(boolean enabled) {
		enabledAdvices = enabled;
	}

	/** Remembers a point of the monitor in use (moved 10 px inside it); the given point is not changed */
	public void setLastKnownLocation(Point location) {
		this.lastKnownLocation = location == null ? null : new Point(location.x + 10, location.y + 10);
	}

	public Dimension getIF_SCROLLABLE_DEF_DIMENSION() {
		return IF_SCROLLABLE_DEF_DIMENSION;
	}

	public void setIF_SCROLLABLE_DEF_DIMENSION(Dimension iF_SCROLLABLE_DEF_DIMENSION) {
		IF_SCROLLABLE_DEF_DIMENSION = iF_SCROLLABLE_DEF_DIMENSION;
	}

	// ------------------------------------------------------------------ messages (blank texts get a default)

	/** Error with the message also as title */
	public void error(String msg) {
		msg = orDefault(msg, DEF_ERR_MSG);
		showMessageCommon(msg, msg, ERR, okOnlyOptions, okOnlyOptions[0]);
	}

	public void error(String msg, String title) {
		showMessageCommon(orDefault(msg, DEF_ERR_MSG), orDefault(title, DEF_ERR_MSG), ERR, okOnlyOptions, okOnlyOptions[0]);
	}

	/** Shows the error and logs it with its cause */
	public void error(String msg, SafeLogger logger, Throwable e) {
		error(msg);
		logger.error(msg, e);
	}

	/** Shows the error and logs it */
	public void error(String msg, SafeLogger logger) {
		error(msg);
		logger.error(msg);
	}

	/** Warning with the message also as title */
	public void warn(String msg) {
		msg = orDefault(msg, DEF_WARN_MSG);
		showMessageCommon(msg, msg, WARN, okOnlyOptions, okOnlyOptions[0]);
	}

	public void warn(String msg, String title) {
		showMessageCommon(orDefault(msg, DEF_WARN_MSG), orDefault(title, DEF_WARN_MSG), WARN, okOnlyOptions, okOnlyOptions[0]);
	}

	/** Information with the message also as title */
	public void info(String msg) {
		msg = orDefault(msg, DEF_INFO_MSG);
		showMessageCommon(msg, msg, INFO, okOnlyOptions, okOnlyOptions[0]);
	}

	public void info(String msg, String title) {
		showMessageCommon(orDefault(msg, DEF_INFO_MSG), orDefault(title, DEF_INFO_MSG), INFO, okOnlyOptions, okOnlyOptions[0]);
	}

	/** Shows the information and logs it */
	public void info(String msg, SafeLogger logger) {
		info(msg);
		logger.info(msg);
	}

	public void question(String msg, String title) {
		showMessageCommon(orDefault(msg, DEF_INFO_MSG), orDefault(title, DEF_INFO_MSG), QUESTION, okOnlyOptions, okOnlyOptions[0]);
	}

	public void plainMsg(String msg, String title) {
		showMessageCommon(orDefault(msg, "Information message not specified"), orDefault(title, "Message"), PLAIN, okOnlyOptions, okOnlyOptions[0]);
	}

	/** Message of the given type with a single OK button */
	public void showTypedOKDialog(String msg, String title, int msgType) {
		showMessageCommon(msg, title, msgType, okOnlyOptions, okOnlyOptions[0]);
	}

	// ------------------------------------------------------------------ long messages in a scrollable text

	/** Long error asked as a yes/no question (shown even with advices disabled): true for yes */
	public boolean errorScroll(String msg, String title) {
		return showYNMessageCommon(getScrollableDialogPanel(orDefault(msg, DEF_ERR_MSG)), title, ERR, false, false, false);
	}

	/** Long error followed by the stack trace of the cause */
	public void errorScroll(String msg, String title, Throwable e) {
		showMessageCommon(getScrollableDialogPanel(withStackTrace(orDefault(msg, DEF_ERR_MSG), e)), title, ERR, okOnlyOptions, okOnlyOptions[0]);
	}

	/**
	 * Long error followed by the stack trace of the cause, with the given buttons (shown even with advices disabled)
	 * @return the chosen option, null when the dialog is closed without a choice
	 */
	public Object errorScroll(String msg, String title, Throwable e, Object[] options, int msgOption) {
		return chooseOption(getScrollableDialogPanel(withStackTrace(orDefault(msg, DEF_ERR_MSG), e)), title, ERR, options, msgOption);
	}

	public void warnScroll(String msg, String title) {
		showMessageCommon(getScrollableDialogPanel(orDefault(msg, DEF_WARN_MSG)), title, WARN, okOnlyOptions, okOnlyOptions[0]);
	}

	/**
	 * Long warning followed by the stack trace of the cause, with the given buttons (shown even with advices disabled)
	 * @return the chosen option, null when the dialog is closed without a choice
	 */
	public Object warnScroll(String msg, String title, Throwable e, Object[] options, int msgOption) {
		return chooseOption(getScrollableDialogPanel(withStackTrace(orDefault(msg, DEF_WARN_MSG), e)), title, WARN, options, msgOption);
	}

	public void infoScroll(String msg, String title) {
		showMessageCommon(getScrollableDialogPanel(orDefault(msg, DEF_INFO_MSG)), title, INFO, okOnlyOptions, okOnlyOptions[0]);
	}

	public void infoScroll(String msg, String title, Dimension dimension) {
		JScrollPane scroller = getScrollableDialogPanel(orDefault(msg, DEF_INFO_MSG));
		scroller.setMinimumSize(dimension);
		scroller.setPreferredSize(dimension);
		showMessageCommon(scroller, title, INFO, okOnlyOptions, okOnlyOptions[0]);
	}

	// ------------------------------------------------------------------ questions

	/** Yes/no question: true only for yes */
	public boolean showYNDialog(String msg, String title, int msgType) {
		return showYNMessageCommon(msg, title, msgType, false, false, false);
	}

	/** Yes/no question with the warning icon: true only for yes */
	public boolean showYNDialogWarn(String msg, String title, int msgType) {
		return showYNMessageCommon(msg, title, msgType, false, true, false);
	}

	/** Yes/no question: null when closed without an answer, "No" is the default button */
	public Boolean showYNOrNullDialog(String msg, String title, int msgType) {
		return showYNMessageCommon(msg, title, msgType, true, false, false);
	}

	/** Yes/no warning: null when closed without an answer, "No" is the default button */
	public Boolean showYNOrNullDialogWarn(String msg, String title) {
		return showYNMessageCommon(msg, title, WARN, true, true, false);
	}

	public boolean yesOrNo(String msg, String title) {
		return showYNMessageCommon(orDefault(msg, "Choose an Option"), orDefault(title, "Choose an option"), QUESTION, false, false, false);
	}

	/** Yes/no question with the message also as title */
	public boolean yesOrNo(String msg) {
		msg = orDefault(msg, "Choose an Option");
		return showYNMessageCommon(msg, msg, QUESTION, false, false, false);
	}

	/** Question before something that cannot be taken back: "No" is the default button, so Enter pressed by habit deletes nothing */
	public boolean confirmDelete(String msg, String title) {
		return Boolean.TRUE.equals(showYNOrNullDialogWarn(msg, title));
	}

	public boolean askOverwriteFile(File file) {
		return yesOrNo(various.common.light.i18n.I18n.fmt("msg.file_exists_overwrite_q", file), "Overwrite?");
	}

	/** @return {@link #OK} for yes, {@link #NO} for no, {@link #CANC} for cancel or when closed (X, Esc) */
	public int yesNoOrCanc(String msg, String title) {
		Boolean answer = showYNMessageCommon(orDefault(msg, "Information message not specified"), orDefault(title, "Plain"), QUESTION, true, false, true);
		return answer == null ? CANC : answer ? OK : NO;
	}

	/**
	 * Asks yes/no/cancel only when the precondition holds.
	 * @return false without asking when the precondition is false; else true for yes, false for no, null for cancel or closed
	 */
	public Boolean askYorNPrecond(String title, String msg, Component parent, boolean precondition) {
		if (!precondition) {
			return false;
		}
		int answer = yesNoOrCanc(msg, title);
		return answer == OK ? Boolean.TRUE : (answer == NO ? Boolean.FALSE : null);
	}

	// ------------------------------------------------------------------ input

	/** @return the text typed, empty when the dialog is closed */
	public String askForString(String msg, String title) {
		return askForString(orDefault(msg, "Insert a String"), orDefault(title, "Specify a String"), "New");
	}

	/** @return the text typed, empty when the dialog is closed */
	public String askForString(String msg) {
		msg = orDefault(msg, "Insert a String");
		return askForString(msg, msg, "New");
	}

	/** @return the text typed, empty when the dialog is closed */
	public String askForString(String msg, String title, String initialValue) {
		String typed = askForStringNullable(msg, title, initialValue, new Object[]{"Confirm"});
		return typed == null ? "" : typed;
	}

	/** @return the text typed, null when the dialog is closed */
	public String askForStringNullable(String msg, String title) {
		return askForStringNullable(msg, title, "", new Object[]{"Confirm"});
	}

	/** @return the text typed, null when the dialog is closed */
	public String askForStringNullable(String msg, String title, String initialVal) {
		return askForStringNullable(msg, title, initialVal, new Object[]{"Confirm"});
	}

	/**
	 * Text field with the initial value selected, ready to be overwritten.
	 * @return the text typed, null when the dialog is closed without confirming
	 */
	public String askForStringNullable(Object msg, String title, String initialValue, Object[] options) {
		JOptionPane pane = new JOptionPane(styled(msg), QUESTION, JOptionPane.OK_CANCEL_OPTION, null, options, firstOf(options));
		pane.setWantsInput(true);
		pane.setInitialSelectionValue(initialValue);
		pane.setComponentOrientation(ComponentOrientation.LEFT_TO_RIGHT);
		showPaneDialog(pane, title, windowIcon(QUESTION));

		Object typed = pane.getInputValue();
		return typed == JOptionPane.UNINITIALIZED_VALUE ? null : (String) typed;
	}

	/** @return the password typed, null when the dialog is closed */
	public char[] askForPasswordNullable(String msg, String title, int maxLength, String confirmBtnText) {
		Choice<char[]> result = askForPasswordNullable(msg, title, maxLength, new Object[] {confirmBtnText});
		return result != null ? result.value : null;
	}

	/**
	 * Password field (focused when the dialog opens) with the given buttons. maxLength is not enforced.
	 * @return the index of the button pressed with the password typed, null when the dialog is closed
	 */
	public Choice<char[]> askForPasswordNullable(String msg, String title, int maxLength, Object[] options) {
		JPanel panel = new JPanel();
		final JPasswordField password = new JPasswordField(10);
		various.common.light.gui.PasswordPicker.install(password);
		panel.add(new JLabel(msg));
		panel.add(password);
		password.addAncestorListener(new AncestorListener() {
			@Override
			public void ancestorAdded(AncestorEvent event) {
				SwingUtilities.invokeLater(password::requestFocusInWindow);
			}
			@Override
			public void ancestorRemoved(AncestorEvent event) { }
			@Override
			public void ancestorMoved(AncestorEvent event) { }
		});

		JOptionPane pane = new JOptionPane(panel, QUESTION, JOptionPane.DEFAULT_OPTION, null, options, firstOf(options));
		int pressed = Arrays.asList(options).indexOf(showPaneDialog(pane, title, windowIcon(QUESTION)));
		return pressed >= 0 ? new Choice<char[]>(pressed, password.getPassword()) : null;
	}

	// ------------------------------------------------------------------ dialogs (overridable)

	/**
	 * Yes/no (or yes/no/cancel) question.
	 * @param allowNull null instead of false when closed without an answer; the last button is then the default
	 * @param warningType warning icon instead of the question one
	 * @return true for yes; null for cancel; false or null (see allowNull) when closed
	 */
	public Boolean showYNMessageCommon(Object msg, String title, int msgType, boolean allowNull, boolean warningType, boolean cancEnabled) {
		Object[] options = cancEnabled ? defaultOptionsExtended : defaultOptions;
		JOptionPane pane = new JOptionPane(styled(msg), msgType, cancEnabled ? YES_OR_NO_CANC : YES_OR_NO,
				warningType ? ICON_WARN_REF : ICON_QUESTION_REF, options, allowNull ? options[options.length - 1] : options[0]);
		Object answer = showPaneDialog(pane, title, windowIcon(warningType ? WARN : QUESTION));

		if (!isAnswer(answer)) {
			return allowNull ? null : false;
		}
		if (cancEnabled && answer.equals(defaultOptionsExtended[2])) {
			return null;
		}
		return answer.equals(options[0]);
	}

	/** Question with the given buttons; returns the button chosen, null when closed without a choice */
	public String showYNMessageCommon(Object msg, String title, int msgType, boolean warningType, String[] optionsAvailable, int initialOptionIndex) {
		JOptionPane pane = new JOptionPane(styled(msg), msgType, YES_OR_NO_CANC, warningType ? ICON_WARN_REF : ICON_QUESTION_REF,
				optionsAvailable, optionsAvailable[initialOptionIndex]);
		Object answer = showPaneDialog(pane, title, windowIcon(warningType ? WARN : QUESTION));
		return isAnswer(answer) ? (String) answer : null;
	}

	/** Message with the given buttons; nothing is shown while advices are disabled */
	protected void showMessageCommon(Object msg, String title, int msgType, Object[] choiceOptions, Object defaultOption) {
		if (!enabledAdvices) {
			return;
		}
		JOptionPane pane = new JOptionPane(styled(msg), msgType, JOptionPane.DEFAULT_OPTION, messageIcon(msgType), choiceOptions, defaultOption);
		showPaneDialog(pane, title, windowIcon(msgType));
	}

	/**
	 * Shows the pane in a modal, always on top dialog centered on the monitor in use and returns the pane value once
	 * it is closed. Esc closes it like the X: no answer. For the first seconds the dialog takes the focus back from
	 * other windows (while the application starts they may steal it from a question).
	 */
	protected Object showPaneDialog(final JOptionPane pane, String title, Image windowIcon) {
		GraphicsConfiguration monitor = getCurrentMonitor(getDialogParent());
		final JDialog dialog = new JDialog(getDialogWindow(), title, Dialog.ModalityType.APPLICATION_MODAL, monitor);
		dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
		dialog.setContentPane(pane);
		if (windowIcon != null) {
			dialog.setIconImage(windowIcon);
		}
		dialog.pack();
		dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
				KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
		// a button (or Enter in the input field) sets the value: the dialog closes
		pane.addPropertyChangeListener(evt -> {
			String property = evt.getPropertyName();
			if (dialog.isVisible() && (JOptionPane.VALUE_PROPERTY.equals(property) || JOptionPane.INPUT_VALUE_PROPERTY.equals(property))) {
				dialog.setVisible(false);
			}
		});

		Rectangle bounds = monitor.getBounds();
		dialog.setLocation(bounds.x + (bounds.width - dialog.getWidth()) / 2, bounds.y + (bounds.height - dialog.getHeight()) / 2);
		dialog.setAlwaysOnTop(true);
		dialog.addWindowListener(new FocusGuard(dialog, pane));
		dialog.setVisible(true);
		dialog.dispose();
		return pane.getValue();
	}

	/** Icon inside message dialogs */
	protected Icon messageIcon(int msgType) {
		switch (msgType) {
			case ERR: return ICON_ERR_REF;
			case WARN: return ICON_WARN_REF;
			case QUESTION: return ICON_QUESTION_REF;
			default: return ICON_INFO_REF;
		}
	}

	/** Icon of the dialog window (title bar, task bar), null for the default one */
	protected Image windowIcon(int msgType) {
		Icon icon = messageIcon(msgType);
		try {
			return icon == null ? null : GuiUtils.iconToImage(icon);
		} catch (RuntimeException e) {
			return null;
		}
	}

	/**
	 * Component the dialogs refer to, resolved when the dialog is shown: the given parent if visible,
	 * else the active window, else the first visible frame (null if the application has no window yet).
	 */
	protected Component getDialogParent() {
		if (parentComponent != null && parentComponent.isShowing()) {
			return parentComponent;
		}
		Window active = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
		if (active != null && active.isShowing()) {
			return active;
		}
		for (Window window : Window.getWindows()) {
			if (window instanceof Frame && window.isShowing()) {
				return window;
			}
		}
		return parentComponent;
	}

	/** Window owning the dialogs: the parent itself when it is a window (getWindowAncestor skips it), null if none */
	protected Window getDialogWindow() {
		Component parent = getDialogParent();
		if (parent == null) {
			// standalone tools (e.g. the updater) may have no window at all
			return null;
		}
		return parent instanceof Window ? (Window) parent : SwingUtilities.getWindowAncestor(parent);
	}

	/** Monitor of the visible parent, else the one of {@link #lastKnownLocation}, else the one last used by the application */
	protected GraphicsConfiguration getCurrentMonitor(Component parent) {
		if (parent != null && parent.isShowing() && parent.getGraphicsConfiguration() != null) {
			return parent.getGraphicsConfiguration();
		}
		GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
		Point reference = lastKnownLocation;
		if (reference == null) {
			Rectangle lastScreen = ScreenMemory.getLastScreenBounds();
			reference = new Point((int) lastScreen.getCenterX(), (int) lastScreen.getCenterY());
		}
		for (GraphicsDevice device : ge.getScreenDevices()) {
			GraphicsConfiguration gc = device.getDefaultConfiguration();
			if (gc.getBounds().contains(reference)) {
				return gc;
			}
		}
		return ge.getDefaultScreenDevice().getDefaultConfiguration();
	}

	/** Read-only scrollable text for long messages, scrolled to the top */
	protected JScrollPane getScrollableDialogPanel(String text) {
		JTextArea textArea = new JTextArea(text == null ? "" : text);
		textArea.setEditable(false);
		textArea.setBackground(Color.DARK_GRAY);
		textArea.setForeground(Color.WHITE);
		textArea.setLineWrap(true);
		textArea.setWrapStyleWord(true);
		textArea.setMargin(new Insets(6, 6, 6, 6));
		textArea.setFont(Fonts.of("Segoe UI", Font.PLAIN, 18));
		textArea.setCaretPosition(0);

		JScrollPane scrollPane = new JScrollPane(textArea);
		scrollPane.setBackground(Color.DARK_GRAY);
		scrollPane.setForeground(Color.WHITE);
		scrollPane.setPreferredSize(IF_SCROLLABLE_DEF_DIMENSION);
		GuiUtils.scrollJScrollPane(scrollPane, false);
		return scrollPane;
	}

	/** Centered label with the dialogs font, for text messages: a label ignores the line breaks of a plain text, so they become HTML ones */
	public JLabel getLabelStyledText(String msg) {
		JLabel label = new JLabel(withLineBreaks(msg), SwingConstants.CENTER);
		label.setOpaque(false);
		label.setFont(DEFAULT_FONT);
		return label;
	}

	static String withLineBreaks(String msg) {
		if (msg == null || msg.indexOf('\n') < 0 || msg.trim().toLowerCase(Locale.ROOT).startsWith("<html")) {
			return msg;
		}
		String escaped = msg.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
		return "<html>" + escaped.replace("\r", "").replace("\n", "<br>") + "</html>";
	}

	/** Question with its own buttons, the first is the default one. @return the index of the button pressed, -1 when closed */
	public int choose(String msg, String title, Object... options) {
		JOptionPane pane = new JOptionPane(styled(msg), QUESTION, JOptionPane.DEFAULT_OPTION, null, options, firstOf(options));
		return Arrays.asList(options).indexOf(showPaneDialog(pane, title, windowIcon(QUESTION)));
	}

	/** Answer chosen among the given options, null when closed without a choice */
	private Object chooseOption(Object content, String title, int msgType, Object[] options, int optionType) {
		JOptionPane pane = new JOptionPane(content, msgType, optionType, messageIcon(msgType), options, null);
		Object answer = showPaneDialog(pane, title, windowIcon(msgType));
		return isAnswer(answer) ? answer : null;
	}

	private Object styled(Object msg) {
		return msg instanceof String ? getLabelStyledText((String) msg) : msg;
	}

	/** Pane value of a real choice: not null, not uninitialized (X or Esc), not CLOSED_OPTION */
	private static boolean isAnswer(Object value) {
		return value != null && value != JOptionPane.UNINITIALIZED_VALUE && !Integer.valueOf(JOptionPane.CLOSED_OPTION).equals(value);
	}

	private static Object firstOf(Object[] options) {
		return options == null || options.length == 0 ? null : options[0];
	}

	private static String orDefault(String text, String def) {
		return StringWorker.isEmpty(text) ? def : text;
	}

	/** The message followed by the full stack trace of the cause (with its own causes) */
	static String withStackTrace(String msg, Throwable cause) {
		if (cause == null) {
			return msg;
		}
		StringWriter trace = new StringWriter();
		cause.printStackTrace(new PrintWriter(trace));
		return msg + "\n\n" + trace;
	}

	/** Brings the dialog to front when it opens, and back to front if another window takes the focus at once */
	private static final class FocusGuard extends WindowAdapter {
		private final JDialog dialog;
		private final JOptionPane pane;
		private final long openedAt = System.currentTimeMillis();

		FocusGuard(JDialog dialog, JOptionPane pane) {
			this.dialog = dialog;
			this.pane = pane;
		}

		@Override
		public void windowOpened(WindowEvent e) {
			dialog.toFront();
			dialog.requestFocus();
			// focus on the input field (initial text selected) or on the default button
			pane.selectInitialValue();
		}

		@Override
		public void windowDeactivated(WindowEvent e) {
			if (dialog.isShowing() && System.currentTimeMillis() - openedAt < FOCUS_GUARD_MILLIS) {
				SwingUtilities.invokeLater(() -> {
					if (dialog.isShowing()) {
						dialog.toFront();
						dialog.requestFocus();
					}
				});
			}
		}
	}

	/** Button pressed (index of the options) and value typed in an input dialog */
	public static class Choice<T> {
		public int option = -1;
		public T value;

		public Choice() {
		}

		public Choice(int option, T value) {
			this.option = option;
			this.value = value;
		}
	}
}
