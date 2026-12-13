/*
 * =============================================================================
 *
 *   Copyright (c) 2019, AM-Design-Development (Alessio Moraschini)
 *
 * =============================================================================
 */
package multimedia.conversion;

import static org.junit.Assert.assertTrue;

import java.io.File;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import net.sourceforge.tess4j.TesseractException;

public class ImageToTextExtractorTest {

	@Rule
	public final TemporaryFolder tmp = new TemporaryFolder();

	/** A PDF with real text is read as it is, without OCR */
	@Test
	public void textOfAPdf() throws Exception {
		File pdf = tmp.newFile("a.pdf");
		try (PDDocument document = new PDDocument()) {
			PDPage page = new PDPage();
			document.addPage(page);
			try (PDPageContentStream content = new PDPageContentStream(document, page)) {
				content.beginText();
				content.setFont(PDType1Font.HELVETICA, 12);
				content.newLineAtOffset(50, 700);
				content.showText("Hello ScreepT");
				content.endText();
			}
			document.save(pdf);
		}
		assertTrue(new ImageToTextExtractor().readTextFromImage(pdf).contains("Hello ScreepT"));
	}

	@Test(expected = TesseractException.class)
	public void unsupportedImageIsReported() throws Exception {
		new ImageToTextExtractor().readTextFromImage(tmp.newFile("a.png"));
	}
}
