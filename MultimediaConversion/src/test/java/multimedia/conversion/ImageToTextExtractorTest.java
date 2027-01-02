/*
 * =============================================================================
 *
 *   Copyright (c) 2019, AM-Design-Development (Alessio Moraschini)
 *
 * =============================================================================
 */
package multimedia.conversion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;

import javax.imageio.ImageIO;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import net.sourceforge.tess4j.Tesseract;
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

	/** A photo of a page taken with the phone upright: the file is lying down, with the rotation in the EXIF */
	@Test
	public void aPhotoIsReadUpright() throws Exception {
		ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB), "jpg", jpeg);
		byte[] data = jpeg.toByteArray();
		byte[] turnRight = { (byte) 0xFF, (byte) 0xE1, 0, 34, 'E', 'x', 'i', 'f', 0, 0, 'M', 'M', 0, 42, 0, 0, 0, 8, 0, 1, 1, 0x12, 0, 3, 0, 0, 0, 1, 0, 6, 0, 0,
				0, 0, 0, 0 };
		File photo = tmp.newFile("photo.jpg");
		try (FileOutputStream out = new FileOutputStream(photo)) {
			out.write(data, 0, 2);
			out.write(turnRight);
			out.write(data, 2, data.length - 2);
		}
		ImageToTextExtractor extractor = new ImageToTextExtractor();
		extractor.setInstanceOfExporter(new Tesseract() {
			@Override
			public String doOCR(int width, int height, ByteBuffer pixels, Rectangle area, int bits) {
				return width + "x" + height;
			}
		});
		assertEquals("20x40", extractor.readTextFromImage(photo));
	}

	@Test(expected = TesseractException.class)
	public void unsupportedImageIsReported() throws Exception {
		new ImageToTextExtractor().readTextFromImage(tmp.newFile("a.png"));
	}
}
