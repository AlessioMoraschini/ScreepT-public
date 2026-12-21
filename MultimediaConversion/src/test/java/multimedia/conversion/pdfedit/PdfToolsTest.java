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

import static multimedia.conversion.pdfedit.PdfFixtures.pageCount;
import static multimedia.conversion.pdfedit.PdfFixtures.pageTexts;
import static multimedia.conversion.pdfedit.PdfFixtures.textPdf;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageXYZDestination;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.rules.Timeout;

public class PdfToolsTest {

	@Rule
	public final TemporaryFolder temp = new TemporaryFolder();
	@Rule
	public final Timeout timeout = Timeout.seconds(25);

	private File abcd() throws IOException {
		return textPdf(temp.getRoot(), "abcd.pdf", "A", "B", "C", "D");
	}

	private static String[] letters(String... values) {
		return values;
	}

	private static List<String> leftovers(File folder) {
		List<String> names = new ArrayList<>();
		for (String name : folder.list()) {
			if (name.startsWith(".screept-")) {
				names.add(name);
			}
		}
		return names;
	}

	/** Applies the change and returns the texts of the pages after saving */
	private String[] after(File source, ThrowingChange change) throws IOException {
		File out = new File(temp.getRoot(), "after.pdf");
		List<Closeable> resources = new ArrayList<>();
		try (PDDocument doc = PdfTools.load(source)) {
			change.apply(doc, resources);
			doc.save(out);
		} finally {
			for (Closeable resource : resources) {
				resource.close();
			}
		}
		return pageTexts(out);
	}

	private interface ThrowingChange {
		void apply(PDDocument doc, List<Closeable> resources) throws IOException;
	}

	////////////////////////////////// parsePages //////////////////////////////////

	@Test
	public void parsePagesReadsSinglePagesAndRanges() {
		assertArrayEquals(new int[] { 0, 1, 2, 6 }, PdfTools.parsePages("1-3,7", 10));
		assertArrayEquals(new int[] { 4 }, PdfTools.parsePages("5", 5));
		assertArrayEquals(new int[] { 0 }, PdfTools.parsePages("1", 1));
	}

	@Test
	public void parsePagesKeepsTheGivenOrderAndCountsDown() {
		assertArrayEquals(new int[] { 4, 3, 2 }, PdfTools.parsePages("5-3", 9));
		assertArrayEquals(new int[] { 6, 0, 1 }, PdfTools.parsePages("7,1-2", 7));
	}

	@Test
	public void parsePagesDropsRepetitionsAndTolleratesSpacesAndSemicolons() {
		assertArrayEquals(new int[] { 0, 1, 2, 3 }, PdfTools.parsePages(" 1 - 3 ; 2 , 4 ,, ", 4));
	}

	@Test
	public void parsePagesRejectsEmptyAndOutOfRangeInput() {
		for (String bad : new String[] { "", "   ", ",;", "0", "-1", "6", "1-6", "abc", "1-2-3", "1,x", "1.5", "2-" }) {
			try {
				PdfTools.parsePages(bad, 5);
				fail("accepted '" + bad + "'");
			} catch (IllegalArgumentException expected) {
				assertFalse(expected.getMessage().isEmpty());
			}
		}
	}

	@Test
	public void parsePagesMessageSaysTheValidRange() {
		try {
			PdfTools.parsePages("8", 3);
			fail();
		} catch (IllegalArgumentException e) {
			assertTrue(e.getMessage(), e.getMessage().contains("1 to 3"));
		}
	}

	////////////////////////////////// load / writeAtomically //////////////////////////////////

	@Test
	public void loadRejectsMissingEmptyAndCorruptFiles() throws Exception {
		File empty = temp.newFile("empty.pdf");
		File garbage = temp.newFile("garbage.pdf");
		Files.write(garbage.toPath(), "this is not a pdf at all".getBytes(StandardCharsets.UTF_8));
		for (File bad : new File[] { new File(temp.getRoot(), "missing.pdf"), empty, garbage }) {
			try {
				PdfTools.load(bad).close();
				fail("loaded " + bad.getName());
			} catch (IOException expected) {
				// the editor shows the message of this exception
			}
		}
	}

	@Test
	public void writeAtomicallyWritesAndReplaces() throws Exception {
		File target = new File(temp.getRoot(), "t.bin");
		PdfTools.writeAtomically(target, tmp -> Files.write(tmp.toPath(), new byte[] { 1, 2, 3 }));
		assertArrayEquals(new byte[] { 1, 2, 3 }, Files.readAllBytes(target.toPath()));
		PdfTools.writeAtomically(target, tmp -> Files.write(tmp.toPath(), new byte[] { 9 }));
		assertArrayEquals(new byte[] { 9 }, Files.readAllBytes(target.toPath()));
		assertTrue(leftovers(temp.getRoot()).isEmpty());
	}

	@Test
	public void writeAtomicallyLeavesTheTargetUntouchedWhenTheWriterFails() throws Exception {
		File target = new File(temp.getRoot(), "t.bin");
		Files.write(target.toPath(), new byte[] { 7 });
		try {
			PdfTools.writeAtomically(target, tmp -> {
				Files.write(tmp.toPath(), new byte[] { 1, 1, 1 });
				throw new IOException("disk full");
			});
			fail();
		} catch (IOException e) {
			assertEquals("disk full", e.getMessage());
		}
		assertArrayEquals(new byte[] { 7 }, Files.readAllBytes(target.toPath()));
		assertTrue("temporary file left behind", leftovers(temp.getRoot()).isEmpty());
	}

	@Test(expected = IOException.class)
	public void writeAtomicallyFailsWhenTheFolderDoesNotExist() throws Exception {
		PdfTools.writeAtomically(new File(temp.getRoot(), "nope/t.bin"), tmp -> Files.write(tmp.toPath(), new byte[1]));
	}

	////////////////////////////////// extract //////////////////////////////////

	@Test
	public void extractWritesTheGivenPagesInTheGivenOrder() throws Exception {
		File out = new File(temp.getRoot(), "out.pdf");
		PdfTools.extract(abcd(), new int[] { 3, 0, 2 }, out);
		assertArrayEquals(letters("D", "A", "C"), pageTexts(out));
	}

	@Test
	public void extractOfASinglePageDocumentCopiesItAll() throws Exception {
		File one = textPdf(temp.getRoot(), "one.pdf", "ONLY");
		File out = new File(temp.getRoot(), "out.pdf");
		PdfTools.extract(one, new int[] { 0 }, out);
		assertArrayEquals(letters("ONLY"), pageTexts(out));
	}

	@Test
	public void extractWithAPageOutOfRangeWritesNothing() throws Exception {
		File out = new File(temp.getRoot(), "out.pdf");
		try {
			PdfTools.extract(abcd(), new int[] { 0, 4 }, out);
			fail();
		} catch (IndexOutOfBoundsException expected) {
			// the page does not exist
		}
		assertFalse(out.exists());
		assertTrue(leftovers(temp.getRoot()).isEmpty());
	}

	@Test
	public void extractOfACorruptFileFails() throws Exception {
		File garbage = temp.newFile("garbage.pdf");
		Files.write(garbage.toPath(), new byte[] { 1, 2, 3 });
		File out = new File(temp.getRoot(), "out.pdf");
		try {
			PdfTools.extract(garbage, new int[] { 0 }, out);
			fail();
		} catch (IOException expected) {
			assertFalse(out.exists());
		}
	}

	@Test
	public void extractDropsLinksToOtherPagesButKeepsWebLinks() throws Exception {
		File source = new File(temp.getRoot(), "links.pdf");
		try (PDDocument doc = new PDDocument()) {
			for (int i = 0; i < 3; i++) {
				PdfFixtures.rawPage(doc, PdfFixtures.line("P" + i, 100, 700));
			}
			PDAnnotationLink toPage = new PDAnnotationLink();
			toPage.setRectangle(new PDRectangle(10, 10, 50, 20));
			PDPageXYZDestination destination = new PDPageXYZDestination();
			destination.setPage(doc.getPage(2));
			toPage.setDestination(destination);
			PDAnnotationLink web = new PDAnnotationLink();
			web.setRectangle(new PDRectangle(10, 50, 50, 20));
			PDActionURI uri = new PDActionURI();
			uri.setURI("http://example.com/");
			web.setAction(uri);
			doc.getPage(0).setAnnotations(Arrays.<PDAnnotation>asList(toPage, web));
			doc.save(source);
		}
		File out = new File(temp.getRoot(), "out.pdf");
		PdfTools.extract(source, new int[] { 0 }, out);
		try (PDDocument result = PDDocument.load(out)) {
			assertEquals("the page the link led to must not come along", 1, result.getNumberOfPages());
			List<PDAnnotation> annotations = result.getPage(0).getAnnotations();
			assertEquals(1, annotations.size());
			assertTrue(((PDAnnotationLink) annotations.get(0)).getAction() instanceof PDActionURI);
		}
	}

	@Test
	public void extractKeepsWhatThePageInheritsFromTheTree() throws Exception {
		File source = new File(temp.getRoot(), "inherit.pdf");
		try (PDDocument doc = new PDDocument()) {
			PdfFixtures.rawPage(doc, PdfFixtures.line("X", 10, 10));
			PdfFixtures.rawPage(doc, PdfFixtures.line("Y", 10, 10));
			for (PDPage page : doc.getPages()) {
				page.getCOSObject().removeItem(COSName.MEDIA_BOX);
			}
			doc.getPages().getCOSObject().setItem(COSName.MEDIA_BOX, new PDRectangle(0, 0, 300, 400));
			doc.getPages().getCOSObject().setInt(COSName.ROTATE, 90);
			doc.save(source);
		}
		File out = new File(temp.getRoot(), "out.pdf");
		PdfTools.extract(source, new int[] { 1 }, out);
		try (PDDocument result = PDDocument.load(out)) {
			assertEquals(300, result.getPage(0).getMediaBox().getWidth(), 0.01);
			assertEquals(400, result.getPage(0).getMediaBox().getHeight(), 0.01);
			assertEquals(90, result.getPage(0).getRotation());
		}
		assertArrayEquals(letters("Y"), pageTexts(out));
	}

	////////////////////////////////// merge //////////////////////////////////

	@Test
	public void mergeJoinsTheFilesInOrder() throws Exception {
		File a = textPdf(temp.getRoot(), "a.pdf", "A1", "A2");
		File b = textPdf(temp.getRoot(), "b.pdf", "B1");
		File out = new File(temp.getRoot(), "merged.pdf");
		PdfTools.merge(Arrays.asList(b, a, b), out);
		assertArrayEquals(letters("B1", "A1", "A2", "B1"), pageTexts(out));
		assertTrue(leftovers(temp.getRoot()).isEmpty());
	}

	@Test
	public void mergeCanWriteTheSourceNameOnEveryPage() throws Exception {
		File a = textPdf(temp.getRoot(), "alpha.pdf", "A1", "A2");
		File b = textPdf(temp.getRoot(), "beta.pdf", "B1");
		File out = new File(temp.getRoot(), "merged.pdf");
		String[] names = { "A1 alpha.pdf", "A2 alpha.pdf", "B1 beta.pdf" };
		for (PdfTools.LabelPlace place : PdfTools.LabelPlace.values()) {
			PdfTools.merge(Arrays.asList(a, b), out, place);
			String[] texts = pageTexts(out);
			assertEquals(place.name(), names.length, texts.length);
			for (int i = 0; i < names.length; i++) {
				for (String word : names[i].split(" ")) {
					assertTrue(place.name() + " " + texts[i], texts[i].contains(word));
				}
			}
		}
		assertTrue(leftovers(temp.getRoot()).isEmpty());
	}

	@Test
	public void mergeLabelOfARotatedPageStaysOnThePage() throws Exception {
		File a = textPdf(temp.getRoot(), "rot.pdf", "R1");
		try (PDDocument doc = PdfTools.load(a)) {
			doc.getPage(0).setRotation(90);
			doc.save(a);
		}
		File out = new File(temp.getRoot(), "merged.pdf");
		PdfTools.merge(Arrays.asList(a), out, PdfTools.LabelPlace.TOP_RIGHT);
		assertTrue(pageTexts(out)[0].contains("rot.pdf"));
		assertEquals(90, PdfFixtures.rotation(out, 0));
	}

	@Test
	public void mergeWithACorruptSourceFailsAndWritesNothing() throws Exception {
		File a = textPdf(temp.getRoot(), "a.pdf", "A1");
		File garbage = temp.newFile("garbage.pdf");
		Files.write(garbage.toPath(), "garbage".getBytes(StandardCharsets.UTF_8));
		File out = new File(temp.getRoot(), "merged.pdf");
		try {
			PdfTools.merge(Arrays.asList(a, garbage), out);
			fail();
		} catch (IOException expected) {
			assertFalse(out.exists());
			assertTrue(leftovers(temp.getRoot()).isEmpty());
		}
	}

	@Test
	public void mergeOfAMissingFileFails() throws Exception {
		File a = textPdf(temp.getRoot(), "a.pdf", "A1");
		try {
			PdfTools.merge(Arrays.asList(a, new File(temp.getRoot(), "ghost.pdf")), new File(temp.getRoot(), "m.pdf"));
			fail();
		} catch (IOException expected) {
			assertFalse(new File(temp.getRoot(), "m.pdf").exists());
		}
	}

	////////////////////////////////// rotate / delete //////////////////////////////////

	@Test
	public void rotateAddsAndWrapsTheAngle() throws Exception {
		try (PDDocument doc = PdfTools.load(abcd())) {
			PdfTools.rotate(doc, new int[] { 0, 2 }, 90);
			PdfTools.rotate(doc, new int[] { 0 }, 90);
			PdfTools.rotate(doc, new int[] { 1 }, -90);
			PdfTools.rotate(doc, new int[] { 2 }, 270);
			PdfTools.rotate(doc, new int[] { 2 }, 90);
			assertEquals(180, doc.getPage(0).getRotation());
			assertEquals(270, doc.getPage(1).getRotation());
			assertEquals(90, doc.getPage(2).getRotation());
			assertEquals(0, doc.getPage(3).getRotation());
		}
	}

	@Test(expected = IndexOutOfBoundsException.class)
	public void rotateOfAMissingPageFails() throws Exception {
		try (PDDocument doc = PdfTools.load(abcd())) {
			PdfTools.rotate(doc, new int[] { 4 }, 90);
		}
	}

	@Test
	public void deleteRemovesTheGivenPages() throws Exception {
		assertArrayEquals(letters("A", "D"), after(abcd(), (doc, r) -> PdfTools.delete(doc, new int[] { 2, 1 })));
	}

	@Test
	public void deleteRefusesToEmptyTheDocument() throws Exception {
		try (PDDocument doc = PdfTools.load(abcd())) {
			PdfTools.delete(doc, new int[] { 0, 1, 2, 3 });
			fail();
		} catch (IllegalArgumentException e) {
			assertTrue(e.getMessage(), e.getMessage().contains("at least one page"));
		}
		File one = textPdf(temp.getRoot(), "one.pdf", "ONLY");
		try (PDDocument doc = PdfTools.load(one)) {
			PdfTools.delete(doc, new int[] { 0 });
			fail();
		} catch (IllegalArgumentException expected) {
			// the only page stays
		}
	}

	@Test(expected = IndexOutOfBoundsException.class)
	public void deleteOfAMissingPageFails() throws Exception {
		try (PDDocument doc = PdfTools.load(abcd())) {
			PdfTools.delete(doc, new int[] { 9 });
		}
	}

	////////////////////////////////// move //////////////////////////////////

	@Test
	public void moveSwapsAPageWithItsNeighbour() throws Exception {
		assertArrayEquals(letters("A", "C", "B", "D"), after(abcd(), (doc, r) -> PdfTools.move(doc, new int[] { 2 }, -1)));
		assertArrayEquals(letters("A", "C", "B", "D"), after(abcd(), (doc, r) -> PdfTools.move(doc, new int[] { 1 }, 1)));
	}

	@Test
	public void moveLeavesPagesAtTheBorderWhereTheyAre() throws Exception {
		assertArrayEquals(letters("A", "B", "C", "D"), after(abcd(), (doc, r) -> PdfTools.move(doc, new int[] { 0 }, -1)));
		assertArrayEquals(letters("A", "B", "C", "D"), after(abcd(), (doc, r) -> PdfTools.move(doc, new int[] { 3 }, 1)));
		assertArrayEquals(letters("A", "B", "C", "D"), after(abcd(), (doc, r) -> PdfTools.move(doc, new int[] { 0, 1 }, -1)));
		assertArrayEquals(letters("A", "B", "C", "D"), after(abcd(), (doc, r) -> PdfTools.move(doc, new int[] { 2, 3 }, 1)));
	}

	@Test
	public void moveShiftsAGroupTogether() throws Exception {
		assertArrayEquals(letters("B", "C", "A", "D"), after(abcd(), (doc, r) -> PdfTools.move(doc, new int[] { 1, 2 }, -1)));
		assertArrayEquals(letters("A", "D", "B", "C"), after(abcd(), (doc, r) -> PdfTools.move(doc, new int[] { 1, 2 }, 1)));
	}

	@Test
	public void moveWithAPageAtTheBorderMovesOnlyTheOthers() throws Exception {
		assertArrayEquals(letters("A", "C", "B", "D"), after(abcd(), (doc, r) -> PdfTools.move(doc, new int[] { 0, 2 }, -1)));
		assertArrayEquals(letters("A", "C", "B", "D"), after(abcd(), (doc, r) -> PdfTools.move(doc, new int[] { 1, 3 }, 1)));
	}

	@Test
	public void moveOnASinglePageDocumentChangesNothing() throws Exception {
		File one = textPdf(temp.getRoot(), "one.pdf", "ONLY");
		assertArrayEquals(letters("ONLY"), after(one, (doc, r) -> PdfTools.move(doc, new int[] { 0 }, 1)));
	}

	////////////////////////////////// insert //////////////////////////////////

	private String[] insertAt(int position) throws IOException {
		File other = textPdf(temp.getRoot(), "other.pdf", "X", "Y");
		return after(abcd(), (doc, resources) -> PdfTools.insert(doc, other, position, resources));
	}

	@Test
	public void insertPlacesThePagesAtThePosition() throws Exception {
		assertArrayEquals(letters("X", "Y", "A", "B", "C", "D"), insertAt(0));
		assertArrayEquals(letters("A", "B", "X", "Y", "C", "D"), insertAt(2));
		assertArrayEquals(letters("A", "B", "C", "D", "X", "Y"), insertAt(4));
	}

	@Test
	public void insertClampsThePosition() throws Exception {
		assertArrayEquals(letters("X", "Y", "A", "B", "C", "D"), insertAt(-7));
		assertArrayEquals(letters("A", "B", "C", "D", "X", "Y"), insertAt(99));
	}

	@Test
	public void insertKeepsTheSourceOpenUntilTheCallerClosesIt() throws Exception {
		File other = textPdf(temp.getRoot(), "other.pdf", "X");
		List<Closeable> resources = new ArrayList<>();
		try (PDDocument doc = PdfTools.load(abcd())) {
			PdfTools.insert(doc, other, 1, resources);
			assertEquals(1, resources.size());
			doc.save(new File(temp.getRoot(), "saved.pdf"));
		} finally {
			for (Closeable resource : resources) {
				resource.close();
			}
		}
		assertEquals(5, pageCount(new File(temp.getRoot(), "saved.pdf")));
	}

	@Test
	public void insertOfACorruptFileFailsAndLeavesTheDocumentAlone() throws Exception {
		File garbage = temp.newFile("garbage.pdf");
		Files.write(garbage.toPath(), new byte[] { 5, 5, 5 });
		try (PDDocument doc = PdfTools.load(abcd())) {
			try {
				PdfTools.insert(doc, garbage, 1, new ArrayList<>());
				fail();
			} catch (IOException expected) {
				assertEquals(4, doc.getNumberOfPages());
			}
		}
	}
}
