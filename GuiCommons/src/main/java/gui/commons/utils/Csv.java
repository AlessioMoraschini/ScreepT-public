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
package gui.commons.utils;

import java.util.ArrayList;
import java.util.List;

/** Reading and writing of delimiter separated text (RFC 4180 quoting) */
public final class Csv {

	private Csv() {
	}

	/** The separator of a csv or tsv text, guessed from its first line: tab, semicolon or comma */
	public static char guessSeparator(String text) {
		int commas = 0, semicolons = 0, tabs = 0;
		boolean quoted = false;
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c == '"') {
				quoted = !quoted;
			} else if (!quoted && (c == '\n' || c == '\r')) {
				break;
			} else if (!quoted) {
				commas += c == ',' ? 1 : 0;
				semicolons += c == ';' ? 1 : 0;
				tabs += c == '\t' ? 1 : 0;
			}
		}
		if (tabs > 0 && tabs >= commas && tabs >= semicolons) {
			return '\t';
		}
		return semicolons > commas ? ';' : ',';
	}

	public static List<List<String>> parse(String text, char separator) {
		List<List<String>> rows = new ArrayList<List<String>>();
		List<String> row = new ArrayList<String>();
		StringBuilder cell = new StringBuilder();
		boolean quoted = false;
		int length = text.length();
		for (int i = 0; i < length; i++) {
			char c = text.charAt(i);
			if (quoted) {
				if (c != '"') {
					cell.append(c);
				} else if (i + 1 < length && text.charAt(i + 1) == '"') {
					cell.append('"');
					i++;
				} else {
					quoted = false;
				}
			} else if (c == '"' && cell.length() == 0) {
				quoted = true;
			} else if (c == separator) {
				row.add(cell.toString());
				cell.setLength(0);
			} else if (c == '\n' || c == '\r') {
				if (c == '\r' && i + 1 < length && text.charAt(i + 1) == '\n') {
					i++;
				}
				row.add(cell.toString());
				cell.setLength(0);
				rows.add(row);
				row = new ArrayList<String>();
			} else {
				cell.append(c);
			}
		}
		if (cell.length() > 0 || !row.isEmpty() || quoted) {
			row.add(cell.toString());
			rows.add(row);
		}
		return rows;
	}

	public static String format(List<? extends List<String>> rows, char separator, String lineEnd) {
		StringBuilder out = new StringBuilder();
		for (List<String> row : rows) {
			for (int i = 0; i < row.size(); i++) {
				if (i > 0) {
					out.append(separator);
				}
				String value = row.get(i) == null ? "" : row.get(i);
				if (value.indexOf(separator) >= 0 || value.indexOf('"') >= 0 || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0) {
					out.append('"').append(value.replace("\"", "\"\"")).append('"');
				} else {
					out.append(value);
				}
			}
			out.append(lineEnd);
		}
		return out.toString();
	}
}
