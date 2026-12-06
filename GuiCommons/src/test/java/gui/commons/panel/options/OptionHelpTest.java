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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;

import org.junit.After;
import org.junit.Assume;
import org.junit.Test;

import gui.commons.panel.options.OptionHelpCard.Entry;
import gui.commons.panel.options.OptionHelpCard.RichLine;

/** The description card of the options: geometry, rich text, live texts and the show / dismiss flow on a real frame */
public class OptionHelpTest {

	private static final Rectangle SCREEN = new Rectangle(0, 0, 1920, 1080);

	private JFrame frame;

	@After
	public void close() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			OptionHelp.hidePopup();
			if (frame != null) {
				frame.dispose();
			}
		});
	}

	////////// GEOMETRY ////////////////

	@Test
	public void usableAreaLeavesOutTheTaskBar() {
		assertEquals(new Rectangle(0, 0, 1920, 1040), OptionHelpGeometry.usable(SCREEN, new Insets(0, 0, 40, 0)));
		assertEquals(new Rectangle(1960, 30, 1880, 1050), OptionHelpGeometry.usable(new Rectangle(1920, 0, 1920, 1080), new Insets(30, 40, 0, 0)));
		assertEquals(SCREEN, OptionHelpGeometry.usable(SCREEN, null));
	}

	@Test
	public void cardIsAQuarterOfTheMonitorTallerWhenLive() {
		int pad = 2 * OptionHelpGeometry.SHADOW;
		assertEquals(new Dimension(480 + pad, 270 + pad), OptionHelpGeometry.cardSize(SCREEN, false));
		assertEquals(new Dimension(480 + pad, 360 + pad), OptionHelpGeometry.cardSize(SCREEN, true));
		// small monitor: never under the minimum...
		Dimension small = OptionHelpGeometry.cardSize(new Rectangle(0, 0, 800, 400), false);
		assertEquals(OptionHelpGeometry.MIN_SIZE.width + pad, small.width);
		assertEquals(OptionHelpGeometry.MIN_SIZE.height + pad, small.height);
		// ...and never larger than the monitor
		assertEquals(new Dimension(200, 100), OptionHelpGeometry.cardSize(new Rectangle(0, 0, 200, 100), true));
	}

	@Test
	public void cardGoesBelowTheOptionNearThePointer() {
		Dimension size = new Dimension(300, 200);
		Rectangle anchor = new Rectangle(500, 400, 100, 20);
		Point p = OptionHelpGeometry.place(SCREEN, anchor, new Point(550, 410), size);
		assertEquals(550 - 100, p.x);
		assertEquals(420 - OptionHelpGeometry.SHADOW + 4, p.y);
		// no pointer: the option's corner is used
		assertEquals(500 - 100, OptionHelpGeometry.place(SCREEN, anchor, null, size).x);
	}

	@Test
	public void cardGoesAboveWhenNoRoomBelowAndStaysInsideTheMonitor() {
		Dimension size = new Dimension(300, 200);
		Point p = OptionHelpGeometry.place(SCREEN, new Rectangle(1850, 1000, 60, 20), new Point(1900, 1010), size);
		assertEquals(1000 - 200 + OptionHelpGeometry.SHADOW - 4, p.y);
		assertEquals(1920 - 300, p.x);
		// left edge of a second monitor
		Rectangle right = new Rectangle(1920, 0, 1920, 1080);
		assertEquals(1920, OptionHelpGeometry.place(right, new Rectangle(1920, 5, 10, 10), new Point(1921, 6), size).x);
		// option at the very top of a short screen: clamped to the top
		Rectangle tiny = new Rectangle(0, 0, 400, 205);
		assertEquals(0, OptionHelpGeometry.place(tiny, new Rectangle(0, 0, 10, 10), new Point(0, 0), size).y);
	}

	@Test
	public void edgesAndCornersGiveResizeZonesAndCursors() {
		int w = 300;
		int h = 200;
		int s = OptionHelpGeometry.SHADOW;
		assertEquals(OptionHelpGeometry.NONE, OptionHelpGeometry.zoneAt(new Point(150, 100), w, h));
		assertEquals(OptionHelpGeometry.W, OptionHelpGeometry.zoneAt(new Point(s, 100), w, h));
		assertEquals(OptionHelpGeometry.E, OptionHelpGeometry.zoneAt(new Point(w - s, 100), w, h));
		assertEquals(OptionHelpGeometry.N, OptionHelpGeometry.zoneAt(new Point(150, s - 2), w, h));
		assertEquals(OptionHelpGeometry.S, OptionHelpGeometry.zoneAt(new Point(150, h - s + 2), w, h));
		assertEquals(OptionHelpGeometry.W | OptionHelpGeometry.N, OptionHelpGeometry.zoneAt(new Point(s, s), w, h));
		assertEquals(OptionHelpGeometry.E | OptionHelpGeometry.S, OptionHelpGeometry.zoneAt(new Point(w - s, h - s), w, h));
		// the shadow outside the card is not an edge
		assertEquals(OptionHelpGeometry.NONE, OptionHelpGeometry.zoneAt(new Point(0, 100), w, h));

		int[][] expected = { { OptionHelpGeometry.W, Cursor.W_RESIZE_CURSOR }, { OptionHelpGeometry.E, Cursor.E_RESIZE_CURSOR },
				{ OptionHelpGeometry.N, Cursor.N_RESIZE_CURSOR }, { OptionHelpGeometry.S, Cursor.S_RESIZE_CURSOR },
				{ OptionHelpGeometry.W | OptionHelpGeometry.N, Cursor.NW_RESIZE_CURSOR }, { OptionHelpGeometry.E | OptionHelpGeometry.N, Cursor.NE_RESIZE_CURSOR },
				{ OptionHelpGeometry.W | OptionHelpGeometry.S, Cursor.SW_RESIZE_CURSOR }, { OptionHelpGeometry.E | OptionHelpGeometry.S, Cursor.SE_RESIZE_CURSOR },
				{ OptionHelpGeometry.NONE, Cursor.DEFAULT_CURSOR }, { OptionHelpGeometry.W | OptionHelpGeometry.E, Cursor.DEFAULT_CURSOR } };
		for (int[] pair : expected) {
			assertEquals("zone " + pair[0], pair[1], OptionHelpGeometry.cursorFor(pair[0]));
		}
	}

	@Test
	public void draggingAnEdgeMovesOnlyThatEdgeAndKeepsTheMinimum() {
		Rectangle start = new Rectangle(100, 100, 400, 300);
		assertEquals(new Rectangle(100, 100, 450, 300), OptionHelpGeometry.resize(start, OptionHelpGeometry.E, 50, 99));
		assertEquals(new Rectangle(100, 100, 400, 330), OptionHelpGeometry.resize(start, OptionHelpGeometry.S, 99, 30));
		// west / north: the opposite edge stays where it is
		assertEquals(new Rectangle(80, 100, 420, 300), OptionHelpGeometry.resize(start, OptionHelpGeometry.W, -20, 0));
		assertEquals(new Rectangle(100, 60, 400, 340), OptionHelpGeometry.resize(start, OptionHelpGeometry.N, 0, -40));
		Rectangle shrunk = OptionHelpGeometry.resize(start, OptionHelpGeometry.W | OptionHelpGeometry.N, 1000, 1000);
		assertEquals(OptionHelpGeometry.MIN_SIZE, shrunk.getSize());
		assertEquals(500, shrunk.x + shrunk.width);
		assertEquals(400, shrunk.y + shrunk.height);
		assertEquals(OptionHelpGeometry.MIN_SIZE, OptionHelpGeometry.resize(start, OptionHelpGeometry.E | OptionHelpGeometry.S, -1000, -1000).getSize());
		assertEquals(start, OptionHelpGeometry.resize(start, OptionHelpGeometry.NONE, 10, 10));
	}

	////////// TEXT ////////////////

	@Test
	public void richTextHasBoldPartsAndIndentLevels() {
		List<RichLine> lines = OptionHelpCard.parseRich("**CPU:** 12%\r\n  **core 1:** 3%\n    deep\n");
		assertEquals(4, lines.size());
		assertEquals(0, lines.get(0).level);
		assertEquals(Arrays.asList("", "CPU:", " 12%"), lines.get(0).parts);
		assertFalse(lines.get(0).isBold(0));
		assertTrue(lines.get(0).isBold(1));
		assertEquals(1, lines.get(1).level);
		assertEquals(Arrays.asList("", "core 1:", " 3%"), lines.get(1).parts);
		assertEquals(2, lines.get(2).level);
		assertEquals(Arrays.asList("deep"), lines.get(2).parts);
		assertEquals(Arrays.asList(""), lines.get(3).parts);
	}

	@Test
	public void unpairedBoldMarkerStaysText() {
		assertEquals(Arrays.asList("a ", "b", " c **d"), OptionHelpCard.parseRich("a **b** c **d").get(0).parts);
		assertEquals(Arrays.asList("x**"), OptionHelpCard.parseRich("x**").get(0).parts);
		// an odd indent keeps its extra space
		assertEquals(Arrays.asList(" odd"), OptionHelpCard.parseRich("   odd").get(0).parts);
	}

	@Test
	public void liveTextFallsBackWhenTheSupplierFailsOrGivesNull() {
		assertEquals("fixed", new Entry("t", "fixed", null, false).currentText());
		assertEquals("now", new Entry("t", "", () -> "now", false).currentText());
		assertEquals("", new Entry("t", "", () -> null, false).currentText());
		assertEquals("last", new Entry("t", "last", () -> {
			throw new IllegalStateException("gone");
		}, false).currentText());
	}

	@Test
	public void blendMixesColours() {
		assertEquals(new java.awt.Color(127, 127, 127), OptionHelpCard.blend(java.awt.Color.BLACK, java.awt.Color.WHITE, 0.5));
		assertEquals(java.awt.Color.BLACK, OptionHelpCard.blend(java.awt.Color.BLACK, java.awt.Color.WHITE, 0));
	}

	////////// CARD AND FLOW ////////////////

	@Test
	public void richCardMakesLabelsBoldAndLiveRefreshKeepsUp() throws Exception {
		assumeDisplay();
		String[] value = { "**Used:** 1 GB\n  **Free:** 2 GB" };
		Entry entry = new Entry("RAM", "", () -> value[0], true);
		OptionHelpCard card = onEdt(() -> new OptionHelpCard(entry, new javax.swing.JWindow()));
		StyledDocument doc = ((JTextPane) card.body()).getStyledDocument();
		assertEquals("Used: 1 GB\nFree: 2 GB", doc.getText(0, doc.getLength()));
		assertTrue(StyleConstants.isBold(doc.getCharacterElement(0).getAttributes()));
		assertFalse(StyleConstants.isBold(doc.getCharacterElement(7).getAttributes()));
		assertEquals(16f, StyleConstants.getLeftIndent(doc.getParagraphElement(12).getAttributes()), 0.01f);

		value[0] = "**Used:** 3 GB";
		onEdt(() -> {
			card.refresh(entry);
			return null;
		});
		assertEquals("Used: 3 GB", doc.getText(0, doc.getLength()));
		BufferedImage image = new BufferedImage(300, 200, BufferedImage.TYPE_INT_ARGB);
		onEdt(() -> {
			card.setSize(300, 200);
			card.paint(image.getGraphics());
			card.removeNotify();
			return null;
		});
		assertTrue("card painted", image.getRGB(150, 100) != 0);
	}

	@Test
	public void hoverShowsTheCardAndClickOutsideDismissesItUntilTheMouseLeaves() throws Exception {
		assumeDisplay();
		JLabel option = new JLabel("Option");
		JLabel other = new JLabel("Other");
		AtomicReference<JPanel> inner = new AtomicReference<>();
		onEdt(() -> {
			frame = new JFrame("OptionHelpTest");
			JPanel panel = new JPanel(new java.awt.GridLayout(1, 3));
			JPanel nested = new JPanel();
			inner.set(nested);
			option.setToolTipText("plain tooltip");
			panel.add(option);
			panel.add(other);
			panel.add(nested);
			frame.setContentPane(panel);
			frame.setSize(600, 120);
			frame.setLocation(100, 100);
			frame.setVisible(true);
			OptionHelp.attach("Title", "A long description", option);
			OptionHelp.attach("Ignored", "   ", other);
			OptionHelp.attach("Ignored", null, other);
			OptionHelp.attachLive("Live", () -> "live text", inner.get());
			OptionHelp.attachLive("Ignored", null, other);
			return null;
		});
		assertNull("tooltip replaced by the card", option.getToolTipText());
		assertNull("blank text is not registered", OptionHelp.entryOf(other));
		assertNotNull(OptionHelp.entryOf(option));

		move(option);
		waitFor(OptionHelp::isShowing);
		assertSame(frame, OptionHelp.popup().getOwner());
		assertTrue(OptionHelp.keepsCard(centerOf(option)));
		assertFalse(OptionHelp.keepsCard(new Point(-5000, -5000)));

		// moving on the same option does nothing; a press outside dismisses it
		move(option);
		assertTrue(OptionHelp.isShowing());
		press(other);
		assertFalse(OptionHelp.isShowing());
		// dismissed: back on the same option it does not open again...
		move(option);
		Thread.sleep(700);
		assertFalse(OptionHelp.isShowing());
		// ...until the mouse has been somewhere else
		move(other);
		move(inner.get());
		waitFor(OptionHelp::isShowing);
		assertTrue(OptionHelp.popup().getHeight() > 0);
		// another option closes the shown card at once
		move(option);
		assertFalse(OptionHelp.isShowing());
		waitFor(OptionHelp::isShowing);

		// watch: the option disappears -> the card goes
		onEdt(() -> {
			OptionHelp.watch();
			frame.setVisible(false);
			OptionHelp.watch();
			return null;
		});
		assertFalse(OptionHelp.isShowing());
		onEdt(() -> {
			OptionHelp.watch();
			OptionHelp.dismiss();
			return null;
		});
		assertNull(OptionHelp.popup());
	}

	////////// HELPERS ////////////////

	private static void assumeDisplay() {
		Assume.assumeFalse(GraphicsEnvironment.isHeadless());
	}

	private static Point centerOf(java.awt.Component c) throws Exception {
		return onEdt(() -> {
			Point p = c.getLocationOnScreen();
			return new Point(p.x + c.getWidth() / 2, p.y + c.getHeight() / 2);
		});
	}

	private static void move(java.awt.Component c) throws Exception {
		send(c, MouseEvent.MOUSE_MOVED);
	}

	private static void press(java.awt.Component c) throws Exception {
		send(c, MouseEvent.MOUSE_PRESSED);
	}

	private static void send(java.awt.Component c, int id) throws Exception {
		Point screen = centerOf(c);
		onEdt(() -> {
			Point local = new Point(screen);
			SwingUtilities.convertPointFromScreen(local, c);
			OptionHelp.onMouse(new MouseEvent(c, id, System.currentTimeMillis(), 0, local.x, local.y, screen.x, screen.y, 1, false, MouseEvent.BUTTON1));
			return null;
		});
	}

	private static void waitFor(Callable<Boolean> condition) throws Exception {
		long end = System.currentTimeMillis() + 5000;
		while (!onEdt(condition)) {
			assertTrue("timed out", System.currentTimeMillis() < end);
			Thread.sleep(50);
		}
	}

	private static <T> T onEdt(Callable<T> task) throws Exception {
		AtomicReference<T> result = new AtomicReference<>();
		AtomicReference<Exception> error = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> {
			try {
				result.set(task.call());
			} catch (Exception e) {
				error.set(e);
			}
		});
		if (error.get() != null) {
			throw error.get();
		}
		return result.get();
	}
}
