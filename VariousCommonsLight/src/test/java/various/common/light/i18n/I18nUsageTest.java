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

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.Test;

/**
 * Checks the literal calls {@code I18n.t("id")} / {@code I18n.fmt("id", args...)} of the sources against the English
 * master pack: every id must exist and every {@code fmt} call must pass enough arguments for the placeholders.
 * Placeholder parity between the packs is already covered by {@link I18nPacksTest}.
 */
public class I18nUsageTest {

	private static final Pattern ID_LIKE = Pattern.compile("[a-z0-9_]+(\\.[a-z0-9_]+)+");
	private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d)\\}");
	/** I18n.t("literal") or I18n.fmt("literal" , / ) : non-literal first arguments simply do not match */
	private static final Pattern CALL = Pattern.compile("\\bI18n\\.(t|fmt)\\s*\\(\\s*\"([^\"\\\\\\n]*)\"\\s*([,)])");

	/** Finds the directory that holds both repositories, walking up from the module working dir */
	private static File findRoot() {
		for (File dir = new File("").getAbsoluteFile(); dir != null; dir = dir.getParentFile()) {
			if (new File(dir, "ScreepT-public").isDirectory() && new File(dir, "ScreepT_Repository").isDirectory()) {
				return dir;
			}
		}
		return null;
	}

	/** English master pack: id -> text (same parsing rules as the application) */
	private static Map<String, String> readEnglish() throws IOException {
		Map<String, String> values = new HashMap<String, String>();
		try (InputStream in = I18n.class.getResourceAsStream("/i18n/en.properties")) {
			assertTrue("pack en is missing from the resources", in != null);
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
				String line;
				while ((line = reader.readLine()) != null) {
					int equal = line.indexOf('=');
					if (line.isEmpty() || line.charAt(0) == '#' || equal <= 0) {
						continue;
					}
					values.put(line.substring(0, equal).trim(), line.substring(equal + 1));
				}
			}
		}
		return values;
	}

	private static List<Path> javaSources(File root) throws IOException {
		final List<Path> files = new ArrayList<Path>();
		Files.walkFileTree(root.toPath(), new SimpleFileVisitor<Path>() {
			@Override
			public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
				String name = dir.getFileName() == null ? "" : dir.getFileName().toString();
				return name.equals("target") || name.equals(".git") || name.equals("node_modules")
						? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
				String path = file.toString().replace('\\', '/');
				if (path.endsWith(".java") && path.contains("/src/main/java/")) {
					files.add(file);
				}
				return FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult visitFileFailed(Path file, IOException e) {
				return FileVisitResult.CONTINUE;
			}
		});
		return files;
	}

	/** Index of the closing quote of the literal starting at {@code from}, or -1 if it does not close on the same line */
	private static int skipLiteral(String text, int from, char quote) {
		for (int j = from + 1; j < text.length(); j++) {
			char c = text.charAt(j);
			if (c == '\\') {
				j++;
			} else if (c == quote) {
				return j;
			} else if (c == '\n') {
				return -1;
			}
		}
		return -1;
	}

	/**
	 * Number of top-level arguments of the call whose '(' is at {@code open}, or -1 when unsure
	 * (multi-line call, comments, generics, arrays passed as varargs).
	 */
	private static int countArgs(String text, int open) {
		int depth = 0;
		int commas = 0;
		for (int i = open; i < text.length(); i++) {
			char c = text.charAt(i);
			switch (c) {
			case '\n':
			case '<':
				return -1;
			case '"':
			case '\'':
				i = skipLiteral(text, i, c);
				if (i < 0) {
					return -1;
				}
				break;
			case '/':
				if (i + 1 < text.length() && (text.charAt(i + 1) == '/' || text.charAt(i + 1) == '*')) {
					return -1;
				}
				break;
			case '[':
				if (i + 1 < text.length() && text.charAt(i + 1) == ']') {
					return -1;
				}
				depth++;
				break;
			case '(':
			case '{':
				depth++;
				break;
			case ')':
			case ']':
			case '}':
				depth--;
				if (depth == 0) {
					return commas + 1;
				}
				break;
			case ',':
				if (depth == 1) {
					commas++;
				}
				break;
			default:
				break;
			}
		}
		return -1;
	}

	private static int maxPlaceholder(String text) {
		int max = -1;
		Matcher m = PLACEHOLDER.matcher(text);
		while (m.find()) {
			max = Math.max(max, Integer.parseInt(m.group(1)));
		}
		return max;
	}

	private static int lineOf(String text, int offset) {
		int line = 1;
		for (int i = 0; i < offset; i++) {
			if (text.charAt(i) == '\n') {
				line++;
			}
		}
		return line;
	}

	@Test
	public void everyLiteralIdUsedInTheSourcesExistsAndGetsEnoughArguments() throws Exception {
		File root = findRoot();
		assumeTrue("repositories not found above " + new File("").getAbsolutePath(), root != null);
		Map<String, String> en = readEnglish();

		List<String> problems = new ArrayList<String>();
		int calls = 0;
		for (String repo : new String[] { "ScreepT-public", "ScreepT_Repository" }) {
			for (Path file : javaSources(new File(root, repo))) {
				String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
				Matcher m = CALL.matcher(text);
				while (m.find()) {
					String kind = m.group(1);
					String id = m.group(2);
					// plain English texts (spaces, uppercase) are accepted by the API: not ids
					if (!ID_LIKE.matcher(id).matches()) {
						continue;
					}
					// t() takes exactly one argument; anything else is not a plain id lookup
					if (kind.equals("t") && !m.group(3).equals(")")) {
						continue;
					}
					calls++;
					String where = root.toPath().relativize(file) + ":" + lineOf(text, m.start());
					String value = en.get(id);
					if (value == null) {
						problems.add(where + " id not in en.properties: " + id);
						continue;
					}
					if (!kind.equals("fmt")) {
						continue;
					}
					int total = countArgs(text, text.indexOf('(', m.start(1)));
					int needed = maxPlaceholder(value) + 1;
					if (total >= 1 && total - 1 < needed) {
						problems.add(where + " fmt(" + id + ") passes " + (total - 1) + " argument(s), the text needs "
								+ needed + ": " + value);
					}
				}
			}
		}
		assertTrue("no literal I18n.t/fmt call found: scan or regex is broken", calls > 0);
		assertTrue(problems.size() + " i18n usage problem(s):\n" + String.join("\n", problems), problems.isEmpty());
	}

	/** The calculator does not know I18n: its texts go through tr("English") and are looked for by {@link I18n#trIn} */
	@Test
	public void theTextsOfTheCalculatorAreTranslated() throws Exception {
		File root = findRoot();
		org.junit.Assume.assumeTrue(root != null);
		Pattern call = Pattern.compile("[^a-zA-Z.]tr\\(\"([^\"]+)\"\\)");
		List<String> missing = new ArrayList<String>();
		int found = 0;
		try {
			I18n.setLanguage("it");
			for (Path file : javaSources(new File(root, "ScreepT-public/UltimateCalculator"))) {
				Matcher m = call.matcher(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
				while (m.find()) {
					found++;
					String english = m.group(1);
					String shown = I18n.trIn("calc", english);
					// the second time it is the label itself that is translated: the text must stay
					if (shown.equals(english) || !shown.equals(I18n.tr(I18n.sourceOf(shown)))) {
						missing.add(file.getFileName() + ": " + english);
					}
				}
			}
			assertTrue("texts found: " + found, found > 40);
			assertTrue(missing.toString(), missing.isEmpty());
			assertTrue("only in the calculator", "Tempo".equals(I18n.trIn("calc", "Time")) && !"Tempo".equals(I18n.tr("Time")));
		} finally {
			I18n.setLanguage("en");
		}
	}
}
