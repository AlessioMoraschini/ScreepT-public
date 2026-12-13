/*
 * =============================================================================
 *
 *   Copyright (c) 2019, AM-Design-Development (Alessio Moraschini)
 *
 * =============================================================================
 */
package markdown.viewer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.Inflater;

import javax.imageio.ImageIO;

import org.junit.Test;

public class MarkdownPdfTest {

	private static String raw(byte[] pdf) {
		return new String(pdf, StandardCharsets.ISO_8859_1);
	}

	/** The drawing operators of all the pages */
	private static String content(byte[] pdf) throws Exception {
		Matcher m = Pattern.compile("<< /Filter /FlateDecode /Length (\\d+) >>\nstream\n").matcher(raw(pdf));
		StringBuilder all = new StringBuilder();
		while (m.find()) {
			Inflater inflater = new Inflater();
			inflater.setInput(pdf, m.end(), Integer.parseInt(m.group(1)));
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] buffer = new byte[4096];
			while (!inflater.finished()) {
				out.write(buffer, 0, inflater.inflate(buffer));
			}
			inflater.end();
			all.append(new String(out.toByteArray(), "windows-1252"));
		}
		return all.toString();
	}

	private static int pages(byte[] pdf) {
		Matcher m = Pattern.compile("/Type /Pages /Count (\\d+)").matcher(raw(pdf));
		assertTrue(m.find());
		return Integer.parseInt(m.group(1));
	}

	private static byte[] render(String body) {
		return MarkdownPdf.render(body, "T\u00ectle", null);
	}

	/** Every entry of the cross reference table must point to its object */
	private static void assertWellFormed(byte[] pdf) {
		String text = raw(pdf);
		assertTrue(text.startsWith("%PDF-1.4"));
		assertTrue(text.endsWith("%%EOF\n"));
		int xref = Integer.parseInt(text.substring(text.lastIndexOf("startxref") + 10, text.lastIndexOf("%%EOF")).trim());
		assertTrue(text.startsWith("xref\n", xref));
		String[] lines = text.substring(xref).split("\n");
		int count = Integer.parseInt(lines[1].split(" ")[1]);
		for (int i = 1; i < count; i++) {
			int offset = Integer.parseInt(lines[2 + i].substring(0, 10));
			assertTrue("object " + i, text.startsWith(i + " 0 obj", offset));
		}
	}

	@Test
	public void textIsSelectableAndHeadingsAreBookmarks() throws Exception {
		byte[] pdf = render("<h1><a name=\"top\"></a>Perch\u00e9 (s\u00ec)</h1><p>Plain <strong>bold</strong> and "
				+ "<a href=\"https://example.org/a\">a link</a>, <a href=\"#top\">up</a>.</p><h2>Sub</h2>");
		assertWellFormed(pdf);
		assertEquals(1, pages(pdf));
		String content = content(pdf);
		assertTrue(content.contains("(Perch\u00e9 \\(s\u00ec\\)) Tj"));
		assertTrue(content.contains("(bold) Tj"));
		assertTrue(raw(pdf).contains("/Outlines"));
		assertTrue(raw(pdf).contains("/URI (https://example.org/a)"));
		assertTrue(raw(pdf).contains("/Dest ["));
	}

	@Test
	public void charactersOutsideTheStandardFontsBecomeShapes() throws Exception {
		String content = content(render("<p>\u03b1 \u2264 \u03b2 \uD83D\uDE00</p>"));
		assertTrue(content.contains(" c\n") || content.contains(" l\n"));
		assertTrue(content.contains("f\n"));
	}

	@Test
	public void longDocumentsGoOnAcrossPages() throws Exception {
		StringBuilder body = new StringBuilder("<ul><li>first<ul><li>nested</li></ul></li></ul><pre><code>");
		for (int i = 0; i < 150; i++) {
			body.append("line ").append(i).append('\n');
		}
		body.append("</code></pre><table><thead><tr><th>Head</th><th>Other</th></tr></thead><tbody>");
		for (int i = 0; i < 90; i++) {
			body.append("<tr><td>row ").append(i).append("</td><td>x</td></tr>");
		}
		body.append("</tbody></table>");
		byte[] pdf = render(body.toString());
		assertWellFormed(pdf);
		assertTrue(pages(pdf) >= 4);
		String content = content(pdf);
		assertTrue(content.contains("(line 149) Tj"));
		assertTrue(content.contains("(row 89) Tj"));
		// the header row comes back on the pages the table goes on
		assertTrue(content.split("\\(Head\\) Tj", -1).length > 2);
	}

	@Test
	public void hugeWordsCellsAndRowsFitThePage() throws Exception {
		StringBuilder word = new StringBuilder();
		for (int i = 0; i < 9000; i++) {
			word.append('w');
		}
		StringBuilder cells = new StringBuilder();
		for (int i = 0; i < 40; i++) {
			cells.append("<td>column").append(i).append("</td>");
		}
		byte[] pdf = render("<p>" + word + "</p><table><tr>" + cells + "</tr></table><table><tr><td>" + word + " " + word
				+ "</td><td>end</td></tr></table>");
		assertWellFormed(pdf);
		assertTrue(pages(pdf) > 1);
		assertTrue(content(pdf).contains("(end) Tj"));
	}

	@Test
	public void emptyDocumentAndImages() throws Exception {
		assertWellFormed(render(""));
		BufferedImage image = new BufferedImage(30, 20, BufferedImage.TYPE_INT_ARGB);
		ByteArrayOutputStream png = new ByteArrayOutputStream();
		ImageIO.write(image, "png", png);
		String data = "data:image/png;base64," + Base64.getEncoder().encodeToString(png.toByteArray());
		byte[] pdf = render("<p><img src=\"" + data + "\"><img src=\"" + data + "\"></p><p><img src=\"https://example.org/x.png\" alt=\"badge\"></p>");
		assertWellFormed(pdf);
		assertTrue(raw(pdf).contains("/Width 30 /Height 20"));
		assertEquals(1, raw(pdf).split("/ColorSpace /DeviceRGB", -1).length - 1);
		assertTrue(content(pdf).contains("([badge]) Tj"));
	}
}
