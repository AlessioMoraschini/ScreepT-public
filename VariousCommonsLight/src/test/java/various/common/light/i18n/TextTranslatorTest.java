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
package various.common.light.i18n;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.StringReader;
import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

/** Matching of English texts to their translation, pack parsing and {@link I18n#fill}: pure logic, no resources */
public class TextTranslatorTest {

	private static TextTranslator translator(String... idEnglishTranslation) {
		Map<String, String> en = new HashMap<String, String>();
		Map<String, String> pack = new HashMap<String, String>();
		for (int i = 0; i < idEnglishTranslation.length; i += 3) {
			en.put(idEnglishTranslation[i], idEnglishTranslation[i + 1]);
			if (idEnglishTranslation[i + 2] != null) {
				pack.put(idEnglishTranslation[i], idEnglishTranslation[i + 2]);
			}
		}
		return new TextTranslator(en, pack);
	}

	private static final TextTranslator IT = translator(
			"a.save", "Save", "Salva",
			"a.open", "Open file", "Apri file",
			"a.missing", "Not translated", null,
			"a.done", "Done.", "Fatto.",
			"a.wait", "Please wait!", "Attendere!",
			"a.count", "Found {0} files in {1}", "Trovati {0} file in {1}",
			"a.swap", "{0} before {1}", "{1} dopo {0}",
			"a.colon", "{0}:", "{0} :",
			"a.bare", "{0}", "NEVER",
			"a.bare2", "{0}{1}", "NEVER",
			"prefix.a.delete", "Delete file ", "Elimina file ",
			"prefix.a.delete_all", "Delete file and folder ", "Elimina file e cartella ");

	@Test
	public void noneTranslatesNothing() {
		assertTrue(TextTranslator.NONE.isEmpty());
		assertEquals("Save", TextTranslator.NONE.translate("Save"));
		assertNull(TextTranslator.NONE.translate(null));
	}

	@Test
	public void exactTextKeepsSurroundingSpaces() {
		assertEquals("Salva", IT.translate("Save"));
		assertEquals("  Salva\n", IT.translate("  Save\n"));
		assertEquals("", IT.translate(""));
		assertEquals("   ", IT.translate("   "));
	}

	@Test
	public void unknownAndUntranslatedTextsStayAsTheyAre() {
		String text = "Something else";
		assertSame(text, IT.translate(text));
		assertEquals("Not translated", IT.translate("Not translated"));
	}

	@Test
	public void capitalsAndSuffixesAreTolerated() {
		assertEquals("Apri file", IT.translate("OPEN FILE"));
		assertEquals("Salva:", IT.translate("Save:"));
		assertEquals("Salva...", IT.translate("Save..."));
		assertEquals("Salva\u2026", IT.translate("Save\u2026"));
		assertEquals("Salva *", IT.translate("Save *"));
		assertEquals("Salva (*)", IT.translate("Save (*)"));
		assertEquals(":", IT.translate(":"));
	}

	@Test
	public void shortcutStaysAndDescriptionIsTranslated() {
		assertEquals("[Ctrl + S] Salva", IT.translate("[Ctrl + S] Save"));
		assertEquals("[Ctrl + X] Unknown", IT.translate("[Ctrl + X] Unknown"));
		TextTranslator variable = translator("save_as", "Save as {0}", "Salva come {0}");
		assertEquals("[Ctrl + Shift+S] Salva come .txt", variable.translate("[Ctrl + Shift+S] Save as .txt"));
	}

	@Test
	public void htmlWrappedText() {
		assertEquals("<html>Salva</html>", IT.translate("<html>Save</html>"));
		assertEquals("<HTML>Salva", IT.translate("<HTML>Save"));
		assertEquals("<html><b>Salva</b> - Apri file</html>", IT.translate("<html><b>Save</b> - Open file</html>"));
		assertEquals("<html>Nothing</html>", IT.translate("<html>Nothing</html>"));
		assertEquals("Save <unclosed", IT.translate("Save <unclosed"));
	}

	@Test
	public void templatesKeepTheirArgumentsAndTranslateThem() {
		assertEquals("Trovati 12 file in C:\\tmp", IT.translate("Found 12 files in C:\\tmp"));
		assertEquals("Salva dopo Apri file", IT.translate("Open file before Save"));
		assertEquals("Salva:", IT.translate("Save:")); // the suffix rule wins over the template
		assertEquals("x :", IT.translate("x:"));
	}

	@Test
	public void templateMadeOnlyOfPlaceholdersIsIgnored() {
		// "{0}" would match every text with the whole text as argument: endless recursion
		assertEquals("Anything", IT.translate("Anything"));
		assertEquals("ab", IT.translate("ab"));
	}

	@Test
	public void longestPrefixWins() {
		assertEquals("Elimina file e cartella x.txt", IT.translate("Delete file and folder x.txt"));
		assertEquals("Elimina file x.txt", IT.translate("Delete file x.txt"));
		assertEquals("Delete file", IT.translate("Delete file"));
	}

	@Test
	public void linesAndSentencesAreTranslatedOneByOne() {
		assertEquals("Salva\nother\nApri file", IT.translate("Save\nother\nOpen file"));
		assertEquals("Fatto. Attendere! Unknown.", IT.translate("Done. Please wait! Unknown."));
		assertEquals("Nothing here. Nor here.", IT.translate("Nothing here. Nor here."));
	}

	@Test
	public void packEscapes() throws Exception {
		assertEquals("a\nb\tc\rd\\e f", PackReader.unescape("a\\nb\\tc\\rd\\\\e\\ f"));
		assertEquals("A", PackReader.unescape("\\u0041"));
		assertEquals("u004", PackReader.unescape("\\u004"));
		assertEquals("u-041x", PackReader.unescape("\\u-041x"));
		assertEquals("uZZZZ", PackReader.unescape("\\uZZZZ"));
		assertEquals("end\\", PackReader.unescape("end\\"));
		assertEquals("plain", PackReader.unescape("plain"));
	}

	@Test
	public void aTextOfThePackWithSpacesAroundIsFound() {
		TextTranslator it = translator("a", "Current file: ", "File attuale: ", "b", " {0} files left ", " {0} file rimasti ");
		assertEquals("File attuale: ", it.translate("Current file: "));
		assertEquals("File attuale:", it.translate("Current file:"));
		assertEquals(" 3 file rimasti ", it.translate(" 3 files left "));
	}

	@Test
	public void aTextWithValuesIsTranslatedInHtmlToo() {
		TextTranslator it = translator("out", "Output: {0} px, about {1}", "Risultato: {0} px, circa {1}");
		assertEquals("<html><body style='width:170px'>Risultato: 80 px, circa 7,3 kB</body></html>", it.translate("<html><body style='width:170px'>Output: 80 px, about 7,3 kB</body></html>"));
		assertEquals("<html>Risultato: 80 px, circa 7,3 kB</html>", it.translate("<html>Output: 80 px, about 7,3 kB</html>"));
		assertEquals("<html><b>Output: 80 px</b>, about 7</html>", it.translate("<html><b>Output: 80 px</b>, about 7</html>"));
	}

	/** The name of a file, or a sentence without translation, was changed in the middle: "house di cards.txt" */
	@Test
	public void aTemplateOfAFewLettersIsOnlyForNumbers() {
		TextTranslator it = translator("count", "{0} of {1}", "{0} di {1}", "lines", "{0} lines", "{0} righe", "sent", "Sent to {0}", "Inviato a {0}",
				"matches", "{0} matches", "{0} corrispondenze");
		assertEquals("3 di 12", it.translate("3 of 12"));
		assertEquals("1.250 righe", it.translate("1.250 lines"));
		assertEquals("house of cards.txt", it.translate("house of cards.txt"));
		assertEquals("Checks the boxes of the selected lines", it.translate("Checks the boxes of the selected lines"));
		assertEquals("power lines", it.translate("power lines"));
		assertEquals("12 corrispondenze", it.translate("12 matches"));
		assertEquals("Animate bracket matches", it.translate("Animate bracket matches"));
		assertEquals("Inviato a Mario", it.translate("Sent to Mario"));
	}

	/** A short template ("{0} at {1}") must not take a longer text that only contains its words */
	@Test
	public void textInAnHtmlBodyIsLookedUpWhole() {
		TextTranslator it = translator("when", "{0} at {1}", "{0} alle {1}", "beta", "Beta: use it at your own risk", "Beta: la usi a tuo rischio");
		assertEquals("<html><body style='width:380px'>Beta: la usi a tuo rischio</body></html>",
				it.translate("<html><body style='width:380px'>Beta: use it at your own risk</body></html>"));
		assertEquals("Monday alle 10:00", it.translate("Monday at 10:00"));
	}

	@Test
	public void packLines() throws Exception {
		Map<String, String> map = PackReader.parse(new StringReader("# comment\n\n a.b = x=y\n=novalue\nnoequal\nc=\n"));
		assertEquals(2, map.size());
		assertEquals(" x=y", map.get("a.b"));
		assertEquals("", map.get("c"));
		assertTrue(PackReader.load("xx").isEmpty());
		assertFalse(PackReader.load("en").isEmpty());
	}

	@Test
	public void fillReplacesInOnePass() {
		assertEquals("a {1} b", I18n.fill("a {0} b", new Object[] {"{1}", "NO"}));
		assertEquals("x null y", I18n.fill("x {0} y", new Object[] {null}));
		assertEquals("{1} {} {a} {", I18n.fill("{1} {} {a} {", new Object[] {"z"}));
		assertEquals("10th", I18n.fill("{10}th", new Object[] {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10}));
		assertEquals("ok", I18n.fmt("ok", (Object[]) null));
		assertNull(I18n.fmt(null, "a"));
	}
}
