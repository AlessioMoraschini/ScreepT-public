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
package plugin.external.root.speech;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How a text is pronounced, asked to eSpeak NG. It is run as a separate program and never linked: it is GPL 3. It drops the
 * punctuation, that the voices need for the pauses and the tone: every clause goes in as a paragraph and gets its own back.
 */
final class Phonemes {

	/** Sounds that some voices (not all) want as one symbol, given to sherpa-onnx as a character of the private area */
	static final List<String> CLUSTERS = Arrays.asList("a\u026a", "a\u028a", "\u0254\u026a", "e\u026a", "o\u028a");

	private static final Pattern CLAUSE = Pattern.compile("(.+?)([.!?;:,\u2026]+(?=[\\s\"'\u00bb\u201d\u2019)\\]]|$)|$)");

	private Phonemes() {
	}

	static String symbolOf(int cluster) {
		return String.valueOf((char) (0xe001 + cluster));
	}

	/** The clauses and the sign that ends each of them */
	static List<String[]> clauses(String text) {
		List<String[]> result = new ArrayList<String[]>();
		Matcher matcher = CLAUSE.matcher(text.replaceAll("\\s+", " ").trim());
		while (matcher.find()) {
			String words = matcher.group(1).trim();
			if (words.codePoints().anyMatch(Character::isLetterOrDigit)) {
				String sign = matcher.group(2);
				result.add(new String[] { words, sign.isEmpty() || sign.charAt(0) == '\u2026' ? "." : sign.substring(0, 1) });
			}
		}
		return result;
	}

	/** One list of symbols for each sentence, empty when there is nothing to say */
	static int[][] of(String text, String voice, File program, String symbols) throws IOException {
		List<String[]> clauses = clauses(text);
		if (clauses.isEmpty()) {
			return new int[0][];
		}
		StringBuilder input = new StringBuilder();
		for (String[] clause : clauses) {
			input.append(clause[0]).append(" .\n\n");
		}
		List<String> spoken = run(program, voice, input.toString());
		List<int[]> result = new ArrayList<int[]>();
		StringBuilder sentence = new StringBuilder();
		boolean aligned = spoken.size() == clauses.size();
		for (int i = 0; i < spoken.size(); i++) {
			// it may cut a very long clause in more lines: then no sign can be trusted, a comma is the safest pause
			String sign = aligned ? clauses.get(i)[1] : i == spoken.size() - 1 ? clauses.get(clauses.size() - 1)[1] : ",";
			sentence.append(spoken.get(i)).append(sign).append(' ');
			if (".!?".contains(sign)) {
				result.add(encode(sentence.toString(), symbols));
				sentence.setLength(0);
			}
		}
		if (sentence.length() > 0) {
			result.add(encode(sentence.toString(), symbols));
		}
		return result.toArray(new int[0][]);
	}

	/** @param symbols the characters the voice knows: the others are left out */
	static int[] encode(String phonemes, String symbols) {
		String text = Normalizer.normalize(phonemes.trim(), Normalizer.Form.NFD);
		for (int i = 0; i < CLUSTERS.size(); i++) {
			if (symbols.contains(symbolOf(i))) {
				text = text.replace(CLUSTERS.get(i), symbolOf(i));
			}
		}
		return text.codePoints().filter(c -> symbols.indexOf(c) >= 0).toArray();
	}

	private static List<String> run(File program, String voice, String text) throws IOException {
		List<String> command = new ArrayList<String>(Arrays.asList(program.getPath(), "-q", "-b", "1", "--ipa", "--stdin", "-v", voice));
		if (new File(program.getParentFile(), "espeak-ng-data").isDirectory()) {
			command.add("--path=" + program.getParent());
		}
		Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
		// all of it before reading: the program answers only at the end of the text, that is short
		try (OutputStream out = process.getOutputStream()) {
			out.write(text.getBytes(StandardCharsets.UTF_8));
		}
		List<String> lines = new ArrayList<String>();
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
			String line;
			while ((line = reader.readLine()) != null) {
				// "(en)" marks the words read with the rules of another language
				line = line.replaceAll("\\([a-z-]+\\)", "").trim();
				if (!line.isEmpty()) {
					lines.add(line);
				}
			}
		}
		try {
			if (process.waitFor() != 0) {
				throw new IOException("eSpeak NG: " + (lines.isEmpty() ? "error " + process.exitValue() : lines.get(0)));
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException(e);
		}
		return lines;
	}
}
