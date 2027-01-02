package gui.commons.office;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class OfficeTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	@After
	public void restoreCap() {
		OfficeReader.maxEntryBytes = 256L * 1024 * 1024;
	}

	private File zip(String name, String... pathsAndContents) throws IOException {
		File file = tmp.newFile(name);
		try (OutputStream out = Files.newOutputStream(file.toPath()); ZipOutputStream zip = new ZipOutputStream(out)) {
			for (int i = 0; i < pathsAndContents.length; i += 2) {
				zip.putNextEntry(new ZipEntry(pathsAndContents[i]));
				zip.write(pathsAndContents[i + 1].getBytes(StandardCharsets.UTF_8));
				zip.closeEntry();
			}
		}
		return file;
	}

	private File xlsx(String sheetData) throws IOException {
		return zip("book.xlsx", "xl/workbook.xml",
				"<workbook xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>"
						+ "<sheet name=\"Conti\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>",
				"xl/_rels/workbook.xml.rels",
				"<Relationships><Relationship Id=\"rId1\" Target=\"worksheets/sheet1.xml\"/></Relationships>",
				"xl/sharedStrings.xml", "<sst><si><t>nome</t></si><si><r><t>due </t></r><r><t>pezzi</t></r></si></sst>",
				"xl/styles.xml", "<styleSheet><cellXfs><xf numFmtId=\"0\"/><xf numFmtId=\"14\"/></cellXfs></styleSheet>",
				"xl/worksheets/sheet1.xml", "<worksheet><sheetData>" + sheetData + "</sheetData></worksheet>");
	}

	@Test
	public void xlsxStringsNumbersDatesAndGaps() throws IOException {
		List<OfficeReader.Sheet> sheets = OfficeReader.readSpreadsheet(xlsx("<row r=\"1\"><c r=\"A1\" t=\"s\"><v>0</v></c><c r=\"C1\" t=\"s\"><v>1</v></c></row>"
				+ "<row r=\"3\"><c r=\"A3\"><v>42.5</v></c><c r=\"B3\" s=\"1\"><v>45292</v></c><c r=\"C3\" t=\"b\"><v>1</v></c>"
				+ "<c r=\"D3\" t=\"inlineStr\"><is><t>qui</t></is></c></row>"));
		assertEquals(1, sheets.size());
		assertEquals("Conti", sheets.get(0).name);
		assertEquals(Arrays.asList("nome", "", "due pezzi"), sheets.get(0).rows.get(0));
		assertTrue(sheets.get(0).rows.get(1).isEmpty());
		assertEquals(Arrays.asList("42.5", "2024-01-01", "TRUE", "qui"), sheets.get(0).rows.get(2));
	}

	@Test
	public void aCellFarAwayIsNotMaterialised() throws IOException {
		OfficeReader.Sheet sheet = OfficeReader.readSpreadsheet(xlsx("<row r=\"999999\"><c r=\"ZZZZ999999\"><v>1</v></c></row>")).get(0);
		assertTrue(sheet.truncated);
		assertTrue(sheet.rows.isEmpty());
	}

	@Test
	public void odsWithRepeatedCellsAndRows() throws IOException {
		File file = zip("book.ods", "content.xml", "<office:document-content xmlns:office=\"o\" xmlns:table=\"t\" xmlns:text=\"x\"><office:body>"
				+ "<table:table table:name=\"Uno\">"
				+ "<table:table-row table:number-rows-repeated=\"2\"><table:table-cell table:number-columns-repeated=\"2\"><text:p>a</text:p></table:table-cell>"
				+ "<table:table-cell table:number-columns-repeated=\"3\"/><table:table-cell><text:p>z</text:p></table:table-cell></table:table-row>"
				+ "<table:table-row table:number-rows-repeated=\"1048000\"><table:table-cell table:number-columns-repeated=\"16000\"/></table:table-row>"
				+ "</table:table></office:body></office:document-content>");
		OfficeReader.Sheet sheet = OfficeReader.readSpreadsheet(file).get(0);
		assertEquals("Uno", sheet.name);
		assertEquals(2, sheet.rows.size());
		assertEquals(Arrays.asList("a", "a", "", "", "", "z"), sheet.rows.get(1));
		assertFalse(sheet.truncated);
	}

	@Test
	public void docxHeadingsRunsAndTables() throws IOException {
		File file = zip("a.docx", "word/document.xml", "<w:document xmlns:w=\"w\"><w:body>"
				+ "<w:p><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr><w:r><w:t>Titolo</w:t></w:r></w:p>"
				+ "<w:p><w:r><w:rPr><w:b/></w:rPr><w:t>forte</w:t></w:r><w:r><w:t> normale</w:t></w:r></w:p>"
				+ "<w:tbl><w:tr><w:tc><w:p><w:r><w:t>cella</w:t></w:r></w:p></w:tc></w:tr></w:tbl>" + "</w:body></w:document>");
		String html = OfficeReader.readDocumentHtml(file);
		assertTrue(html, html.contains("<h1>Titolo</h1>"));
		assertTrue(html, html.contains("<p><b>forte</b> normale</p>"));
		assertTrue(html, html.contains("<td valign=\"top\"><p>cella</p></td>"));
	}

	@Test
	public void odtHeadingsSpansAndLists() throws IOException {
		File file = zip("a.odt", "content.xml", "<office:document-content xmlns:office=\"o\" xmlns:style=\"s\" xmlns:fo=\"f\" xmlns:text=\"x\">"
				+ "<office:automatic-styles><style:style style:name=\"T1\"><style:text-properties fo:font-weight=\"bold\"/></style:style></office:automatic-styles>"
				+ "<office:body><text:h text:outline-level=\"2\">Capo</text:h><text:p>uno <text:span text:style-name=\"T1\">due</text:span></text:p>"
				+ "<text:list><text:list-item><text:p>voce</text:p></text:list-item></text:list></office:body></office:document-content>");
		String html = OfficeReader.readDocumentHtml(file);
		assertTrue(html, html.contains("<h2>Capo</h2>"));
		assertTrue(html, html.contains("<p>uno <b>due</b></p>"));
		assertTrue(html, html.contains("<p>&#8226;&nbsp;voce</p>"));
	}

	@Test
	public void markupInTheTextIsShownNotInterpreted() throws IOException {
		File file = zip("evil.docx", "word/document.xml",
				"<w:document xmlns:w=\"w\"><w:body><w:p><w:r><w:t>&lt;img src=\"http://example.org/x\"&gt;</w:t></w:r></w:p></w:body></w:document>");
		String html = OfficeReader.readDocumentHtml(file);
		assertFalse(html, html.contains("<img"));
		assertTrue(html, html.contains("&lt;img"));
	}

	@Test
	public void externalEntitiesAreNotResolved() throws IOException {
		File secret = tmp.newFile("secret.txt");
		Files.write(secret.toPath(), "TOP-SECRET-CONTENT".getBytes(StandardCharsets.UTF_8));
		File file = zip("xxe.docx", "word/document.xml", "<?xml version=\"1.0\"?><!DOCTYPE d [<!ENTITY x SYSTEM \"" + secret.toURI() + "\">]>"
				+ "<w:document xmlns:w=\"w\"><w:body><w:p><w:r><w:t>&x;</w:t></w:r></w:p></w:body></w:document>");
		try {
			assertFalse(OfficeReader.readDocumentHtml(file).contains("TOP-SECRET-CONTENT"));
		} catch (IOException refused) {
			// refusing the document is as good
		}
	}

	@Test
	public void anEntryThatUnpacksTooLargeIsRefused() throws IOException {
		StringBuilder big = new StringBuilder("<w:document xmlns:w=\"w\"><w:body>");
		for (int i = 0; i < 5000; i++) {
			big.append("<w:p><w:r><w:t>aaaaaaaaaaaaaaaaaaaa</w:t></w:r></w:p>");
		}
		File file = zip("bomb.docx", "word/document.xml", big.append("</w:body></w:document>").toString());
		OfficeReader.maxEntryBytes = 10000;
		try {
			OfficeReader.readDocumentHtml(file);
			fail();
		} catch (IOException expected) {
			// capped
		}
	}

	/** The reason is told in the words of who opens the document, not with the error of a zip */
	@Test
	public void aFileThatIsNotADocumentSaysWhy() throws IOException {
		byte[] withPassword = { (byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, 0, 0, 0 };
		Object[][] cases = { { "hello".getBytes(StandardCharsets.UTF_8), "office.damaged" }, { new byte[0], "office.damaged" },
				{ withPassword, "office.protected" } };
		for (Object[] one : cases) {
			File file = tmp.newFile();
			Files.write(file.toPath(), (byte[]) one[0]);
			for (boolean sheet : new boolean[] { true, false }) {
				try {
					if (sheet) {
						OfficeReader.readSpreadsheet(file);
					} else {
						OfficeReader.readDocumentHtml(file);
					}
					fail();
				} catch (IOException expected) {
					assertEquals(various.common.light.i18n.I18n.t((String) one[1]), expected.getMessage());
				}
			}
			assertTrue("not kept open", file.delete());
		}
	}

	@Test
	public void columnNames() {
		assertEquals("A", OfficePanel.columnName(0));
		assertEquals("Z", OfficePanel.columnName(25));
		assertEquals("AA", OfficePanel.columnName(26));
		assertEquals(27, OfficeReader.columnOf("AB12"));
	}

	private File csv(String name, byte[] content) throws IOException {
		File file = tmp.newFile(name);
		Files.write(file.toPath(), content);
		return file;
	}

	@Test
	public void anUntouchedCsvIsWrittenBackIdentical() throws IOException {
		byte[] original = "a;b;c\nuno;\"due;tre\";\nragged\n".getBytes(StandardCharsets.UTF_8);
		File file = csv("t.csv", original);
		CsvTable.load(file).save(file);
		assertArrayEquals(original, Files.readAllBytes(file.toPath()));
	}

	@Test
	public void bomAndWindowsLineEndingsStay() throws IOException {
		byte[] original = "﻿a,b\r\nc,d\r\n".getBytes(StandardCharsets.UTF_8);
		File file = csv("t.csv", original);
		CsvTable.load(file).save(file);
		assertArrayEquals(original, Files.readAllBytes(file.toPath()));
	}

	/** What Excel saves as "Unicode text": it was shown as single characters with empty ones between them */
	@Test
	public void aUtf16TableIsReadAndStaysUtf16() throws IOException {
		byte[] original = "\uFEFFcitt\u00E0\tx\r\n1\t2\r\n".getBytes(StandardCharsets.UTF_16LE);
		File file = csv("t.tsv", original);
		CsvTable table = CsvTable.load(file);
		assertEquals("citt\u00E0", table.getValueAt(0, 0));
		assertEquals("2", table.getValueAt(1, 1));
		table.save(file);
		assertArrayEquals(original, Files.readAllBytes(file.toPath()));
	}

	@Test
	public void anAnsiFileStaysAnsi() throws IOException {
		byte[] original = "città,perché\r\n".getBytes(Charset.forName("windows-1252"));
		File file = csv("t.csv", original);
		CsvTable table = CsvTable.load(file);
		assertEquals("città", table.getValueAt(0, 0));
		table.save(file);
		assertArrayEquals(original, Files.readAllBytes(file.toPath()));
	}

	@Test
	public void whatTheOldEncodingCannotHoldSwitchesToUtf8() throws IOException {
		File file = csv("t.csv", "città,x\r\n".getBytes(Charset.forName("windows-1252")));
		CsvTable table = CsvTable.load(file);
		table.setValueAt("漢字", 0, 1);
		table.save(file);
		assertEquals("città,漢字\r\n", new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
	}

	@Test
	public void rowsAndColumns() throws IOException {
		File file = csv("t.tsv", "a\tb\nc\td\n".getBytes(StandardCharsets.UTF_8));
		CsvTable table = CsvTable.load(file);
		assertFalse(table.isModified());
		table.insertColumn(1);
		table.insertRow(2);
		assertTrue(table.isModified());
		table.setValueAt("new", 2, 0);
		table.save(file);
		assertFalse(table.isModified());
		assertEquals("a\t\tb\nc\t\td\nnew\t\t\n", new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
		table.deleteRows(new int[] { 0, 2 });
		table.deleteColumns(new int[] { 1, 2 });
		table.save(file);
		assertEquals("c\n", new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
	}

	@Test
	public void theImplementorTakesOnlyItsFiles() throws IOException {
		OfficeViewer.Implementor implementor = new OfficeViewer.Implementor();
		assertTrue(implementor.canOpen(tmp.newFile("a.DOCX")));
		assertFalse(implementor.canOpen(tmp.newFile("a.txt")));
		assertFalse(implementor.canOpen(new File(tmp.getRoot(), "missing.csv")));
	}

	/** The dark themes turned the white page dark and left the dark text on it */
	@Test
	public void documentsAndMainButtonsAreReadableInEveryTheme() throws Exception {
		javax.swing.LookAndFeel before = javax.swing.UIManager.getLookAndFeel();
		try {
			javax.swing.SwingUtilities.invokeAndWait(() -> {
				try {
					OfficePanel.Desk desk = null;
					for (javax.swing.LookAndFeel laf : new javax.swing.LookAndFeel[] {new gui.commons.guistyle.laf.ScreepTDarkLaf(),
							new gui.commons.guistyle.laf.ScreepTLightLaf(), new gui.commons.guistyle.laf.ScreepTNeonLaf()}) {
						javax.swing.UIManager.setLookAndFeel(laf);
						for (String key : new String[] {"Button.default.background", "Button.default.focusedBackground", "Button.default.startBackground"}) {
							java.awt.Color behind = javax.swing.UIManager.getColor(key);
							assertTrue(laf.getName() + " " + key, behind == null || gui.commons.frameutils.frame.arch.ToolStyle
									.contrast(javax.swing.UIManager.getColor("Button.default.foreground"), behind) >= 4);
						}
						desk = new OfficePanel.Desk("<html><body><h1>Title</h1><p>text</p></body></html>");
						javax.swing.text.html.StyleSheet css = ((javax.swing.text.html.HTMLDocument) desk.page.getDocument()).getStyleSheet();
						for (String tag : new String[] {"body", "h1", "h2", "h3"}) {
							java.awt.Color ink = css.getForeground(css.getRule(tag));
							double contrast = gui.commons.frameutils.frame.arch.ToolStyle.contrast(ink, desk.page.getBackground());
							assertTrue(laf.getName() + " " + tag + " " + contrast, contrast >= 4.5);
						}
					}
				} catch (javax.swing.UnsupportedLookAndFeelException e) {
					throw new IllegalStateException(e);
				}
			});
		} finally {
			javax.swing.UIManager.setLookAndFeel(before);
		}
	}
}
