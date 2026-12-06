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

import static org.junit.Assert.fail;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import javax.imageio.ImageIO;

import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.common.PDStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;

/** PDF files built in code for the tests of the editor: every page is A4 (595.28 x 841.89 points), text is Helvetica */
final class PdfFixtures {

	static final float PAGE_HEIGHT = PDRectangle.A4.getHeight();

	private PdfFixtures() {
	}

	/** A page whose content stream is exactly the given operators; /F1 is Helvetica, /Im1 a 4x4 image, /Fm1 a 50x40 form, /GS1 half transparent fill */
	static PDPage rawPage(PDDocument doc, String content) throws IOException {
		PDPage page = new PDPage(PDRectangle.A4);
		PDResources resources = new PDResources();
		resources.put(COSName.getPDFName("F1"), PDType1Font.HELVETICA);
		resources.put(COSName.getPDFName("Im1"), LosslessFactory.createFromImage(doc, square(4, 4, Color.RED)));
		PDFormXObject form = new PDFormXObject(doc);
		form.setBBox(new PDRectangle(0, 0, 50, 40));
		form.setResources(new PDResources());
		try (OutputStream out = form.getStream().createOutputStream()) {
			out.write("0 0 50 40 re f BT /F1 10 Tf 5 5 Td (Hidden) Tj ET".getBytes(StandardCharsets.ISO_8859_1));
		}
		resources.put(COSName.getPDFName("Fm1"), form);
		PDExtendedGraphicsState transparent = new PDExtendedGraphicsState();
		transparent.setNonStrokingAlphaConstant(0.5f);
		resources.put(COSName.getPDFName("GS1"), transparent);
		page.setResources(resources);
		page.setContents(new PDStream(doc, new ByteArrayInputStream(content.getBytes(StandardCharsets.ISO_8859_1))));
		doc.addPage(page);
		return page;
	}

	/** One document with one raw page */
	static PDDocument rawDoc(String content) throws IOException {
		PDDocument doc = new PDDocument();
		rawPage(doc, content);
		return doc;
	}

	/** Content showing the text at (x, y), Helvetica 12 */
	static String line(String text, float x, float y) {
		return "BT /F1 12 Tf " + x + " " + y + " Td (" + text + ") Tj ET\n";
	}

	/** One page for every text, written at (100, 700) in Helvetica 12 */
	static File textPdf(File folder, String name, String... pageTexts) throws IOException {
		try (PDDocument doc = new PDDocument()) {
			for (String text : pageTexts) {
				rawPage(doc, line(text, 100, 700));
			}
			return save(doc, new File(folder, name));
		}
	}

	static File save(PDDocument doc, File file) throws IOException {
		doc.save(file);
		return file;
	}

	/** The document saved and read again, as the editor does between two changes */
	static PDDocument reload(PDDocument doc) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		doc.save(bytes);
		return PDDocument.load(bytes.toByteArray());
	}

	static BufferedImage square(int width, int height, Color color) {
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		g.setColor(color);
		g.fillRect(0, 0, width, height);
		g.dispose();
		return image;
	}

	static File png(File folder, String name, int width, int height) throws IOException {
		File file = new File(folder, name);
		ImageIO.write(square(width, height, Color.BLUE), "png", file);
		return file;
	}

	static PDImageXObject image(PDDocument doc, int width, int height) throws IOException {
		return LosslessFactory.createFromImage(doc, square(width, height, Color.GREEN));
	}

	/** The text of every page, spaces and line breaks collapsed */
	static String[] pageTexts(File file) throws IOException {
		try (PDDocument doc = PDDocument.load(file)) {
			return pageTexts(doc);
		}
	}

	static String[] pageTexts(PDDocument doc) throws IOException {
		PDFTextStripper stripper = new PDFTextStripper();
		String[] texts = new String[doc.getNumberOfPages()];
		for (int i = 0; i < texts.length; i++) {
			stripper.setStartPage(i + 1);
			stripper.setEndPage(i + 1);
			texts[i] = stripper.getText(doc).replaceAll("\\s+", " ").trim();
		}
		return texts;
	}

	static int pageCount(File file) throws IOException {
		try (PDDocument doc = PDDocument.load(file)) {
			return doc.getNumberOfPages();
		}
	}

	static int rotation(File file, int page) throws IOException {
		try (PDDocument doc = PDDocument.load(file)) {
			return doc.getPage(page).getRotation();
		}
	}

	static List<PdfContent.Element> scan(File file, int page) throws IOException {
		try (PDDocument doc = PDDocument.load(file)) {
			return PdfContent.scan(doc.getPage(page)).elements;
		}
	}

	static List<PdfContent.Element> scan(PDDocument doc, int page) throws IOException {
		return PdfContent.scan(doc.getPage(page)).elements;
	}

	/** Index of the element with exactly this text */
	static int indexOf(List<PdfContent.Element> elements, String text) {
		for (int i = 0; i < elements.size(); i++) {
			if (elements.get(i).isText() && text.equals(elements.get(i).getText())) {
				return i;
			}
		}
		fail("No element with text '" + text + "' in " + texts(elements));
		return -1;
	}

	static PdfContent.Element element(List<PdfContent.Element> elements, String text) {
		return elements.get(indexOf(elements, text));
	}

	/** The first element that is not text */
	static PdfContent.Element graphic(List<PdfContent.Element> elements) {
		for (PdfContent.Element element : elements) {
			if (!element.isText()) {
				return element;
			}
		}
		fail("No graphic element in " + texts(elements));
		return null;
	}

	static String texts(List<PdfContent.Element> elements) {
		StringBuilder out = new StringBuilder("[");
		for (PdfContent.Element element : elements) {
			out.append(element.isText() ? "'" + element.getText() + "'" : "<graphic>").append(' ');
		}
		return out.append(']').toString();
	}

	/** Protects the document with a 128 bit key; when canModify is false the user (empty password) may not change it */
	static File encrypted(File source, File target, String owner, String user, boolean canModify) throws IOException {
		try (PDDocument doc = PDDocument.load(source)) {
			AccessPermission permission = new AccessPermission();
			permission.setCanModify(canModify);
			StandardProtectionPolicy policy = new StandardProtectionPolicy(owner, user, permission);
			policy.setEncryptionKeyLength(128);
			doc.protect(policy);
			doc.save(target);
		}
		return target;
	}

	/** True when Windows' Arial is there (the editor embeds it for new text) */
	static boolean hasArial() {
		String windows = System.getenv("WINDIR");
		return windows != null && new File(windows, "Fonts/arial.ttf").isFile();
	}
}
