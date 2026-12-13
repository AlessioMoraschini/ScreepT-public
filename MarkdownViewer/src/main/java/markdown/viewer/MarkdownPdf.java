/*
 * =============================================================================
 *
 *   Copyright (c) 2019, AM-Design-Development (Alessio Moraschini)
 *
 * =============================================================================
 */
package markdown.viewer;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

/**
 * Lays the html of a rendered markdown document out on PDF pages: headings (also as bookmarks), lists and tasks, quotes, alerts,
 * highlighted code, tables that go on across pages, images and links.
 */
final class MarkdownPdf {

	private static final float MARGIN = 54;
	private static final float BOTTOM = PdfDocument.HEIGHT - 58;
	private static final float CONTENT = PdfDocument.WIDTH - 2 * MARGIN;
	private static final float BODY = 10.5f;
	private static final float LEADING = 1.45f;
	private static final int MAX_IMAGE_SIDE = 1600;

	private static final Color INK = new Color(0x24292f);
	private static final Color MUTED = new Color(0x57606a);
	private static final Color LINK = new Color(0x0969da);
	private static final Color CODE_BACK = new Color(0xf3f4f6);
	private static final Color BORDER = new Color(0xd0d7de);
	private static final Color MARK = new Color(0xfff3a3);
	private static final float[] HEADING = { 21, 16.5f, 13.5f, 12, 11, 10.5f };

	private static final Set<String> BLOCKS = new HashSet<String>(Arrays.asList("address", "article", "aside", "blockquote", "center",
			"dd", "details", "div", "dl", "dt", "figcaption", "figure", "footer", "h1", "h2", "h3", "h4", "h5", "h6", "header", "hr",
			"li", "main", "nav", "ol", "p", "pre", "section", "summary", "table", "ul"));
	private static final Pattern WORDS = Pattern.compile("[ \\t\\r\\n\\f]+|[^ \\t\\r\\n\\f]+");

	private static final int LEFT = 0;
	private static final int CENTER = 1;
	private static final int RIGHT = 2;

	private static final class Style {
		int font;
		float size = BODY;
		Color color = INK;
		Color back;
		boolean underline;
		boolean strike;
		float rise;
		String link;

		Style copy() {
			Style s = new Style();
			s.font = font;
			s.size = size;
			s.color = color;
			s.back = back;
			s.underline = underline;
			s.strike = strike;
			s.rise = rise;
			s.link = link;
			return s;
		}
	}

	/** A word, a space, a line break or an image */
	private static final class Piece {
		String text = "";
		Style style;
		boolean space;
		boolean breaks;
		int image = -1;
		float width;
		float height;
	}

	private static final class Line {
		final List<Piece> pieces = new ArrayList<Piece>();
		float width;
		float height;

		void add(Piece p) {
			pieces.add(p);
			width += p.width;
			height = Math.max(height, p.height);
		}
	}

	/** A bar and / or a background drawn beside the lines of a block, across pages */
	private static final class Deco {
		float x, w;
		Color bar, back;
	}

	private final PdfDocument pdf = new PdfDocument();
	private final File baseDir;
	private final Map<String, int[]> images = new HashMap<String, int[]>();
	private final List<Deco> decos = new ArrayList<Deco>();
	private float y = MARGIN;
	private float gap;
	/** Bullet or number waiting for the first line of its list item */
	private String marker;
	private float markerX;
	private int listDepth;

	private MarkdownPdf(File baseDir) {
		this.baseDir = baseDir;
	}

	/**
	 * @param bodyHtml the html of the document body
	 * @param baseDir  where relative image paths start from, may be null
	 */
	static byte[] render(String bodyHtml, String title, File baseDir) {
		MarkdownPdf layout = new MarkdownPdf(baseDir);
		layout.blocks(Jsoup.parseBodyFragment(bodyHtml).body().childNodes(), MARGIN, CONTENT, new Style(), LEFT);
		layout.numberPages();
		return layout.pdf.toBytes(title);
	}

	private void numberPages() {
		int count = pdf.pageCount();
		if (count < 2) {
			return;
		}
		for (int i = 0; i < count; i++) {
			pdf.selectPage(i);
			String number = (i + 1) + " / " + count;
			pdf.text(number, (PdfDocument.WIDTH - pdf.textWidth(number, 0, 8)) / 2, PdfDocument.HEIGHT - 30, 0, 8, MUTED);
		}
	}

	// ------------------------------------------------------------------ vertical flow

	/** The space before the next line: the biggest one asked for wins */
	private void margin(float space) {
		gap = Math.max(gap, space);
	}

	private void flushGap() {
		if (gap > 0 && y > MARGIN && y + gap <= BOTTOM) {
			take(gap);
		}
		gap = 0;
	}

	private void newPage() {
		pdf.newPage();
		y = MARGIN;
	}

	/** Reserves a strip of the page and returns its top */
	private float take(float height) {
		if (y + height > BOTTOM && y > MARGIN) {
			newPage();
		}
		float top = y;
		for (Deco d : decos) {
			if (d.back != null) {
				pdf.fill(d.x, top, d.w, height + 0.4f, d.back);
			}
			if (d.bar != null) {
				pdf.fill(d.x, top, 2.5f, height + 0.4f, d.bar);
			}
		}
		y += height;
		return top;
	}

	private Deco open(float x, float w, Color bar, Color back, float padding) {
		flushGap();
		Deco d = new Deco();
		d.x = x;
		d.w = w;
		d.bar = bar;
		d.back = back;
		decos.add(d);
		if (padding > 0) {
			take(padding);
		}
		return d;
	}

	private void close(Deco d, float padding) {
		gap = 0;
		if (padding > 0) {
			take(padding);
		}
		decos.remove(d);
		margin(8);
	}

	// ------------------------------------------------------------------ blocks

	/** Block elements one under the other; the inline content between them makes paragraphs of its own */
	private void blocks(List<Node> nodes, float x, float width, Style style, int align) {
		List<Piece> inline = new ArrayList<Piece>();
		for (Node node : nodes) {
			if (node instanceof Element && BLOCKS.contains(((Element) node).tagName())) {
				paragraph(inline, x, width, align);
				block((Element) node, x, width, style, align);
			} else {
				collect(node, style, inline, false, width);
			}
		}
		paragraph(inline, x, width, align);
	}

	private void paragraph(List<Piece> pieces, float x, float width, int align) {
		boolean visible = false;
		for (Piece p : pieces) {
			visible |= !p.space;
		}
		if (visible) {
			flushGap();
			for (Line line : wrap(pieces, width)) {
				draw(line, x, width, align);
			}
		}
		pieces.clear();
	}

	private void block(Element e, float x, float width, Style style, int align) {
		String tag = e.tagName();
		// headings register theirs once they know their page
		if (!tag.matches("h[1-6]")) {
			anchors(e);
		}
		if (tag.length() == 2 && tag.charAt(0) == 'h' && Character.isDigit(tag.charAt(1))) {
			heading(e, tag.charAt(1) - '0', x, width, style);
		} else if ("p".equals(tag)) {
			margin(7);
			Style s = style;
			if (e.hasClass("alert-title")) {
				s = style.copy();
				s.font |= PdfDocument.BOLD;
				s.color = alertColor(e.parent());
			}
			blocks(e.childNodes(), x, width, s, align);
			margin(7);
		} else if ("ul".equals(tag) || "ol".equals(tag)) {
			list(e, x, width, style, align);
		} else if ("blockquote".equals(tag)) {
			Deco d = open(x, width, BORDER, null, 0);
			Style muted = style.copy();
			muted.color = MUTED;
			blocks(e.childNodes(), x + 12, width - 12, muted, align);
			close(d, 0);
		} else if ("pre".equals(tag)) {
			code(e, x, width, style);
		} else if ("table".equals(tag)) {
			table(e, x, width, style);
		} else if ("hr".equals(tag)) {
			margin(8);
			flushGap();
			float top = take(6);
			pdf.line(x, top + 3, x + width, top + 3, 0.8f, BORDER);
			margin(8);
		} else if ("div".equals(tag) && e.className().startsWith("alert-")) {
			Color color = alertColor(e);
			Deco d = open(x, width, color, tint(color), 5);
			blocks(e.childNodes(), x + 12, width - 20, style, align);
			close(d, 5);
		} else if ("div".equals(tag) && e.hasClass("math")) {
			margin(8);
			blocks(e.childNodes(), x, width, style, CENTER);
			margin(8);
		} else if ("dd".equals(tag)) {
			blocks(e.childNodes(), x + 18, width - 18, style, align);
		} else if ("dt".equals(tag) || "summary".equals(tag)) {
			Style bold = style.copy();
			bold.font |= PdfDocument.BOLD;
			blocks(e.childNodes(), x, width, bold, align);
		} else {
			blocks(e.childNodes(), x, width, style, "center".equals(tag) || "center".equals(e.attr("align")) ? CENTER : align);
		}
	}

	private void anchors(Element e) {
		for (Element named : e.select("[id], a[name]")) {
			if (named != e && !e.tagName().startsWith("h")) {
				continue;
			}
			String name = named.id().isEmpty() ? named.attr("name") : named.id();
			if (!name.isEmpty()) {
				pdf.anchor(name, y);
			}
		}
	}

	private void heading(Element e, int level, float x, float width, Style style) {
		Style s = style.copy();
		s.font |= PdfDocument.BOLD;
		s.size = HEADING[Math.min(level, HEADING.length) - 1];
		if (level >= 6) {
			s.color = MUTED;
		}
		List<Piece> pieces = new ArrayList<Piece>();
		for (Node node : e.childNodes()) {
			collect(node, s, pieces, false, width);
		}
		margin(level <= 2 ? 16 : 11);
		List<Line> lines = wrap(pieces, width);
		float needed = gap;
		for (Line line : lines) {
			needed += line.height;
		}
		// never alone at the bottom of a page
		if (y > MARGIN && y + needed + 3 * BODY * LEADING > BOTTOM) {
			newPage();
		}
		flushGap();
		anchors(e);
		pdf.bookmark(level, e.text().trim(), y);
		for (Line line : lines) {
			draw(line, x, width, LEFT);
		}
		if (level <= 2) {
			float top = take(5);
			pdf.line(x, top + 2, x + width, top + 2, 0.7f, BORDER);
		}
		margin(6);
	}

	private void list(Element list, float x, float width, Style style, int align) {
		margin(listDepth == 0 ? 7 : 1);
		listDepth++;
		boolean ordered = "ol".equals(list.tagName());
		int number = 1;
		try {
			number = Integer.parseInt(list.attr("start"));
		} catch (NumberFormatException e) {
			// starts from one
		}
		float indent = ordered ? Math.max(18, pdf.textWidth((number + list.children().size()) + ". ", style.font, style.size)) : 16;
		for (Element item : list.children()) {
			boolean task = item.hasClass("task-list-item") || item.selectFirst("> input[type=checkbox], > p > input[type=checkbox]") != null;
			if (task) {
				Element box = item.selectFirst("input[type=checkbox]");
				marker = box != null && box.hasAttr("checked") ? "[x]" : "[ ]";
			} else {
				marker = ordered ? number++ + "." : listDepth == 1 ? "•" : "–";
			}
			markerX = x;
			margin(2);
			anchors(item);
			blocks(item.childNodes(), x + indent, width - indent, style, align);
			marker = null;
		}
		listDepth--;
		margin(listDepth == 0 ? 7 : 1);
	}

	private void code(Element pre, float x, float width, Style style) {
		Style mono = style.copy();
		mono.font = PdfDocument.MONO;
		mono.size = 9;
		List<Piece> pieces = new ArrayList<Piece>();
		for (Node node : pre.childNodes()) {
			collect(node, mono, pieces, true, width - 16);
		}
		// the newline that closes the block is not a line of its own
		while (!pieces.isEmpty() && pieces.get(pieces.size() - 1).breaks) {
			pieces.remove(pieces.size() - 1);
		}
		margin(8);
		Deco d = open(x, width, null, CODE_BACK, 7);
		for (Line line : wrap(pieces, width - 16)) {
			draw(line, x + 8, width - 16, LEFT);
		}
		close(d, 7);
	}

	// ------------------------------------------------------------------ inline content

	private void collect(Node node, Style style, List<Piece> out, boolean pre, float width) {
		if (node instanceof TextNode) {
			text(((TextNode) node).getWholeText(), style, out, pre);
			return;
		}
		if (!(node instanceof Element)) {
			return;
		}
		Element e = (Element) node;
		String tag = e.tagName();
		if ("br".equals(tag)) {
			out.add(lineBreak(style));
			return;
		}
		if ("img".equals(tag)) {
			image(e, style, out, width);
			return;
		}
		if ("input".equals(tag) || "script".equals(tag) || "style".equals(tag)) {
			return;
		}
		Style s = style.copy();
		if ("strong".equals(tag) || "b".equals(tag) || "th".equals(tag)) {
			s.font |= PdfDocument.BOLD;
		} else if ("em".equals(tag) || "i".equals(tag)) {
			s.font |= PdfDocument.ITALIC;
		} else if ("del".equals(tag) || "s".equals(tag) || "strike".equals(tag)) {
			s.strike = true;
		} else if ("u".equals(tag) || "ins".equals(tag)) {
			s.underline = true;
		} else if (("code".equals(tag) || "kbd".equals(tag) || "tt".equals(tag)) && !pre) {
			s.font |= PdfDocument.MONO;
			s.size = style.size * 0.9f;
			s.back = CODE_BACK;
		} else if ("mark".equals(tag)) {
			s.back = MARK;
		} else if ("sup".equals(tag) || "sub".equals(tag)) {
			s.rise = "sup".equals(tag) ? style.size * 0.35f : -style.size * 0.15f;
			s.size = style.size * 0.75f;
		} else if ("a".equals(tag)) {
			String href = e.attr("href");
			if (href.startsWith("#") || href.startsWith("http:") || href.startsWith("https:") || href.startsWith("mailto:")) {
				s.link = href;
				s.color = LINK;
			}
		} else if (e.className().startsWith("tk-") && e.className().length() == 4) {
			s.color = tokenColor(e.className().charAt(3), style.color);
		}
		for (Node child : e.childNodes()) {
			collect(child, s, out, pre, width);
		}
	}

	private void text(String text, Style style, List<Piece> out, boolean pre) {
		if (pre) {
			String[] rows = text.replace("\t", "    ").replace("\r", "").split("\n", -1);
			for (int i = 0; i < rows.length; i++) {
				if (i > 0) {
					out.add(lineBreak(style));
				}
				if (!rows[i].isEmpty()) {
					out.add(word(rows[i], style, false));
				}
			}
			return;
		}
		Matcher m = WORDS.matcher(text);
		while (m.find()) {
			boolean space = m.group().trim().isEmpty() && m.group().charAt(0) != ' ';
			if (space && (out.isEmpty() || out.get(out.size() - 1).space || out.get(out.size() - 1).breaks)) {
				continue;
			}
			out.add(word(space ? " " : m.group(), style, space));
		}
	}

	private Piece word(String text, Style style, boolean space) {
		Piece p = new Piece();
		p.text = text;
		p.style = style;
		p.space = space;
		p.width = pdf.textWidth(text, style.font, style.size);
		p.height = style.size * LEADING;
		return p;
	}

	private static Piece lineBreak(Style style) {
		Piece p = new Piece();
		p.style = style;
		p.breaks = true;
		p.height = style.size * LEADING;
		return p;
	}

	private void image(Element e, Style style, List<Piece> out, float width) {
		int[] info = load(e.attr("src"));
		if (info == null) {
			String alt = e.attr("alt").isEmpty() ? e.attr("src") : e.attr("alt");
			Style s = style.copy();
			s.color = style.link != null ? style.color : MUTED;
			text("[" + (alt.length() > 80 ? alt.substring(0, 80) + "..." : alt) + "]", s, out, false);
			return;
		}
		// screen pixels to points, then fit
		float w = info[1] * 0.75f;
		try {
			w = Float.parseFloat(e.attr("width").replace("px", "")) * 0.75f;
		} catch (NumberFormatException ex) {
			// natural size
		}
		float h = w * info[2] / info[1];
		float scale = Math.min(1, Math.min(width / w, (BOTTOM - MARGIN - 20) / h));
		Piece p = new Piece();
		p.style = style;
		p.image = info[0];
		p.width = w * scale;
		p.height = h * scale + 4;
		out.add(p);
	}

	/** @return image id, pixel width and height, or null when it can't be read (web images are not downloaded) */
	private int[] load(String src) {
		if (images.containsKey(src)) {
			return images.get(src);
		}
		int[] result = null;
		try {
			byte[] data = bytes(src);
			BufferedImage image = data == null ? null : ImageIO.read(new ByteArrayInputStream(data));
			if (image != null) {
				boolean jpeg = data.length > 2 && (data[0] & 0xff) == 0xff && (data[1] & 0xff) == 0xd8
						&& image.getRaster().getNumBands() == 3;
				int side = Math.max(image.getWidth(), image.getHeight());
				int w = image.getWidth();
				int h = image.getHeight();
				if (side > MAX_IMAGE_SIDE) {
					BufferedImage small = new BufferedImage(Math.max(1, w * MAX_IMAGE_SIDE / side), Math.max(1, h * MAX_IMAGE_SIDE / side),
							jpeg ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB);
							Graphics2D g = small.createGraphics();
					g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
					g.drawImage(image, 0, 0, small.getWidth(), small.getHeight(), null);
					g.dispose();
					image = small;
					if (jpeg) {
						// a photo stays a JPEG, or the document grows many times
						ByteArrayOutputStream packed = new ByteArrayOutputStream();
						ImageIO.write(small, "jpg", packed);
						data = packed.toByteArray();
					}
				}
				result = new int[] { pdf.addImage(image, jpeg ? data : null), w, h };
			}
		} catch (Exception | OutOfMemoryError e) {
			result = null;
		}
		images.put(src, result);
		return result;
	}

	private byte[] bytes(String src) throws Exception {
		if (src.startsWith("data:")) {
			int comma = src.indexOf(',');
			return comma > 0 && src.substring(0, comma).endsWith("base64") ? Base64.getMimeDecoder().decode(src.substring(comma + 1)) : null;
		}
		File file;
		if (src.startsWith("file:")) {
			file = new File(new URI(src));
		} else if (src.matches("^[a-zA-Z][a-zA-Z0-9+.-]+:.*")) {
			return null;
		} else {
			String path = src.split("[?#]", 2)[0];
			path = URLDecoder.decode(path.replace("+", "%2B"), "UTF-8");
			file = new File(path);
			if (!file.isAbsolute()) {
				if (baseDir == null) {
					return null;
				}
				file = new File(baseDir, path);
			}
		}
		return file.isFile() && file.length() <= 16L * 1024 * 1024 ? Files.readAllBytes(file.toPath()) : null;
	}

	// ------------------------------------------------------------------ lines

	private List<Line> wrap(List<Piece> pieces, float width) {
		List<Line> lines = new ArrayList<Line>();
		Line line = new Line();
		int i = 0;
		while (i < pieces.size()) {
			Piece p = pieces.get(i);
			if (p.breaks) {
				if (line.pieces.isEmpty()) {
					line.height = p.height;
				}
				lines.add(line);
				line = new Line();
				i++;
				continue;
			}
			// pieces with no space between them (**bold**, and the comma) stay together
			int end = i + 1;
			float total = p.width;
			while (!p.space && end < pieces.size() && !pieces.get(end).space && !pieces.get(end).breaks) {
				total += pieces.get(end++).width;
			}
			if (!p.space && !line.pieces.isEmpty() && line.width + total > width) {
				lines.add(line);
				line = new Line();
			}
			for (; i < end; i++) {
				Piece piece = pieces.get(i);
				if (piece.space) {
					if (!line.pieces.isEmpty()) {
						line.add(piece);
					}
				} else if (piece.image < 0 && line.width + piece.width > width + 0.01f) {
					// longer than a whole line: cut anywhere
					int from = 0;
					while (from < piece.text.length()) {
						int to = from;
						float used = line.width;
						while (to < piece.text.length()) {
							int next = to + Character.charCount(piece.text.codePointAt(to));
							float w = pdf.textWidth(piece.text.substring(to, next), piece.style.font, piece.style.size);
							if (used + w > width && (to > from || !line.pieces.isEmpty())) {
								break;
							}
							used += w;
							to = next;
						}
						if (to > from) {
							line.add(word(piece.text.substring(from, to), piece.style, false));
						}
						from = to;
						if (from < piece.text.length()) {
							lines.add(line);
							line = new Line();
						}
					}
				} else {
					line.add(piece);
				}
			}
		}
		if (!line.pieces.isEmpty()) {
			lines.add(line);
		}
		return lines;
	}

	private void draw(Line line, float x, float width, int align) {
		float top = take(line.height);
		draw(line, x, width, align, top);
	}

	private void draw(Line line, float x, float width, int align, float top) {
		float free = width - line.width;
		float at = x + (align == CENTER ? free / 2 : align == RIGHT ? free : 0);
		float size = 0;
		for (Piece p : line.pieces) {
			size = Math.max(size, p.image < 0 ? p.style.size : 0);
		}
		float baseline = top + line.height - size * 0.45f;
		if (marker != null) {
			drawMarker(baseline, size == 0 ? BODY : size);
			marker = null;
		}
		int i = 0;
		while (i < line.pieces.size()) {
			Piece p = line.pieces.get(i);
			if (p.image >= 0) {
				pdf.drawImage(p.image, at, top + line.height - p.height + 2, p.width, p.height - 4);
				if (p.style.link != null) {
					pdf.link(at, top, p.width, line.height, p.style.link);
				}
				at += p.width;
				i++;
				continue;
			}
			Style s = p.style;
			StringBuilder text = new StringBuilder();
			float w = 0;
			while (i < line.pieces.size() && line.pieces.get(i).image < 0 && line.pieces.get(i).style == s) {
				text.append(line.pieces.get(i).text);
				w += line.pieces.get(i).width;
				i++;
			}
			float base = baseline - s.rise;
			if (s.back != null) {
				pdf.fill(at - 0.5f, base - s.size * 0.85f, w + 1, s.size * 1.2f, s.back);
			}
			pdf.text(text.toString(), at, base, s.font, s.size, s.color);
			if (s.underline || s.link != null) {
				pdf.line(at, base + s.size * 0.13f, at + w, base + s.size * 0.13f, 0.5f, s.color);
			}
			if (s.strike) {
				pdf.line(at, base - s.size * 0.28f, at + w, base - s.size * 0.28f, 0.6f, s.color);
			}
			if (s.link != null) {
				pdf.link(at, top, w, line.height, s.link);
			}
			at += w;
		}
	}

	private void drawMarker(float baseline, float size) {
		if (marker.startsWith("[")) {
			float side = size * 0.72f;
			float left = markerX + 1;
			float boxTop = baseline - side;
			pdf.fill(left, boxTop, side, side, MUTED);
			pdf.fill(left + 0.8f, boxTop + 0.8f, side - 1.6f, side - 1.6f, Color.WHITE);
			if (marker.contains("x")) {
				pdf.line(left + side * 0.2f, boxTop + side * 0.55f, left + side * 0.42f, boxTop + side * 0.78f, 1.2f, LINK);
				pdf.line(left + side * 0.42f, boxTop + side * 0.78f, left + side * 0.82f, boxTop + side * 0.22f, 1.2f, LINK);
			}
		} else {
			pdf.text(marker, markerX + 2, baseline, 0, size, INK);
		}
	}

	// ------------------------------------------------------------------ tables

	private static final class Cell {
		List<Piece> pieces = new ArrayList<Piece>();
		List<Line> lines;
		int align;
		int next;
	}

	private void table(Element table, float x, float width, Style style) {
		boolean plain = table.hasClass("frontmatter");
		List<List<Cell>> rows = new ArrayList<List<Cell>>();
		int headers = 0;
		int columns = 0;
		for (Element tr : table.select("tr")) {
			columns = Math.max(columns, tr.children().size());
		}
		Style body = style.copy();
		// many columns: smaller text and tighter cells
		body.size = columns > 8 ? Math.max(5.5f, 9.5f * 8 / columns) : 9.5f;
		float pad = columns > 8 ? 2 : 5;
		for (Element tr : table.select("tr")) {
			List<Cell> row = new ArrayList<Cell>();
			boolean header = !tr.children().isEmpty();
			for (Element td : tr.children()) {
				Cell cell = new Cell();
				Style s = body;
				if (plain && "th".equals(td.tagName())) {
					s = body.copy();
					s.color = MUTED;
				}
				collect(td, s, cell.pieces, false, width - 10);
				String hint = (td.attr("align") + " " + td.attr("style")).toLowerCase(java.util.Locale.ROOT);
				cell.align = hint.contains("center") ? CENTER : hint.contains("right") ? RIGHT : LEFT;
				row.add(cell);
				header &= "th".equals(td.tagName());
			}
			if (header && !plain && headers == rows.size()) {
				headers++;
			}

			rows.add(row);
		}
		if (columns == 0) {
			return;
		}
		float[] natural = new float[columns];
		float[] least = new float[columns];
		for (List<Cell> row : rows) {
			for (int c = 0; c < row.size(); c++) {
				float line = 0;
				float word = 0;
				for (Piece p : row.get(c).pieces) {
					line = p.breaks ? 0 : line + p.width;
					word = p.space || p.breaks ? 0 : word + p.width;
					natural[c] = Math.max(natural[c], line + 2 * pad + 1);
					least[c] = Math.max(least[c], word + 2 * pad + 1);
				}
			}
		}
		float sumNatural = 0;
		float sumLeast = 0;
		for (int c = 0; c < columns; c++) {
			natural[c] = Math.max(natural[c], 2 * pad + 8);
			least[c] = Math.max(least[c], 2 * pad + 8);
			sumNatural += natural[c];
			sumLeast += least[c];
		}
		float[] widths = new float[columns];
		for (int c = 0; c < columns; c++) {
			if (sumNatural <= width) {
				widths[c] = natural[c];
			} else if (sumLeast < width) {
				widths[c] = least[c] + (natural[c] - least[c]) * (width - sumLeast) / (sumNatural - sumLeast);
			}
		}
		if (sumLeast >= width && sumNatural > width) {
			share(widths, least, width);
		}
		for (List<Cell> row : rows) {
			for (int c = 0; c < row.size(); c++) {
				row.get(c).lines = wrap(row.get(c).pieces, widths[c] - 2 * pad);
			}
		}
		margin(8);
		flushGap();
		for (int r = 0; r < rows.size(); r++) {
			row(rows.get(r), r < headers ? null : rows.subList(0, headers), r < headers, plain, x, widths, pad);
		}
		margin(8);
	}

	/** Not even the longest words fit: narrow columns keep their width, the wide ones share what is left */
private static void share(float[] widths, float[] least, float width) {
	float[] sorted = least.clone();
	Arrays.sort(sorted);
	float left = width;
	float cap = width / widths.length;
	for (int i = 0; i < sorted.length; i++) {
		cap = left / (sorted.length - i);
		if (sorted[i] >= cap) {
			break;
		}
		left -= sorted[i];
	}
	for (int c = 0; c < widths.length; c++) {
		widths[c] = Math.min(least[c], cap);
	}
}

/** One row; it moves to the next page when it fits there, and is cut only when it is taller than a page */
	private void row(List<Cell> row, List<List<Cell>> headers, boolean header, boolean plain, float x, float[] widths, float pad) {
		float padY = 3;
		float height = height(row);
		float headerHeight = 0;
		if (headers != null) {
			for (List<Cell> h : headers) {
				headerHeight += height(h) + 2 * padY;
			}
		}
		if (y + height + 2 * padY > BOTTOM && height + 2 * padY + headerHeight <= BOTTOM - MARGIN) {
			newPage();
			repeat(headers, plain, x, widths, pad);
		}
		for (Cell cell : row) {
			cell.next = 0;
		}
		boolean more = true;
		while (more) {
			float room = BOTTOM - y - 2 * padY;
			float used = 0;
			int[] upTo = new int[row.size()];
			boolean took = false;
			boolean left = false;
			for (int c = 0; c < row.size(); c++) {
				Cell cell = row.get(c);
				float h = 0;
				int i = cell.next;
				while (i < cell.lines.size() && h + cell.lines.get(i).height <= room) {
					h += cell.lines.get(i++).height;
					took = true;
				}
				upTo[c] = i;
				used = Math.max(used, h);
				left |= cell.next < cell.lines.size();
			}
			if (left && !took && y > MARGIN + headerHeight) {
				newPage();
				repeat(headers, plain, x, widths, pad);
				continue;
			}
			float total = (took ? used : BODY * LEADING) + 2 * padY;
			float top = take(total);
			float at = x;
			more = false;
			for (int c = 0; c < widths.length; c++) {
				if (!plain) {
					if (header) {
						pdf.fill(at, top, widths[c], total, CODE_BACK);
					}
					pdf.line(at, top, at + widths[c], top, 0.6f, BORDER);
					pdf.line(at, top + total, at + widths[c], top + total, 0.6f, BORDER);
					pdf.line(at, top, at, top + total, 0.6f, BORDER);
					pdf.line(at + widths[c], top, at + widths[c], top + total, 0.6f, BORDER);
				}
				if (c < row.size()) {
					Cell cell = row.get(c);
					float lineTop = top + padY;
					for (int i = cell.next; i < upTo[c]; i++) {
						draw(cell.lines.get(i), at + pad, widths[c] - 2 * pad, cell.align, lineTop);
						lineTop += cell.lines.get(i).height;
					}
					cell.next = upTo[c];
					more |= took && cell.next < cell.lines.size();
				}
				at += widths[c];
			}
		}
	}

	private void repeat(List<List<Cell>> headers, boolean plain, float x, float[] widths, float pad) {
		if (headers != null) {
			for (List<Cell> header : headers) {
				row(header, null, true, plain, x, widths, pad);
			}
		}
	}

	private static float height(List<Cell> row) {
		float max = BODY * LEADING;
		for (Cell cell : row) {
			float h = 0;
			for (Line line : cell.lines) {
				h += line.height;
			}
			max = Math.max(max, h);
		}
		return max;
	}

	// ------------------------------------------------------------------ colors

	private static Color alertColor(Element alert) {
		String name = alert == null ? "" : alert.className();
		if (name.contains("tip")) {
			return new Color(0x1a7f37);
		}
		if (name.contains("important")) {
			return new Color(0x8250df);
		}
		if (name.contains("warning")) {
			return new Color(0x9a6700);
		}
		if (name.contains("caution")) {
			return new Color(0xcf222e);
		}
		return LINK;
	}

	private static Color tint(Color c) {
		return new Color(255 - (255 - c.getRed()) / 14, 255 - (255 - c.getGreen()) / 14, 255 - (255 - c.getBlue()) / 14);
	}

	/** The same colors as the light theme of the exported page */
	private static Color tokenColor(char kind, Color other) {
		switch (kind) {
		case 'c':
			return new Color(0x6a737d);
		case 'k':
			return new Color(0xcf222e);
		case 's':
			return new Color(0x0a7d3c);
		case 'n':
			return new Color(0x0550ae);
		case 'f':
			return new Color(0x8250df);
		case 'a':
			return new Color(0x9a6700);
		case 't':
			return new Color(0x116329);
		default:
			return other;
		}
	}
}
