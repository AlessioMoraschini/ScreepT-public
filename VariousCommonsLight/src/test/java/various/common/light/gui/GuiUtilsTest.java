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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Image;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

import various.common.light.files.om.FileNamed;
import various.common.light.utility.string.KeyVal;

/** Behaviour of GuiUtils without showing windows nor moving the real mouse */
public class GuiUtilsTest {

	@BeforeClass
	public static void needsScreen() {
		Assume.assumeFalse(java.awt.GraphicsEnvironment.isHeadless());
	}

	private static void flushEdt() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
		});
	}

	private static String duplicate(String text, int selStart, int selEnd, boolean up) throws Exception {
		JTextArea area = new JTextArea(text);
		area.setSelectionStart(selStart);
		area.setSelectionEnd(selEnd);
		assertTrue(GuiUtils.duplicateTextAreaCurrentLine(area, up));
		return area.getText();
	}

	@Test
	public void duplicateLine() throws Exception {
		assertEquals("a\nb\nb\nc", duplicate("a\nb\nc", 2, 2, false));
		assertEquals("a\nb\nb\nc", duplicate("a\nb\nc", 3, 3, true));
		// last line, no new line at the end: it used to become "cc"
		assertEquals("a\nc\nc", duplicate("a\nc", 3, 3, false));
		assertEquals("a\nc\nc", duplicate("a\nc", 2, 2, true));
		assertEquals("only\nonly", duplicate("only", 0, 0, false));
		assertEquals("\n", duplicate("", 0, 0, false));
	}

	@Test
	public void duplicateSelectedLines() throws Exception {
		// selection inside lines 1..2: whole lines are copied, after them or before them
		assertEquals("ab\ncd\nab\ncd\nef", duplicate("ab\ncd\nef", 1, 4, false));
		assertEquals("ab\ncd\nab\ncd\nef", duplicate("ab\ncd\nef", 1, 4, true));
		// selection ending at the start of a line does not take that line
		assertEquals("ab\ncd\nab\ncd\nef", duplicate("ab\ncd\nef", 0, 6, false));
		// backwards selection
		JTextArea area = new JTextArea("ab\ncd");
		area.setCaretPosition(5);
		area.moveCaretPosition(0);
		GuiUtils.duplicateTextAreaCurrentLine(area, false);
		assertEquals("ab\ncd\nab\ncd", area.getText());
	}

	@Test
	public void insertLine() {
		JTextArea area = new JTextArea("xy");
		assertTrue(GuiUtils.insertLineIntoTextArea(1, "-", area));
		assertEquals("x-y", area.getText());
		assertFalse(GuiUtils.insertLineIntoTextArea(99, "-", area));
		assertEquals("x-y", area.getText());
	}

	@Test
	public void selectedOrAllTextAndSelectAll() {
		JTextArea area = new JTextArea("hello world");
		assertEquals("hello world", GuiUtils.getSelectedOrAllText(area));
		area.select(0, 5);
		assertEquals("hello", GuiUtils.getSelectedOrAllText(area));
		GuiUtils.selectAllText(area);
		assertEquals("hello world", area.getSelectedText());
		GuiUtils.selectAllText(null);
	}

	@Test
	public void caretSync() {
		JTextArea area = new JTextArea("0123456789");
		GuiUtils.syncCaretPosition(area, 2, 5);
		assertEquals("234", area.getSelectedText());
		GuiUtils.syncCaretPosition(area, 4, 4);
		assertEquals(4, area.getCaretPosition());
		assertNull(area.getSelectedText());
		GuiUtils.syncCaretPosition(area, 6, null);
		assertEquals(6, area.getCaretPosition());
		GuiUtils.syncCaretPosition(area, 99, null); // out of range: logged, nothing thrown
	}

	@Test
	public void componentContainsOnlyDirectChildren() {
		JPanel panel = new JPanel();
		JPanel inner = new JPanel();
		JLabel deep = new JLabel();
		inner.add(deep);
		panel.add(inner);
		assertTrue(GuiUtils.checkIfComponentContains(panel, inner));
		assertFalse(GuiUtils.checkIfComponentContains(panel, deep));
	}

	@Test
	public void centerOfComponent() {
		JLabel label = new JLabel();
		label.setBounds(10, 20, 100, 50);
		assertEquals(new Point(60, 45), GuiUtils.getCenter(label));
		assertNull(GuiUtils.getCenter(null));
	}

	@Test
	public void actionListenerGetsASourceAnyway() {
		AtomicReference<ActionEvent> got = new AtomicReference<ActionEvent>();
		GuiUtils.fireActionListener(got::set, null);
		assertTrue(got.get().getSource() instanceof JButton);
		JLabel source = new JLabel();
		GuiUtils.fireActionListener(got::set, source);
		assertSame(source, got.get().getSource());
	}

	@Test
	public void scrollStaysInsideTheContent() throws Exception {
		// on the interface thread: from another one its pending layouts could move the view between two checks
		javax.swing.SwingUtilities.invokeAndWait(this::checkScrollStaysInsideTheContent);
	}

	private void checkScrollStaysInsideTheContent() {
		JPanel content = new JPanel();
		content.setPreferredSize(new Dimension(1000, 1000));
		JScrollPane scroll = new JScrollPane(content);
		scroll.setSize(200, 200);
		scroll.doLayout();
		scroll.getViewport().doLayout();
		int maxY = scroll.getViewport().getViewSize().height - scroll.getViewport().getExtentSize().height;
		GuiUtils.scrollJscrollPane(scroll, -50, true);
		assertEquals(0, scroll.getViewport().getViewPosition().y);
		GuiUtils.scrollJscrollPane(scroll, 120, true);
		assertEquals(120, scroll.getViewport().getViewPosition().y);
		GuiUtils.scrollJscrollPane(scroll, 100000, true);
		assertEquals(maxY, scroll.getViewport().getViewPosition().y);
		GuiUtils.scrollJscrollPane(scroll, -30, false);
		assertEquals(0, scroll.getViewport().getViewPosition().x);
		GuiUtils.scrollJscrollPane(scroll, 30, false);
		assertEquals(30, scroll.getViewport().getViewPosition().x);
	}

	@Test
	public void scrollToTopOrBottomLater() throws Exception {
		JPanel content = new JPanel();
		content.setPreferredSize(new Dimension(100, 1000));
		JScrollPane scroll = new JScrollPane(content);
		scroll.setSize(200, 200);
		scroll.doLayout();
		scroll.getViewport().doLayout();
		javax.swing.JScrollBar bar = scroll.getVerticalScrollBar();
		GuiUtils.scrollJScrollPane(scroll, true);
		flushEdt();
		assertEquals(bar.getMaximum() - bar.getVisibleAmount(), bar.getValue());
		assertTrue(bar.getValue() > 0);
		GuiUtils.scrollJScrollPane(scroll, false);
		flushEdt();
		assertEquals(0, scroll.getVerticalScrollBar().getValue());
	}

	@Test
	public void transparentButtons() {
		JButton button = new JButton();
		JToggleButton toggle = new JToggleButton();
		GuiUtils.makeTransparentJButton(button);
		GuiUtils.makeTransparentJToggleButton(toggle);
		for (javax.swing.AbstractButton b : Arrays.asList(button, toggle)) {
			assertFalse(b.isOpaque());
			assertFalse(b.isContentAreaFilled());
			assertFalse(b.isBorderPainted());
		}
	}

	@Test
	public void checkboxClickRunsItsAction() {
		JCheckBox box = new JCheckBox();
		AtomicInteger actions = new AtomicInteger();
		box.addActionListener(e -> actions.incrementAndGet());
		GuiUtils.clickAndTriggerCheckbox(box, true);
		assertEquals(1, actions.get());
		assertFalse(box.isSelected()); // set to true, then the click toggles it
		GuiUtils.clickAndTriggerCheckbox(null, true);
	}

	@Test
	public void keyListenersRemoved() {
		JLabel label = new JLabel();
		label.addKeyListener(new java.awt.event.KeyAdapter() {
		});
		assertTrue(GuiUtils.removeKeyListeners(label));
		assertEquals(0, label.getKeyListeners().length);
		assertFalse(GuiUtils.removeKeyListeners(null));
	}

	@Test
	public void iconToImageKeepsTransparency() {
		assertNull(GuiUtils.iconToImage(null));
		Image plain = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);
		assertSame(plain, GuiUtils.iconToImage(new ImageIcon(plain)));
		Icon painted = new Icon() {
			@Override
			public void paintIcon(Component c, java.awt.Graphics g, int x, int y) {
				g.setColor(java.awt.Color.RED);
				g.fillRect(0, 0, 1, 1);
			}

			@Override
			public int getIconWidth() {
				return 3;
			}

			@Override
			public int getIconHeight() {
				return 2;
			}
		};
		BufferedImage image = (BufferedImage) GuiUtils.iconToImage(painted);
		assertEquals(3, image.getWidth());
		assertEquals(0xFFFF0000, image.getRGB(0, 0));
		assertEquals(0, image.getRGB(2, 1) >>> 24); // was black before
	}

	@Test
	public void htmlHelpers() {
		assertEquals("<html>x</html>", GuiUtils.encapsulateInHtml("x"));
		assertEquals("<ul><li>a</li><li>b</li></ul>", GuiUtils.getAsHtmlList(Arrays.asList("a", "b")));
		assertEquals("<ul></ul>", GuiUtils.getAsHtmlList(null));
		assertEquals("<div>x</div>", GuiUtils.encapsulateInTag("x", " div "));
		assertEquals("<a href=\"u\" class=\"c\">x</a>", GuiUtils.encapsulateInTag("x", "a",
				Arrays.asList(new KeyVal("href", "u"), null, new KeyVal(" class", "c "))));
		assertEquals("<a href=\"l\" target=\"_blank\">x</a>", GuiUtils.encapsulateInAnchorTag("x", "l", true));
		assertEquals("<a href=\"l\" >x</a>", GuiUtils.encapsulateInAnchorTag("x", "l", false));
		assertEquals("<pre><b>x</b>\r\n</pre>", GuiUtils.encapsulateInTagPre("x", "b"));
	}

	@Test
	public void comboMatchByFileName() {
		JComboBox<FileNamed> combo = new JComboBox<FileNamed>();
		combo.addItem(new FileNamed(new java.io.File("a.txt")));
		combo.addItem(new FileNamed(new java.io.File("b.txt")));
		assertEquals(1, GuiUtils.getFirstIndexMatchFromFileNamedCombo(combo, "b.txt"));
		assertEquals(-1, GuiUtils.getFirstIndexMatchFromFileNamedCombo(combo, "c.txt"));
		assertEquals(-1, GuiUtils.getFirstIndexMatchFromFileNamedCombo(null, "a.txt"));
		assertEquals(-1, GuiUtils.getFirstIndexMatchFromFileNamedCombo(combo, null));
	}

	@Test
	public void customCursorFallsBackToDefault() {
		assertSame(GuiUtils.CURSOR_DEFAULT, GuiUtils.getCustomCursor("missing-file.png", null));
	}

	@Test
	public void tooltipsSetup() {
		java.awt.Font font = new java.awt.Font(java.awt.Font.DIALOG, java.awt.Font.PLAIN, 11);
		GuiUtils.setupTooltips(10, 20, font);
		assertEquals(10, javax.swing.ToolTipManager.sharedInstance().getInitialDelay());
		assertEquals(20, javax.swing.ToolTipManager.sharedInstance().getDismissDelay());
		assertEquals(1800, javax.swing.ToolTipManager.sharedInstance().getReshowDelay());
		assertSame(font, UIManager.get("ToolTip.font"));
	}

	@Test
	public void screenSizes() {
		Dimension screen = GuiUtils.getScreenSize();
		assertEquals(new Dimension(screen.width / 2, screen.height / 2), GuiUtils.getScreenSizePerc(50));
		assertEquals(new Dimension(screen.width - 20, screen.height), GuiUtils.getScreenSize(10));
		JFrame frame = new JFrame();
		try {
			Rectangle bounds = frame.getGraphicsConfiguration().getBounds();
			assertEquals(bounds.getSize(), GuiUtils.getScreenSize(frame));
			assertEquals(new Dimension(bounds.width / 4, bounds.height / 4), GuiUtils.getScreenSizePerc(25, frame));
		} finally {
			frame.dispose();
		}
	}

	@Test
	public void centeringAndMovingStayOnTheMonitor() {
		JFrame frame = new JFrame();
		try {
			Rectangle screen = GuiUtils.getTargetScreenBounds(frame);
			GuiUtils.centerComponent(frame, 200, 100);
			assertEquals(new Rectangle(screen.x + (screen.width - 200) / 2, screen.y + (screen.height - 100) / 2, 200, 100), frame.getBounds());
			GuiUtils.centerFrame(frame, 50);
			assertEquals(new Dimension((int) (screen.width * .5f), (int) (screen.height * .5f)), frame.getSize());
			frame.setSize(300, 200);
			GuiUtils.centerComponent(frame);
			assertEquals(new Point(screen.x + (screen.width - 300) / 2, screen.y + (screen.height - 200) / 2), frame.getLocation());
			GuiUtils.centerComponent(frame, new Dimension(100, 100));
			assertEquals(new Dimension(100, 100), frame.getSize());

			GuiUtils.moveFrame(frame, -100000, -100000);
			assertEquals(new Point(screen.x, screen.y), frame.getLocation());
			GuiUtils.moveFrame(frame, 100000, 100000);
			assertEquals(new Point(screen.x + screen.width - 100, screen.y + screen.height - 100), frame.getLocation());
			GuiUtils.moveFrame(frame, -10, -5);
			assertEquals(new Point(screen.x + screen.width - 110, screen.y + screen.height - 105), frame.getLocation());
			GuiUtils.moveFrame(null, 1, 1);
			GuiUtils.centerComponent(null, 50);
		} finally {
			frame.dispose();
		}
	}

	@Test
	public void frameIcons() {
		JFrame frame = new JFrame();
		try {
			Image icon = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
			assertFalse(GuiUtils.setFrameIcon((Image) null, frame));
			assertFalse(GuiUtils.setFrameIcon((ImageIcon) null, frame));
			assertTrue(GuiUtils.setFrameIcon(icon, frame));
			assertSame(icon, frame.getIconImage());
			assertTrue(GuiUtils.setFrameIcon(new ImageIcon(icon), frame));
			GuiUtils.setFrameIcon("missing.png", frame);
			assertNotNull(frame.getIconImage());
		} finally {
			frame.dispose();
		}
	}

	private static int closed(JFrame frame) {
		return ((AtomicInteger) frame.getRootPane().getClientProperty("count")).get();
	}

	private static JFrame popup() {
		JFrame frame = new JFrame();
		frame.getRootPane().putClientProperty("count", new AtomicInteger());
		frame.addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosing(WindowEvent e) {
				((AtomicInteger) frame.getRootPane().getClientProperty("count")).incrementAndGet();
			}
		});
		frame.setBounds(100, 100, 200, 200);
		frame.pack(); // displayable, never shown
		frame.setBounds(100, 100, 200, 200);
		return frame;
	}

	private static MouseEvent mouse(Component source, int id, int screenX, int screenY) {
		return new MouseEvent(source, id, 0, 0, 0, 0, screenX, screenY, 1, false, MouseEvent.BUTTON1);
	}

	@Test
	public void escClosesOnlyWithEscape() {
		JFrame frame = popup();
		try {
			GuiUtils.addEscAdapter(frame);
			GuiUtils.addEscAdapter(null);
			KeyListener listener = frame.getKeyListeners()[0];
			listener.keyReleased(new KeyEvent(frame, KeyEvent.KEY_RELEASED, 0, 0, KeyEvent.VK_A, 'a'));
			assertEquals(0, closed(frame)); // any key used to close the window
			listener.keyReleased(new KeyEvent(frame, KeyEvent.KEY_RELEASED, 0, KeyEvent.CTRL_DOWN_MASK, KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED));
			assertEquals(0, closed(frame));
			listener.keyReleased(new KeyEvent(frame, KeyEvent.KEY_RELEASED, 0, 0, KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED));
			assertEquals(1, closed(frame));
		} finally {
			frame.dispose();
		}
	}

	@Test
	public void clickOutsideUsesScreenPositionsAndListenerGoesAwayAfterwards() throws Exception {
		JFrame frame = popup();
		JTextArea under = new JTextArea();
		MouseListener listener = GuiUtils.getClickOutDisposeListener(frame);
		under.addMouseListener(listener);
		// inside the popup on screen (the point relative to the text area is meaningless)
		listener.mouseReleased(mouse(under, MouseEvent.MOUSE_RELEASED, 150, 150));
		flushEdt();
		assertTrue(frame.isDisplayable());
		listener.mouseReleased(mouse(under, MouseEvent.MOUSE_RELEASED, 5, 5));
		flushEdt();
		assertEquals(1, closed(frame));
		assertFalse(frame.isDisplayable());
		listener.mouseReleased(mouse(under, MouseEvent.MOUSE_RELEASED, 5, 5));
		flushEdt();
		assertFalse(Arrays.asList(under.getMouseListeners()).contains(listener));
		assertEquals(1, closed(frame));
	}

	@Test
	public void mouseLeavingThePopupClosesIt() throws Exception {
		JFrame frame = popup();
		JTextArea under = new JTextArea();
		MouseMotionListener listener = GuiUtils.getMouseExitedDisposeListener(frame);
		under.addMouseMotionListener(listener);
		listener.mouseMoved(mouse(under, MouseEvent.MOUSE_MOVED, 5, 5));
		flushEdt();
		assertTrue("outside before entering: stays", frame.isDisplayable());
		listener.mouseMoved(mouse(under, MouseEvent.MOUSE_MOVED, 150, 150));
		listener.mouseMoved(mouse(under, MouseEvent.MOUSE_MOVED, 5, 5));
		flushEdt();
		assertFalse(frame.isDisplayable());
		listener.mouseMoved(mouse(under, MouseEvent.MOUSE_MOVED, 5, 5));
		flushEdt();
		assertFalse(Arrays.asList(under.getMouseMotionListeners()).contains(listener));
	}

	@Test
	public void focusLostClosesThePopup() throws Exception {
		JFrame frame = popup();
		GuiUtils.getFocusOutDisposeListener(frame).focusLost(new java.awt.event.FocusEvent(new JLabel(), java.awt.event.FocusEvent.FOCUS_LOST));
		flushEdt();
		assertEquals(1, closed(frame));
		assertFalse(frame.isDisplayable());
	}

	@Test
	public void runnablesSyncAndAsync() throws Exception {
		AtomicInteger runs = new AtomicInteger();
		GuiUtils.launchRunnable(runs::incrementAndGet, false, false, true);
		assertEquals(1, runs.get());
		java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(2);
		GuiUtils.launchRunnable(latch::countDown, true, true, true);
		GuiUtils.launchThreadSafeSwing(latch::countDown);
		assertTrue(latch.await(5, java.util.concurrent.TimeUnit.SECONDS));
	}

	@Test
	public void frameStateChangedLater() throws Exception {
		JFrame frame = new JFrame();
		JFrame other = new JFrame();
		try {
			GuiUtils.changeFrameStateLaterUnchecked(frame, other, JFrame.ICONIFIED);
			GuiUtils.changeFrameStateLaterUnchecked(frame, (JFrame) null, JFrame.NORMAL); // ignored
			flushEdt();
			assertEquals(JFrame.ICONIFIED, frame.getExtendedState());
			GuiUtils.changeFrameStateLaterUnchecked(frame, (javax.swing.JDialog) null, JFrame.NORMAL);
			flushEdt();
			assertEquals(JFrame.NORMAL, frame.getExtendedState());
		} finally {
			frame.dispose();
			other.dispose();
		}
	}

	@Test
	public void windowHelpersWithoutShowing() throws Exception {
		JFrame frame = new JFrame();
		JFrame other = new JFrame();
		javax.swing.JDialog dialog = new javax.swing.JDialog(frame);
		try {
			GuiUtils.setCursor(frame, GuiUtils.CURSOR_WAIT);
			assertSame(GuiUtils.CURSOR_WAIT, frame.getGlassPane().getCursor());
			assertTrue(frame.getGlassPane().isVisible());
			GuiUtils.setCursor(frame.getRootPane(), GuiUtils.CURSOR_HAND);
			assertSame(GuiUtils.CURSOR_HAND, frame.getGlassPane().getCursor());
			GuiUtils.setCursor((JFrame) null, GuiUtils.CURSOR_HAND);

			frame.setSize(120, 80);
			assertEquals(new Dimension(120, 80), GuiUtils.makeFullScreen(frame));
			assertTrue(frame.isUndecorated());

			assertSame(frame.getGraphicsConfiguration().getDevice(), GuiUtils.showOnSameScreen(other, frame));
			GuiUtils.extendFramesAndMoveToTop(frame, other, JFrame.ICONIFIED);
			assertEquals(JFrame.ICONIFIED, other.getExtendedState());
			GuiUtils.extendFramesAndMoveToTop(null, other, JFrame.NORMAL);
			assertEquals(JFrame.ICONIFIED, other.getExtendedState());

			GuiUtils.setDialogModalType(dialog, java.awt.Dialog.ModalityType.DOCUMENT_MODAL);
			long end = System.currentTimeMillis() + 5000;
			while (dialog.getModalityType() != java.awt.Dialog.ModalityType.DOCUMENT_MODAL && System.currentTimeMillis() < end) {
				Thread.sleep(10);
			}
			assertTrue(dialog.isModal());
			assertFalse(dialog.isVisible());

			GuiUtils.giveFocusToComponent(null);
			GuiUtils.giveFocusToComponent(new javax.swing.JTextField());
			flushEdt();
			GuiUtils.forceToFront(null);
			GuiUtils.mouseMove(null);
			GuiUtils.openInFileSystem(null);
			GuiUtils.openInFileSystem(new java.io.File("missing-folder-xyz"));
			GuiUtils.openWithSystemDefault(null);
			assertTrue(java.util.Arrays.asList(java.awt.Frame.getFrames()).contains(GuiUtils.getTopFrame()));
		} finally {
			dialog.dispose();
			other.dispose();
			frame.dispose();
		}
	}
}
