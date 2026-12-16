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
package multimedia.conversion.media.ui;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Times as they are read and typed: 1:02:03.4, 02:03.4, 3.4 */
final class TimeCode {

	private static final Pattern PATTERN = Pattern.compile("(?:(?:(\\d{1,3}):)?(\\d{1,2}):)?(\\d{1,6})(?:[.,](\\d{1,3}))?");

	private TimeCode() {
	}

	static String format(long millis) {
		long tenths = (millis + 50) / 100;
		long seconds = tenths / 10;
		String rest = String.format(Locale.ROOT, "%02d:%02d.%d", seconds / 60 % 60, seconds % 60, tenths % 10);
		return seconds >= 3600 ? seconds / 3600 + ":" + rest : rest;
	}

	/** @return milliseconds, -1 if the text is not a time */
	static long parse(String text) {
		Matcher m = PATTERN.matcher(text == null ? "" : text.trim());
		if (!m.matches()) {
			return -1;
		}
		long hours = m.group(1) == null ? 0 : Long.parseLong(m.group(1));
		long minutes = m.group(2) == null ? 0 : Long.parseLong(m.group(2));
		long seconds = Long.parseLong(m.group(3));
		String fraction = m.group(4) == null ? "" : m.group(4);
		long millis = fraction.isEmpty() ? 0 : Long.parseLong((fraction + "00").substring(0, 3));
		return ((hours * 60 + minutes) * 60 + seconds) * 1000 + millis;
	}
}
