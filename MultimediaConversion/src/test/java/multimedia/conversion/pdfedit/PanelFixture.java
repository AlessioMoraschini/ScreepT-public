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
package multimedia.conversion.pdfedit;

import static org.junit.Assert.assertNotNull;

import java.awt.Component;
import java.awt.Container;
import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.SwingUtilities;

/**
 * A {@link PdfEditPanel} driven like a person does: buttons are clicked and the mouse is moved over the page, always on the
 * event thread. {@link #settle()} waits (without sleeping) until the background work and the interface updates it caused are done.
 */
final class PanelFixture {

	static final int MARGIN = 20;

	final PdfEditPanel panel;
	final AtomicInteger changes = new AtomicInteger();
	final AtomicInteger leftEditMode = new AtomicInteger();
	final ExecutorService worker;
	final JComponent canvas;
	final JList<?> pageList;

	PanelFixture(File file, int page) throws Exception {
		panel = new PdfEditPanel(file, page, changes::incrementAndGet, leftEditMode::incrementAndGet);
		worker = get("worker");
		canvas = get("canvas");
		pageList = get("pageList");
		settle();
	}

	@SuppressWarnings("unchecked")
	<T> T get(String name) throws Exception {
		Field field = PdfEditPanel.class.getDeclaredField(name);
		field.setAccessible(true);
		return (T) field.get(panel);
	}

	/** Waits for the background thread and then for the interface thread, twice: a refresh may start more work (thumbnails) */
	void settle() throws Exception {
		for (int i = 0; i < 3; i++) {
			try {
				worker.submit(() -> { }).get(30, TimeUnit.SECONDS);
			} catch (RejectedExecutionException released) {
				// the panel was released: nothing more will run
			}
			SwingUtilities.invokeAndWait(() -> { });
		}
	}

	/** Runs on the event thread and waits (a dialog opened by the code is answered by the script of the test) */
	void edt(Runnable action) throws Exception {
		final AtomicReference<Throwable> failure = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> {
			try {
				action.run();
			} catch (Throwable e) {
				failure.set(e);
			}
		});
		if (failure.get() instanceof Error) {
			throw (Error) failure.get();
		}
		if (failure.get() != null) {
			throw new RuntimeException(failure.get());
		}
	}

	<T> T onEdt(java.util.function.Supplier<T> action) throws Exception {
		final AtomicReference<T> result = new AtomicReference<>();
		edt(() -> result.set(action.get()));
		return result.get();
	}

	JButton button(String text) {
		List<JButton> found = new ArrayList<>();
		collect(panel, text, found);
		assertNotNull("no button " + text, found.isEmpty() ? null : found.get(0));
		return found.get(0);
	}

	private static void collect(Container root, String text, List<JButton> out) {
		for (Component child : root.getComponents()) {
			if (child instanceof JButton && text.equals(((AbstractButton) child).getText())) {
				out.add((JButton) child);
			}
			if (child instanceof Container) {
				collect((Container) child, text, out);
			}
		}
	}

	/** Clicks the button and waits for what it started */
	void click(String text) throws Exception {
		edt(() -> button(text).doClick(0));
		settle();
	}

	void key(int code) throws Exception {
		edt(() -> canvas.getActionMap().get("pdf-key-" + code).actionPerformed(null));
		settle();
	}

	String status() throws Exception {
		return ((JLabel) get("status")).getText();
	}

	String zoom() throws Exception {
		return ((JLabel) get("zoomLabel")).getText();
	}

	int currentPage() throws Exception {
		return (Integer) get("pageIndex");
	}

	boolean isBusy() throws Exception {
		return (Boolean) get("busy");
	}

	int selectedElement() throws Exception {
		return (Integer) get("selected");
	}

	List<PdfContent.Element> elements() throws Exception {
		return PdfFixtures.scan(panel.getCurrentVersion(), currentPage());
	}

	String[] texts() throws Exception {
		return PdfFixtures.pageTexts(panel.getCurrentVersion());
	}

	////////////////////////////////// the page //////////////////////////////////

	AffineTransform pageToImage() throws Exception {
		return get("pageToImage");
	}

	/** Pixels per point of the page */
	double scale() throws Exception {
		AffineTransform t = pageToImage();
		return Math.hypot(t.getScaleX(), t.getShearY());
	}

	/** The point of the canvas where the point of the page is shown */
	Point at(double x, double y) throws Exception {
		Point2D p = pageToImage().transform(new Point2D.Double(x, y), null);
		return new Point((int) Math.round(p.getX()) + MARGIN, (int) Math.round(p.getY()) + MARGIN);
	}

	Point centerOf(Rectangle2D page) throws Exception {
		return at(page.getCenterX(), page.getCenterY());
	}

	/** The element a person sees at that point of the canvas: the area of its frame */
	Rectangle2D frameOf(Rectangle2D page) throws Exception {
		return pageToImage().createTransformedShape(page).getBounds2D();
	}

	void mouse(int id, int x, int y, int clicks, int modifiers) throws Exception {
		edt(() -> canvas.dispatchEvent(new MouseEvent(canvas, id, System.currentTimeMillis(), modifiers, x, y, clicks, false,
				id == MouseEvent.MOUSE_MOVED ? MouseEvent.NOBUTTON : MouseEvent.BUTTON1)));
	}

	void move(Point p) throws Exception {
		mouse(MouseEvent.MOUSE_MOVED, p.x, p.y, 0, 0);
	}

	void press(Point p, int clicks) throws Exception {
		mouse(MouseEvent.MOUSE_PRESSED, p.x, p.y, clicks, InputEvent.BUTTON1_MASK);
	}

	void drag(Point p, boolean alt) throws Exception {
		mouse(MouseEvent.MOUSE_DRAGGED, p.x, p.y, 0, InputEvent.BUTTON1_MASK | (alt ? InputEvent.ALT_MASK : 0));
	}

	void release(Point p) throws Exception {
		mouse(MouseEvent.MOUSE_RELEASED, p.x, p.y, 1, InputEvent.BUTTON1_MASK);
		settle();
	}

	/** A click: select what is there (or nothing) */
	void click(Point p) throws Exception {
		press(p, 1);
		release(p);
	}

	/** Press, drag and release; the drag goes through the middle first, as a real mouse does */
	void dragFromTo(Point from, Point to, boolean alt) throws Exception {
		press(from, 1);
		drag(new Point((from.x + to.x) / 2, (from.y + to.y) / 2), alt);
		drag(to, alt);
		release(to);
	}

	/** What the canvas shows now */
	BufferedImage paint() throws Exception {
		return onEdt(() -> {
			canvas.setSize(canvas.getPreferredSize());
			BufferedImage image = new BufferedImage(canvas.getWidth(), canvas.getHeight(), BufferedImage.TYPE_INT_RGB);
			java.awt.Graphics2D g = image.createGraphics();
			canvas.paint(g);
			g.dispose();
			return image;
		});
	}

	/** True if any pixel of the area is not white nor the blue of the selection */
	static boolean hasInk(BufferedImage image, Rectangle2D area) {
		for (int x = (int) area.getMinX(); x <= (int) area.getMaxX(); x++) {
			for (int y = (int) area.getMinY(); y <= (int) area.getMaxY(); y++) {
				if (x >= 0 && y >= 0 && x < image.getWidth() && y < image.getHeight()) {
					int rgb = image.getRGB(x, y) & 0xFFFFFF;
					int r = rgb >> 16 & 255;
					int g = rgb >> 8 & 255;
					int b = rgb & 255;
					if (r < 120 && g < 120 && b < 120) { // dark: text or image, not the blue frame
						return true;
					}
					if (r > 200 && g < 60 && b < 60) { // the red image of the fixtures
						return true;
					}
				}
			}
		}
		return false;
	}

	void select(int... pages) throws Exception {
		edt(() -> pageList.setSelectedIndices(pages));
		settle();
	}

	void release() {
		panel.release();
	}
}
