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
package various.common.light.om;

import java.util.ArrayList;
import java.util.List;

/**
 * A list written in one line with a separator that its values may contain too (a comma is legal in the name of a file).
 * Only such a value goes between double quotes, with its own ones doubled: every other line stays as it always was, and the old ones are read
 * as before.
 */
public final class QuotedList {

	private static final char QUOTE = '"';

	private QuotedList() {
	}

	public static String join(Iterable<String> values, String separator) {
		StringBuilder line = new StringBuilder();
		boolean first = true;
		for (String value : values) {
			if (!first) {
				line.append(separator);
			}
			first = false;
			line.append(needsQuotes(value, separator) ? quoted(value) : value);
		}
		return line.toString();
	}

	/** All the values, the empty ones too; what is not between quotes written by {@link #join} is taken as it is */
	public static List<String> split(String line, String separator) {
		List<String> values = new ArrayList<>();
		int from = 0;
		while (true) {
			int end = endOfQuotes(line, from, separator);
			if (end > 0) {
				values.add(unquoted(line.substring(from, end)));
			} else {
				end = line.indexOf(separator, from);
				if (end < 0) {
					values.add(line.substring(from));
					return values;
				}
				values.add(line.substring(from, end));
			}
			if (end == line.length()) {
				return values;
			}
			from = end + separator.length();
		}
	}

	private static boolean needsQuotes(String value, String separator) {
		return value != null && value.contains(separator);
	}

	private static String quoted(String value) {
		return QUOTE + value.replace("\"", "\"\"") + QUOTE;
	}

	private static String unquoted(String text) {
		return text.substring(1, text.length() - 1).replace("\"\"", "\"");
	}

	/** Where the quoted value that begins here ends; -1 if it is not one of ours (an old line can have quotes of its own) */
	private static int endOfQuotes(String line, int from, String separator) {
		if (from >= line.length() || line.charAt(from) != QUOTE) {
			return -1;
		}
		for (int i = from + 1; i < line.length(); i++) {
			if (line.charAt(i) != QUOTE) {
				continue;
			}
			if (i + 1 < line.length() && line.charAt(i + 1) == QUOTE) {
				i++; // a quote of the value
				continue;
			}
			int end = i + 1;
			boolean closed = end == line.length() || line.startsWith(separator, end);
			return closed && needsQuotes(unquoted(line.substring(from, end)), separator) ? end : -1;
		}
		return -1;
	}
}
