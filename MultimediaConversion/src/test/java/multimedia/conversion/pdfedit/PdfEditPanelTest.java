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

import static multimedia.conversion.pdfedit.DialogScript.choose;
import static multimedia.conversion.pdfedit.DialogScript.click;
import static multimedia.conversion.pdfedit.DialogScript.type;
import static multimedia.conversion.pdfedit.PdfFixtures.pageCount;
import static multimedia.conversion.pdfedit.PdfFixtures.pageTexts;
import static multimedia.conversion.pdfedit.PdfFixtures.rotation;
import static multimedia.conversion.pdfedit.PdfFixtures.textPdf;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.swing.ImageIcon;
import javax.swing.JFrame;
import javax.swing.JTextField;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.After;
import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.rules.Timeout;

/** The editor as a whole: pages, zoom, history, saving, warnings, and the dialogs that go with them */
public class PdfEditPanelTest {

	private static final String RIGHT = "↻";
	private static final String LEFT = "↺";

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

	private File abc() throws IOException {
		return textPdf(temp.getRoot(), "abc.pdf", "A", "B", "C");
	}

	private PanelFixture open(File file, int page) throws Exception {
		fixture = new PanelFixture(file, page);
		return fixture;
	}

	private PanelFixture open() throws Exception {
		return open(abc(), 0);
	}

	////////////////////////////////// opening //////////////////////////////////

	@Test
	public void opensOnTheGivenPageWithNothingToUndo() throws Exception {
		PanelFixture f = open(abc(), 2);
		assertEquals(2, f.currentPage());
		assertEquals(2, f.pageList.getSelectedIndex());
		assertEquals(3, f.pageList.getModel().getSize());
		assertEquals("125%", f.zoom());
		assertFalse(f.button("Undo").isEnabled());
		assertFalse(f.button("Redo").isEnabled());
		assertFalse(f.button("Save").isEnabled());
		assertTrue(f.button("Done").isEnabled());
		assertFalse(f.panel.isModified());
		assertSame(f.panel, f.panel.getComponent());
		assertTrue(f.panel.getCurrentVersion().isFile());
		assertFalse("the editor works on a copy", f.panel.getCurrentVersion().equals(f.panel.getTarget()));
	}

	@Test
	public void aPageNumberOutOfRangeShowsTheNearestPage() throws Exception {
		assertEquals(2, open(abc(), 99).currentPage());
		fixture.release();
		assertEquals(0, open(abc(), -4).currentPage());
	}

	@Test
	public void aPageWithoutElementsSaysSo() throws Exception {
		File blank = new File(temp.getRoot(), "blank.pdf");
		try (PDDocument doc = PdfFixtures.rawDoc("")) {
			doc.save(blank);
		}
		PanelFixture f = open(blank, 0);
		assertTrue(f.status(), f.status().contains("Nothing editable"));
	}

	@Test
	public void doneLeavesTheEditMode() throws Exception {
		PanelFixture f = open();
		f.click("Done");
		assertEquals(1, f.leftEditMode.get());
	}

	@Test
	public void aFileThatCannotBeEditedIsRefused() throws Exception {
		File garbage = temp.newFile("garbage.pdf");
		Files.write(garbage.toPath(), "garbage".getBytes(StandardCharsets.UTF_8));
		for (File bad : new File[] { garbage, new File(temp.getRoot(), "missing.pdf"),
				PdfFixtures.encrypted(abc(), new File(temp.getRoot(), "readonly.pdf"), "owner", "", false),
				PdfFixtures.encrypted(abc(), new File(temp.getRoot(), "locked.pdf"), "owner", "secret", true) }) {
			try {
				new PdfEditPanel(bad, 0, () -> { }, () -> { });
				fail("opened " + bad.getName());
			} catch (IOException expected) {
				assertNotNull(expected.getMessage());
			}
		}
	}

	@Test
	public void aDocumentWithoutPagesShowsTheProblemAndStaysUsable() throws Exception {
		File none = new File(temp.getRoot(), "none.pdf");
		try (PDDocument doc = new PDDocument()) {
			doc.save(none);
		}
		dialogs.expect(click("OK"));
		PanelFixture f = open(none, 0);
		assertTrue(dialogs.lastSeen(), dialogs.lastSeen().startsWith("PDF"));
		assertFalse(f.isBusy());
		assertTrue(f.button("Done").isEnabled());
	}

	////////////////////////////////// navigation / zoom //////////////////////////////////

	@Test
	public void showPageAndTheListMoveBetweenPages() throws Exception {
		PanelFixture f = open();
		f.edt(() -> f.panel.showPage(1));
		f.settle();
		assertEquals(1, f.currentPage());
		assertEquals(1, f.pageList.getSelectedIndex());
		f.edt(() -> f.panel.showPage(-1));
		f.settle();
		assertEquals("a negative page is ignored", 1, f.currentPage());
		f.edt(() -> f.panel.showPage(50));
		f.settle();
		assertEquals("the last page is the nearest", 2, f.currentPage());
		f.edt(() -> f.pageList.setSelectedIndex(0));
		f.settle();
		assertEquals(0, f.currentPage());
		assertFalse("looking at pages changes nothing", f.panel.isModified());
		assertEquals(0, f.changes.get());
	}

	@Test
	public void zoomButtonsStayBetweenAQuarterAndFiveTimes() throws Exception {
		File small = new File(temp.getRoot(), "small.pdf");
		try (PDDocument doc = new PDDocument()) {
			PdfFixtures.rawPage(doc, PdfFixtures.line("tiny", 10, 10)).setMediaBox(new PDRectangle(100, 100));
			doc.save(small);
		}
		PanelFixture f = open(small, 0);
		f.click("+");
		assertEquals("156%", f.zoom());
		f.click("−");
		f.click("−");
		assertEquals("100%", f.zoom());
		for (int i = 0; i < 9; i++) {
			f.click("−");
		}
		assertEquals("25%", f.zoom());
		for (int i = 0; i < 14; i++) {
			f.click("+");
		}
		assertEquals("500%", f.zoom());
		assertTrue("the page is drawn at the zoom", ((BufferedImage) f.get("image")).getWidth() >= 600);
	}

	@Test
	public void aHugePageIsDrawnWithAReducedZoomToSaveMemory() throws Exception {
		File huge = new File(temp.getRoot(), "huge.pdf");
		try (PDDocument doc = new PDDocument()) {
			PdfFixtures.rawPage(doc, PdfFixtures.line("big", 10, 10)).setMediaBox(new PDRectangle(3000, 3000));
			doc.save(huge);
		}
		PanelFixture f = open(huge, 0);
		BufferedImage image = f.get("image");
		assertTrue(image.getWidth() * (double) image.getHeight() <= 24e6);
		assertTrue("smaller than the zoom asked", image.getWidth() < 1.25 * 96 / 72 * 3000);
		assertEquals("the label still tells the zoom asked", "125%", f.zoom());
	}

	////////////////////////////////// page operations //////////////////////////////////

	@Test
	public void rotateButtonsTurnTheSelectedPages() throws Exception {
		PanelFixture f = open();
		f.click(RIGHT);
		assertEquals(90, rotation(f.panel.getCurrentVersion(), 0));
		assertEquals(0, rotation(f.panel.getCurrentVersion(), 1));
		f.click(LEFT);
		f.click(LEFT);
		assertEquals(270, rotation(f.panel.getCurrentVersion(), 0));
		f.select(1, 2);
		f.click(RIGHT);
		assertEquals(90, rotation(f.panel.getCurrentVersion(), 1));
		assertEquals(90, rotation(f.panel.getCurrentVersion(), 2));
		assertEquals(270, rotation(f.panel.getCurrentVersion(), 0));
		assertEquals(4, f.changes.get());
	}

	@Test
	public void upAndDownMoveThePagesAndTheSelectionWithThem() throws Exception {
		PanelFixture f = open();
		f.select(1);
		f.click("Up");
		assertArrayEquals(new String[] { "B", "A", "C" }, f.texts());
		assertEquals(0, f.pageList.getSelectedIndex());
		assertEquals(0, f.currentPage());
		f.click("Down");
		assertArrayEquals(new String[] { "A", "B", "C" }, f.texts());
		f.select(0, 1);
		f.click("Down");
		assertArrayEquals(new String[] { "C", "A", "B" }, f.texts());
		assertArrayEquals(new int[] { 1, 2 }, f.pageList.getSelectedIndices());
	}

	@Test
	public void pagesAtTheBorderDoNotMove() throws Exception {
		PanelFixture f = open();
		f.click("Up");
		assertArrayEquals(new String[] { "A", "B", "C" }, f.texts());
		assertEquals(0, f.currentPage());
		f.select(2);
		f.click("Down");
		assertArrayEquals(new String[] { "A", "B", "C" }, f.texts());
		assertEquals(2, f.currentPage());
		f.select(0, 1);
		f.click("Up");
		assertArrayEquals(new String[] { "A", "B", "C" }, f.texts());
	}

	@Test
	public void removeAsksAndThenDeletesThePage() throws Exception {
		PanelFixture f = open();
		f.select(1);
		dialogs.expect(click("No"), click("Yes"));
		f.click("Remove");
		assertEquals(3, pageCount(f.panel.getCurrentVersion()));
		assertFalse(f.panel.isModified());
		f.click("Remove");
		assertArrayEquals(new String[] { "A", "C" }, f.texts());
		assertTrue(dialogs.seen().get(0), dialogs.seen().get(0).contains("Delete page 2?"));
		assertEquals("the pages are shown without the removed one", 2, f.pageList.getModel().getSize());
	}

	@Test
	public void removingAllThePagesIsRefused() throws Exception {
		PanelFixture f = open();
		f.select(0, 1, 2);
		dialogs.expect(click("Yes"), click("OK"));
		f.click("Remove");
		assertTrue(dialogs.seen().get(0), dialogs.seen().get(0).contains("Delete 3 pages?"));
		assertTrue(dialogs.lastSeen(), dialogs.lastSeen().contains("at least one page"));
		assertEquals(3, pageCount(f.panel.getCurrentVersion()));
		assertFalse(f.panel.isModified());
		assertFalse(f.isBusy());
		assertTrue("the buttons work again", f.button("Remove").isEnabled());
	}

	@Test
	public void insertPutsThePagesOfAnotherFileAfterTheCurrentPage() throws Exception {
		PanelFixture f = open();
		File other = textPdf(temp.getRoot(), "other.pdf", "X", "Y");
		dialogs.expect(choose(other), DialogScript.cancelChooser());
		f.click("Insert...");
		assertArrayEquals(new String[] { "A", "X", "Y", "B", "C" }, f.texts());
		assertEquals(5, f.pageList.getModel().getSize());
		f.click("Insert...");
		assertEquals(5, pageCount(f.panel.getCurrentVersion()));
	}

	@Test
	public void insertOfAFileThatIsNotAPdfReportsTheProblem() throws Exception {
		PanelFixture f = open();
		File garbage = temp.newFile("garbage.pdf");
		Files.write(garbage.toPath(), "garbage".getBytes(StandardCharsets.UTF_8));
		dialogs.expect(choose(garbage), click("OK"));
		f.click("Insert...");
		assertEquals(3, pageCount(f.panel.getCurrentVersion()));
		assertFalse(f.panel.isModified());
	}

	@Test
	public void extractWritesTheAskedPagesInANewFile() throws Exception {
		PanelFixture f = open();
		File out = new File(temp.getRoot(), "some.pdf");
		CountDownLatch told = new CountDownLatch(1);
		dialogs.expect(type("3,1", "OK"), choose(out), DialogScript.signal(told, "OK"));
		f.click("Extract...");
		assertTrue(told.await(15, TimeUnit.SECONDS));
		assertArrayEquals(new String[] { "C", "A" }, pageTexts(out));
		assertFalse("the document itself is not changed", f.panel.isModified());
	}

	@Test
	public void extractProposesTheCurrentPageAndTheOutputNextToTheFile() throws Exception {
		PanelFixture f = open(abc(), 1);
		dialogs.expect(dialog -> {
			assertEquals("2", DialogScript.find(dialog, JTextField.class).getText());
			DialogScript.clickButton(dialog, "Cancel");
		});
		f.click("Extract...");
		assertEquals("a cancelled question writes nothing", 1, dialogs.seen().size());
	}

	@Test
	public void extractWithAWrongRangeOrACancelledOutputWritesNothing() throws Exception {
		PanelFixture f = open();
		dialogs.expect(type("9", "OK"), click("OK"), type("1", "OK"), DialogScript.cancelChooser());
		f.click("Extract...");
		assertTrue(dialogs.lastSeen(), dialogs.lastSeen().contains("1 to 3"));
		f.click("Extract...");
		assertFalse(new File(temp.getRoot(), "abc_pages.pdf").exists());
	}

	@Test
	public void extractProposesTheMarkedPagesWhenTheEditorIsOnScreen() throws Exception {
		Assume.assumeFalse(GraphicsEnvironment.isHeadless());
		PanelFixture f = open();
		JFrame frame = f.onEdt(() -> {
			JFrame window = new JFrame("test");
			window.getContentPane().add(f.panel);
			window.setSize(900, 700);
			window.setVisible(true);
			return window;
		});
		try {
			f.select(0, 2);
			dialogs.expect(dialog -> {
				String proposed = DialogScript.find(dialog, JTextField.class).getText();
				DialogScript.clickButton(dialog, "Cancel");
				assertEquals("1,3", proposed);
			});
			f.click("Extract...");
		} finally {
			f.edt(frame::dispose);
		}
	}

	////////////////////////////////// merge //////////////////////////////////

	@Test
	public void mergeOpensTheMergeDialogWithTheFile() throws Exception {
		PanelFixture f = open();
		dialogs.expect(dialog -> assertEquals("Merge PDF files", dialog.getTitle()));
		f.click("Merge...");
		assertEquals(1, dialogs.seen().size());
	}

	@Test
	public void mergeOfAModifiedDocumentCanSaveItFirst() throws Exception {
		PanelFixture f = open();
		File file = f.panel.getTarget();
		f.click(RIGHT);
		dialogs.expect(click("Yes"), dialog -> { });
		f.click("Merge...");
		assertTrue(dialogs.seen().get(0), dialogs.seen().get(0).contains("Save the changes first?"));
		assertEquals("saved before merging", 90, rotation(file, 0));
		assertFalse(f.panel.isModified());
	}

	/** Enter in the "Save as" dialog must not write over the original */
	@Test
	public void saveAsProposesAnotherName() throws Exception {
		PanelFixture f = open();
		String original = f.panel.getTarget().getName();
		String[] proposed = { null };
		dialogs.expect(dialog -> {
			javax.swing.JFileChooser chooser = DialogScript.find(dialog, javax.swing.JFileChooser.class);
			proposed[0] = chooser.getSelectedFile().getName();
			chooser.cancelSelection();
		});
		assertFalse(f.onEdt(f.panel::saveAs));
		assertEquals(original.replace(".pdf", " (1).pdf"), proposed[0]);
	}

	@Test
	public void mergeOfAModifiedDocumentCanUseTheSavedFile() throws Exception {
		PanelFixture f = open();
		File file = f.panel.getTarget();
		f.click(RIGHT);
		dialogs.expect(click("No"), dialog -> { });
		f.click("Merge...");
		assertEquals(0, rotation(file, 0));
		assertTrue(f.panel.isModified());
	}

	@Test
	public void mergeStopsWhenTheSaveBeforeItIsRefused() throws Exception {
		PanelFixture f = open();
		File file = f.panel.getTarget();
		f.click(RIGHT);
		Files.write(file.toPath(), "someone else wrote this".getBytes(StandardCharsets.UTF_8));
		dialogs.expect(click("Yes"), click("No"));
		f.click("Merge...");
		assertEquals("no merge dialog", 2, dialogs.seen().size());
		assertTrue(f.panel.isModified());
	}

	////////////////////////////////// history / saving //////////////////////////////////

	@Test
	public void undoAndRedoGoThroughTheHistoryWithButtonsAndMethods() throws Exception {
		PanelFixture f = open();
		f.edt(f.panel::undo);
		f.edt(f.panel::redo);
		f.settle();
		assertEquals("nothing to undo or redo", 0, f.changes.get());
		f.click(RIGHT);
		assertTrue(f.button("Undo").isEnabled());
		assertFalse(f.button("Redo").isEnabled());
		assertTrue(f.button("Save").isEnabled());
		f.click("Undo");
		assertEquals(0, rotation(f.panel.getCurrentVersion(), 0));
		assertFalse(f.panel.isModified());
		assertFalse(f.button("Undo").isEnabled());
		assertTrue(f.button("Redo").isEnabled());
		assertFalse(f.button("Save").isEnabled());
		f.edt(f.panel::redo);
		f.settle();
		assertEquals(90, rotation(f.panel.getCurrentVersion(), 0));
		assertTrue(f.panel.isModified());
		assertEquals("the owner is told after every change and every undo", 3, f.changes.get());
	}

	@Test
	public void saveWritesTheTargetAndTheSaveButtonGoesOff() throws Exception {
		PanelFixture f = open();
		File file = f.panel.getTarget();
		f.click(RIGHT);
		assertEquals("the file is not written before saving", 0, rotation(file, 0));
		assertTrue(f.onEdt(f.panel::save));
		assertEquals(90, rotation(file, 0));
		assertFalse(f.panel.isModified());
		assertFalse(f.button("Save").isEnabled());
		assertEquals(2, f.changes.get());
	}

	@Test
	public void saveWithoutChangesDoesNotTouchTheFile() throws Exception {
		PanelFixture f = open();
		long time = f.panel.getTarget().lastModified();
		assertTrue(f.onEdt(f.panel::save));
		assertEquals(time, f.panel.getTarget().lastModified());
		assertEquals(0, f.changes.get());
	}

	@Test
	public void saveButtonSaves() throws Exception {
		PanelFixture f = open();
		f.click(LEFT);
		f.click("Save");
		assertEquals(270, rotation(f.panel.getTarget(), 0));
	}

	@Test
	public void saveAsksBeforeOverwritingAFileChangedByAnotherProgram() throws Exception {
		PanelFixture f = open();
		File file = f.panel.getTarget();
		File foreign = textPdf(temp.getRoot(), "foreign.pdf", "FOREIGN");
		f.click(RIGHT);
		Files.copy(foreign.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		assertTrue(file.setLastModified(file.lastModified() + 60000));
		dialogs.expect(click("No"), click("Yes"));
		assertFalse(f.onEdt(f.panel::save));
		assertArrayEquals(new String[] { "FOREIGN" }, pageTexts(file));
		assertTrue(f.panel.isModified());
		assertTrue(f.onEdt(f.panel::save));
		assertEquals(90, rotation(file, 0));
		assertTrue(dialogs.seen().get(0), dialogs.seen().get(0).contains("changed by another program"));
	}

	@Test
	public void saveFailureIsReportedAndTheChangesStay() throws Exception {
		File folder = temp.newFolder("work");
		File file = textPdf(folder, "doc.pdf", "A", "B");
		PanelFixture f = open(file, 0);
		f.click(RIGHT);
		assertTrue(file.delete());
		assertTrue(folder.delete());
		dialogs.expect(click("OK"));
		assertFalse(f.onEdt(f.panel::save));
		assertTrue(f.panel.isModified());
		assertEquals(1, dialogs.seen().size());
	}

	@Test
	public void saveAsWritesAnotherFileWhichBecomesTheTarget() throws Exception {
		PanelFixture f = open();
		File original = f.panel.getTarget();
		File copy = new File(temp.getRoot(), "copy.pdf");
		f.click(RIGHT);
		dialogs.expect(DialogScript.cancelChooser(), choose(copy));
		assertFalse("cancelled", f.onEdt(f.panel::saveAs));
		assertTrue(f.panel.isModified());
		assertTrue(f.onEdt(f.panel::saveAs));
		assertEquals(copy, f.panel.getTarget());
		assertEquals(90, rotation(copy, 0));
		assertEquals("the first file keeps its content", 0, rotation(original, 0));
		assertFalse(f.panel.isModified());
		f.click(RIGHT);
		f.click("Save");
		assertEquals("Save writes the new target", 180, rotation(copy, 0));
	}

	@Test
	public void saveAsButtonWorks() throws Exception {
		PanelFixture f = open();
		File copy = new File(temp.getRoot(), "button.pdf");
		dialogs.expect(choose(copy));
		f.click("Save as...");
		assertTrue(copy.isFile());
		assertEquals(copy, f.panel.getTarget());
	}

	////////////////////////////////// warnings / busy / release //////////////////////////////////

	@Test
	public void aProtectedPdfAsksOnceBeforeTheFirstChange() throws Exception {
		File protectedFile = PdfFixtures.encrypted(abc(), new File(temp.getRoot(), "protected.pdf"), "owner", "", true);
		PanelFixture f = open(protectedFile, 0);
		dialogs.expect(click("No"), click("Yes"));
		f.click(RIGHT);
		assertFalse("refused", f.panel.isModified());
		f.click(RIGHT);
		assertTrue(dialogs.lastSeen(), dialogs.lastSeen().contains("not be protected any more"));
		assertEquals(90, rotation(f.panel.getCurrentVersion(), 0));
		f.click(RIGHT); // no more questions
		assertEquals(180, rotation(f.panel.getCurrentVersion(), 0));
		assertEquals(2, dialogs.seen().size());
	}

	@Test
	public void whileTheEditorWorksTheButtonsAndTheMethodsAreOff() throws Exception {
		PanelFixture f = open();
		CountDownLatch gate = new CountDownLatch(1);
		f.worker.submit(() -> {
			gate.await();
			return null;
		});
		try {
			f.edt(() -> f.button(RIGHT).doClick(0));
			assertTrue(f.isBusy());
			assertEquals("Working...", f.status());
			assertFalse(f.button("Remove").isEnabled());
			assertFalse(f.button("+").isEnabled());
			f.edt(() -> {
				f.panel.showPage(2);
				f.panel.undo();
				f.panel.redo();
				f.button("+").doClick(0);
				f.button(LEFT).doClick(0);
			});
			Point anywhere = new Point(100, 100);
			f.press(anywhere, 1);
			f.mouse(java.awt.event.MouseEvent.MOUSE_MOVED, 100, 100, 0, 0);
		} finally {
			gate.countDown();
		}
		f.settle();
		assertFalse(f.isBusy());
		assertEquals("only the first change happened", 90, rotation(f.panel.getCurrentVersion(), 0));
		assertEquals(0, f.currentPage());
		assertEquals("125%", f.zoom());
	}

	@Test
	public void thumbnailsAreDrawnForTheRowsSeenAndRenewedAfterAChange() throws Exception {
		PanelFixture f = open();
		paintList(f);
		f.settle();
		Map<Integer, ImageIcon> thumbnails = f.get("thumbnails");
		assertEquals(3, thumbnails.size());
		paintList(f);
		for (ImageIcon icon : thumbnails.values()) {
			assertEquals("the real picture replaced the empty one", 255, ((BufferedImage) icon.getImage()).getRGB(1, 1) >>> 24);
		}
		f.click(RIGHT);
		assertTrue("another version: the pictures are made again", thumbnails.isEmpty());
	}

	private static void paintList(PanelFixture f) throws Exception {
		f.edt(() -> {
			f.pageList.setSize(200, 700);
			BufferedImage image = new BufferedImage(200, 700, BufferedImage.TYPE_INT_RGB);
			java.awt.Graphics2D g = image.createGraphics();
			f.pageList.paint(g);
			g.dispose();
		});
	}

	@Test
	public void releaseDeletesTheTemporaryFilesAndStopsTheEditor() throws Exception {
		PanelFixture f = open();
		File copy = f.panel.getCurrentVersion();
		assertTrue(copy.isFile());
		f.release();
		assertTrue(f.worker.awaitTermination(15, TimeUnit.SECONDS));
		assertFalse(copy.exists());
		f.release();
		f.edt(() -> {
			f.panel.showPage(1);
			f.button(RIGHT).doClick(0);
		});
		assertTrue("the original is never touched", f.panel.getTarget().isFile());
		assertEquals(0, rotation(f.panel.getTarget(), 0));
	}
}
