/**
 *
 * =========================================================================================
 *  Copyright (C) 2019-2020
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
package multimedia.conversion;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Locale;

import org.apache.log4j.Logger;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;

import gui.commons.imagestudio.ImageEdit;
import net.sourceforge.tess4j.ITesseract;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;
import resources.GeneralConfig;

public class ImageToTextExtractor {
	
	// ImageToTextExtractor logger creation
	static Logger logger = Logger.getLogger(ImageToTextExtractor.class);
				
	/** Resolution of the PDF pages given to the OCR */
	private static final int PDF_OCR_DPI = 300;

	private ITesseract instanceOfExporter;
	private String cachedText;
	
	/**
	 * Uses default tessdata path = GeneralConfig.RESOURCES_DIR  + "lib/tessdata"
	 */
	public ImageToTextExtractor() {
		instanceOfExporter = new Tesseract();
		instanceOfExporter.setDatapath(GeneralConfig.RESOURCES_DIR  + "lib/tessdata");
		cachedText = "";
	}
	
	/**
	 * Use custom tessDataFolderPath where you put the folder for configuration
	 * @param tessDataFolderPath
	 */
	public ImageToTextExtractor(String tessDataFolderPath) {
		instanceOfExporter = new Tesseract();
		instanceOfExporter.setDatapath(tessDataFolderPath);
		cachedText = "";
	}

	/** Text of an image, or of a PDF (its own text; the pages that are only pictures are read by the OCR) */
	public String readTextFromImage(File imageFile) throws TesseractException {
		if (imageFile == null) {
			throw new TesseractException("No file selected");
		}
		try {
			cachedText = imageFile.getName().toLowerCase(Locale.ROOT).endsWith(".pdf") ? readPdf(imageFile) : readImage(imageFile);
			return cachedText;
		} catch (IOException e) {
			throw new TesseractException(e);
		}
	}

	private String readImage(File imageFile) throws IOException, TesseractException {
		BufferedImage image = ImageEdit.read(imageFile); // upright: a photo lying on its side has no readable text
		if (image == null) {
			throw new TesseractException("This image format is not supported: " + imageFile.getName());
		}
		return ocr(image);
	}

	private String readPdf(File pdf) throws IOException, TesseractException {
		StringBuilder text = new StringBuilder();
		try (PDDocument document = PDDocument.load(pdf)) {
			PDFTextStripper stripper = new PDFTextStripper();
			PDFRenderer renderer = new PDFRenderer(document);
			for (int page = 0; page < document.getNumberOfPages(); page++) {
				stripper.setStartPage(page + 1);
				stripper.setEndPage(page + 1);
				String pageText = stripper.getText(document);
				if (pageText.trim().isEmpty()) {
					pageText = ocr(renderer.renderImageWithDPI(page, PDF_OCR_DPI, ImageType.GRAY));
				}
				text.append(pageText);
			}
		}
		return text.toString();
	}

	/**
	 * The pixels are handed to Tesseract as they are: its own file reading needs the jai-imageio library, which is not
	 * in the plugin, and failed with a NoClassDefFoundError
	 */
	private String ocr(BufferedImage image) throws TesseractException {
		BufferedImage gray = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_BYTE_GRAY);
		Graphics2D g = gray.createGraphics();
		g.setColor(Color.WHITE); // transparent areas are read as paper
		g.fillRect(0, 0, gray.getWidth(), gray.getHeight());
		g.drawImage(image, 0, 0, null);
		g.dispose();
		byte[] pixels = ((DataBufferByte) gray.getRaster().getDataBuffer()).getData();
		ByteBuffer buffer = ByteBuffer.allocateDirect(pixels.length);
		buffer.put(pixels).flip();
		return instanceOfExporter.doOCR(gray.getWidth(), gray.getHeight(), buffer, null, 8);
	}

	public ITesseract getInstanceOfExporter() {
		return instanceOfExporter;
	}

	public void setInstanceOfExporter(Tesseract instanceOfExporter) {
		this.instanceOfExporter = instanceOfExporter;
	}

	public String getCachedText() {
		return cachedText;
	}
	
}
