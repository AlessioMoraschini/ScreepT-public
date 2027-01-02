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

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.RandomStringUtils;
import org.apache.commons.lang3.StringEscapeUtils;

import resources.GeneralConfig;
import various.common.light.om.EscapeType;
import various.common.light.utility.string.StringWorker;

@SuppressWarnings("deprecation")
public class StringWorkerExtended extends StringWorker {

	public static final String UNPRINTABLE_ESCAPES = "[^\\x20-\\x7e]";
	/** Backslash and what follows it (group 1 if it is a "u" without its four digits), or the number of a character entity (group 2) */
	private static final Pattern WRONG_SEQUENCE = Pattern.compile("\\\\(?:(u++(?!\\+?[0-9a-fA-F]{4}))|[^&])|&#([xX]?[0-9a-fA-F]+)", Pattern.DOTALL);
	
	static {
		TXT_EDITOR_UPPERCASE_SEPARATORS = GeneralConfig.TXT_EDITOR_UPPERCASE_SEPARATORS;
	}

	// this array contains all char that trigger uppercase next char
	public StringWorkerExtended(String input) {
		currentString = new String(input);
	}
	
	public static String forceLength(String src, int length) {
		return replaceOccurrencesWithRandom(String.format("%1$"+length+ "s", src), " ").substring(0, length);
	}
	
	public static String forceLength(String src, int length, char[] possibleCharacters) {
		return replaceOccurrencesWithRandom(String.format("%1$"+length+ "s", src), " ", possibleCharacters).substring(0, length);
	}
	
	public static String replaceOccurrencesWithRandom(String source, String match, char[] possibleCharacters) {
		
		while(source.contains(match)){
			source = source.replaceFirst(Pattern.quote(match), Matcher.quoteReplacement(RandomStringUtils.random(1, possibleCharacters)));
		}
		
		return source;
	}

	public static String replaceOccurrencesWithRandom(String source, String match) {
		
		while(source.contains(match)){
			source = source.replaceFirst(Pattern.quote(match), Matcher.quoteReplacement(RandomStringUtils.randomAscii(1)));
		}
		
		return source;
	}
	
	/**
     * Convert given string to the same string but with replaced special chars with escape sequences.
     * The language used correspond to the type specified in type parameter.
     * @param source the source string into which replace found special chars
     * @param type the type of language to convert from/to
     * @return the source string with replaced special characters
     */
    public static String replaceSpecialWithEscapes(String source, EscapeType type) {
    	if (EscapeType.HTML_3.equals(type)) {
			return StringEscapeUtils.escapeHtml3(source);
		}else if (EscapeType.HTML_4.equals(type)) {
			return StringEscapeUtils.escapeHtml4(source);
		}else if (EscapeType.ECMASCRIPT.equals(type)) {
			return StringEscapeUtils.escapeEcmaScript(source);
		}else if (EscapeType.JSON.equals(type)) {
			return StringEscapeUtils.escapeJson(source);
		}else if (EscapeType.JAVA.equals(type)) {
			return StringEscapeUtils.escapeJava(source);
		}else if (EscapeType.XML.equals(type)) {
			return StringEscapeUtils.escapeXml(source);
		}else if (EscapeType.XML_10.equals(type)) {
			return StringEscapeUtils.escapeXml10(source);
		}else if (EscapeType.XML_11.equals(type)) {
			return StringEscapeUtils.escapeXml11(source);
		}else {
			// if no match found
			return source;
		}
    }
    
    /**
     * Convert given string to the same string but with replaced escape sequences with original special chars.
     * The language used correspond to the type specified in type parameter.
     * @param source the source string into which replace found escape sequences.
     * @param type the type of language to convert from/to
     * @return the source string with replaced escape sequences.
     */
    public static String replaceEscapesWithSpecials(String source, EscapeType type) {
    	if (source == null) {
    		return null;
    	}
    	// a sequence that means nothing (the u of C:/users, with a backslash) stays as it is: the library refuses the whole text
    	StringBuilder result = new StringBuilder();
    	Matcher wrong = WRONG_SEQUENCE.matcher(source);
    	int done = 0;
    	while (wrong.find()) {
    		if (wrong.group(1) != null || wrong.group(2) != null && !isCharacter(wrong.group(2))) {
    			result.append(unescape(source.substring(done, wrong.start()), type)).append(wrong.group());
    			done = wrong.end();
    		}
    	}
    	return result.append(unescape(source.substring(done), type)).toString();
    }

    /** Number of a character entity: 65 or x41 */
    private static boolean isCharacter(String number) {
    	try {
    		boolean hex = Character.toLowerCase(number.charAt(0)) == 'x';
    		return Integer.parseInt(hex ? number.substring(1) : number, hex ? 16 : 10) <= Character.MAX_CODE_POINT;
    	} catch (NumberFormatException e) {
    		return false; // too long
    	}
    }

    private static String unescape(String source, EscapeType type) {
    	if (EscapeType.HTML_3.equals(type)) {
			return StringEscapeUtils.unescapeHtml3(source);
		}else if (EscapeType.HTML_4.equals(type)) {
			return StringEscapeUtils.unescapeHtml4(source);
		}else if (EscapeType.ECMASCRIPT.equals(type)) {
			return StringEscapeUtils.unescapeEcmaScript(source);
		}else if (EscapeType.JSON.equals(type)) {
			return StringEscapeUtils.unescapeJson(source);
		}else if (EscapeType.JAVA.equals(type)) {
			return StringEscapeUtils.unescapeJava(source);
		}else if (EscapeType.XML.equals(type) || EscapeType.XML_10.equals(type) || EscapeType.XML_11.equals(type)) {
			return StringEscapeUtils.unescapeXml(source);
		}else {
			// if no match found
			return source;
		}
    }
}
