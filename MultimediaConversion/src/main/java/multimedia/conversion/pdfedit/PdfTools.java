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

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.io.MemoryUsageSetting;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDPageTree;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionGoTo;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.util.Matrix;

import gui.commons.treeutils.WrittenFiles;
import various.common.light.files.FileWorker;

/** Operations on whole pages and files */
public final class PdfTools {

	private static final long MEMORY_BEFORE_DISK = 64L * 1024 * 1024;

	private PdfTools() {
	}

	/** Writes a file: the content goes to a temporary file first, so the target is never left half written */
	public interface Writer {
		void writeTo(File temporary) throws IOException;
	}

	public static PDDocument load(File file) throws IOException {
		return PDDocument.load(file, MemoryUsageSetting.setupMixed(MEMORY_BEFORE_DISK));
	}

	public static void writeAtomically(File target, Writer writer) throws IOException {
		Path destination = target.getAbsoluteFile().toPath();
		Path temporary = File.createTempFile(".screept-", ".pdf.tmp", destination.getParent().toFile()).toPath(); // Files would make it readable only by the user
		try {
			writer.writeTo(temporary.toFile());
			FileWorker.keepPermissions(target, temporary.toFile());
			try {
				Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(temporary);
		}
		WrittenFiles.written(target);
	}

	/** "1-3,7" (1 based, in the given order, "5-3" counts down) as 0 based page indexes without repetitions */
	public static int[] parsePages(String text, int pageCount) {
		Set<Integer> pages = new LinkedHashSet<>();
		for (String part : text.split("[,;]")) {
			if (part.trim().isEmpty()) {
				continue;
			}
			String[] bounds = part.trim().split("\\s*-\\s*", -1);
			if (bounds.length > 2) {
				throw new IllegalArgumentException("Not a page range: " + part.trim());
			}
			int from;
			int to;
			try {
				from = Integer.parseInt(bounds[0]);
				to = bounds.length == 2 ? Integer.parseInt(bounds[1]) : from;
			} catch (NumberFormatException e) {
				throw new IllegalArgumentException("Not a page range: " + part.trim());
			}
			if (from < 1 || to < 1 || from > pageCount || to > pageCount) {
				throw new IllegalArgumentException("Pages go from 1 to " + pageCount + ": " + part.trim());
			}
			int step = from <= to ? 1 : -1;
			for (int page = from; page != to + step; page += step) {
				pages.add(page - 1);
			}
		}
		if (pages.isEmpty()) {
			throw new IllegalArgumentException("No page given");
		}
		return pages.stream().mapToInt(Integer::intValue).toArray();
	}

	/** Writes the given pages of the source in a new file */
	public static void extract(File source, int[] pages, File target) throws IOException {
		try (PDDocument document = load(source); PDDocument result = new PDDocument(MemoryUsageSetting.setupMixed(MEMORY_BEFORE_DISK))) {
			for (int index : pages) {
				PDPage page = document.getPage(index);
				detach(page);
				// links to other pages would drag them into the new file
				List<PDAnnotation> kept = new ArrayList<>();
				for (PDAnnotation annotation : page.getAnnotations()) {
					annotation.getCOSObject().removeItem(COSName.P);
					if (!leadsToAnotherPage(annotation)) {
						kept.add(annotation);
					}
				}
				page.setAnnotations(kept);
				result.importPage(page);
			}
			writeAtomically(target, result::save);
		}
	}

	private static boolean leadsToAnotherPage(PDAnnotation annotation) throws IOException {
		if (!(annotation instanceof PDAnnotationLink)) {
			return false;
		}
		PDAnnotationLink link = (PDAnnotationLink) annotation;
		return link.getDestination() != null || link.getAction() instanceof PDActionGoTo;
	}

	public static void merge(List<File> sources, File target) throws IOException {
		merge(sources, target, null);
	}

	/** Where the name of the source file is written on each of its pages */
	public enum LabelPlace {
		TOP_LEFT(true, 0), TOP_CENTER(true, 1), TOP_RIGHT(true, 2), BOTTOM_LEFT(false, 0), BOTTOM_CENTER(false, 1), BOTTOM_RIGHT(false, 2);

		final boolean top;
		final int align; // 0 left, 1 center, 2 right

		LabelPlace(boolean top, int align) {
			this.top = top;
			this.align = align;
		}

		public static LabelPlace of(boolean top, int align) {
			for (LabelPlace place : values()) {
				if (place.top == top && place.align == align) {
					return place;
				}
			}
			return TOP_RIGHT;
		}
	}

	/** As merge, and with a place also writes on every page the name of the file it comes from */
	public static void merge(List<File> sources, File target, LabelPlace place) throws IOException {
		writeAtomically(target, temporary -> {
			List<File> stamped = new ArrayList<>();
			try {
				PDFMergerUtility merger = new PDFMergerUtility();
				for (File source : sources) {
					File input = source;
					if (place != null) {
						input = Files.createTempFile(temporary.getAbsoluteFile().getParentFile().toPath(), ".screept-", ".label.tmp").toFile();
						stamped.add(input);
						label(source, place, input);
					}
					merger.addSource(input);
				}
				merger.setDestinationFileName(temporary.getAbsolutePath());
				merger.mergeDocuments(MemoryUsageSetting.setupMixed(MEMORY_BEFORE_DISK));
			} finally {
				for (File file : stamped) {
					Files.deleteIfExists(file.toPath());
				}
			}
		});
	}

	private static final float LABEL_SIZE = 9f;
	private static final float LABEL_MARGIN = 14f;

	/** Writes the file name on each page of the source, upright as the page is shown, and saves the result */
	private static void label(File source, LabelPlace place, File output) throws IOException {
		PDType1Font font = PDType1Font.HELVETICA;
		String text = printable(source.getName(), font);
		float width = font.getStringWidth(text) / 1000f * LABEL_SIZE;
		try (PDDocument document = load(source)) {
			for (PDPage page : document.getPages()) {
				PDRectangle box = page.getCropBox();
				int rotation = ((page.getRotation() % 360) + 360) % 360;
				float w = box.getWidth();
				float h = box.getHeight();
				float shownWidth = rotation % 180 == 0 ? w : h;
				float shownHeight = rotation % 180 == 0 ? h : w;
				float vx = place.align == 0 ? LABEL_MARGIN : place.align == 1 ? (shownWidth - width) / 2 : shownWidth - LABEL_MARGIN - width;
				vx = Math.max(2f, vx);
				float vy = place.top ? shownHeight - LABEL_MARGIN - LABEL_SIZE * 0.7f : LABEL_MARGIN - LABEL_SIZE * 0.3f;
				// from the shown page (origin bottom left) to the page as stored
				float x = rotation == 0 ? vx : rotation == 90 ? w - vy : rotation == 180 ? w - vx : vy;
				float y = rotation == 0 ? vy : rotation == 90 ? vx : rotation == 180 ? h - vy : h - vx;
				try (PDPageContentStream content = new PDPageContentStream(document, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
					content.beginText();
					content.setFont(font, LABEL_SIZE);
					content.setNonStrokingColor(0.25f, 0.25f, 0.25f);
					content.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(rotation), box.getLowerLeftX() + x, box.getLowerLeftY() + y));
					content.showText(text);
					content.endText();
				}
			}
			document.save(output);
		}
	}

	/** The name with what the standard font cannot draw replaced by "?" */
	private static String printable(String name, PDType1Font font) {
		StringBuilder result = new StringBuilder();
		name.codePoints().forEach(codePoint -> {
			String character = new String(Character.toChars(codePoint));
			try {
				font.encode(character);
				result.append(character);
			} catch (IOException | IllegalArgumentException e) {
				result.append('?');
			}
		});
		return result.toString();
	}

	public static void rotate(PDDocument document, int[] pages, int degrees) {
		for (int index : pages) {
			PDPage page = document.getPage(index);
			page.setRotation(((page.getRotation() + degrees) % 360 + 360) % 360);
		}
	}

	public static void delete(PDDocument document, int[] pages) {
		if (pages.length >= document.getNumberOfPages()) {
			throw new IllegalArgumentException("A document must keep at least one page");
		}
		List<PDPage> removed = new ArrayList<>();
		for (int index : pages) {
			removed.add(document.getPage(index));
		}
		removed.forEach(document::removePage);
	}

	/** Moves the pages one position before (direction -1) or after (+1); pages at the border stay there */
	public static void move(PDDocument document, int[] sortedPages, int direction) {
		List<PDPage> order = pagesOf(document);
		// the first position a selected page can still reach: the ones already at the border block those next to them
		int limit = direction < 0 ? 0 : order.size() - 1;
		for (int i = 0; i < sortedPages.length; i++) {
			int from = sortedPages[direction < 0 ? i : sortedPages.length - 1 - i];
			if (from == limit) {
				limit = from - direction;
			} else {
				Collections.swap(order, from, from + direction);
			}
		}
		reorder(document, order);
	}

	/** Inserts the pages of another file before the given position; the source stays in resources until the document is saved */
	public static void insert(PDDocument document, File other, int position, List<Closeable> resources) throws IOException {
		PDDocument source = load(other);
		resources.add(source);
		int before = document.getNumberOfPages();
		new PDFMergerUtility().appendDocument(document, source);
		List<PDPage> order = pagesOf(document);
		List<PDPage> added = new ArrayList<>(order.subList(before, order.size()));
		order.subList(before, order.size()).clear();
		order.addAll(Math.max(0, Math.min(position, before)), added);
		reorder(document, order);
	}

	private static List<PDPage> pagesOf(PDDocument document) {
		List<PDPage> pages = new ArrayList<>();
		document.getPages().forEach(pages::add);
		return pages;
	}

	private static void reorder(PDDocument document, List<PDPage> order) {
		order.forEach(PdfTools::detach);
		PDPageTree tree = document.getPages();
		order.forEach(tree::remove);
		order.forEach(tree::add);
	}

	/** Gives the page its own copy of what it inherits from the page tree, so it can be moved elsewhere */
	private static void detach(PDPage page) {
		if (page.getResources() != null) {
			page.setResources(page.getResources());
		}
		page.setMediaBox(page.getMediaBox());
		page.setCropBox(page.getCropBox());
		page.setRotation(page.getRotation());
	}
}
