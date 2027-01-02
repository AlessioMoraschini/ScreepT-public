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
import static multimedia.conversion.pdfedit.DialogScript.clickButton;
import static multimedia.conversion.pdfedit.PdfFixtures.pageTexts;
import static multimedia.conversion.pdfedit.PdfFixtures.textPdf;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.Cursor;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import javax.swing.JDialog;
import javax.swing.JList;
import javax.swing.JPanel;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.rules.Timeout;

import various.common.light.i18n.I18n;

public class PdfDialogsTest {

	@Rule
	public final TemporaryFolder temp = new TemporaryFolder();
	@Rule
	public final DialogScript dialogs = new DialogScript();
	@Rule
	public final Timeout timeout = Timeout.seconds(28);

	private static Consumer<JDialog> thenCount(CountDownLatch latch, String button) {
		return dialog -> {
			latch.countDown();
			clickButton(dialog, button);
		};
	}

	////////////////////////////////// choose //////////////////////////////////

	@Test
	public void chooseReturnsNothingWhenCancelled() {
		dialogs.expect(DialogScript.cancelChooser());
		assertTrue(PdfDialogs.choose(null, temp.getRoot(), false, "PDF", "pdf").isEmpty());
	}

	@Test
	public void chooseReturnsTheSelectedFile() throws Exception {
		File file = textPdf(temp.getRoot(), "a.pdf", "A");
		dialogs.expect(choose(file));
		List<File> chosen = PdfDialogs.choose(null, temp.getRoot(), false, "PDF", "pdf");
		assertEquals(1, chosen.size());
		assertEquals(file, chosen.get(0));
	}

	@Test
	public void chooseReturnsAllTheSelectedFilesWhenSeveralAreAllowed() throws Exception {
		File a = textPdf(temp.getRoot(), "a.pdf", "A");
		File b = textPdf(temp.getRoot(), "b.pdf", "B");
		dialogs.expect(choose(a, b));
		List<File> chosen = PdfDialogs.choose(null, temp.getRoot(), true, "PDF", "pdf");
		assertEquals(2, chosen.size());
		assertTrue(chosen.contains(a) && chosen.contains(b));
	}

	////////////////////////////////// chooseOutput //////////////////////////////////

	@Test
	public void chooseOutputReturnsNullWhenCancelled() {
		dialogs.expect(DialogScript.cancelChooser());
		assertNull(PdfDialogs.chooseOutput(null, new File(temp.getRoot(), "x.pdf")));
	}

	@Test
	public void chooseOutputKeepsAPdfNameAsItIs() {
		File wanted = new File(temp.getRoot(), "Report.PDF");
		dialogs.expect(choose(wanted));
		assertEquals(wanted, PdfDialogs.chooseOutput(null, new File(temp.getRoot(), "x.pdf")));
	}

	@Test
	public void chooseOutputAddsTheExtension() {
		dialogs.expect(choose(new File(temp.getRoot(), "report")));
		assertEquals(new File(temp.getRoot(), "report.pdf"), PdfDialogs.chooseOutput(null, new File(temp.getRoot(), "x.pdf")));
	}

	@Test
	public void chooseOutputAsksBeforeOverwritingAFile() throws Exception {
		File existing = textPdf(temp.getRoot(), "report.pdf", "OLD");
		dialogs.expect(choose(existing), click(I18n.t("common.cancel")));
		assertNull(PdfDialogs.chooseOutput(null, new File(temp.getRoot(), "x.pdf")));
		dialogs.expect(choose(existing), click(I18n.fmt("gui.save_as_other", "report (1).pdf")));
		assertEquals(new File(temp.getRoot(), "report (1).pdf"), PdfDialogs.chooseOutput(null, new File(temp.getRoot(), "x.pdf")));
	}

	@Test
	public void chooseOutputAsksBeforeOverwritingTheFileWithTheAddedExtension() throws Exception {
		File existing = textPdf(temp.getRoot(), "report.pdf", "OLD");
		File proposal = new File(temp.getRoot(), "x.pdf");
		dialogs.expect(choose(new File(temp.getRoot(), "report")), click(I18n.t("common.cancel")));
		assertNull(PdfDialogs.chooseOutput(null, proposal));
		dialogs.expect(choose(new File(temp.getRoot(), "report")), click(I18n.t("misc.overwrite")));
		assertEquals(existing, PdfDialogs.chooseOutput(null, proposal));
		assertTrue(dialogs.seen().get(1), dialogs.seen().get(1).contains(I18n.fmt("msg.file_already_there", "report.pdf")));
	}

	////////////////////////////////// confirm / error //////////////////////////////////

	@Test
	public void confirmAnswersYesNoAndClosing() {
		dialogs.expect(click("Yes"), click("No"), DialogScript.close());
		assertTrue(PdfDialogs.confirm(null, "Sure?"));
		assertFalse(PdfDialogs.confirm(null, "Sure?"));
		assertFalse("closing the question is not a yes", PdfDialogs.confirm(null, "Sure?"));
		assertTrue(dialogs.lastSeen(), dialogs.lastSeen().contains("Sure?"));
	}

	@Test
	public void errorShowsTheMessageOfTheCause() {
		dialogs.expect(click("OK"), click("OK"), click("OK"), click("OK"));
		PdfDialogs.error(null, new IOException("disk full"));
		assertTrue(dialogs.lastSeen(), dialogs.lastSeen().contains("disk full"));
		PdfDialogs.error(null, new ExecutionException(new IOException("inner problem")));
		assertTrue(dialogs.lastSeen(), dialogs.lastSeen().contains("inner problem"));
		PdfDialogs.error(null, new IllegalStateException());
		assertTrue("no message: the class tells what happened", dialogs.lastSeen().contains("IllegalStateException"));
		PdfDialogs.error(null, new OutOfMemoryError("heap"));
		assertTrue(dialogs.lastSeen(), dialogs.lastSeen().contains("Not enough memory"));
	}

	@Test
	public void errorOfAnExecutionExceptionWithoutCauseShowsItself() {
		dialogs.expect(click("OK"));
		PdfDialogs.error(null, new ExecutionException("wrapper only", null));
		assertTrue(dialogs.lastSeen(), dialogs.lastSeen().contains("wrapper only"));
	}

	////////////////////////////////// inBackground //////////////////////////////////

	@Test
	public void inBackgroundWritesAndTellsWhere() throws Exception {
		File out = new File(temp.getRoot(), "made.bin");
		CountDownLatch told = new CountDownLatch(1);
		dialogs.expect(thenCount(told, "OK"));
		JPanel parent = new JPanel();
		Cursor before = parent.getCursor();
		PdfDialogs.inBackground(parent, out, target -> Files.write(target.toPath(), "done".getBytes(StandardCharsets.UTF_8)));
		assertTrue(told.await(15, TimeUnit.SECONDS));
		assertEquals("done", new String(Files.readAllBytes(out.toPath()), StandardCharsets.UTF_8));
		assertTrue(dialogs.lastSeen(), dialogs.lastSeen().contains("Created " + out.getAbsolutePath()));
		assertEquals(before, parent.getCursor());
	}

	@Test
	public void inBackgroundReportsAFailureAndRestoresTheCursor() throws Exception {
		CountDownLatch told = new CountDownLatch(1);
		dialogs.expect(thenCount(told, "OK"));
		JPanel parent = new JPanel();
		Cursor before = parent.getCursor();
		PdfDialogs.inBackground(parent, new File(temp.getRoot(), "never.bin"), target -> {
			throw new IOException("no space left");
		});
		assertTrue(told.await(15, TimeUnit.SECONDS));
		assertTrue(dialogs.lastSeen(), dialogs.lastSeen().contains("no space left"));
		assertFalse(new File(temp.getRoot(), "never.bin").exists());
		assertEquals(before, parent.getCursor());
	}

	////////////////////////////////// merge //////////////////////////////////

	/** The list of the merge dialog, with the row selected */
	private static void select(JDialog dialog, int row) {
		DialogScript.find(dialog, JList.class).setSelectedIndex(row);
	}

	@Test
	public void pdfInAFolderFindsOnlyPdfAndOnlyDeepWhenRecursive() throws Exception {
		File top = textPdf(temp.getRoot(), "b.PDF", "T");
		File sub = temp.newFolder("sub");
		File deep = textPdf(sub, "a.pdf", "D");
		temp.newFile("notes.txt");
		assertEquals(java.util.Arrays.asList(top), PdfDialogs.pdfIn(temp.getRoot(), false));
		assertEquals(java.util.Arrays.asList(top, deep), PdfDialogs.pdfIn(temp.getRoot(), true));
	}

	@Test
	public void mergeNeedsAtLeastTwoFiles() throws Exception {
		File a = textPdf(temp.getRoot(), "a.pdf", "A");
		dialogs.expect(dialog -> clickButton(dialog, "Merge..."), click("OK"));
		PdfDialogs.merge(new JPanel(), a);
		assertEquals(2, dialogs.seen().size());
		assertTrue(dialogs.lastSeen(), dialogs.lastSeen().contains("at least two files"));
	}

	@Test
	public void mergeNeverListsTheSameFileTwice() throws Exception {
		File a = textPdf(temp.getRoot(), "a.pdf", "A");
		dialogs.expect(dialog -> {
			clickButton(dialog, "Add..."); // a again, with another spelling of the path
			clickButton(dialog, "Merge...");
		}, choose(new File(temp.getRoot(), "." + File.separator + "a.pdf")), click("OK"));
		PdfDialogs.merge(new JPanel(), a);
		assertTrue(dialogs.lastSeen(), dialogs.lastSeen().contains("at least two files"));
	}

	@Test
	public void mergeWithoutAnyFileProposedStartsEmpty() {
		dialogs.expect(dialog -> clickButton(dialog, "Merge..."), click("OK"));
		PdfDialogs.merge(new JPanel(), null);
		assertTrue(dialogs.lastSeen(), dialogs.lastSeen().contains("at least two files"));
	}

	@Test
	public void mergeJoinsTheFilesInTheOrderOfTheList() throws Exception {
		File a = textPdf(temp.getRoot(), "a.pdf", "A1", "A2");
		File b = textPdf(temp.getRoot(), "b.pdf", "B1");
		File c = textPdf(temp.getRoot(), "c.pdf", "C1");
		File out = new File(temp.getRoot(), "joined.pdf");
		CountDownLatch told = new CountDownLatch(1);
		dialogs.expect(dialog -> {
			clickButton(dialog, "Add..."); // b, c
			select(dialog, 2);
			clickButton(dialog, "Remove"); // a, b
			select(dialog, 0);
			clickButton(dialog, "Up"); // already first: nothing
			select(dialog, 1);
			clickButton(dialog, "Up"); // b, a
			select(dialog, 1);
			clickButton(dialog, "Down"); // already last: nothing
			clickButton(dialog, "Merge...");
		}, choose(b, c), choose(out), thenCount(told, "OK"));
		PdfDialogs.merge(new JPanel(), a);
		assertTrue(told.await(15, TimeUnit.SECONDS));
		assertArrayEquals(new String[] { "B1", "A1", "A2" }, pageTexts(out));
	}

	@Test
	public void mergeDownMovesAFileAfterTheNext() throws Exception {
		File a = textPdf(temp.getRoot(), "a.pdf", "A1");
		File b = textPdf(temp.getRoot(), "b.pdf", "B1");
		File out = new File(temp.getRoot(), "joined.pdf");
		CountDownLatch told = new CountDownLatch(1);
		dialogs.expect(dialog -> {
			clickButton(dialog, "Add...");
			select(dialog, 0);
			clickButton(dialog, "Down"); // b, a
			clickButton(dialog, "Merge...");
		}, choose(b), choose(out), thenCount(told, "OK"));
		PdfDialogs.merge(new JPanel(), a);
		assertTrue(told.await(15, TimeUnit.SECONDS));
		assertArrayEquals(new String[] { "B1", "A1" }, pageTexts(out));
	}

	@Test
	public void mergeCancelledAtTheOutputWritesNothing() throws Exception {
		File a = textPdf(temp.getRoot(), "a.pdf", "A1");
		File b = textPdf(temp.getRoot(), "b.pdf", "B1");
		dialogs.expect(dialog -> {
			clickButton(dialog, "Add...");
			clickButton(dialog, "Merge...");
		}, choose(b), DialogScript.cancelChooser());
		PdfDialogs.merge(new JPanel(), a);
		assertFalse(new File(temp.getRoot(), "merged.pdf").exists());
	}

	@Test
	public void mergeOfAFileThatIsNotAPdfReportsTheProblem() throws Exception {
		File a = textPdf(temp.getRoot(), "a.pdf", "A1");
		File garbage = temp.newFile("garbage.pdf");
		Files.write(garbage.toPath(), "no pdf".getBytes(StandardCharsets.UTF_8));
		File out = new File(temp.getRoot(), "joined.pdf");
		CountDownLatch told = new CountDownLatch(1);
		dialogs.expect(dialog -> {
			clickButton(dialog, "Add...");
			clickButton(dialog, "Merge...");
		}, choose(garbage), choose(out), thenCount(told, "OK"));
		PdfDialogs.merge(new JPanel(), a);
		assertTrue(told.await(15, TimeUnit.SECONDS));
		assertFalse(out.exists());
		assertFalse(dialogs.lastSeen(), dialogs.lastSeen().contains("Created"));
	}
}
