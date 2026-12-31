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

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Translates English texts that are not asked by id (plain Swing texts, old messages) into one language, matching them
 * to the English master through the ids. Immutable: a new one is built at every change of language.
 * <p>
 * Besides the exact text it understands: different capitals, a trailing {@code : ... … * (*)}, {@code [Ctrl + S] text},
 * {@code <html>text</html>}, keys with {0}, {1}... (any value in their place), {@code prefix.*} ids (fixed start followed
 * by something dynamic), HTML with several texts between the tags, and messages made of several lines or sentences.
 */
final class TextTranslator {

	static final TextTranslator NONE = new TextTranslator(Collections.<String, String>emptyMap(), Collections.<String, String>emptyMap());

	private static final String LOWER = "#lc#";
	private static final String[] SUFFIXES = {":", "...", "…", " *", " (*)"};
	/** " of ", " at ", " lines": too little to say which text it is */
	private static final int FEW_LETTERS = 5;
	private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d)\\}");
	private static final Pattern SHORTCUT = Pattern.compile("^(\\[[^\\]]{1,40}\\]\\s*)(.+)$", Pattern.DOTALL);
	private static final Pattern SENTENCES = Pattern.compile("(?<=[.!?])\\s+");
	private static final Pattern LEADING_SEPARATOR = Pattern.compile("^([\\s\\-–:·]+)(.+)$", Pattern.DOTALL);

	/** A pack key with {0}, {1}...: "Replace every {0} spaces with a tab" matches any number */
	private static final class Template {
		/** Fixed text before the first and after the last placeholder: most texts are excluded by these, without the regex */
		final String head;
		final String tail;
		final String regex;
		final String translation;
		final int[] numbers;
		final int keyLength;
		/** "{0} of {1}" is for "3 of 12", its last value is a number: with any value it would also translate the middle of a sentence, or of the name of a file */
		final boolean onlyNumbers;
		private volatile Pattern pattern;

		Template(String head, String tail, String regex, String translation, int[] numbers, int keyLength, boolean onlyNumbers) {
			this.head = head;
			this.tail = tail;
			this.regex = regex;
			this.translation = translation;
			this.numbers = numbers;
			this.keyLength = keyLength;
			this.onlyNumbers = onlyNumbers;
		}

		/** The match of the whole text, null when it does not match */
		Matcher match(String text) {
			if (text.length() <= head.length() + tail.length() || !text.startsWith(head) || !text.endsWith(tail)) {
				return null;
			}
			Pattern compiled = pattern;
			if (compiled == null) {
				compiled = Pattern.compile(regex, Pattern.DOTALL);
				pattern = compiled;
			}
			Matcher matcher = compiled.matcher(text);
			return matcher.matches() && (!onlyNumbers || Character.isDigit(matcher.group(matcher.groupCount()).charAt(0))) ? matcher : null;
		}
	}

	/** English text (and LOWER + lower case English text) -> translation */
	private final Map<String, String> table = new HashMap<String, String>();
	/** English fixed start -> translated start, longest first */
	private final List<String[]> prefixes = new ArrayList<String[]>();
	/** longest key first */
	private final List<Template> templates = new ArrayList<Template>();

	/** @param english id -> English text (master); @param pack id -> text of the language (ids missing here stay in English) */
	TextTranslator(Map<String, String> english, Map<String, String> pack) {
		for (Map.Entry<String, String> entry : english.entrySet()) {
			String translation = pack.get(entry.getKey());
			if (translation == null) {
				continue;
			}
			if (I18n.isOfASection(entry.getKey())) {
				continue;
			}
			String source = entry.getValue();
			if (entry.getKey().startsWith("prefix.")) {
				prefixes.add(new String[] {source, translation});
				continue;
			}
			table.put(source, translation);
			table.put(LOWER + source.toLowerCase(Locale.ROOT), translation);
			// "File: " is looked for without the spaces around it, that are put back afterwards
			String trimmed = source.trim();
			if (trimmed.length() != source.length() && !trimmed.isEmpty()) {
				table.putIfAbsent(trimmed, translation.trim());
				table.putIfAbsent(LOWER + trimmed.toLowerCase(Locale.ROOT), translation.trim());
				source = trimmed;
				translation = translation.trim();
			}
			Template template = templateOf(source, translation);
			if (template != null) {
				templates.add(template);
			}
		}
		prefixes.sort((a, b) -> b[0].length() - a[0].length());
		templates.sort((a, b) -> b.keyLength - a.keyLength);
	}

	/** null when the key has no {n} or nothing but {n} (that would match every text, the argument being the whole text again) */
	private static Template templateOf(String key, String translation) {
		Matcher m = PLACEHOLDER.matcher(key);
		StringBuilder regex = new StringBuilder("^");
		List<Integer> numbers = new ArrayList<Integer>();
		int last = 0;
		int literal = 0;
		String head = null;
		while (m.find()) {
			literal += m.start() - last;
			if (head == null) {
				head = key.substring(0, m.start());
			}
			regex.append(Pattern.quote(key.substring(last, m.start()))).append("(.+?)");
			numbers.add(Integer.parseInt(m.group(1)));
			last = m.end();
		}
		literal += key.length() - last;
		if (numbers.isEmpty() || literal == 0) {
			return null;
		}
		regex.append(Pattern.quote(key.substring(last))).append('$');
		int[] order = new int[numbers.size()];
		for (int i = 0; i < order.length; i++) {
			order[i] = numbers.get(i);
		}
		long letters = PLACEHOLDER.matcher(key).replaceAll("").chars().filter(Character::isLetter).count();
		return new Template(head, key.substring(last), regex.toString(), translation, order, key.length(), head.isEmpty() && letters > 0 && letters <= (order.length == 1 ? FEW_LETTERS + 2 : FEW_LETTERS));
	}

	boolean isEmpty() {
		return table.isEmpty() && prefixes.isEmpty();
	}

	/** The text in the language, keeping the spaces around it; the same text if nothing matches */
	String translate(String text) {
		if (text == null || text.isEmpty() || isEmpty()) {
			return text;
		}
		int a = 0;
		int b = text.length();
		while (a < b && Character.isWhitespace(text.charAt(a))) {
			a++;
		}
		while (b > a && Character.isWhitespace(text.charAt(b - 1))) {
			b--;
		}
		if (a >= b) {
			return text;
		}
		String core = text.substring(a, b);
		String found = lookup(core);
		if (found == null) {
			found = translateHtmlWrapped(core);
		}
		if (found == null) {
			found = translateTemplate(core);
		}
		if (found == null && core.indexOf('<') >= 0 && core.indexOf('>') > core.indexOf('<')) {
			found = translateMarkup(core);
		}
		if (found == null) {
			found = translatePrefix(core);
		}
		if (found == null) {
			found = translatePieces(core);
		}
		return found == null ? text : text.substring(0, a) + found + text.substring(b);
	}

	/** {@code <html><body style=...>text</body></html>}: the text is looked up whole, before a short template such as "{0} at {1}" takes it */
	private static final Pattern HTML_BODY = Pattern.compile("(?is)(<html>\\s*<body[^>]*>)(.*)(</body>\\s*</html>)");

	/** {@code <html>text</html>} with the same text in the pack */
	private String translateHtmlWrapped(String core) {
		if (!core.regionMatches(true, 0, "<html>", 0, 6)) {
			return null;
		}
		Matcher body = HTML_BODY.matcher(core);
		if (body.matches()) {
			String found = lookupPlain(body.group(2).trim());
			return found == null ? null : body.group(1) + found + body.group(3);
		}
		String inner = core.substring(6);
		String closing = "";
		if (inner.toLowerCase(Locale.ROOT).endsWith("</html>")) {
			closing = inner.substring(inner.length() - 7);
			inner = inner.substring(0, inner.length() - 7);
		}
		String found = lookupPlain(inner.trim());
		return found == null ? null : core.substring(0, 6) + found + closing;
	}

	/** Without tags inside it is one text only, that may have variable parts */
	private String lookupPlain(String text) {
		String found = lookup(text);
		return found == null && text.indexOf('<') < 0 ? translateTemplate(text) : found;
	}

	/** The variable parts are kept (and translated, if they are texts of the pack) */
	private String translateTemplate(String core) {
		for (Template template : templates) {
			Matcher m = template.match(core);
			if (m != null) {
				String result = template.translation;
				for (int i = 0; i < template.numbers.length; i++) {
					result = result.replace("{" + template.numbers[i] + "}", translate(m.group(i + 1)));
				}
				return result;
			}
		}
		return null;
	}

	private String translatePrefix(String core) {
		for (String[] prefix : prefixes) {
			if (core.length() > prefix[0].length() && core.startsWith(prefix[0])) {
				return prefix[1] + core.substring(prefix[0].length());
			}
		}
		return null;
	}

	/** Messages made of several lines or sentences: every line / sentence found in the pack is translated, the rest stays */
	private String translatePieces(String core) {
		String[] pieces = core.indexOf('\n') >= 0 ? core.split("(?<=\n)") : SENTENCES.split(core);
		if (pieces.length < 2) {
			return null;
		}
		StringBuilder out = new StringBuilder(core.length() + 16);
		boolean changed = false;
		int position = 0;
		for (String piece : pieces) {
			int start = core.indexOf(piece, position);
			out.append(core, position, start);
			changed |= appendTranslated(out, piece, false);
			position = start + piece.length();
		}
		out.append(core.substring(position));
		return changed ? out.toString() : null;
	}

	/** HTML texts (tooltips, messages): every piece of text between the tags is translated on its own */
	private String translateMarkup(String html) {
		StringBuilder out = new StringBuilder(html.length() + 16);
		boolean changed = false;
		int i = 0;
		while (i < html.length()) {
			int open = html.indexOf('<', i);
			int close = open < 0 ? -1 : html.indexOf('>', open);
			if (close < 0) {
				changed |= appendTranslated(out, html.substring(i), true);
				break;
			}
			changed |= appendTranslated(out, html.substring(i, open), true);
			out.append(html, open, close + 1);
			i = close + 1;
		}
		return changed ? out.toString() : null;
	}

	/** Appends the piece translated (spaces around it kept) or as it is; true if translated */
	private boolean appendTranslated(StringBuilder out, String piece, boolean allowLeadingSeparator) {
		String core = piece.trim();
		String found = core.isEmpty() ? null : lookup(core);
		if (found == null && allowLeadingSeparator && !core.isEmpty()) {
			// " - Uppercase text" after a bold tag: the text is looked up without the separator
			Matcher lead = LEADING_SEPARATOR.matcher(core);
			if (lead.matches()) {
				String rest = lookup(lead.group(2).trim());
				found = rest == null ? null : lead.group(1) + rest;
			}
		}
		if (found == null) {
			out.append(piece);
			return false;
		}
		int start = piece.indexOf(core);
		out.append(piece, 0, start).append(found).append(piece.substring(start + core.length()));
		return true;
	}

	private String lookup(String core) {
		String found = table.get(core);
		if (found != null) {
			return found;
		}
		Matcher shortcut = SHORTCUT.matcher(core);
		if (shortcut.matches()) {
			// "[Ctrl + S] Save current file": the key is the description, the shortcut stays as it is
			String description = lookupPlain(shortcut.group(2).trim());
			if (description != null) {
				return shortcut.group(1) + description;
			}
		}
		found = table.get(LOWER + core.toLowerCase(Locale.ROOT));
		if (found != null) {
			return found;
		}
		for (String suffix : SUFFIXES) {
			if (core.endsWith(suffix) && core.length() > suffix.length()) {
				String base = table.get(core.substring(0, core.length() - suffix.length()).trim());
				if (base != null) {
					return base + suffix;
				}
			}
		}
		return null;
	}
}
