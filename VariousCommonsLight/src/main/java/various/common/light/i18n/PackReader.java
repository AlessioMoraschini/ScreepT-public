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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Reads a language pack: UTF-8, {@code id=text}, lines that start with # are comments, escapes as in .properties */
final class PackReader {

	private PackReader() {
	}

	/** Pack {@code /i18n/<code>.properties} from the class path; empty if missing or unreadable (the texts fall back to English) */
	static Map<String, String> load(String code) {
		try (InputStream in = I18n.class.getResourceAsStream("/i18n/" + code + ".properties")) {
			return in == null ? new HashMap<String, String>() : parse(new InputStreamReader(in, StandardCharsets.UTF_8));
		} catch (IOException e) {
			return new HashMap<String, String>();
		}
	}

	static Map<String, String> parse(Reader source) throws IOException {
		Map<String, String> map = new HashMap<String, String>(1024);
		BufferedReader reader = new BufferedReader(source);
		String line;
		while ((line = reader.readLine()) != null) {
			if (line.isEmpty() || line.charAt(0) == '#') {
				continue;
			}
			int equal = line.indexOf('=');
			if (equal > 0) {
				map.put(line.substring(0, equal).trim(), unescape(line.substring(equal + 1)));
			}
		}
		return map;
	}

	/** \\n new line, \\t tab, \\r, \\\\ backslash, \\ followed by any other char = that char, \\uXXXX */
	static String unescape(String s) {
		if (s.indexOf('\\') < 0) {
			return s;
		}
		StringBuilder out = new StringBuilder(s.length());
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c != '\\' || i + 1 >= s.length()) {
				out.append(c);
				continue;
			}
			char n = s.charAt(++i);
			switch (n) {
			case 'n':
				out.append('\n');
				break;
			case 't':
				out.append('\t');
				break;
			case 'r':
				out.append('\r');
				break;
			case 'u':
				if (i + 4 < s.length() && isHex(s, i + 1, i + 5)) {
					out.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16));
					i += 4;
				} else {
					out.append(n);
				}
				break;
			default:
				out.append(n);
			}
		}
		return out.toString();
	}

	private static boolean isHex(String s, int from, int to) {
		for (int i = from; i < to; i++) {
			if (Character.digit(s.charAt(i), 16) < 0) {
				return false;
			}
		}
		return true;
	}
}
