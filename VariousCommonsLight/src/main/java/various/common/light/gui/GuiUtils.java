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

import various.common.light.i18n.I18n;

import java.awt.AWTException;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dialog;
import java.awt.Dialog.ModalityType;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Frame;
import java.awt.Graphics2D;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.InputEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionAdapter;
import java.awt.event.MouseMotionListener;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JRootPane;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import javax.swing.JViewport;
import javax.swing.RootPaneContainer;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;
import javax.swing.UIManager;
import javax.swing.text.BadLocationException;
import javax.swing.text.JTextComponent;

import various.common.light.files.om.FileNamed;
import various.common.light.gui.dialogs.msg.JOptionHelper;
import various.common.light.utility.log.SafeLogger;
import various.common.light.utility.manipulation.ImageWorker;
import various.common.light.utility.string.KeyVal;
import various.common.light.utility.string.StringWorker;
import various.common.light.utility.string.StringWorker.EOL;

public class GuiUtils {

	// INItializer logger creation
	static SafeLogger logger = new SafeLogger(GuiUtils.class);

	public static final Cursor CURSOR_WAIT = Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR);
	public static final Cursor CURSOR_DEFAULT = Cursor.getDefaultCursor();
	public static final Cursor CURSOR_TEXT = new Cursor(Cursor.TEXT_CURSOR);
	public static final Cursor CURSOR_HAND = new Cursor(Cursor.HAND_CURSOR);
	public static final Cursor CURSOR_CROSS = new Cursor(Cursor.CROSSHAIR_CURSOR);

	public static final Dimension DEF_CUSTOM_CURSOR_SIZE = new Dimension(8, 8);

	public static JOptionHelper dialogHelper = new JOptionHelper(null);

	/**
	 * Retrieve selected text from JTextaea if something is selected, else retrieve
	 * all text
	 *
	 * @param source
	 * @return
	 */
	public static String getSelectedOrAllText(JTextArea source) {
		String selection = source.getSelectedText();
		return selection == null ? source.getText() : selection;
	}

	/** true if toSearch is a direct child of container */
	public static boolean checkIfComponentContains(Container container, Component toSearch) {
		return Arrays.asList(container.getComponents()).contains(toSearch);
	}

	/** Sends WINDOW_CLOSING (so the window listeners run) and disposes the window */
	static void closeWindow(Window target) {
		target.dispatchEvent(new WindowEvent(target, WindowEvent.WINDOW_CLOSING));
		target.dispose();
	}

	/**
	 * Listener for a component under a popup window: a click outside the window closes it. Once the window is gone
	 * the listener removes itself from the component.
	 */
	public static MouseListener getClickOutDisposeListener(final JFrame target) {
		return new MouseAdapter() {
			@Override
			public void mouseReleased(final MouseEvent e) {
				Point onScreen = e.getLocationOnScreen();
				SwingUtilities.invokeLater(() -> {
					if (target == null || !target.isDisplayable()) {
						((Component) e.getSource()).removeMouseListener(this);
					} else if (!target.getBounds().contains(onScreen)) {
						closeWindow(target);
					}
				});
			}
		};
	}

	public static void forceToFront(Window target) {
		forceToFront(target, null);
	}

	public static void forceToFront(Window target, Component mouseMouseOn) {

		if (target != null) {
			boolean alwayOnTopBackup = target.isAlwaysOnTop();
			target.setAlwaysOnTop(!alwayOnTopBackup);
			target.toBack();
			target.toFront();
			target.setAlwaysOnTop(alwayOnTopBackup);

			if (mouseMouseOn != null) {
				SwingUtilities.invokeLater(() -> {
					mouseMove(getCenter(mouseMouseOn));
					mouseClick();
				});
			}
		}
	}

	public static Point getCenter(Component comp) {

		if (comp == null)
			return null;

		Rectangle bounds = comp.getBounds();
		return new Point(bounds.x + bounds.width / 2, bounds.y + bounds.height / 2);
	}

	/** Moves the real mouse there and clicks (Robot: real input, never in tests) */
	public static void mouseClick(int x, int y) {
		withRobot(bot -> {
			bot.mouseMove(x, y);
			click(bot);
		});
	}

	/** Clicks where the real mouse is */
	public static void mouseClick() {
		withRobot(GuiUtils::click);
	}

	public static void mouseMove(Point p) {
		if (p != null) {
			mouseMove(p.x, p.y);
		}
	}

	public static void mouseMove(int x, int y) {
		withRobot(bot -> bot.mouseMove(x, y));
	}

	private static void click(Robot bot) {
		bot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
		bot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
	}

	private static void withRobot(Consumer<Robot> action) {
		try {
			action.accept(new Robot());
		} catch (AWTException | SecurityException e) {
			logger.error("Cannot use the mouse", e);
		}
	}

	/** The window closes as soon as the component loses the focus */
	public static FocusListener getFocusOutDisposeListener(final JFrame target) {
		return new FocusAdapter() {
			@Override
			public void focusLost(FocusEvent e) {
				SwingUtilities.invokeLater(() -> {
					if (target != null) {
						closeWindow(target);
					}
				});
			}
		};
	}

	public static boolean isFocusedOnTop(Window window) {
		return window.getFocusOwner() != null && window.isFocusableWindow();
	}

	public static void giveFocusToComponent(Component component) {
		if (component == null)
			return;

		SwingUtilities.invokeLater(() -> {
			if (component instanceof JTextComponent)
				((JTextComponent) component).setRequestFocusEnabled(true);

			if (component instanceof Window)
				((Window) component).toFront();

			component.requestFocus();
			component.requestFocusInWindow();
		});
	}

	/**
	 * The window closes when the mouse, after being over it, leaves it (positions on screen). Once the window is gone
	 * the listener removes itself from the component.
	 */
	public static MouseMotionListener getMouseExitedDisposeListener(final JFrame target) {
		return new MouseMotionAdapter() {
			private boolean mouseEntered = false;

			@Override
			public void mouseMoved(final MouseEvent e) {
				Point onScreen = e.getLocationOnScreen();
				SwingUtilities.invokeLater(() -> {
					if (!target.isDisplayable()) {
						((Component) e.getSource()).removeMouseMotionListener(this);
					} else if (target.getBounds().contains(onScreen)) {
						mouseEntered = true;
					} else if (mouseEntered) {
						closeWindow(target);
					}
				});
			}
		};
	}

	/** Runs the action on a new thread, started now or later on the EDT; if not async waits for it to end */
	public static void launchRunnable(Runnable action, final boolean async, boolean invokeLater, boolean daemon) {
		Runnable r = () -> {
			Thread t = new Thread(action);
			t.setDaemon(daemon);
			t.start();
			if (!async) {
				try {
					t.join();
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					logger.error("can't join thread!", e);
				}
			}
		};
		if (invokeLater) {
			SwingUtilities.invokeLater(r);
		} else {
			r.run();
		}
	}

	/** Starts the action on a new thread once the EDT has processed the pending events */
	public static void launchThreadSafeSwing(Runnable threadAction) {
		SwingUtilities.invokeLater(() -> new Thread(threadAction).start());
	}

	public static void fireActionListener(ActionListener listener, Component nullableTarget) {
		nullableTarget = nullableTarget == null ? new JButton() : nullableTarget;
		ActionEvent event = new ActionEvent(nullableTarget, ActionEvent.ACTION_PERFORMED, "Anything");
		listener.actionPerformed(event);
	}

	/**
	 * Refresh caret selection in textArea
	 */
	public static void syncCaretPosition(JTextArea target, int start, Integer end) {
		try {
			if (end != null && end != start) {
				target.setSelectionStart(start);
				target.setSelectionEnd(end);
			} else {
				target.setCaretPosition(0);
				target.setCaretPosition(start);
			}
		} catch (Exception e) {
			logger.warn("ERROR setting caret position into textArea miniMap");
		}
	}

	public static void setupTooltips(int delay, int timeout, Font font) {
		setupTooltips(delay, timeout, 1800, font);
	}

	/** Scrolls to the top or to the bottom, later on the EDT */
	public static void scrollJScrollPane(JScrollPane scrollPane, boolean bottom) {
		SwingUtilities.invokeLater(() -> {
			JScrollBar vertical = scrollPane.getVerticalScrollBar();
			vertical.setValue(bottom ? vertical.getMaximum() : vertical.getMinimum());
		});
	}

	/** Scrolls the view by increment pixels, never beyond the start or the end of the content */
	public static void scrollJscrollPane(JScrollPane scrollPane, int increment, boolean verticalScroll) {
		JViewport viewport = scrollPane.getViewport();
		Point view = viewport.getViewPosition();
		Dimension content = viewport.getViewSize();
		Dimension extent = viewport.getExtentSize();
		if (verticalScroll) {
			view.y = clamp(view.y + increment, 0, content.height - extent.height);
		} else {
			view.x = clamp(view.x + increment, 0, content.width - extent.width);
		}
		viewport.setViewPosition(view);
	}

	private static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(value, Math.max(min, max)));
	}

	/** No background, no border: only text and icon are painted */
	public static void makeTransparent(AbstractButton targetButton) {
		targetButton.setOpaque(false);
		targetButton.setContentAreaFilled(false);
		targetButton.setBorderPainted(false);
	}

	public static void makeTransparentJButton(JButton targetButton) {
		makeTransparent(targetButton);
	}

	public static void makeTransparentJToggleButton(JToggleButton targetButton) {
		makeTransparent(targetButton);
	}

	/** Moves toFront over frame, then (later on the EDT) changes the state of frame (JFrame.MAXIMIZED_BOTH...) and brings toFront to the front */
	public static void changeFrameStateLaterUnchecked(JFrame frame, JFrame toFront, int finalState) {
		if (frame == null || toFront == null) {
			return;
		}
		toFront.setLocationRelativeTo(frame);
		changeFrameStateLater(frame, toFront, finalState);
	}

	/** Later on the EDT changes the state of frame (JFrame.MAXIMIZED_BOTH...) and brings toFront (if any) to the front */
	public static void changeFrameStateLaterUnchecked(JFrame frame, JDialog toFront, int finalState) {
		changeFrameStateLater(frame, toFront, finalState);
	}

	private static void changeFrameStateLater(JFrame frame, Window toFront, int finalState) {
		SwingUtilities.invokeLater(() -> {
			frame.setExtendedState(finalState);
			if (toFront != null) {
				toFront.toFront();
			}
		});
	}

	public static boolean removeKeyListeners(Component target) {
		if (target == null) {
			return false;
		}
		for (KeyListener key : target.getKeyListeners()) {
			target.removeKeyListener(key);
		}
		return true;
	}

	/** false (and nothing changes) when there is no icon */
	public static boolean setFrameIcon(Image icon, JFrame frameToSet) {
		if (icon == null) {
			return false;
		}
		frameToSet.setIconImage(icon);
		return true;
	}

	public static boolean setFrameIcon(ImageIcon icon, JFrame frameToSet) {
		return icon != null && setFrameIcon(icon.getImage(), frameToSet);
	}

	/** Icon read from a file path */
	public static void setFrameIcon(String icon, JFrame frameToSet) {
		frameToSet.setIconImage(new ImageIcon(icon).getImage());
	}

	public static void setFrameIcon(String icon, Dialog frameToSet) {
		frameToSet.setIconImage(new ImageIcon(icon).getImage());
	}

	/**
	 * this method makes the current frame that's invoking this method to move on
	 * same monitor as the given frame
	 *
	 * @param frame his monitor will be the target for the current window
	 * @return the found graphicsDevice obj of target frame
	 */
	public static GraphicsDevice showOnSameScreen(JFrame son, Window frame) {
		GraphicsDevice result = frame.getGraphicsConfiguration().getDevice();
		son.setLocationRelativeTo(frame);

		return result;
	}

	/**
	 * Use JFrame states as state to modify a frame (icon, maximized, etc,...) with
	 * invokeLater built in. Prevent maximize if before was not maxified
	 *
	 * <b>if toFront is not null it will be take to front last</b>
	 */
	public static void extendFramesAndMoveToTop(JFrame frame, JFrame toFront, int finalState) {

		if (frame == null || toFront == null) {
			return;
		}

		toFront.setLocationRelativeTo(frame);
		frame.setExtendedState(finalState);
		toFront.setExtendedState(finalState);
		toFront.toFront();
	}

	public static Dimension getScreenSize() {
		try {
			return Toolkit.getDefaultToolkit().getScreenSize();
		} catch (Throwable e) {
			GraphicsDevice gd = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
			int width = gd.getDisplayMode().getWidth();
			int height = gd.getDisplayMode().getHeight();
			return new Dimension(width, height);
		}
	}

	public static Dimension makeFullScreen(Component element) {
		// Dimension screen = getScreenSize(element);
		Dimension returnDim = new Dimension(element.getWidth(), element.getHeight());
		if (element instanceof JFrame) {
			((JFrame) element).setUndecorated(true);
		}
		// element.setMinimumSize(screen);
		return returnDim;
	}

	public static Dimension getScreenSize(Component frame) {
		return getRealScreenSize(frame);
	}

	public static Dimension getRealScreenSize(Component frame) {
		Rectangle bounds = frame.getGraphicsConfiguration().getBounds();
		return new Dimension(bounds.width, bounds.height);
	}

	public static Dimension getScreenSizePerc(int factorPerc, JFrame frame) {
		Dimension screen = getScreenSize(frame);
		int w = (screen.width * factorPerc) / 100;
		int h = (screen.height * factorPerc) / 100;
		return new Dimension(w, h);
	}

	public static Dimension getScreenSizePerc(int factorPerc) {
		Dimension screen = getScreenSize();
		int w = (screen.width * factorPerc) / 100;
		int h = (screen.height * factorPerc) / 100;
		return new Dimension(w, h);
	}

	public static Dimension getScreenSize(int marginLeftRight) {
		Dimension screen = getScreenSize();
		return new Dimension(screen.width - (marginLeftRight + marginLeftRight), screen.height);
	}

	/**
	 * Bounds of the monitor where a window must be placed: the one hosting it when it is already visible,
	 * otherwise the monitor last used by the main ScreepT window (so launcher, plugin manager, progress bars and
	 * dialogs always open where the application opens).
	 */
	public static Rectangle getTargetScreenBounds(Component component) {
		if (component != null && component.isShowing() && component.getGraphicsConfiguration() != null) {
			return component.getGraphicsConfiguration().getBounds();
		}
		return ScreenMemory.getLastScreenBounds();
	}

	/** Size = percentSize % of the monitor (see {@link #getTargetScreenBounds}), centered on it */
	public static void centerComponent(Component targetComponent, int percentSize) {
		if (targetComponent != null) {
			Rectangle screen = getTargetScreenBounds(targetComponent);
			centerComponent(targetComponent, (int) (screen.width * (percentSize / 100f)), (int) (screen.height * (percentSize / 100f)));
		}
	}

	/** Size W x H centered on its monitor (see {@link #getTargetScreenBounds}) */
	public static void centerComponent(Component targetFrame, int W, int H) {
		if (targetFrame != null) {
			Rectangle screen = getTargetScreenBounds(targetFrame);
			targetFrame.setBounds(screen.x + (screen.width - W) / 2, screen.y + (screen.height - H) / 2, W, H);
		}
	}

	/** Centered on its monitor, size unchanged */
	public static void centerComponent(Component targetFrame) {
		if (targetFrame != null) {
			centerComponent(targetFrame, targetFrame.getWidth(), targetFrame.getHeight());
		}
	}

	public static void centerFrame(JFrame targetFrame, int percentSize) {
		centerComponent(targetFrame, percentSize);
	}

	public static void centerFrame(JFrame targetFrame, int W, int H) {
		centerComponent(targetFrame, W, H);
	}

	/** Moves the component by the given amount, keeping it inside its monitor (see {@link #getTargetScreenBounds}) */
	public static void moveFrame(Component element, int xDiff, int yDiff) {
		if (element != null) {
			Rectangle screen = getTargetScreenBounds(element);
			int x = clamp(element.getX() + xDiff, screen.x, screen.x + screen.width - element.getWidth());
			int y = clamp(element.getY() + yDiff, screen.y, screen.y + screen.height - element.getHeight());
			element.setLocation(x, y);
		}
	}

	public static void openInFileSystem(File destination) {
		if (destination != null && destination.exists()) {
			try {
				if (isWindows()) {
					openInFileSystemWin(destination);
				} else if (destination.isDirectory()) {
					openWithDesktop(destination);
				} else {
					openWithDesktop(destination.getAbsoluteFile().getParentFile());
				}
				logger.debug(destination.getAbsolutePath() + " Opened in system explorer");

			} catch (IOException e1) {
				logger.error("Error opening folder in system explorer !", e1);
			}
		}
	}

	/** Some Linux desktops have no support for {@link Desktop} (it throws unchecked exceptions too): there xdg-open does the same */
	private static void openWithDesktop(File destination) throws IOException {
		try {
			Desktop.getDesktop().open(destination);
		} catch (IOException | RuntimeException e) {
			if (!System.getProperty("os.name", "generic").toLowerCase(Locale.ENGLISH).contains("linux")) {
				throw e;
			}
			logger.debug("Desktop not available, trying xdg-open: " + e.getMessage());
			new ProcessBuilder("xdg-open", destination.getAbsolutePath()).start();
		}
	}

	private static boolean isWindows() {
		String osNameShort = System.getProperty("os.name", "generic").toLowerCase(Locale.ENGLISH);
		return osNameShort.indexOf("win") >= 0;
	}

	/**
	 * View the file with windows explorer, selecting the given file
	 */
	public static void openInFileSystemWin(File destination) {
		String path;
		try {
			path = destination.getCanonicalPath();
			// separate arguments: a single line would lose the double spaces of the path
			new ProcessBuilder("explorer.exe", "/select,", "\"" + path + "\"").start();
		} catch (IOException e) {
			logger.error("Error opening in file system", e);
		}
	}

	public static void openWithSystemDefault(File destination) {
		if (destination != null && destination.exists()) {
			try {
				openWithDesktop(destination);
				logger.debug(destination.getAbsolutePath() + " Opened with default application");

			} catch (IOException e1) {
				logger.error("Error opening folder in system explorer !", e1);
			}
		}
	}

	public static void setCursor(JFrame frame, Cursor cursor) {
		if (frame != null) {
			RootPaneContainer root = (RootPaneContainer) frame.getRootPane().getTopLevelAncestor();
			root.getGlassPane().setCursor(cursor);
			root.getGlassPane().setVisible(true);
		}
	}

	public static void setCursor(JRootPane frame, Cursor cursor) {
		if (frame != null) {
			RootPaneContainer root = (RootPaneContainer) frame.getTopLevelAncestor();
			root.getGlassPane().setCursor(cursor);
			root.getGlassPane().setVisible(true);
		}
	}

	public static void clickAndTriggerCheckbox(JCheckBox checkbox, boolean triggerUncheckAction) {
		if (checkbox != null) {
			checkbox.setSelected(triggerUncheckAction);
			checkbox.doClick(0);
		}
	}

	public static void selectAllText(JTextComponent field) {
		if (field != null) {
			field.requestFocus();
			field.setSelectionStart(0);
			field.setSelectionEnd(field.getText().length());
		}
	}

	/**
	 * Duplicates the line of the caret, or all the lines touched by the selection, inserting the copy after them
	 * (upDirection false) or before them (upDirection true). The last line of the text, that has no new line, gets one.
	 *
	 * @return false if the text could not be changed
	 */
	public static boolean duplicateTextAreaCurrentLine(JTextArea textArea, boolean upDirection) throws BadLocationException {
		int from = Math.min(textArea.getSelectionStart(), textArea.getSelectionEnd());
		int to = Math.max(textArea.getSelectionStart(), textArea.getSelectionEnd());
		int firstLine = textArea.getLineOfOffset(from);
		int lastLine = textArea.getLineOfOffset(to);
		if (lastLine > firstLine && to == textArea.getLineStartOffset(lastLine)) {
			lastLine--; // selection that ends at the start of a line does not touch that line
		}
		int start = textArea.getLineStartOffset(firstLine);
		int end = textArea.getLineEndOffset(lastLine);
		String block = textArea.getText(start, end - start);
		if (block.endsWith("\n")) {
			return insertLineIntoTextArea(upDirection ? start : end, block, textArea);
		}
		// last line of the text
		return upDirection ? insertLineIntoTextArea(start, block + "\n", textArea) : insertLineIntoTextArea(end, "\n" + block, textArea);
	}

	public static Image iconToImage(Icon source) {

		if (source == null)
			return null;

		if (source instanceof ImageIcon) {
			return ((ImageIcon) source).getImage();
		} else {
			// translucent: the transparent pixels of the icon must not become black
			BufferedImage image = new BufferedImage(Math.max(1, source.getIconWidth()), Math.max(1, source.getIconHeight()), BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = image.createGraphics();
			source.paintIcon(null, g, 0, 0);
			g.dispose();
			return image;
		}
	}

	/**
	 * Insert a the given string at the given caret position offset.
	 *
	 * @param caretPosStart the caret start position
	 * @param newLine       the string to insert
	 * @param textArea      the target textarea to insert into
	 *
	 * @return true if line has been inserted, false if not
	 */
	public static boolean insertLineIntoTextArea(int caretPosStart, String newLine, JTextArea textArea) {
		try {
			textArea.getDocument().insertString(caretPosStart, newLine, null);
			return true;
		} catch (Exception e) {
			logger.error("Cannot insert line at caret n°: " + caretPosStart + "TextArea length is: "
					+ textArea.getText().length());
			return false;
		}
	}

	public static void setupTooltips(int delay, int timeout, int reshowDelay, Font font) {
		// Tooltip General settings
		ToolTipManager.sharedInstance().setInitialDelay(delay);
		ToolTipManager.sharedInstance().setDismissDelay(timeout);
		ToolTipManager.sharedInstance().setReshowDelay(reshowDelay);
		UIManager.put("ToolTip.font", font);
	}

	public static void centerComponent(Component targetFrame, Dimension dimension) {
		centerComponent(targetFrame, dimension.width, dimension.height);
	}

	public static int getFirstIndexMatchFromFileNamedCombo(JComboBox<FileNamed> comboBox, String match) {
		if (comboBox == null || match == null) {
			return -1;
		}
		for (int i = 0; i < comboBox.getItemCount(); i++) {
			if (comboBox.getItemAt(i).getFileName().equals(match)) {
				return i;
			}
		}

		return -1;
	}

	public static Frame getTopFrame() {
		Frame[] frames = Frame.getFrames();
		for (int i = 0; i < frames.length; i++) {
			if (frames[i].getFocusOwner() != null) {
				return frames[i];
			}
		}
		if (frames.length > 0) {
			return frames[0];
		}
		return null;
	}

	public static Cursor getCustomCursor(String imgPath, Dimension size) {
		Dimension correctSize = size;
		if (correctSize == null) {
			correctSize = DEF_CUSTOM_CURSOR_SIZE;
		}

		Cursor result = CURSOR_DEFAULT;
		try {
			Point hotSpot = new Point(0, 0);
			BufferedImage cursorImg = ImageIO.read(new File(imgPath));
			cursorImg = ImageWorker.scaleImage(cursorImg, BufferedImage.TYPE_4BYTE_ABGR_PRE, correctSize.width,
					correctSize.height);
			result = Toolkit.getDefaultToolkit().createCustomCursor(cursorImg, hotSpot, imgPath);
		} catch (Exception e) {
			logger.error("", e);
		}

		return result;
	}

	public static void manageFormatterException(Exception e, String extension) {
		// SoundsManager.playSound(SoundsConfigurator.ERROR, null);
		String exception = Arrays.deepToString(e.getStackTrace());
		logger.error("error formatting " + extension + " string !", e);
		dialogHelper.errorScroll(I18n.fmt("msg.error_reading_format", extension, exception), I18n.t("msg.format_error"));
	}

	public static String encapsulateInHtml(String original) {
		return "<html>" + original + "</html>";
	}

	public static String getAsHtmlList(List<String> originals) {
		StringBuilder builder = new StringBuilder();
		if (originals != null) {

			for (String original : originals) {
				builder.append("<li>").append(original).append("</li>");
			}
		}

		return "<ul>" + builder.toString() + "</ul>";
	}

	/** {@code <tag key="value" ...>original</tag>}; values are not escaped */
	public static String encapsulateInTag(String original, String tag, List<KeyVal> attributes) {
		String trimmedTag = StringWorker.trimToEmpty(tag);
		StringBuilder open = new StringBuilder("<").append(trimmedTag);
		if (attributes != null) {
			for (KeyVal keyVal : attributes) {
				if (keyVal != null) {
					open.append(' ').append(StringWorker.trimToEmpty(keyVal.key)).append("=\"").append(StringWorker.trimToEmpty(keyVal.value)).append('"');
				}
			}
		}
		return open.append('>').append(original).append("</").append(trimmedTag).append('>').toString();
	}

	public static String encapsulateInTag(String original, String tag) {
		return encapsulateInTag(original, tag, null);
	}

	public static String encapsulateInAnchorTag(String original, String link, boolean newTab) {
		String newTabStr = newTab ? "target=\"_blank\"" : "";
		return "<a href=\"" + link + "\" " + newTabStr + ">" + original + "</a>";
	}

	public static String encapsulateInTagPre(String original, String tag) {

		return encapsulateInTag(encapsulateInTag(original, tag) + EOL.CRLF.eol, "pre");
	}

	public static void addEscAdapter(Window window) {

		if (window == null) {
			return;
		}

		window.addKeyListener(new KeyAdapter() {
			@Override
			public void keyReleased(KeyEvent e) {
				if (e.getKeyCode() == KeyEvent.VK_ESCAPE && !e.isControlDown() && !e.isAltDown() && !e.isShiftDown()) {
					logger.debug("ESCAPE pressed.. closing window!");
					window.dispatchEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSING));
				}
			}
		});
	}

	public static void setDialogModalType(Dialog target, ModalityType type) {
		setDialogModalType(target, type, false);
	}

	public static void setDialogModalType(Dialog target, ModalityType type, boolean switchVisible) {

		launchThreadSafeSwing(() -> {
			boolean wasVisible = target.isVisible();

			if (switchVisible)
				target.setVisible(!wasVisible);

			target.setModalityType(type);
			target.setModal(!ModalityType.MODELESS.equals(type));

			if (switchVisible)
				target.setVisible(wasVisible);
		});
	}

}
