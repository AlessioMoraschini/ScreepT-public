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

import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * Translation of the whole interface with plain Java, no dependencies.
 * <p>
 * The code asks for a text by its ID: {@code I18n.t("app.about_screept")}. The texts live in the resources, one file per
 * language {@code /i18n/<code>.properties} (UTF-8, {@code id=text}, {@code \n} is a new line, lines that start with # are
 * comments) and every language uses the same ids: {@code en.properties} is the English one, the default of the application,
 * and the master for the other packs. Only English and the language in use are kept in memory (a few hundred KB).
 * A text missing from a pack is shown in English; an unknown id is shown as it is.
 * <p>
 * Swing components that still use a plain English text (not yet migrated to ids) are translated anyway by a global listener
 * ({@link ComponentTranslator}): the English text is matched to its id through {@code en.properties} ({@link TextTranslator}).
 * Switching language translates again the windows that are already open.
 * <p>
 * RULE: every new or changed user text needs its id in EVERY pack in {@code /i18n}.
 */
public final class I18n {

	/** A language of the application: ISO code and its name written in that language */
	public static final class Language {
		public final String code;
		public final String nativeName;

		Language(String code, String nativeName) {
			this.code = code;
			this.nativeName = nativeName;
		}

		@Override
		public String toString() {
			return nativeName;
		}
	}

	public static final List<Language> LANGUAGES = Collections.unmodifiableList(Arrays.asList(
			new Language("en", "English"),
			new Language("it", "Italiano"),
			new Language("es", "Espa\u00f1ol"),
			new Language("fr", "Fran\u00e7ais"),
			new Language("de", "Deutsch"),
			new Language("pt", "Portugu\u00eas"),
			new Language("zh", "\u4e2d\u6587 (\u7b80\u4f53)")));

	private static volatile String current = "en";
	/** id -> text of the current language */
	private static volatile Map<String, String> byId = Collections.emptyMap();
	/** id -> English text (master), read at first use */
	private static volatile Map<String, String> english;
	/** English texts not asked by id -> current language */
	private static volatile TextTranslator translator = TextTranslator.NONE;
	/** Text given by {@link #t} (the very same String object) -> its English text, to translate it again when the language changes. Texts of every language already used stay here (small) */
	private static final Map<String, String> SOURCES = Collections.synchronizedMap(new IdentityHashMap<String, String>());

	private I18n() {
	}

	/** "it_IT", "IT", "it-it" -> "it"; anything not supported -> "en" */
	public static String normalize(String code) {
		if (code == null) {
			return "en";
		}
		String c = code.trim().toLowerCase(Locale.ROOT);
		int cut = 0;
		while (cut < c.length() && Character.isLetter(c.charAt(cut))) {
			cut++;
		}
		c = c.substring(0, cut);
		for (Language language : LANGUAGES) {
			if (language.code.equals(c)) {
				return c;
			}
		}
		return "en";
	}

	public static String getLanguage() {
		return current;
	}

	public static Language getLanguageInfo(String code) {
		String c = normalize(code);
		for (Language language : LANGUAGES) {
			if (language.code.equals(c)) {
				return language;
			}
		}
		return LANGUAGES.get(0);
	}

	/** Changes the language of the application, translating also the windows that are already open */
	public static synchronized void setLanguage(String code) {
		String language = normalize(code);
		Map<String, String> en = englishPack();
		Map<String, String> pack = "en".equals(language) ? en : PackReader.load(language);
		byId = pack;
		for (Map.Entry<String, String> entry : pack.entrySet()) {
			String master = en.get(entry.getKey());
			if (master != null && !isOfASection(entry.getKey())) {
				SOURCES.put(entry.getValue(), master);
			}
		}
		translator = "en".equals(language) ? TextTranslator.NONE : new TextTranslator(en, pack);
		current = language; // last: who sees the new language and redraws must find its texts
		ComponentTranslator.translateOptionPaneTexts();
		ComponentTranslator.install();
		if (SwingUtilities.isEventDispatchThread()) {
			ComponentTranslator.retranslateOpenWindows();
		} else {
			SwingUtilities.invokeLater(ComponentTranslator::retranslateOpenWindows);
		}
	}

	/** Text of the id in the current language; English if the pack has no such id; the id itself if nobody knows it */
	public static String t(String id) {
		String found = byId.get(id);
		if (found == null) {
			found = englishPack().get(id);
		}
		return found != null ? found : id;
	}

	/**
	 * The texts of the component are data of the user (names of files, cells of a table, words of a note): they are shown as they are, or
	 * a file "Notes" would become "Note" in Italian. On a table, tree, list or combo box it is for its
	 * cells (the header stays translated), on a tabbed pane for its titles.
	 */
	public static <T extends JComponent> T userContent(T component) {
		ComponentTranslator.markContent(component);
		return component;
	}

	/** Text translated in the current language starting from its English text (texts not migrated to ids), or the same text if it is not in the pack */
	public static String tr(String english) {
		return translate(english);
	}

	/** Words like "Time" or "None", right only in the calculator: found by {@link #trIn}, never starting from a text shown elsewhere */
	static boolean isOfASection(String id) {
		return id.startsWith("calc.");
	}

	/**
	 * Like {@link #tr}, but the texts of the section come first: "Time" is an amount in the calculator and an hour elsewhere. The id is the
	 * section and the English text with underscores ("Real value" of "calc" = calc.real_value)
	 */
	public static String trIn(String section, String english) {
		String id = section + '.' + english.toLowerCase(java.util.Locale.ROOT).replace("(%)", "pct").replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
		String found = t(id);
		return found.equals(id) ? tr(english) : found;
	}

	/**
	 * Text of an id with variable parts: {0}, {1}... in the text are replaced by the arguments
	 * (for example {@code fmt("app.file_exists_overwrite", name)}), so the whole sentence can be translated.
	 * Also accepts an English pattern that is not an id yet. An argument is never searched for placeholders.
	 */
	public static String fmt(String idOrEnglish, Object... args) {
		String text = idOrEnglish != null && englishPack().containsKey(idOrEnglish) ? t(idOrEnglish) : translate(idOrEnglish);
		return text == null || args == null ? text : fill(text, args);
	}

	/** {n} -> args[n] in one pass; placeholders without an argument stay */
	static String fill(String text, Object[] args) {
		StringBuilder out = new StringBuilder(text.length() + 32);
		int i = 0;
		while (i < text.length()) {
			char c = text.charAt(i);
			int close = c == '{' ? text.indexOf('}', i) : -1;
			if (close > i + 1 && close - i <= 3) {
				String number = text.substring(i + 1, close);
				if (isDigits(number) && Integer.parseInt(number) < args.length) {
					out.append(String.valueOf(args[Integer.parseInt(number)]));
					i = close + 1;
					continue;
				}
			}
			out.append(c);
			i++;
		}
		return out.toString();
	}

	private static boolean isDigits(String s) {
		for (int i = 0; i < s.length(); i++) {
			if (!Character.isDigit(s.charAt(i))) {
				return false;
			}
		}
		return true;
	}

	/** false in English: nothing to translate */
	static boolean isTranslating() {
		return !translator.isEmpty();
	}

	static String translate(String text) {
		return translator.translate(text);
	}

	/** English text of a text given by {@link #t} (in any language), or the text itself */
	static String sourceOf(String shown) {
		if (shown == null) {
			return null;
		}
		String master = SOURCES.get(shown);
		return master != null ? master : shown;
	}

	private static Map<String, String> englishPack() {
		Map<String, String> en = english;
		if (en == null) {
			en = PackReader.load("en");
			english = en;
		}
		return en;
	}
}
