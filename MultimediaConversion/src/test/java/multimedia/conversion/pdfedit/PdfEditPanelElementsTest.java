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

import static multimedia.conversion.pdfedit.DialogScript.click;
import static multimedia.conversion.pdfedit.DialogScript.type;
import static multimedia.conversion.pdfedit.PdfFixtures.element;
import static multimedia.conversion.pdfedit.PdfFixtures.graphic;
import static multimedia.conversion.pdfedit.PdfFixtures.line;
import static multimedia.conversion.pdfedit.PdfFixtures.rawPage;
import static multimedia.conversion.pdfedit.PdfFixtures.texts;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import java.util.List;

import javax.swing.JSpinner;
import javax.swing.JTextArea;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.rules.Timeout;

/** Selecting, moving, resizing, changing, adding and deleting the elements of a page with the mouse and the buttons */
public class PdfEditPanelElementsTest {

	private static final String IMAGE = "q 100 0 0 50 200 400 cm /Im1 Do Q\n";

	@Rule
	public final TemporaryFolder temp = new TemporaryFolder();
	@Rule
	public final DialogScript dialogs = new DialogScript();
	@Rule
	public final Timeout timeout = Timeout.seconds(28);

	private PanelFixture fixture;

	@After
	public void release() {
		if (fixture != null) {
			fixture.release();
		}
	}

	/** Alpha and Bravo (text) and a red image, on the first of two pages */
	private PanelFixture open() throws Exception {
		File file = new File(temp.getRoot(), "sample.pdf");
		try (PDDocument doc = new PDDocument()) {
			rawPage(doc, line("Alpha", 100, 700) + line("Bravo", 100, 670) + IMAGE);
			rawPage(doc, line("Second", 100, 700));
			doc.save(file);
		}
		fixture = new PanelFixture(file, 0);
		return fixture;
	}

	private static Rectangle2D bounds(PanelFixture f, String text) throws Exception {
		return element(f.elements(), text).getBounds();
	}

	private static boolean has(PanelFixture f, String text) throws Exception {
		for (PdfContent.Element element : f.elements()) {
			if (element.isText() && text.equals(element.getText())) {
				return true;
			}
		}
		return false;
	}

	private static int graphics(PanelFixture f) throws Exception {
		int count = 0;
		for (PdfContent.Element element : f.elements()) {
			count += element.isText() ? 0 : 1;
		}
		return count;
	}

	////////////////////////////////// geometry //////////////////////////////////

	@Test
	public void thePageIsDrawnWhereTheMappingSaysItIs() throws Exception {
		PanelFixture f = open();
		double s = 1.25 * 96 / 72;
		assertEquals(s, f.scale(), 1e-6);
		Point alpha = f.at(100, 700);
		assertEquals(PanelFixture.MARGIN + 100 * s, alpha.x, 1);
		assertEquals(PanelFixture.MARGIN + (PdfFixtures.PAGE_HEIGHT - 700) * s, alpha.y, 1);
		BufferedImage shown = f.paint();
		assertEquals("the area around the page", new Color(70, 70, 76).getRGB(), shown.getRGB(5, 5));
		Rectangle2D frame = f.frameOf(bounds(f, "Alpha"));
		frame.setRect(frame.getX() + PanelFixture.MARGIN, frame.getY() + PanelFixture.MARGIN, frame.getWidth(), frame.getHeight());
		assertTrue("the text is where its frame is", PanelFixture.hasInk(shown, frame));
		Point empty = f.at(450, 150);
		assertEquals("white paper elsewhere", 0xFFFFFF, shown.getRGB(empty.x, empty.y) & 0xFFFFFF);
		assertTrue(f.status(), f.status().contains("Drag to move"));
	}

	@Test
	public void everyRotationOfThePageKeepsTheElementsUnderTheMouse() throws Exception {
		for (int rotation : new int[] { 90, 180, 270 }) {
			File file = new File(temp.getRoot(), "rotated" + rotation + ".pdf");
			try (PDDocument doc = new PDDocument()) {
				rawPage(doc, line("Alpha", 100, 700) + line("Bravo", 100, 600) + IMAGE).setRotation(rotation);
				doc.save(file);
			}
			PanelFixture f = new PanelFixture(file, 0);
			try {
				Rectangle2D before = f.frameOf(bounds(f, "Alpha"));
				BufferedImage shown = f.paint();
				assertTrue("rotation " + rotation + ": ink under the frame of the text", PanelFixture.hasInk(shown,
						new Rectangle2D.Double(before.getX() + PanelFixture.MARGIN, before.getY() + PanelFixture.MARGIN, before.getWidth(), before.getHeight())));
				f.dragFromTo(f.centerOf(bounds(f, "Alpha")), new Point(f.centerOf(bounds(f, "Alpha")).x + 60, f.centerOf(bounds(f, "Alpha")).y), true);
				Point afterRight = f.centerOf(bounds(f, "Alpha"));
				Point start = new Point((int) Math.round(before.getCenterX()) + PanelFixture.MARGIN, (int) Math.round(before.getCenterY()) + PanelFixture.MARGIN);
				assertEquals("rotation " + rotation + " right", start.x + 60, afterRight.x, 2);
				assertEquals("rotation " + rotation + " right", start.y, afterRight.y, 2);
				f.dragFromTo(afterRight, new Point(afterRight.x, afterRight.y + 40), true);
				Point afterDown = f.centerOf(bounds(f, "Alpha"));
				assertEquals("rotation " + rotation + " down", start.x + 60, afterDown.x, 2);
				assertEquals("rotation " + rotation + " down", start.y + 40, afterDown.y, 2);
			} finally {
				f.release();
			}
		}
	}

	////////////////////////////////// selecting //////////////////////////////////

	@Test
	public void theCursorTellsWhatCanBeDone() throws Exception {
		PanelFixture f = open();
		f.move(f.centerOf(bounds(f, "Alpha")));
		assertEquals(Cursor.MOVE_CURSOR, f.canvas.getCursor().getType());
		f.paint(); // the hovered frame
		f.move(f.at(450, 150));
		assertEquals(Cursor.DEFAULT_CURSOR, f.canvas.getCursor().getType());
		Rectangle2D image = graphic(f.elements()).getBounds();
		f.click(f.centerOf(image));
		f.move(f.at(image.getMaxX(), image.getMinY()));
		assertEquals("the corner of a selected image resizes", Cursor.SE_RESIZE_CURSOR, f.canvas.getCursor().getType());
		f.click("Add text");
		f.move(f.centerOf(bounds(f, "Alpha")));
		assertEquals("while adding the crosshair stays", Cursor.CROSSHAIR_CURSOR, f.canvas.getCursor().getType());
	}

	@Test
	public void aClickSelectsTheSmallestElementAndAClickOnNothingClearsTheSelection() throws Exception {
		PanelFixture f = open();
		f.click(f.centerOf(bounds(f, "Bravo")));
		assertEquals(PdfFixtures.indexOf(f.elements(), "Bravo"), f.selectedElement());
		f.paint();
		f.click(f.at(450, 150));
		assertEquals(-1, f.selectedElement());
		assertFalse(f.panel.isModified());
	}

	@Test
	public void onlyTheLeftButtonActs() throws Exception {
		PanelFixture f = open();
		Point p = f.centerOf(bounds(f, "Alpha"));
		f.mouse(MouseEvent.MOUSE_PRESSED, p.x, p.y, 1, InputEvent.BUTTON3_MASK);
		assertEquals(-1, f.selectedElement());
	}

	////////////////////////////////// delete //////////////////////////////////

	@Test
	public void deleteKeyRemovesTheSelectedElementAndUndoBringsItBack() throws Exception {
		PanelFixture f = open();
		f.click(f.centerOf(bounds(f, "Alpha")));
		f.key(KeyEvent.VK_DELETE);
		assertFalse(texts(f.elements()), has(f, "Alpha"));
		assertTrue(has(f, "Bravo"));
		assertTrue(f.panel.isModified());
		assertEquals(1, f.changes.get());
		assertEquals("nothing is selected after a change", -1, f.selectedElement());
		f.click("Undo");
		assertTrue(has(f, "Alpha"));
		assertFalse(f.panel.isModified());
		f.click("Redo");
		assertFalse(has(f, "Alpha"));
		assertTrue(f.panel.isModified());
	}

	@Test
	public void deleteButtonRemovesAnImage() throws Exception {
		PanelFixture f = open();
		f.click(f.centerOf(graphic(f.elements()).getBounds()));
		f.click("Delete");
		assertEquals(0, graphics(f));
		assertTrue(has(f, "Alpha"));
	}

	@Test
	public void deleteWithoutSelectionDoesNothing() throws Exception {
		PanelFixture f = open();
		f.click("Delete");
		f.key(KeyEvent.VK_DELETE);
		assertFalse(f.panel.isModified());
		assertEquals(0, f.changes.get());
	}

	////////////////////////////////// edit text //////////////////////////////////

	@Test
	public void doubleClickEditsTheText() throws Exception {
		PanelFixture f = open();
		dialogs.expect(type("Changed", "OK"));
		Point p = f.centerOf(bounds(f, "Alpha"));
		f.press(p, 2);
		f.release(p);
		assertTrue(texts(f.elements()), has(f, "Changed"));
		assertFalse(has(f, "Alpha"));
		assertEquals(1, f.changes.get());
		assertTrue("the dialog showed the current text", dialogs.seen().get(0).startsWith("Edit text"));
	}

	@Test
	public void editTextButtonChangesTheSelectedLine() throws Exception {
		PanelFixture f = open();
		f.click(f.centerOf(bounds(f, "Bravo")));
		dialogs.expect(type("Bravo bravo", "OK"));
		f.click("Edit text");
		assertTrue(has(f, "Bravo bravo"));
	}

	@Test
	public void editTextCancelledOrUnchangedChangesNothing() throws Exception {
		PanelFixture f = open();
		f.click(f.centerOf(bounds(f, "Alpha")));
		dialogs.expect(DialogScript.close(), type("Alpha", "OK"));
		f.click("Edit text");
		f.click("Edit text");
		assertFalse(f.panel.isModified());
		assertEquals(0, f.changes.get());
	}

	@Test
	public void editTextIsIgnoredWithoutSelectionOrOnAnImage() throws Exception {
		PanelFixture f = open();
		f.click("Edit text");
		f.click(f.centerOf(graphic(f.elements()).getBounds()));
		f.click("Edit text");
		assertFalse(f.panel.isModified());
	}

	////////////////////////////////// move / resize //////////////////////////////////

	@Test
	public void draggingMovesTheElementByTheDistanceOfTheMouse() throws Exception {
		PanelFixture f = open();
		Rectangle2D before = bounds(f, "Alpha");
		Point from = f.centerOf(before);
		f.dragFromTo(from, new Point(from.x + 60, from.y - 30), true);
		Rectangle2D after = bounds(f, "Alpha");
		double s = f.scale();
		assertEquals(before.getX() + 60 / s, after.getX(), 0.05);
		assertEquals(before.getY() + 30 / s, after.getY(), 0.05);
		assertEquals(before.getWidth(), after.getWidth(), 0.05);
		assertEquals(1, f.changes.get());
		assertEquals("the others stay", 100, bounds(f, "Bravo").getX(), 0.05);
	}

	@Test
	public void aDragIsDrawnWhileItGoesOn() throws Exception {
		PanelFixture f = open();
		BufferedImage idle = f.paint();
		Point from = f.centerOf(bounds(f, "Alpha"));
		f.press(from, 1);
		f.drag(new Point(from.x + 40, from.y + 10), false);
		BufferedImage dragging = f.paint();
		assertNotEquals(Arrays.hashCode(idle.getRGB(0, 0, idle.getWidth(), idle.getHeight(), null, 0, idle.getWidth())),
				Arrays.hashCode(dragging.getRGB(0, 0, dragging.getWidth(), dragging.getHeight(), null, 0, dragging.getWidth())));
		f.release(new Point(from.x + 40, from.y + 10));
	}

	@Test
	public void draggingNearAnotherElementSticksToItsEdgeUnlessAltIsHeld() throws Exception {
		PanelFixture f = open();
		Point from = f.centerOf(bounds(f, "Bravo"));
		f.dragFromTo(from, new Point(from.x + 4, from.y), false);
		assertEquals("Bravo sticks to the left edge of Alpha", 100, bounds(f, "Bravo").getX(), 0.05);
		from = f.centerOf(bounds(f, "Bravo"));
		f.dragFromTo(from, new Point(from.x + 4, from.y), true);
		assertEquals("with Alt it is free", 100 + 4 / f.scale(), bounds(f, "Bravo").getX(), 0.05);
	}

	@Test
	public void aTinyMovementIsAClickNotADrag() throws Exception {
		PanelFixture f = open();
		Point from = f.centerOf(bounds(f, "Alpha"));
		f.dragFromTo(from, new Point(from.x + 2, from.y + 1), true);
		assertFalse(f.panel.isModified());
		assertEquals(PdfFixtures.indexOf(f.elements(), "Alpha"), f.selectedElement());
	}

	@Test
	public void theCornerOfAnImageResizesIt() throws Exception {
		PanelFixture f = open();
		Rectangle2D image = graphic(f.elements()).getBounds();
		f.click(f.centerOf(image));
		Point corner = f.at(image.getMaxX(), image.getMinY());
		f.dragFromTo(corner, new Point(corner.x + 83, corner.y + 20), true);
		Rectangle2D after = graphic(f.elements()).getBounds();
		assertEquals(149.7, after.getWidth(), 2.5);
		assertEquals(after.getWidth() / 2, after.getHeight(), 0.1);
		assertEquals("the top left corner stays", image.getX(), after.getX(), 1.0);
		assertEquals(image.getMaxY(), after.getMaxY(), 1.0);
	}

	@Test
	public void anImageCannotBeShrunkToNothing() throws Exception {
		PanelFixture f = open();
		Rectangle2D image = graphic(f.elements()).getBounds();
		f.click(f.centerOf(image));
		Point corner = f.at(image.getMaxX(), image.getMinY());
		f.dragFromTo(corner, new Point(corner.x - 400, corner.y), true);
		Rectangle2D after = graphic(f.elements()).getBounds();
		assertEquals("at least 5% of the size", 5.0, after.getWidth(), 0.5);
	}

	@Test
	public void resizingWithAlignmentStaysCloseToTheMouse() throws Exception {
		PanelFixture f = open();
		Rectangle2D image = graphic(f.elements()).getBounds();
		f.click(f.centerOf(image));
		Point corner = f.at(image.getMaxX(), image.getMinY());
		f.dragFromTo(corner, new Point(corner.x + 5, corner.y), false);
		assertEquals(1, f.changes.get());
		assertEquals("at most the 6 pixels of the alignment away from the mouse", 100, graphic(f.elements()).getBounds().getWidth(), 6 / f.scale() + 2);
	}

	////////////////////////////////// add //////////////////////////////////

	@Test
	public void addTextPutsTheTextWhereThePageWasClicked() throws Exception {
		PanelFixture f = open();
		dialogs.expect(type("Typed here", "OK"));
		f.click("Add text");
		assertTrue(f.status(), f.status().contains("Click on the page to place the text"));
		f.click(f.at(300, 500));
		Rectangle2D added = bounds(f, "Typed here");
		assertEquals(300, added.getX(), 1.0);
		assertEquals(500, added.getMaxY(), 1.0);
		assertEquals(1, f.changes.get());
		assertFalse("adding ends with the click", f.status().contains("Click on the page"));
	}

	@Test
	public void addTextHasSizeAndColor() throws Exception {
		PanelFixture f = open();
		dialogs.expect(dialog -> {
			DialogScript.find(dialog, JTextArea.class).setText("Big red");
			DialogScript.find(dialog, JSpinner.class).setValue(20);
			DialogScript.clickButton(dialog, "Color...");
			DialogScript.clickButton(dialog, "OK");
		}, DialogScript.pickColor(Color.RED));
		f.click("Add text");
		f.click(f.at(300, 500));
		assertEquals(22, bounds(f, "Big red").getHeight(), 0.1);
		assertEquals(2, dialogs.seen().size());
	}

	@Test
	public void addTextCancelledOrEmptyAddsNothing() throws Exception {
		PanelFixture f = open();
		dialogs.expect(click("Cancel"), type("   ", "OK"));
		f.click("Add text");
		f.click(f.at(300, 500));
		f.click("Add text");
		f.click(f.at(300, 500));
		assertFalse(f.panel.isModified());
		assertEquals(0, f.changes.get());
	}

	@Test
	public void escapeStopsAdding() throws Exception {
		PanelFixture f = open();
		f.click("Add text");
		f.key(KeyEvent.VK_ESCAPE);
		assertFalse(f.status(), f.status().contains("Click on the page"));
		f.click(f.at(300, 500)); // no dialog opens: the script has none
		assertFalse(f.panel.isModified());
	}

	@Test
	public void addImagePutsTheChosenPictureWhereThePageWasClicked() throws Exception {
		PanelFixture f = open();
		File png = PdfFixtures.png(temp.getRoot(), "logo.png", 40, 20);
		dialogs.expect(DialogScript.choose(png));
		f.click("Add image");
		assertTrue(f.status(), f.status().contains("place the image"));
		f.click(f.at(350, 300));
		assertEquals(2, graphics(f));
		List<PdfContent.Element> found = f.elements();
		Rectangle2D added = found.get(found.size() - 1).getBounds();
		assertEquals(30, added.getWidth(), 0.1);
		assertEquals(350, added.getX(), 1.0);
		assertEquals(300, added.getMaxY(), 1.0);
	}

	@Test
	public void addImageCancelledStartsNothing() throws Exception {
		PanelFixture f = open();
		dialogs.expect(DialogScript.cancelChooser());
		f.click("Add image");
		assertFalse(f.status(), f.status().contains("Click on the page"));
		f.click(f.at(350, 300));
		assertFalse(f.panel.isModified());
	}

	@Test
	public void addImageWithAFileThatIsNotAnImageReportsTheProblem() throws Exception {
		PanelFixture f = open();
		File notImage = temp.newFile("notes.png");
		java.nio.file.Files.write(notImage.toPath(), "words".getBytes("UTF-8"));
		dialogs.expect(DialogScript.choose(notImage), click("OK"));
		f.click("Add image");
		f.click(f.at(350, 300));
		assertFalse(f.panel.isModified());
		assertFalse("the editor is usable again", f.isBusy());
		assertTrue(dialogs.lastSeen(), dialogs.lastSeen().startsWith("PDF"));
	}
}
