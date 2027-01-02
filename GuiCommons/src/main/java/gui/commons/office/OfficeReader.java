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
package gui.commons.office;

import java.io.File;
import java.io.FileInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import various.common.light.i18n.I18n;

/**
 * Reads the content of docx, xlsx, odt and ods files with what the JDK has: zip and StAX. Documents come from anywhere,
 * so no DTDs, no external entities, and caps on what is unpacked and kept.
 */
final class OfficeReader {

	static final int MAX_ROWS = 50000;
	static final int MAX_COLUMNS = 512;
	static final int MAX_CELLS = 2000000;
	static final int MAX_HTML_CHARS = 3000000;
	static long maxEntryBytes = 256L * 1024 * 1024;

	static final class Sheet {
		final String name;
		final List<List<String>> rows = new ArrayList<List<String>>();
		boolean truncated;
		private int cells;

		Sheet(String name) {
			this.name = name;
		}

		void set(int row, int column, String value) {
			if (value.isEmpty()) {
				return;
			}
			if (row < 0 || column < 0 || row >= MAX_ROWS || column >= MAX_COLUMNS) {
				truncated = true;
				return;
			}
			while (rows.size() <= row) {
				rows.add(new ArrayList<String>(0));
			}
			List<String> line = rows.get(row);
			int growth = Math.max(0, column + 1 - line.size());
			if (cells + growth > MAX_CELLS) {
				truncated = true;
				return;
			}
			cells += growth;
			while (line.size() <= column) {
				line.add("");
			}
			line.set(column, value);
		}
	}

	private OfficeReader() {
	}

	// ------------------------------------------------------------------ plumbing

	/** "error in opening zip file" says nothing to who opens a document: here is the real reason */
	private static ZipFile open(File file) throws IOException {
		try {
			return new ZipFile(file);
		} catch (ZipException e) {
			byte[] start = new byte[4];
			try (InputStream in = new FileInputStream(file)) { // in use or not readable: the system says it
				int read = in.read(start);
				// the container of xls and doc, and of every document with a password
				boolean old = read == 4 && start[0] == (byte) 0xD0 && start[1] == (byte) 0xCF && start[2] == 0x11 && start[3] == (byte) 0xE0;
				throw new IOException(I18n.t(old ? "office.protected" : "office.damaged"), e);
			}
		}
	}

	private static XMLStreamReader xml(InputStream in) throws XMLStreamException {
		XMLInputFactory factory = XMLInputFactory.newInstance();
		factory.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
		factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
		factory.setProperty(XMLInputFactory.IS_COALESCING, Boolean.TRUE);
		return factory.createXMLStreamReader(in);
	}

	private static InputStream entry(ZipFile zip, String name, boolean required) throws IOException {
		ZipEntry entry = zip.getEntry(name);
		if (entry == null) {
			if (required) {
				throw new IOException("Missing " + name);
			}
			return null;
		}
		return new FilterInputStream(zip.getInputStream(entry)) {
			private long left = maxEntryBytes;

			private void count(long n) throws IOException {
				left -= n;
				if (left < 0) {
					throw new IOException(name + " is too large once unpacked");
				}
			}

			@Override
			public int read() throws IOException {
				int b = super.read();
				if (b >= 0) {
					count(1);
				}
				return b;
			}

			@Override
			public int read(byte[] b, int off, int len) throws IOException {
				int n = super.read(b, off, len);
				if (n > 0) {
					count(n);
				}
				return n;
			}
		};
	}

	/** Attribute by local name, whatever its namespace prefix */
	private static String attribute(XMLStreamReader r, String localName) {
		for (int i = 0; i < r.getAttributeCount(); i++) {
			if (r.getAttributeLocalName(i).equals(localName)) {
				return r.getAttributeValue(i);
			}
		}
		return null;
	}

	private static int number(String text, int fallback) {
		try {
			return text == null ? fallback : Integer.parseInt(text.trim());
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	// ------------------------------------------------------------------ spreadsheets

	static List<Sheet> readSpreadsheet(File file) throws IOException {
		try (ZipFile zip = open(file)) {
			return zip.getEntry("xl/workbook.xml") != null ? xlsx(zip) : ods(zip);
		} catch (XMLStreamException e) {
			throw new IOException(e.getMessage(), e);
		}
	}

	private static List<Sheet> xlsx(ZipFile zip) throws IOException, XMLStreamException {
		Map<String, String> targets = new HashMap<String, String>();
		try (InputStream in = entry(zip, "xl/_rels/workbook.xml.rels", true)) {
			XMLStreamReader r = xml(in);
			while (r.hasNext()) {
				if (r.next() == XMLStreamConstants.START_ELEMENT && r.getLocalName().equals("Relationship")) {
					targets.put(attribute(r, "Id"), attribute(r, "Target"));
				}
			}
		}
		List<String> names = new ArrayList<String>();
		List<String> paths = new ArrayList<String>();
		boolean from1904 = false;
		try (InputStream in = entry(zip, "xl/workbook.xml", true)) {
			XMLStreamReader r = xml(in);
			while (r.hasNext()) {
				if (r.next() != XMLStreamConstants.START_ELEMENT) {
					continue;
				}
				if (r.getLocalName().equals("workbookPr")) {
					String flag = attribute(r, "date1904");
					from1904 = "1".equals(flag) || "true".equals(flag);
				} else if (r.getLocalName().equals("sheet")) {
					String target = null;
					for (int i = 0; i < r.getAttributeCount(); i++) {
						if (r.getAttributeLocalName(i).equals("id") && r.getAttributeNamespace(i) != null
								&& r.getAttributeNamespace(i).contains("relationships")) {
							target = targets.get(r.getAttributeValue(i));
						}
					}
					if (target != null) {
						names.add(attribute(r, "name"));
						paths.add(target.startsWith("/") ? target.substring(1) : "xl/" + target);
					}
				}
			}
		}
		List<String> strings = sharedStrings(zip);
		List<Boolean> dateStyles = dateStyles(zip);
		List<Sheet> sheets = new ArrayList<Sheet>();
		for (int i = 0; i < paths.size(); i++) {
			Sheet sheet = new Sheet(names.get(i));
			try (InputStream in = entry(zip, paths.get(i), false)) {
				if (in != null) {
					xlsxSheet(xml(in), sheet, strings, dateStyles, from1904);
				}
			}
			sheets.add(sheet);
		}
		return sheets;
	}

	private static List<String> sharedStrings(ZipFile zip) throws IOException, XMLStreamException {
		List<String> out = new ArrayList<String>();
		try (InputStream in = entry(zip, "xl/sharedStrings.xml", false)) {
			if (in == null) {
				return out;
			}
			XMLStreamReader r = xml(in);
			StringBuilder current = new StringBuilder();
			while (r.hasNext()) {
				int event = r.next();
				if (event == XMLStreamConstants.START_ELEMENT) {
					if (r.getLocalName().equals("si")) {
						current.setLength(0);
					} else if (r.getLocalName().equals("t")) {
						current.append(r.getElementText());
					} else if (r.getLocalName().equals("rPh")) {
						skip(r);
					}
				} else if (event == XMLStreamConstants.END_ELEMENT && r.getLocalName().equals("si")) {
					out.add(current.toString());
				}
			}
		}
		return out;
	}

	private static void skip(XMLStreamReader r) throws XMLStreamException {
		int depth = 1;
		while (depth > 0 && r.hasNext()) {
			int event = r.next();
			depth += event == XMLStreamConstants.START_ELEMENT ? 1 : event == XMLStreamConstants.END_ELEMENT ? -1 : 0;
		}
	}

	/** For every cell style of the workbook: does it show its number as a date? */
	private static List<Boolean> dateStyles(ZipFile zip) throws IOException, XMLStreamException {
		List<Boolean> out = new ArrayList<Boolean>();
		try (InputStream in = entry(zip, "xl/styles.xml", false)) {
			if (in == null) {
				return out;
			}
			Set<Integer> custom = new HashSet<Integer>();
			XMLStreamReader r = xml(in);
			boolean inCellXfs = false;
			while (r.hasNext()) {
				int event = r.next();
				if (event == XMLStreamConstants.START_ELEMENT) {
					String name = r.getLocalName();
					if (name.equals("numFmt") && isDateFormat(attribute(r, "formatCode"))) {
						custom.add(number(attribute(r, "numFmtId"), -1));
					} else if (name.equals("cellXfs")) {
						inCellXfs = true;
					} else if (inCellXfs && name.equals("xf")) {
						int id = number(attribute(r, "numFmtId"), 0);
						out.add((id >= 14 && id <= 22) || (id >= 45 && id <= 47) || custom.contains(id));
					}
				} else if (event == XMLStreamConstants.END_ELEMENT && r.getLocalName().equals("cellXfs")) {
					inCellXfs = false;
				}
			}
		}
		return out;
	}

	static boolean isDateFormat(String code) {
		if (code == null) {
			return false;
		}
		String bare = code.replaceAll("\"[^\"]*\"|\\[[^\\]]*\\]|\\\\.", "").toLowerCase(Locale.ROOT);
		return bare.matches(".*[ymdhs].*") && !bare.contains("general");
	}

	static String date(double serial, boolean from1904) {
		long millis = Math.round((serial + (from1904 ? 1462 : 0) - 25569) * 86400000d);
		boolean timeOnly = serial >= 0 && serial < 1;
		boolean dateOnly = serial == Math.floor(serial);
		SimpleDateFormat format = new SimpleDateFormat(timeOnly ? "HH:mm:ss" : dateOnly ? "yyyy-MM-dd" : "yyyy-MM-dd HH:mm:ss", Locale.ROOT);
		format.setTimeZone(TimeZone.getTimeZone("UTC"));
		return format.format(new Date(millis));
	}

	/** Zero based column of a cell reference like "BC12"; -1 if there is none */
	static int columnOf(String reference) {
		if (reference == null) {
			return -1;
		}
		int column = 0;
		for (int i = 0; i < reference.length() && reference.charAt(i) >= 'A' && reference.charAt(i) <= 'Z'; i++) {
			column = Math.min(1000000, column * 26 + reference.charAt(i) - 'A' + 1);
		}
		return column - 1;
	}

	private static void xlsxSheet(XMLStreamReader r, Sheet sheet, List<String> strings, List<Boolean> dateStyles, boolean from1904)
			throws XMLStreamException {
		int row = -1, column = -1;
		String type = null;
		int style = 0;
		while (r.hasNext()) {
			if (r.next() != XMLStreamConstants.START_ELEMENT) {
				continue;
			}
			switch (r.getLocalName()) {
			case "row":
				row = number(attribute(r, "r"), row + 2) - 1;
				column = -1;
				break;
			case "c":
				int referenced = columnOf(attribute(r, "r"));
				column = referenced >= 0 ? referenced : column + 1;
				type = attribute(r, "t");
				style = number(attribute(r, "s"), 0);
				break;
			case "t": // inline string
				sheet.set(row, column, r.getElementText());
				break;
			case "v":
				String raw = r.getElementText();
				String value = raw;
				if ("s".equals(type)) {
					int index = number(raw, -1);
					value = index >= 0 && index < strings.size() ? strings.get(index) : raw;
				} else if ("b".equals(type)) {
					value = "1".equals(raw) ? "TRUE" : "FALSE";
				} else if ((type == null || "n".equals(type)) && style >= 0 && style < dateStyles.size() && dateStyles.get(style)) {
					try {
						value = date(Double.parseDouble(raw), from1904);
					} catch (NumberFormatException e) {
						value = raw;
					}
				}
				sheet.set(row, column, value);
				break;
			default:
				break;
			}
		}
	}

	private static List<Sheet> ods(ZipFile zip) throws IOException, XMLStreamException {
		List<Sheet> sheets = new ArrayList<Sheet>();
		try (InputStream in = entry(zip, "content.xml", true)) {
			XMLStreamReader r = xml(in);
			Sheet sheet = null;
			int row = 0, column = 0, rowRepeat = 1, columnRepeat = 1;
			List<String> line = new ArrayList<String>();
			StringBuilder cell = null;
			int paragraphs = 0;
			while (r.hasNext()) {
				int event = r.next();
				if (event == XMLStreamConstants.START_ELEMENT) {
					switch (r.getLocalName()) {
					case "table":
						sheet = new Sheet(attribute(r, "name"));
						sheets.add(sheet);
						row = 0;
						break;
					case "table-row":
						rowRepeat = Math.max(1, number(attribute(r, "number-rows-repeated"), 1));
						column = 0;
						line.clear();
						break;
					case "table-cell":
					case "covered-table-cell":
						columnRepeat = Math.max(1, number(attribute(r, "number-columns-repeated"), 1));
						cell = new StringBuilder();
						paragraphs = 0;
						break;
					case "annotation":
						skip(r);
						break;
					case "p":
						if (cell != null && paragraphs++ > 0) {
							cell.append('\n');
						}
						break;
					case "s":
						if (cell != null) {
							cell.append(spaces(attribute(r, "c")));
						}
						break;
					case "tab":
						if (cell != null) {
							cell.append('\t');
						}
						break;
					default:
						break;
					}
				} else if (event == XMLStreamConstants.CHARACTERS) {
					if (cell != null && paragraphs > 0) {
						cell.append(r.getText());
					}
				} else if (event == XMLStreamConstants.END_ELEMENT) {
					String name = r.getLocalName();
					if ((name.equals("table-cell") || name.equals("covered-table-cell")) && cell != null) {
						String value = cell.toString();
						if (!value.isEmpty()) {
							for (int i = 0; i < columnRepeat && line.size() <= MAX_COLUMNS; i++) {
								while (line.size() < column + i && line.size() <= MAX_COLUMNS) {
									line.add("");
								}
								line.add(value);
							}
						}
						column = (int) Math.min(1000000L, (long) column + columnRepeat);
						cell = null;
					} else if (name.equals("table-row") && sheet != null) {
						// empty rows repeated down to the bottom of the sheet cost nothing
						for (int i = 0; !line.isEmpty() && i < rowRepeat; i++) {
							if (row + i >= MAX_ROWS) {
								sheet.truncated = true;
								break;
							}
							for (int c = 0; c < line.size(); c++) {
								sheet.set(row + i, c, line.get(c));
							}
						}
						row = (int) Math.min(100000000L, (long) row + rowRepeat);
						line.clear();
					}
				}
			}
		}
		return sheets;
	}

	private static String spaces(String count) {
		return String.join("", Collections.nCopies(Math.min(1000, Math.max(1, number(count, 1))), " "));
	}

	// ------------------------------------------------------------------ text documents, as simple html

	static String readDocumentHtml(File file) throws IOException {
		try (ZipFile zip = open(file)) {
			return zip.getEntry("word/document.xml") != null ? docx(zip) : odt(zip);
		} catch (XMLStreamException e) {
			throw new IOException(e.getMessage(), e);
		}
	}

	static String escape(String text) {
		return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
	}

	private static String docx(ZipFile zip) throws IOException, XMLStreamException {
		StringBuilder html = new StringBuilder("<html><body>");
		try (InputStream in = entry(zip, "word/document.xml", true)) {
			XMLStreamReader r = xml(in);
			StringBuilder paragraph = new StringBuilder();
			String tag = "p";
			boolean bold = false, italic = false, underline = false, list = false, inRun = false;
			while (r.hasNext() && html.length() < MAX_HTML_CHARS) {
				int event = r.next();
				if (event == XMLStreamConstants.START_ELEMENT) {
					switch (r.getLocalName()) {
					case "p":
						paragraph.setLength(0);
						tag = "p";
						list = false;
						break;
					case "pStyle":
						tag = headingTag(attribute(r, "val"));
						break;
					case "numPr":
						list = true;
						break;
					case "r":
						inRun = true;
						bold = italic = underline = false;
						break;
					case "b":
						bold |= inRun && on(attribute(r, "val"));
						break;
					case "i":
						italic |= inRun && on(attribute(r, "val"));
						break;
					case "u":
						underline |= inRun && on(attribute(r, "val"));
						break;
					case "t":
						String text = escape(r.getElementText());
						if (bold) {
							text = "<b>" + text + "</b>";
						}
						if (italic) {
							text = "<i>" + text + "</i>";
						}
						if (underline) {
							text = "<u>" + text + "</u>";
						}
						paragraph.append(text);
						break;
					case "tab":
						if (inRun) {
							paragraph.append("&nbsp;&nbsp;&nbsp;&nbsp;");
						}
						break;
					case "br":
						paragraph.append("<br>");
						break;
					case "tbl":
						html.append("<table border=\"1\" cellspacing=\"0\" cellpadding=\"4\">");
						break;
					case "tr":
						html.append("<tr>");
						break;
					case "tc":
						html.append("<td valign=\"top\">");
						break;
					default:
						break;
					}
				} else if (event == XMLStreamConstants.END_ELEMENT) {
					switch (r.getLocalName()) {
					case "r":
						inRun = false;
						break;
					case "p":
						html.append('<').append(tag).append('>').append(list ? "&#8226;&nbsp;" : "")
								.append(paragraph.length() == 0 ? "&nbsp;" : paragraph).append("</").append(tag).append('>');
						paragraph.setLength(0);
						break;
					case "tbl":
						html.append("</table>");
						break;
					case "tr":
						html.append("</tr>");
						break;
					case "tc":
						html.append("</td>");
						break;
					default:
						break;
					}
				}
			}
		}
		return html.append("</body></html>").toString();
	}

	private static boolean on(String value) {
		return value == null || !(value.equals("0") || value.equals("false") || value.equals("none"));
	}

	static String headingTag(String style) {
		if (style == null) {
			return "p";
		}
		if (style.equalsIgnoreCase("Title")) {
			return "h1";
		}
		String lower = style.toLowerCase(Locale.ROOT);
		if (lower.matches("(heading|titolo)[1-6]")) {
			return "h" + lower.charAt(lower.length() - 1);
		}
		return "p";
	}

	private static String odt(ZipFile zip) throws IOException, XMLStreamException {
		StringBuilder html = new StringBuilder("<html><body>");
		try (InputStream in = entry(zip, "content.xml", true)) {
			XMLStreamReader r = xml(in);
			Set<String> bold = new HashSet<String>();
			Set<String> italic = new HashSet<String>();
			String styleName = null;
			boolean inBody = false;
			int text = 0, listDepth = 0;
			List<String> closing = new ArrayList<String>();
			while (r.hasNext() && html.length() < MAX_HTML_CHARS) {
				int event = r.next();
				if (event == XMLStreamConstants.START_ELEMENT) {
					String name = r.getLocalName();
					if (!inBody) {
						if (name.equals("style")) {
							styleName = attribute(r, "name");
						} else if (name.equals("text-properties") && styleName != null) {
							if ("bold".equals(attribute(r, "font-weight"))) {
								bold.add(styleName);
							}
							if ("italic".equals(attribute(r, "font-style"))) {
								italic.add(styleName);
							}
						} else if (name.equals("body")) {
							inBody = true;
						}
						continue;
					}
					switch (name) {
					case "h":
					case "p":
						String tag = name.equals("h") ? "h" + Math.min(6, Math.max(1, number(attribute(r, "outline-level"), 1))) : "p";
						html.append('<').append(tag).append('>');
						if (listDepth > 0) {
							html.append("&#8226;&nbsp;");
						}
						closing.add("</" + tag + ">");
						text++;
						break;
					case "span":
						String style = attribute(r, "style-name");
						boolean b = bold.contains(style), i = italic.contains(style);
						html.append(b ? "<b>" : "").append(i ? "<i>" : "");
						closing.add((i ? "</i>" : "") + (b ? "</b>" : ""));
						break;
					case "s":
						html.append(spaces(attribute(r, "c")).replace(" ", "&nbsp;"));
						break;
					case "tab":
						html.append("&nbsp;&nbsp;&nbsp;&nbsp;");
						break;
					case "line-break":
						html.append("<br>");
						break;
					case "list":
						listDepth++;
						break;
					case "annotation":
						skip(r);
						break;
					case "table":
						html.append("<table border=\"1\" cellspacing=\"0\" cellpadding=\"4\">");
						break;
					case "table-row":
						html.append("<tr>");
						break;
					case "table-cell":
						html.append("<td valign=\"top\">");
						break;
					default:
						break;
					}
				} else if (event == XMLStreamConstants.CHARACTERS) {
					if (text > 0) {
						html.append(escape(r.getText()));
					}
				} else if (event == XMLStreamConstants.END_ELEMENT && inBody) {
					switch (r.getLocalName()) {
					case "h":
					case "p":
						text--;
						html.append(closing.remove(closing.size() - 1));
						break;
					case "span":
						html.append(closing.remove(closing.size() - 1));
						break;
					case "list":
						listDepth--;
						break;
					case "table":
						html.append("</table>");
						break;
					case "table-row":
						html.append("</tr>");
						break;
					case "table-cell":
						html.append("</td>");
						break;
					default:
						break;
					}
				}
			}
		}
		return html.append("</body></html>").toString();
	}
}
