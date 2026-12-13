/*
 * =============================================================================
 *
 *   Copyright (c) 2019, AM-Design-Development (Alessio Moraschini)
 *
 * =============================================================================
 */
package markdown.viewer;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.PathIterator;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.Deflater;

/**
 * A small PDF writer (no library): A4 pages, selectable text in the standard Helvetica and Courier fonts, rectangles, images,
 * links and bookmarks. Characters those fonts do not have (greek, math symbols, emoji...) are drawn as glyph outlines.
 * Coordinates are in points from the top left corner of the page.
 */
final class PdfDocument {

	static final float WIDTH = 595f;
	static final float HEIGHT = 842f;
	static final int BOLD = 1;
	static final int ITALIC = 2;
	static final int MONO = 4;

	private static final Charset WIN_ANSI = Charset.forName("windows-1252");
	private static final String[] FONT_NAMES = { "Helvetica", "Helvetica-Bold", "Helvetica-Oblique", "Helvetica-BoldOblique", "Courier",
			"Courier-Bold", "Courier-Oblique", "Courier-BoldOblique" };
	/** Fonts tried, in order, for the characters drawn as outlines */
	private static final String[] FALLBACKS = { "Arial", "Segoe UI Symbol", "Cambria Math", "Segoe UI Emoji", Font.DIALOG };
	private static final FontRenderContext FRC = new FontRenderContext(null, true, true);
	private static final int FIRST_CHAR = 32;

	private static final class Page {
		final StringBuilder ops = new StringBuilder();
		final List<Link> links = new ArrayList<Link>();
	}

	private static final class Link {
		float x, y, w, h;
		String target;
	}

	private static final class Image {
		byte[] data;
		byte[] alpha;
		int w, h;
		boolean jpeg;
	}

	private static final class Bookmark {
		int level, page, id;
		float y;
		String title;
		Bookmark parent;
		final List<Bookmark> children = new ArrayList<Bookmark>();
	}

	private final List<Page> pages = new ArrayList<Page>();
	private final List<Image> images = new ArrayList<Image>();
	private final Map<String, float[]> anchors = new HashMap<String, float[]>();
	private final List<Bookmark> bookmarks = new ArrayList<Bookmark>();
	/** Advance of every WinAnsi code, in thousandths of the size. Arial has the metrics of Helvetica */
	private final int[][] widths = new int[FONT_NAMES.length][256];
	private final Map<String, Font> fallbackFonts = new HashMap<String, Font>();
	private final CharsetEncoder encoder = WIN_ANSI.newEncoder();
	private Page page;

	PdfDocument() {
		for (int f = 0; f < FONT_NAMES.length; f++) {
			Font font = (f & MONO) != 0 ? null : new Font("Arial", awtStyle(f), 1).deriveFont(1000f);
			for (int code = FIRST_CHAR; code < 256; code++) {
				widths[f][code] = font == null ? 600
						: (int) Math.round(font.getStringBounds(new String(new byte[] { (byte) code }, WIN_ANSI), FRC).getWidth());
			}
		}
		newPage();
	}

	private static int awtStyle(int style) {
		return ((style & BOLD) != 0 ? Font.BOLD : 0) | ((style & ITALIC) != 0 ? Font.ITALIC : 0);
	}

	void newPage() {
		page = new Page();
		pages.add(page);
	}

	int pageCount() {
		return pages.size();
	}

	/** Draws on an earlier page again (page numbers) */
	void selectPage(int index) {
		page = pages.get(index);
	}

	// ------------------------------------------------------------------ text

	private boolean isStandard(int codePoint) {
		return codePoint >= FIRST_CHAR && codePoint < 0x10000 && encoder.canEncode((char) codePoint);
	}

	/** Joiners, variation selectors and control characters draw nothing */
	private static boolean isInvisible(int cp) {
		return cp < FIRST_CHAR || (cp >= 0x200B && cp <= 0x200F) || (cp >= 0xFE00 && cp <= 0xFE0F) || cp == 0x00AD || cp == 0xFEFF;
	}

	private Font fallback(int codePoint, int style, float size) {
		Font found = null;
		for (String name : FALLBACKS) {
			Font base = fallbackFonts.computeIfAbsent(name, n -> new Font(n, Font.PLAIN, 1));
			if (base.canDisplay(codePoint)) {
				found = base;
				break;
			}
		}
		if (found == null) {
			found = fallbackFonts.get(Font.DIALOG);
		}
		return found.deriveFont(awtStyle(style), size);
	}

	float textWidth(String text, int style, float size) {
		float total = 0;
		int i = 0;
		while (i < text.length()) {
			int cp = text.codePointAt(i);
			i += Character.charCount(cp);
			if (isInvisible(cp)) {
				continue;
			}
			if (isStandard(cp)) {
				byte code = String.valueOf((char) cp).getBytes(WIN_ANSI)[0];
				total += widths[style][code & 0xff] * size / 1000f;
			} else {
				String one = new String(Character.toChars(cp));
				total += new TextLayout(one, fallback(cp, style, size), FRC).getAdvance();
			}
		}
		return total;
	}

	void text(String text, float x, float baseline, int style, float size, Color color) {
		StringBuilder run = new StringBuilder();
		float at = x;
		int i = 0;
		while (i < text.length()) {
			int cp = text.codePointAt(i);
			i += Character.charCount(cp);
			if (isInvisible(cp)) {
				continue;
			}
			if (isStandard(cp)) {
				run.append((char) cp);
				continue;
			}
			at += standardText(run.toString(), at, baseline, style, size, color);
			run.setLength(0);
			String one = new String(Character.toChars(cp));
			TextLayout layout = new TextLayout(one, fallback(cp, style, size), FRC);
			path(layout.getOutline(AffineTransform.getTranslateInstance(at, baseline)).getPathIterator(null), color);
			at += layout.getAdvance();
		}
		standardText(run.toString(), at, baseline, style, size, color);
	}

	private float standardText(String text, float x, float baseline, int style, float size, Color color) {
		if (text.isEmpty()) {
			return 0;
		}
		StringBuilder escaped = new StringBuilder();
		for (byte b : text.getBytes(WIN_ANSI)) {
			char c = (char) (b & 0xff);
			if (c == '(' || c == ')' || c == '\\') {
				escaped.append('\\');
			}
			escaped.append(c);
		}
		page.ops.append("BT /F").append(style).append(' ').append(n(size)).append(" Tf ").append(rgb(color)).append(" rg ")
				.append(n(x)).append(' ').append(n(HEIGHT - baseline)).append(" Td (").append(escaped).append(") Tj ET\n");
		return textWidth(text, style, size);
	}

	// ------------------------------------------------------------------ shapes, images, links

	private void path(PathIterator it, Color color) {
		double[] c = new double[6];
		double lastX = 0, lastY = 0;
		StringBuilder ops = page.ops;
		ops.append(rgb(color)).append(" rg\n");
		for (; !it.isDone(); it.next()) {
			switch (it.currentSegment(c)) {
			case PathIterator.SEG_MOVETO:
				point(c[0], c[1]).append("m\n");
				lastX = c[0];
				lastY = c[1];
				break;
			case PathIterator.SEG_LINETO:
				point(c[0], c[1]).append("l\n");
				lastX = c[0];
				lastY = c[1];
				break;
			case PathIterator.SEG_QUADTO:
				// PDF has cubic curves only
				point(lastX + 2.0 / 3 * (c[0] - lastX), lastY + 2.0 / 3 * (c[1] - lastY));
				point(c[2] + 2.0 / 3 * (c[0] - c[2]), c[3] + 2.0 / 3 * (c[1] - c[3]));
				point(c[2], c[3]).append("c\n");
				lastX = c[2];
				lastY = c[3];
				break;
			case PathIterator.SEG_CUBICTO:
				point(c[0], c[1]);
				point(c[2], c[3]);
				point(c[4], c[5]).append("c\n");
				lastX = c[4];
				lastY = c[5];
				break;
			default:
				ops.append("h\n");
				break;
			}
		}
		ops.append("f\n");
	}

	private StringBuilder point(double x, double y) {
		return page.ops.append(n(x)).append(' ').append(n(HEIGHT - y)).append(' ');
	}

	void fill(float x, float y, float w, float h, Color color) {
		page.ops.append(rgb(color)).append(" rg ").append(n(x)).append(' ').append(n(HEIGHT - y - h)).append(' ').append(n(w))
				.append(' ').append(n(h)).append(" re f\n");
	}

	void line(float x1, float y1, float x2, float y2, float thickness, Color color) {
		page.ops.append(rgb(color)).append(" RG ").append(n(thickness)).append(" w ").append(n(x1)).append(' ').append(n(HEIGHT - y1))
				.append(" m ").append(n(x2)).append(' ').append(n(HEIGHT - y2)).append(" l S\n");
	}

	/**
	 * @param jpeg the original file when it is a three channel JPEG (copied as it is), null otherwise
	 * @return the id to give to {@link #drawImage}
	 */
	int addImage(BufferedImage source, byte[] jpeg) {
		Image image = new Image();
		image.w = source.getWidth();
		image.h = source.getHeight();
		if (jpeg != null) {
			image.data = jpeg;
			image.jpeg = true;
		} else {
			BufferedImage argb = new BufferedImage(image.w, image.h, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = argb.createGraphics();
			g.drawImage(source, 0, 0, null);
			g.dispose();
			int[] pixels = argb.getRGB(0, 0, image.w, image.h, null, 0, image.w);
			byte[] rgb = new byte[pixels.length * 3];
			byte[] alpha = new byte[pixels.length];
			boolean transparent = false;
			for (int i = 0; i < pixels.length; i++) {
				rgb[i * 3] = (byte) (pixels[i] >> 16);
				rgb[i * 3 + 1] = (byte) (pixels[i] >> 8);
				rgb[i * 3 + 2] = (byte) pixels[i];
				alpha[i] = (byte) (pixels[i] >>> 24);
				transparent |= (pixels[i] >>> 24) != 0xff;
			}
			image.data = deflate(rgb);
			image.alpha = transparent ? deflate(alpha) : null;
		}
		images.add(image);
		return images.size() - 1;
	}

	void drawImage(int id, float x, float y, float w, float h) {
		page.ops.append("q ").append(n(w)).append(" 0 0 ").append(n(h)).append(' ').append(n(x)).append(' ')
				.append(n(HEIGHT - y - h)).append(" cm /I").append(id).append(" Do Q\n");
	}

	/** @param target a web or mail address, or #anchor */
	void link(float x, float y, float w, float h, String target) {
		Link link = new Link();
		link.x = x;
		link.y = y;
		link.w = w;
		link.h = h;
		link.target = target;
		page.links.add(link);
	}

	void anchor(String name, float y) {
		if (!anchors.containsKey(name)) {
			anchors.put(name, new float[] { pages.indexOf(page), y });
		}
	}

	void bookmark(int level, String title, float y) {
		Bookmark mark = new Bookmark();
		mark.level = level;
		mark.title = title;
		mark.page = pages.indexOf(page);
		mark.y = y;
		bookmarks.add(mark);
	}

	// ------------------------------------------------------------------ file

	/** Objects are numbered in the order they are written: catalog, page tree, fonts, images, pages, bookmarks, info */
	byte[] toBytes(String title) {
		List<byte[]> objects = new ArrayList<byte[]>();
		final int fontBase = 3;
		int next = fontBase + FONT_NAMES.length;
		int[] imageIds = new int[images.size()];
		for (int i = 0; i < images.size(); i++) {
			imageIds[i] = next;
			next += images.get(i).alpha != null ? 2 : 1;
		}
		int resources = next++;
		int[] pageIds = new int[pages.size()];
		for (int i = 0; i < pages.size(); i++) {
			pageIds[i] = next;
			next += 2;
		}
		int outlines = bookmarks.isEmpty() ? 0 : next++;
		List<Bookmark> roots = new ArrayList<Bookmark>();
		Bookmark previous = null;
		for (Bookmark mark : bookmarks) {
			mark.id = next++;
			Bookmark parent = previous;
			while (parent != null && parent.level >= mark.level) {
				parent = parent.parent;
			}
			mark.parent = parent;
			(parent == null ? roots : parent.children).add(mark);
			previous = mark;
		}
		int info = next++;

		objects.add(bytes("<< /Type /Catalog /Pages 2 0 R" + (outlines > 0 ? " /Outlines " + outlines + " 0 R /PageMode /UseOutlines" : "") + " >>"));
		StringBuilder kids = new StringBuilder();
		for (int id : pageIds) {
			kids.append(id).append(" 0 R ");
		}
		objects.add(bytes("<< /Type /Pages /Count " + pages.size() + " /Kids [" + kids + "] >>"));
		for (int f = 0; f < FONT_NAMES.length; f++) {
			StringBuilder array = new StringBuilder();
			for (int code = FIRST_CHAR; code < 256; code++) {
				array.append(widths[f][code]).append(' ');
			}
			objects.add(bytes("<< /Type /Font /Subtype /Type1 /BaseFont /" + FONT_NAMES[f] + " /Encoding /WinAnsiEncoding /FirstChar "
					+ FIRST_CHAR + " /LastChar 255 /Widths [" + array + "] >>"));
		}
		for (int i = 0; i < images.size(); i++) {
			Image image = images.get(i);
			String size = "<< /Type /XObject /Subtype /Image /Width " + image.w + " /Height " + image.h + " /BitsPerComponent 8";
			objects.add(stream(size + " /ColorSpace /DeviceRGB /Filter /" + (image.jpeg ? "DCTDecode" : "FlateDecode")
					+ (image.alpha != null ? " /SMask " + (imageIds[i] + 1) + " 0 R" : ""), image.data));
			if (image.alpha != null) {
				objects.add(stream(size + " /ColorSpace /DeviceGray /Filter /FlateDecode", image.alpha));
			}
		}
		StringBuilder res = new StringBuilder("<< /Font << ");
		for (int f = 0; f < FONT_NAMES.length; f++) {
			res.append("/F").append(f).append(' ').append(fontBase + f).append(" 0 R ");
		}
		res.append(">> /XObject << ");
		for (int i = 0; i < images.size(); i++) {
			res.append("/I").append(i).append(' ').append(imageIds[i]).append(" 0 R ");
		}
		objects.add(bytes(res.append(">> >>").toString()));
		for (int i = 0; i < pages.size(); i++) {
			StringBuilder annots = new StringBuilder();
			for (Link link : pages.get(i).links) {
				String action = action(link.target, pageIds);
				if (action != null) {
					annots.append("<< /Type /Annot /Subtype /Link /Border [0 0 0] /Rect [").append(n(link.x)).append(' ')
							.append(n(HEIGHT - link.y - link.h)).append(' ').append(n(link.x + link.w)).append(' ')
							.append(n(HEIGHT - link.y)).append("] ").append(action).append(" >> ");
				}
			}
			objects.add(bytes("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + n(WIDTH) + " " + n(HEIGHT) + "] /Resources "
					+ resources + " 0 R /Contents " + (pageIds[i] + 1) + " 0 R"
					+ (annots.length() > 0 ? " /Annots [" + annots + "]" : "") + " >>"));
			objects.add(stream("<< /Filter /FlateDecode", deflate(pages.get(i).ops.toString().getBytes(StandardCharsets.ISO_8859_1))));
		}
		if (outlines > 0) {
			objects.add(bytes("<< /Type /Outlines /First " + roots.get(0).id + " 0 R /Last " + roots.get(roots.size() - 1).id
					+ " 0 R /Count " + roots.size() + " >>"));
			for (Bookmark mark : bookmarks) {
				List<Bookmark> siblings = mark.parent == null ? roots : mark.parent.children;
				int at = siblings.indexOf(mark);
				StringBuilder item = new StringBuilder("<< /Title ").append(unicode(mark.title)).append(" /Parent ")
						.append(mark.parent == null ? outlines : mark.parent.id).append(" 0 R /Dest [").append(pageIds[mark.page])
						.append(" 0 R /XYZ 0 ").append(n(HEIGHT - mark.y)).append(" 0]");
				if (at > 0) {
					item.append(" /Prev ").append(siblings.get(at - 1).id).append(" 0 R");
				}
				if (at < siblings.size() - 1) {
					item.append(" /Next ").append(siblings.get(at + 1).id).append(" 0 R");
				}
				if (!mark.children.isEmpty()) {
					item.append(" /First ").append(mark.children.get(0).id).append(" 0 R /Last ")
							.append(mark.children.get(mark.children.size() - 1).id).append(" 0 R /Count -").append(mark.children.size());
				}
				objects.add(bytes(item.append(" >>").toString()));
			}
		}
		objects.add(bytes("<< /Title " + unicode(title) + " /Producer (ScreepT Markdown Viewer) >>"));

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		// the binary comment tells transfer tools this is not a text file
		write(out, bytes("%PDF-1.4\n%âãÏÓ\n"));
		int[] offsets = new int[objects.size()];
		for (int i = 0; i < objects.size(); i++) {
			offsets[i] = out.size();
			write(out, bytes((i + 1) + " 0 obj\n"));
			write(out, objects.get(i));
			write(out, bytes("\nendobj\n"));
		}
		int xref = out.size();
		StringBuilder table = new StringBuilder("xref\n0 " + (objects.size() + 1) + "\n0000000000 65535 f \n");
		for (int offset : offsets) {
			table.append(String.format(Locale.ROOT, "%010d 00000 n \n", offset));
		}
		table.append("trailer\n<< /Size ").append(objects.size() + 1).append(" /Root 1 0 R /Info ").append(info)
				.append(" 0 R >>\nstartxref\n").append(xref).append("\n%%EOF\n");
		write(out, bytes(table.toString()));
		return out.toByteArray();
	}

	private String action(String target, int[] pageIds) {
		if (target.startsWith("#")) {
			float[] at = anchors.get(target.substring(1));
			return at == null ? null : "/Dest [" + pageIds[(int) at[0]] + " 0 R /XYZ 0 " + n(HEIGHT - at[1]) + " 0]";
		}
		try {
			String ascii = new URI(target).toASCIIString();
			return "/A << /S /URI /URI (" + ascii.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)") + ") >>";
		} catch (Exception e) {
			return null;
		}
	}

	private static String unicode(String text) {
		StringBuilder hex = new StringBuilder("<FEFF");
		for (char c : text.toCharArray()) {
			hex.append(String.format(Locale.ROOT, "%04X", (int) c));
		}
		return hex.append('>').toString();
	}

	/** Dictionary (still open) plus its binary stream */
	private static byte[] stream(String dictionary, byte[] data) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		write(out, bytes(dictionary + " /Length " + data.length + " >>\nstream\n"));
		write(out, data);
		write(out, bytes("\nendstream"));
		return out.toByteArray();
	}

	private static byte[] bytes(String text) {
		return text.getBytes(StandardCharsets.ISO_8859_1);
	}

	private static void write(ByteArrayOutputStream out, byte[] data) {
		out.write(data, 0, data.length);
	}

	private static byte[] deflate(byte[] data) {
		Deflater deflater = new Deflater();
		deflater.setInput(data);
		deflater.finish();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] buffer = new byte[8192];
		while (!deflater.finished()) {
			out.write(buffer, 0, deflater.deflate(buffer));
		}
		deflater.end();
		return out.toByteArray();
	}

	private static String rgb(Color c) {
		return n(c.getRed() / 255.0) + " " + n(c.getGreen() / 255.0) + " " + n(c.getBlue() / 255.0);
	}

	private static String n(double value) {
		long hundredths = Math.round(value * 100);
		return hundredths % 100 == 0 ? Long.toString(hundredths / 100) : Double.toString(hundredths / 100.0);
	}
}
