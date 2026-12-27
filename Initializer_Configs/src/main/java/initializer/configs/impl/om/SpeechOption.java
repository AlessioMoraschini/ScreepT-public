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
package initializer.configs.impl.om;

import java.util.LinkedHashMap;
import java.util.Map;

/** Reading aloud and dictation (they need the speech plugin) */
public class SpeechOption {

	public static final int MIN_SPEED = 50;
	public static final int MAX_SPEED = 200;
	public static final int MAX_LEVEL = 200;
	public static final int MAX_GAIN = 400;
	public static final int MAX_PAUSE = 2000;
	public static final int MAX_AUTO_STOP = 10;
	public static final int MAX_IDLE_MINUTES = 60;

	/** Code of the language to read and listen to, empty = the one of the application */
	public String language = "";
	/** Chosen voices: "it=it-paola;en=en-norman", the languages missing use the recommended one */
	public String voices = "";
	/** Percent; every reading starts with this speed */
	public int speed = 100;
	public int volume = 100;
	public int expression = 100;
	/** Milliseconds of silence between two sentences */
	public int pause = 250;
	/** The sentence being read is highlighted and kept in view */
	public boolean follow = true;
	/** Name of the device, empty = the one of the system */
	public String output = "";
	public String input = "";
	/** Percent */
	public int gain = 100;
	public String model = "small";
	/** Seconds of silence that end the dictation, 0 = never */
	public int autoStop = 0;
	public int idleMinutes = 5;
	/** The dictated words go in the text, otherwise they are only shown */
	public boolean write = true;
	/** Sounds that are not words are written too, as "(keyboard clicking)" */
	public boolean noises = false;
	/** Words that start a new line when dictated: "it=a capo, newline;en=", the languages missing use their own, an empty one has none */
	public String newLines = "";

	public String voiceOf(String languageCode) {
		return byLanguage(voices).get(languageCode);
	}

	public void setVoice(String languageCode, String voice) {
		voices = with(voices, languageCode, voice);
	}

	/** Null when the user never changed them */
	public String newLineOf(String languageCode) {
		return byLanguage(newLines).get(languageCode);
	}

	/** @param words separated by commas, null to go back to those of the language */
	public void setNewLine(String languageCode, String words) {
		newLines = with(newLines, languageCode, words == null ? null : words.replaceAll("[;=\\s]+", " ").trim());
	}

	private static String with(String pairs, String languageCode, String value) {
		Map<String, String> map = byLanguage(pairs);
		if (value == null) {
			map.remove(languageCode);
		} else {
			map.put(languageCode, value);
		}
		StringBuilder result = new StringBuilder();
		for (Map.Entry<String, String> entry : map.entrySet()) {
			result.append(result.length() == 0 ? "" : ";").append(entry.getKey()).append('=').append(entry.getValue());
		}
		return result.toString();
	}

	private static Map<String, String> byLanguage(String pairs) {
		Map<String, String> result = new LinkedHashMap<String, String>();
		for (String pair : (pairs == null ? "" : pairs).split(";")) {
			int equal = pair.indexOf('=');
			if (equal > 0) {
				result.put(pair.substring(0, equal), pair.substring(equal + 1));
			}
		}
		return result;
	}

	public void copyFrom(SpeechOption other) {
		language = other.language;
		voices = other.voices;
		speed = other.speed;
		volume = other.volume;
		expression = other.expression;
		pause = other.pause;
		follow = other.follow;
		output = other.output;
		input = other.input;
		gain = other.gain;
		model = other.model;
		autoStop = other.autoStop;
		idleMinutes = other.idleMinutes;
		write = other.write;
		noises = other.noises;
		newLines = other.newLines;
	}

	public static int limit(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}
}
