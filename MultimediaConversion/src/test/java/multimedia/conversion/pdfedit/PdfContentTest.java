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

import static multimedia.conversion.pdfedit.PdfFixtures.element;
import static multimedia.conversion.pdfedit.PdfFixtures.graphic;
import static multimedia.conversion.pdfedit.PdfFixtures.indexOf;
import static multimedia.conversion.pdfedit.PdfFixtures.line;
import static multimedia.conversion.pdfedit.PdfFixtures.pageTexts;
import static multimedia.conversion.pdfedit.PdfFixtures.rawDoc;
import static multimedia.conversion.pdfedit.PdfFixtures.reload;
import static multimedia.conversion.pdfedit.PdfFixtures.scan;
import static multimedia.conversion.pdfedit.PdfFixtures.texts;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.awt.Color;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSNumber;
import org.apache.pdfbox.pdfparser.PDFStreamParser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.junit.After;
import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.rules.Timeout;

public class PdfContentTest {

	private static final double EPS = 0.05;

	@Rule
	public final TemporaryFolder temp = new TemporaryFolder();
	@Rule
	public final Timeout timeout = Timeout.seconds(28);

	private final List<PDDocument> open = new ArrayList<>();

	@After
	public void closeAll() throws IOException {
		for (PDDocument doc : open) {
			doc.close();
		}
	}

	private PDDocument doc(String content) throws IOException {
		PDDocument doc = rawDoc(content);
		open.add(doc);
		return doc;
	}

	private PDDocument tracked(PDDocument doc) {
		open.add(doc);
		return doc;
	}

	private static List<PdfContent.Element> elements(PDDocument doc) throws IOException {
		return scan(doc, 0);
	}

	private static void assertBounds(Rectangle2D bounds, double x, double y, double width, double height) {
		assertEquals("x of " + bounds, x, bounds.getX(), EPS);
		assertEquals("y of " + bounds, y, bounds.getY(), EPS);
		assertEquals("width of " + bounds, width, bounds.getWidth(), EPS);
		assertEquals("height of " + bounds, height, bounds.getHeight(), EPS);
	}

	private static void assertSameBounds(Rectangle2D expected, Rectangle2D actual) {
		assertBounds(actual, expected.getX(), expected.getY(), expected.getWidth(), expected.getHeight());
	}

	/** The operands written before the last occurrence of the operator in the page content, or null */
	private static List<Object> lastOperands(PDDocument doc, String operator) throws IOException {
		PDFStreamParser parser = new PDFStreamParser(doc.getPage(0));
		parser.parse();
		List<Object> operands = new ArrayList<>();
		List<Object> found = null;
		for (Object token : parser.getTokens()) {
			if (token instanceof Operator) {
				if (((Operator) token).getName().equals(operator)) {
					found = new ArrayList<>(operands);
				}
				operands.clear();
			} else {
				operands.add(token);
			}
		}
		return found;
	}

	private static float number(Object token) {
		return ((COSNumber) token).floatValue();
	}

	private static final String IMAGE = "q 100 0 0 50 200 400 cm /Im1 Do Q\n";
	private static final String FORM = "q 1 0 0 1 300 300 cm /Fm1 Do Q\n";

	////////////////////////////////// scan //////////////////////////////////

	@Test
	public void scanReadsTheTextAndItsArea() throws Exception {
		PDDocument doc = doc(line("Hello World", 100, 700));
		List<PdfContent.Element> found = elements(doc);
		assertEquals(texts(found), 1, found.size());
		PdfContent.Element hello = found.get(0);
		assertTrue(hello.isText());
		assertEquals("Hello World", hello.getText());
		// Helvetica 12 pt: 62 points wide, from 3 points under the baseline, 13.2 high
		assertBounds(hello.getBounds(), 100, 697, 62.0, 13.2);
	}

	@Test
	public void scanKeepsTheLinesApart() throws Exception {
		PDDocument doc = doc(line("First", 100, 700) + line("Second", 100, 670));
		List<PdfContent.Element> found = elements(doc);
		assertEquals(2, found.size());
		assertEquals("First", found.get(0).getText());
		assertEquals("Second", found.get(1).getText());
		assertEquals(30, found.get(0).getBounds().getY() - found.get(1).getBounds().getY(), EPS);
	}

	@Test
	public void scanJoinsFollowingRunsOfTheSameLine() throws Exception {
		PDDocument glued = doc("BT /F1 12 Tf 100 700 Td (Hello) Tj ( there) Tj ET");
		assertEquals("Hello there", element(elements(glued), "Hello there").getText());
		assertEquals(1, elements(glued).size());

		PDDocument spaced = doc("BT /F1 12 Tf 100 700 Td (Hello) Tj 38 0 Td (World) Tj ET");
		assertEquals("a gap between the words is a space", "Hello World", elements(spaced).get(0).getText());
		assertEquals(1, elements(spaced).size());

		PDDocument apart = doc("BT /F1 12 Tf 100 700 Td (Hello) Tj 120 0 Td (World) Tj ET");
		assertEquals(2, elements(apart).size());
	}

	@Test
	public void scanReadsKerningArraysAndTurnsWideGapsIntoSpaces() throws Exception {
		PDDocument doc = doc("BT /F1 12 Tf 100 700 Td [(Hel) -300 (lo) 20 (!)] TJ 0 -30 Td [(Hel) -50 (lo)] TJ ET");
		List<PdfContent.Element> found = elements(doc);
		assertEquals("Hel lo!", found.get(0).getText());
		assertEquals("Hello", found.get(1).getText());
	}

	@Test
	public void scanFollowsTheQuoteOperators() throws Exception {
		PDDocument doc = doc("BT /F1 12 Tf 14 TL 100 700 Td (one) Tj (two) ' 3 1 (three) \" ET");
		List<PdfContent.Element> found = elements(doc);
		assertEquals(texts(found), 3, found.size());
		assertEquals("one", found.get(0).getText());
		assertEquals("two", found.get(1).getText());
		assertEquals("three", found.get(2).getText());
		assertEquals(14, found.get(0).getBounds().getY() - found.get(1).getBounds().getY(), EPS);
		assertEquals(14, found.get(1).getBounds().getY() - found.get(2).getBounds().getY(), EPS);
	}

	@Test
	public void scanSkipsTextThatCannotBeEdited() throws Exception {
		PDDocument invisible = doc("BT /F1 12 Tf 3 Tr 100 700 Td (OCR layer) Tj ET");
		assertTrue(elements(invisible).isEmpty());
		PDDocument noSize = doc("BT /F1 0 Tf 100 700 Td (zero) Tj ET");
		assertTrue(elements(noSize).isEmpty());
		PDDocument noFont = doc("BT /Nope 12 Tf 100 700 Td (lost) Tj ET");
		assertTrue(elements(noFont).isEmpty());
		PDDocument empty = doc("BT /F1 12 Tf 100 700 Td () Tj ET");
		assertTrue(elements(empty).isEmpty());
		PDDocument noScaling = doc("BT /F1 12 Tf 0 Tz 100 700 Td (flat) Tj ET");
		assertTrue(elements(noScaling).isEmpty());
	}

	@Test
	public void scanForgetsTheFontAtTheEndOfASavedState() throws Exception {
		PDDocument doc = doc("q BT /F1 12 Tf 100 700 Td (In) Tj ET Q BT 100 650 Td (Out) Tj ET");
		List<PdfContent.Element> found = elements(doc);
		assertEquals(texts(found), 1, found.size());
		assertEquals("In", found.get(0).getText());
	}

	@Test
	public void scanOfAPageWithoutContentIsEmpty() throws Exception {
		assertTrue(elements(doc("")).isEmpty());
		PDDocument bare = tracked(new PDDocument());
		bare.addPage(new PDPage());
		assertTrue(elements(bare).isEmpty());
	}

	@Test
	public void scanFindsImagesAndFormsButNotTheTextInsideForms() throws Exception {
		PDDocument doc = doc(IMAGE + FORM);
		List<PdfContent.Element> found = elements(doc);
		assertEquals(texts(found), 2, found.size());
		assertFalse(found.get(0).isText());
		assertFalse(found.get(1).isText());
		assertEquals("", found.get(0).getText());
		assertBounds(found.get(0).getBounds(), 200, 400, 100, 50);
		assertBounds(found.get(1).getBounds(), 300, 300, 50, 40);
	}

	@Test
	public void scanFindsInlineImages() throws Exception {
		PDDocument doc = doc("q 20 0 0 20 50 60 cm BI /W 1 /H 1 /CS /G /BPC 8 ID \u0080 EI Q");
		List<PdfContent.Element> found = elements(doc);
		assertEquals(texts(found), 1, found.size());
		assertBounds(found.get(0).getBounds(), 50, 60, 20, 20);
	}

	@Test
	public void scanIgnoresMissingObjects() throws Exception {
		PDDocument doc = doc("/Missing Do " + line("Still here", 100, 700));
		List<PdfContent.Element> found = elements(doc);
		assertEquals(texts(found), 1, found.size());
		assertEquals("Still here", found.get(0).getText());
	}

	@Test
	public void scanAppliesTheTransformationOfTheContext() throws Exception {
		PDDocument doc = doc("q 2 0 0 2 0 0 cm " + line("Big", 50, 300) + "Q");
		PdfContent.Element big = elements(doc).get(0);
		assertEquals("Big", big.getText());
		assertEquals(100, big.getBounds().getX(), EPS);
		assertEquals(2 * 297, big.getBounds().getY(), EPS);
		assertEquals(26.4, big.getBounds().getHeight(), EPS);
	}

	@Test
	public void scanReadsTextOnARotatedPageInPageCoordinates() throws Exception {
		PDDocument doc = doc(line("Turned", 100, 700));
		doc.getPage(0).setRotation(90);
		assertBounds(elements(doc).get(0).getBounds(), 100, 697, 38.0, 13.2);
	}

	////////////////////////////////// move //////////////////////////////////

	@Test
	public void moveShiftsOnlyTheChosenText() throws Exception {
		PDDocument doc = doc(line("Hello World", 100, 700) + line("Stays", 100, 650));
		PdfContent.move(doc, 0, indexOf(elements(doc), "Hello World"), 50, -20);
		List<PdfContent.Element> found = elements(doc);
		assertEquals(texts(found), 2, found.size());
		assertBounds(element(found, "Hello World").getBounds(), 150, 677, 62.0, 13.2);
		assertBounds(element(found, "Stays").getBounds(), 100, 647, 30.0, 13.2);
		String extracted = pageTexts(reload(doc))[0];
		assertTrue(extracted, extracted.contains("Hello World") && extracted.contains("Stays"));
	}

	@Test
	public void moveWorksInsideATransformedContext() throws Exception {
		PDDocument doc = doc("q 2 0 0 2 0 0 cm " + line("Big", 50, 300) + "Q");
		PdfContent.move(doc, 0, 0, 40, -10);
		PdfContent.Element big = elements(doc).get(0);
		assertEquals(140, big.getBounds().getX(), EPS);
		assertEquals(2 * 297 - 10, big.getBounds().getY(), EPS);
	}

	@Test
	public void moveKeepsWhatFollowsInPlaceEvenWhenTheMovedTextAdvancesThePosition() throws Exception {
		PDDocument doc = doc("BT /F1 12 Tf 100 700 Td (AAAA) Tj 200 0 Td (BBBB) Tj 0 -30 Td (CCCC) Tj ET");
		List<PdfContent.Element> before = elements(doc);
		Rectangle2D b = element(before, "BBBB").getBounds();
		Rectangle2D c = element(before, "CCCC").getBounds();
		PdfContent.move(doc, 0, indexOf(before, "AAAA"), 0, 100);
		List<PdfContent.Element> after = elements(doc);
		assertSameBounds(b, element(after, "BBBB").getBounds());
		assertSameBounds(c, element(after, "CCCC").getBounds());
		assertEquals(before.get(0).getBounds().getY() + 100, element(after, "AAAA").getBounds().getY(), EPS);
	}

	@Test
	public void moveHandlesTheQuoteOperators() throws Exception {
		PDDocument doc = doc("BT /F1 12 Tf 14 TL 100 700 Td (one) Tj (two) ' 3 1 (three) \" ET");
		List<PdfContent.Element> before = elements(doc);
		PdfContent.move(doc, 0, indexOf(before, "two"), 30, 0);
		List<PdfContent.Element> after = elements(doc);
		assertEquals(3, after.size());
		assertEquals(element(before, "two").getBounds().getX() + 30, element(after, "two").getBounds().getX(), EPS);
		assertSameBounds(element(before, "three").getBounds(), element(after, "three").getBounds());
		assertSameBounds(element(before, "one").getBounds(), element(after, "one").getBounds());
	}

	@Test
	public void moveKeepsColorsAndStateOfTheText() throws Exception {
		PDDocument doc = doc("q /GS1 gs 1 0 0 rg 0 0 1 RG 2 w " + line("Styled", 100, 700) + "Q");
		PdfContent.move(doc, 0, 0, 10, 10);
		assertEquals(1, number(lastOperands(doc, "rg").get(0)), 0.001);
		assertEquals(0, number(lastOperands(doc, "rg").get(1)), 0.001);
		assertEquals(1, number(lastOperands(doc, "RG").get(2)), 0.001);
		assertEquals(2, number(lastOperands(doc, "w").get(0)), 0.001);
		assertEquals(COSName.getPDFName("GS1"), lastOperands(doc, "gs").get(0));
		assertEquals("Styled", elements(doc).get(0).getText());
	}

	@Test
	public void moveKeepsColorSpaces() throws Exception {
		PDDocument doc = doc("/DeviceRGB cs 0 0.5 0 sc /DeviceRGB CS 1 0 0 SC " + line("Spaces", 100, 700));
		PdfContent.move(doc, 0, 0, 5, 5);
		assertNotNull(lastOperands(doc, "cs"));
		assertEquals(0.5, number(lastOperands(doc, "sc").get(1)), 0.001);
		assertNotNull(lastOperands(doc, "CS"));
		assertEquals(1, number(lastOperands(doc, "SC").get(0)), 0.001);
		doc = doc("0.5 g 0 0 0 1 k " + line("Gray", 100, 700));
		PdfContent.move(doc, 0, 0, 5, 5);
		assertEquals(4, lastOperands(doc, "k").size());
	}

	@Test
	public void moveShiftsImagesFormsAndInlineImages() throws Exception {
		PDDocument doc = doc(IMAGE + FORM + "q 20 0 0 20 50 60 cm BI /W 1 /H 1 /CS /G /BPC 8 ID \u0080 EI Q");
		// a moved element goes to the end of the page: the first one is always the next to move
		PdfContent.move(doc, 0, 0, 10, 20);
		PdfContent.move(doc, 0, 0, -5, -5);
		PdfContent.move(doc, 0, 0, 100, 0);
		List<PdfContent.Element> found = elements(doc);
		assertEquals(texts(found), 3, found.size());
		assertBounds(found.get(0).getBounds(), 210, 420, 100, 50);
		assertBounds(found.get(1).getBounds(), 295, 295, 50, 40);
		assertBounds(found.get(2).getBounds(), 150, 60, 20, 20);
	}

	@Test
	public void moveWithAnElementOrPageOutOfRangeFails() throws Exception {
		PDDocument doc = doc(line("One", 100, 700));
		try {
			PdfContent.move(doc, 0, 1, 1, 1);
			fail();
		} catch (IndexOutOfBoundsException expected) {
			assertEquals("the page is untouched", "One", elements(doc).get(0).getText());
		}
		try {
			PdfContent.move(doc, 0, -1, 1, 1);
			fail();
		} catch (IndexOutOfBoundsException expected) {
			// no such element
		}
		try {
			PdfContent.move(doc, 3, 0, 1, 1);
			fail();
		} catch (IndexOutOfBoundsException expected) {
			// no such page
		}
	}

	////////////////////////////////// resize //////////////////////////////////

	@Test
	public void resizeScalesAnImageAroundThePoint() throws Exception {
		PDDocument doc = doc(IMAGE);
		PdfContent.resize(doc, 0, 0, 2, new Point2D.Double(200, 400));
		assertBounds(elements(doc).get(0).getBounds(), 200, 400, 200, 100);
		PDDocument other = doc(IMAGE);
		PdfContent.resize(other, 0, 0, 0.5, new Point2D.Double(300, 450));
		assertBounds(elements(other).get(0).getBounds(), 250, 425, 50, 25);
	}

	@Test
	public void resizeScalesFormsToo() throws Exception {
		PDDocument doc = doc(FORM);
		PdfContent.resize(doc, 0, 0, 3, new Point2D.Double(300, 300));
		assertBounds(elements(doc).get(0).getBounds(), 300, 300, 150, 120);
	}

	@Test
	public void resizeDoesNotTouchText() throws Exception {
		PDDocument doc = doc(line("Text", 100, 700));
		Rectangle2D before = elements(doc).get(0).getBounds();
		PdfContent.resize(doc, 0, 0, 3, new Point2D.Double(100, 700));
		assertEquals(before, elements(doc).get(0).getBounds());
		assertEquals("Text", elements(doc).get(0).getText());
	}

	////////////////////////////////// delete //////////////////////////////////

	@Test
	public void deleteRemovesTextAndLeavesTheFollowingLinesWhereTheyAre() throws Exception {
		PDDocument doc = doc("BT /F1 12 Tf 100 700 Td (AAAA) Tj 0 -30 Td (BBBB) Tj 0 -30 Td (CCCC) Tj ET");
		List<PdfContent.Element> before = elements(doc);
		PdfContent.delete(doc, 0, indexOf(before, "AAAA"));
		List<PdfContent.Element> after = elements(doc);
		assertEquals(texts(after), 2, after.size());
		assertSameBounds(element(before, "BBBB").getBounds(), element(after, "BBBB").getBounds());
		assertSameBounds(element(before, "CCCC").getBounds(), element(after, "CCCC").getBounds());
		assertEquals("BBBB CCCC", pageTexts(reload(doc))[0]);
	}

	@Test
	public void deleteOfALineMadeOfSeveralRunsRemovesAllOfThem() throws Exception {
		PDDocument doc = doc("BT /F1 12 Tf 100 700 Td (Hello) Tj ( there) Tj ET " + line("Other", 100, 600));
		PdfContent.delete(doc, 0, indexOf(elements(doc), "Hello there"));
		assertEquals(texts(elements(doc)), 1, elements(doc).size());
		assertEquals("Other", elements(doc).get(0).getText());
	}

	@Test
	public void deleteWorksOnQuoteOperators() throws Exception {
		PDDocument doc = doc("BT /F1 12 Tf 14 TL 100 700 Td (one) Tj (two) ' 3 1 (three) \" ET");
		List<PdfContent.Element> before = elements(doc);
		PdfContent.delete(doc, 0, indexOf(before, "two"));
		List<PdfContent.Element> after = elements(doc);
		assertEquals(2, after.size());
		assertSameBounds(element(before, "three").getBounds(), element(after, "three").getBounds());
		PdfContent.delete(doc, 0, indexOf(after, "three"));
		assertEquals("one", elements(doc).get(0).getText());
		assertEquals(1, elements(doc).size());
	}

	@Test
	public void deleteRemovesImagesAndForms() throws Exception {
		PDDocument doc = doc(IMAGE + line("Text", 100, 700) + FORM);
		PdfContent.delete(doc, 0, indexOf(elements(doc), "Text") - 1);
		List<PdfContent.Element> found = elements(doc);
		assertEquals(texts(found), 2, found.size());
		PdfContent.delete(doc, 0, indexOf(found, "Text") + 1);
		assertEquals(texts(elements(doc)), 1, elements(doc).size());
		assertEquals("Text", elements(doc).get(0).getText());
	}

	@Test
	public void deleteWithAnElementOutOfRangeFails() throws Exception {
		PDDocument doc = doc(line("One", 100, 700));
		try {
			PdfContent.delete(doc, 0, 5);
			fail();
		} catch (IndexOutOfBoundsException expected) {
			assertEquals(1, elements(doc).size());
		}
	}

	////////////////////////////////// replaceText //////////////////////////////////

	@Test
	public void replaceTextUsesTheCharactersThePageAlreadyShows() throws Exception {
		PDDocument doc = doc("BT /F1 12 Tf 100 700 Td (Hello) Tj 38 0 Td (World) Tj ET " + line("Other", 100, 600));
		PdfContent.replaceText(doc, 0, indexOf(elements(doc), "Hello World"), "World Hello");
		PDDocument saved = tracked(reload(doc));
		List<PdfContent.Element> found = elements(saved);
		assertEquals(texts(found), 2, found.size());
		assertEquals("World Hello", element(found, "World Hello").getText());
		assertEquals("only the first of the two fonts is in the page", 1, fontCount(saved));
	}

	private static int fontCount(PDDocument doc) {
		int count = 0;
		for (COSName ignored : doc.getPage(0).getResources().getFontNames()) {
			count++;
		}
		return count;
	}

	@Test
	public void replaceTextWithAnEmptyTextRemovesTheLine() throws Exception {
		PDDocument doc = doc(line("Gone", 100, 700) + line("Kept", 100, 650));
		PdfContent.replaceText(doc, 0, indexOf(elements(doc), "Gone"), "");
		assertEquals(texts(elements(doc)), 1, elements(doc).size());
		assertEquals("Kept", elements(doc).get(0).getText());
	}

	@Test
	public void replaceTextWithNewCharactersKeepsThePosition() throws Exception {
		PDDocument doc = doc(line("Hello", 100, 700));
		double x = elements(doc).get(0).getBounds().getX();
		double y = elements(doc).get(0).getBounds().getY();
		PdfContent.replaceText(doc, 0, 0, "Zürich");
		PDDocument saved = tracked(reload(doc));
		PdfContent.Element changed = element(elements(saved), "Zürich");
		assertEquals(x, changed.getBounds().getX(), EPS);
		assertEquals(y, changed.getBounds().getY(), 1.0);
	}

	@Test
	public void replaceTextKeepsSpecialCharacters() throws Exception {
		PDDocument doc = doc(line("Hello", 100, 700));
		PdfContent.replaceText(doc, 0, 0, "a(b)c\\d");
		PDDocument saved = tracked(reload(doc));
		assertEquals("a(b)c\\d", elements(saved).get(0).getText());
	}

	@Test
	public void replaceTextWithCharactersNoFontHasIsRefused() throws Exception {
		PDDocument doc = doc(line("Hello", 100, 700));
		try {
			PdfContent.replaceText(doc, 0, 0, "日本語");
			fail();
		} catch (IOException e) {
			assertTrue(e.getMessage(), e.getMessage().contains("not available"));
		}
		assertEquals("Hello", elements(doc).get(0).getText());
	}

	@Test
	public void replaceTextOfAMultiRunLineWritesOneRun() throws Exception {
		PDDocument doc = doc("BT /F1 12 Tf 100 700 Td (Hel) Tj (lo) Tj ET");
		PdfContent.replaceText(doc, 0, 0, "Hello again");
		PDDocument saved = tracked(reload(doc));
		assertEquals(texts(elements(saved)), 1, elements(saved).size());
		assertEquals("Hello again", elements(saved).get(0).getText());
	}

	@Test
	public void replaceTextInASubsetFontUsesKnownGlyphsOrASubstituteFont() throws Exception {
		Assume.assumeTrue("needs Arial", PdfFixtures.hasArial());
		File file = new File(temp.getRoot(), "subset.pdf");
		try (PDDocument doc = new PDDocument()) {
			PDPage page = new PDPage(PDRectangle.A4);
			doc.addPage(page);
			PDType0Font font = PDType0Font.load(doc, new File(System.getenv("WINDIR"), "Fonts/arial.ttf"));
			try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
				cs.beginText();
				cs.setFont(font, 14);
				cs.newLineAtOffset(100, 700);
				cs.showText("Hello World");
				cs.endText();
			}
			doc.save(file);
		}
		PDDocument known = tracked(PDDocument.load(file));
		assertTrue(known.getPage(0).getResources().getFont(known.getPage(0).getResources().getFontNames().iterator().next())
				.getName().contains("+"));
		PdfContent.replaceText(known, 0, 0, "World Hello");
		PDDocument savedKnown = tracked(reload(known));
		assertEquals("World Hello", elements(savedKnown).get(0).getText());
		assertEquals("same font: its characters were enough", 1, fontCount(savedKnown));

		PDDocument other = tracked(PDDocument.load(file));
		PdfContent.replaceText(other, 0, 0, "Hello Zebra");
		PDDocument savedOther = tracked(reload(other));
		assertEquals("Hello Zebra", elements(savedOther).get(0).getText());
		assertEquals("a font with the missing letters is added", 2, fontCount(savedOther));
	}

	@Test
	public void replaceTextWithAnElementOutOfRangeFails() throws Exception {
		PDDocument doc = doc(line("One", 100, 700));
		try {
			PdfContent.replaceText(doc, 0, 4, "x");
			fail();
		} catch (IndexOutOfBoundsException expected) {
			assertEquals("One", elements(doc).get(0).getText());
		}
	}

	////////////////////////////////// addText //////////////////////////////////

	private static String added(PDDocument doc, String text) throws IOException {
		return element(scan(reload(doc), 0), text).getText();
	}

	@Test
	public void addTextPutsTheTopLeftCornerAtThePoint() throws Exception {
		PDDocument doc = doc(line("Existing", 100, 700));
		PdfContent.addText(doc, 0, new Point2D.Double(200, 500), "New text", 20, Color.BLACK);
		PDDocument saved = tracked(reload(doc));
		List<PdfContent.Element> found = elements(saved);
		assertEquals(texts(found), 2, found.size());
		Rectangle2D bounds = element(found, "New text").getBounds();
		assertEquals(200, bounds.getX(), EPS);
		assertEquals(500, bounds.getMaxY(), EPS);
		assertEquals(22, bounds.getHeight(), EPS);
		assertEquals("Existing", element(found, "Existing").getText());
	}

	@Test
	public void addTextWritesEveryLineAndSkipsNothing() throws Exception {
		PDDocument doc = doc("");
		PdfContent.addText(doc, 0, new Point2D.Double(100, 400), "one\r\ntwo\n\nfour\tx", 10, Color.BLACK);
		PDDocument saved = tracked(reload(doc));
		List<PdfContent.Element> found = elements(saved);
		assertEquals(texts(found), 3, found.size());
		double first = element(found, "one").getBounds().getY();
		assertEquals(12, first - element(found, "two").getBounds().getY(), EPS);
		assertEquals("a blank line takes its place", 36, first - element(found, "four    x").getBounds().getY(), EPS);
	}

	@Test
	public void addTextUsesTheColor() throws Exception {
		PDDocument doc = doc("");
		PdfContent.addText(doc, 0, new Point2D.Double(100, 400), "Red", 12, new Color(255, 0, 128));
		List<Object> rgb = lastOperands(doc, "rg");
		assertEquals(1, number(rgb.get(0)), 0.01);
		assertEquals(0, number(rgb.get(1)), 0.01);
		assertEquals(0.5, number(rgb.get(2)), 0.01);
	}

	@Test
	public void addTextWorksOnAPageWithoutContentOrResources() throws Exception {
		PDDocument doc = tracked(new PDDocument());
		doc.addPage(new PDPage(PDRectangle.A4));
		PdfContent.addText(doc, 0, new Point2D.Double(100, 400), "Bare", 12, Color.BLACK);
		assertEquals("Bare", added(doc, "Bare"));
	}

	@Test
	public void addTextIsNotShiftedByWhatThePageLeftOpen() throws Exception {
		PDDocument unclosed = doc("q 1 0 0 1 10 0 cm\n" + line("Old", 100, 700));
		assertEquals(110, element(elements(unclosed), "Old").getBounds().getX(), EPS);
		PdfContent.addText(unclosed, 0, new Point2D.Double(200, 500), "New", 12, Color.BLACK);
		PDDocument saved = tracked(reload(unclosed));
		assertEquals(200, element(elements(saved), "New").getBounds().getX(), EPS);
		assertEquals("what was there keeps its place", 110, element(elements(saved), "Old").getBounds().getX(), EPS);

		PDDocument leaking = doc("1 0 0 1 10 0 cm\n" + line("Old", 100, 700));
		PdfContent.addText(leaking, 0, new Point2D.Double(200, 500), "New", 12, Color.BLACK);
		PDDocument savedLeaking = tracked(reload(leaking));
		assertEquals(200, element(elements(savedLeaking), "New").getBounds().getX(), EPS);

		PDDocument stray = doc("Q Q\n" + line("Old", 100, 700));
		PdfContent.addText(stray, 0, new Point2D.Double(200, 500), "New", 12, Color.BLACK);
		PDDocument savedStray = tracked(reload(stray));
		assertEquals(200, element(elements(savedStray), "New").getBounds().getX(), EPS);
		assertEquals(100, element(elements(savedStray), "Old").getBounds().getX(), EPS);
	}

	@Test
	public void addTextOnARotatedPageKeepsTheCornerAtThePoint() throws Exception {
		PDDocument doc = doc("");
		doc.getPage(0).setRotation(90);
		PdfContent.addText(doc, 0, new Point2D.Double(200, 500), "Side", 20, Color.BLACK);
		Rectangle2D bounds = element(scan(reload(doc), 0), "Side").getBounds();
		assertEquals("the text runs up the page", true, bounds.getHeight() > bounds.getWidth());
		assertEquals(200, bounds.getMinX(), 0.5);
		assertEquals(500, bounds.getMinY(), 0.5);
	}

	@Test
	public void addTextWithCharactersNoFontHasIsRefusedAndChangesNothing() throws Exception {
		PDDocument doc = doc(line("Existing", 100, 700));
		try {
			PdfContent.addText(doc, 0, new Point2D.Double(100, 400), "😀", 12, Color.BLACK);
			fail();
		} catch (IOException e) {
			assertTrue(e.getMessage(), e.getMessage().contains("not available"));
		}
		assertEquals(1, elements(doc).size());
	}

	@Test
	public void addTextOnAMissingPageFails() throws Exception {
		PDDocument doc = doc("");
		try {
			PdfContent.addText(doc, 2, new Point2D.Double(1, 1), "x", 12, Color.BLACK);
			fail();
		} catch (IndexOutOfBoundsException expected) {
			assertEquals(1, doc.getNumberOfPages());
		}
	}

	////////////////////////////////// addImage //////////////////////////////////

	@Test
	public void addImagePutsItsTopLeftCornerAtThePoint() throws Exception {
		PDDocument doc = doc(line("Existing", 100, 700));
		File png = PdfFixtures.png(temp.getRoot(), "small.png", 40, 20);
		PdfContent.addImage(doc, 0, new Point2D.Double(100, 500), png);
		PDDocument saved = tracked(reload(doc));
		List<PdfContent.Element> found = elements(saved);
		assertEquals(texts(found), 2, found.size());
		// 40 pixels are 30 points
		assertBounds(graphic(found).getBounds(), 100, 485, 30, 15);
	}

	@Test
	public void addImageLimitsTheWidthToHalfThePage() throws Exception {
		PDDocument doc = doc("");
		File png = PdfFixtures.png(temp.getRoot(), "wide.png", 1000, 500);
		PdfContent.addImage(doc, 0, new Point2D.Double(50, 800), png);
		Rectangle2D bounds = elements(doc).get(0).getBounds();
		assertEquals(PDRectangle.A4.getWidth() / 2, bounds.getWidth(), EPS);
		assertEquals(bounds.getWidth() / 2, bounds.getHeight(), EPS);
		assertEquals(800, bounds.getMaxY(), EPS);
	}

	@Test
	public void addImageOnARotatedPageTurnsWithThePage() throws Exception {
		PDDocument doc = doc("");
		doc.getPage(0).setRotation(90);
		File png = PdfFixtures.png(temp.getRoot(), "small.png", 40, 20);
		PdfContent.addImage(doc, 0, new Point2D.Double(100, 500), png);
		assertBounds(elements(doc).get(0).getBounds(), 100, 500, 15, 30);
	}

	@Test
	public void addImageRefusesFilesThatAreNotImages() throws Exception {
		PDDocument doc = doc("");
		File text = temp.newFile("notes.txt");
		Files.write(text.toPath(), "just words".getBytes(StandardCharsets.UTF_8));
		try {
			PdfContent.addImage(doc, 0, new Point2D.Double(100, 500), text);
			fail();
		} catch (IOException | IllegalArgumentException expected) {
			assertTrue(elements(doc).isEmpty());
		}
		try {
			PdfContent.addImage(doc, 0, new Point2D.Double(100, 500), new File(temp.getRoot(), "missing.png"));
			fail();
		} catch (IOException expected) {
			assertTrue(elements(doc).isEmpty());
		}
	}

	@Test
	public void changesSurviveSavingAndReopening() throws Exception {
		PDDocument doc = doc(line("Keep", 100, 700) + line("Drop", 100, 650));
		PdfContent.delete(doc, 0, indexOf(elements(doc), "Drop"));
		PdfContent.move(doc, 0, indexOf(elements(doc), "Keep"), 0, -100);
		PDDocument saved = tracked(reload(doc));
		assertEquals("Keep", pageTexts(saved)[0]);
		assertEquals(600, elements(saved).get(0).getBounds().getY() + 3, EPS);
	}
}
