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
package various.common.light.utility.properties;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.StringReader;
import java.nio.charset.Charset;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.Vector;

/**
 * Properties that keep the comment and blank lines of the file and the order of its keys: {@link #store} writes the
 * file back as it was read, with the current values. Keys added later ({@link #add} or put/setProperty) go at the end,
 * removed keys disappear. The file is read and written with the system charset, keys and values escaped as in
 * {@link Properties} (non ASCII characters as \\uXXXX).
 */
public class CommentedProperties extends Properties {

	private static final long serialVersionUID = 6193614529091226425L;

	private static final String CHARSET = Charset.defaultCharset().name();

	/** One element per line of the file: the comment or blank line, "" for a property line */
	public Vector<String> lineData = new Vector<>(0, 1);

	/** One element per line of the file: the key of a property line, "" for a comment or blank line */
	public Vector<String> keyData = new Vector<>(0, 1);

	@Override
	public synchronized Enumeration<Object> keys() {
		return Collections.enumeration(new TreeSet<Object>(super.keySet()));
	}

	@Override
	public synchronized void load(InputStream inStream) throws IOException {
		BufferedReader reader = new BufferedReader(new InputStreamReader(inStream, CHARSET));
		String line;
		while ((line = reader.readLine()) != null) {
			String trimmed = trimLeading(line);
			if (trimmed.isEmpty() || trimmed.charAt(0) == '#' || trimmed.charAt(0) == '!') {
				addLine(line);
				continue;
			}
			StringBuilder logical = new StringBuilder(line);
			while (endsWithContinuation(logical) && (line = reader.readLine()) != null) {
				logical.append('\n').append(line); // java.util.Properties joins the lines and drops the leading spaces
			}
			Properties single = new Properties();
			try {
				single.load(new StringReader(logical.toString()));
			} catch (IllegalArgumentException malformedUnicodeEscape) {
				addLine(logical.toString()); // kept as it is, not as a property
				continue;
			}
			for (Map.Entry<Object, Object> entry : single.entrySet()) {
				add((String) entry.getKey(), (String) entry.getValue());
			}
		}
	}

	private static String trimLeading(String line) {
		int pos = 0;
		while (pos < line.length() && Character.isWhitespace(line.charAt(pos))) {
			pos++;
		}
		return line.substring(pos);
	}

	/** An odd number of backslashes at the end of the line continues it on the next one */
	static boolean endsWithContinuation(CharSequence line) {
		int slashes = 0;
		for (int i = line.length() - 1; i >= 0 && line.charAt(i) == '\\'; i--) {
			slashes++;
		}
		return slashes % 2 == 1;
	}

	/**
	 * Writes the lines in the order they were read, the property lines with their current value; the header is ignored (it
	 * would be read back as a comment and written again at every store).
	 */
	@Override
	public synchronized void store(OutputStream out, String header) throws IOException {
		PrintWriter writer = new PrintWriter(new OutputStreamWriter(out, CHARSET));
		Set<String> written = new HashSet<String>();
		for (int i = 0; i < lineData.size(); i++) {
			String key = keyData.get(i);
			if (key.isEmpty()) {
				writer.println(lineData.get(i));
			} else if (containsKey(key) && written.add(key)) {
				writer.println(propertyLine(key, String.valueOf(get(key))));
			}
		}
		for (Map.Entry<Object, Object> entry : new TreeMap<Object, Object>(this).entrySet()) {
			String key = String.valueOf(entry.getKey());
			if (written.add(key)) {
				writer.println(propertyLine(key, String.valueOf(entry.getValue())));
			}
		}
		writer.flush();
	}

	static String propertyLine(String key, String value) {
		StringBuilder line = new StringBuilder();
		escape(key, line, true);
		line.append('=');
		escape(value, line, false);
		return line.toString();
	}

	/** Spaces are escaped everywhere in a key, only at the start of a value */
	private static void escape(String text, StringBuilder out, boolean key) {
		boolean head = true;
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			switch (c) {
				case '\n':
					out.append("\\n");
					break;
				case '\r':
					out.append("\\r");
					break;
				case '\t':
					out.append("\\t");
					break;
				case '\f':
					out.append("\\f");
					break;
				case ' ':
					out.append(head ? "\\ " : " ");
					break;
				case '\\':
				case '!':
				case '#':
				case '=':
				case ':':
					out.append('\\').append(c);
					break;
				default:
					if (c < ' ' || c > '~') {
						String hex = Integer.toHexString(c);
						out.append("\\u0000", 0, 6 - hex.length()).append(hex);
					} else {
						out.append(c);
					}
			}
			if (c != ' ') {
				head = key;
			}
		}
	}

	/** Adds a property at the end */
	public synchronized void add(String keyString, String value) {
		put(keyString, value);
		lineData.add("");
		keyData.add(keyString);
	}

	/** Adds a comment or blank line at the end (it must be one: it is written as it is) */
	public synchronized void addLine(String line) {
		lineData.add(line);
		keyData.add("");
	}
}
