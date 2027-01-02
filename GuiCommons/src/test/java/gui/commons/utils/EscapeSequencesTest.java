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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.util.Random;

import org.junit.Test;

import various.common.light.om.EscapeType;

public class EscapeSequencesTest {

	private static String back(String text, EscapeType type) {
		return StringWorkerExtended.replaceEscapesWithSpecials(text, type);
	}

	/** A path of Windows stopped the conversion with an exception, and the buttons of the window stayed disabled */
	@Test
	public void aSequenceThatMeansNothingStaysAsItIs() {
		for (EscapeType type : new EscapeType[] { EscapeType.JAVA, EscapeType.JSON, EscapeType.ECMASCRIPT }) {
			assertEquals("C:\\users\tA\\u12 \"", back("C:\\users\\t\\u0041\\u12 \\\"", type));
			assertEquals("the backslash is escaped: the u is a letter", "C:\\users", back("C:\\\\users", type));
			assertEquals("A", back("\\uuu0041", type));
		}
		for (EscapeType type : new EscapeType[] { EscapeType.HTML_3, EscapeType.HTML_4, EscapeType.XML, EscapeType.XML_10, EscapeType.XML_11 }) {
			assertEquals("<A&#x110000;B\\&#99999999999;>", back("&lt;&#65;&#x110000;&#x42;\\&#99999999999;&gt;", type));
			assertEquals("\uD83D\uDE00", back("&#x1F600;", type));
		}
	}

	@Test
	public void noTextStopsTheConversion() {
		String[] pieces = { "\\", "u", "0041", "&#", "x", "110000", "65", ";", "&lt;", "\n", "n", "\"", "+", "\u00e8", "&" };
		Random random = new Random(4);
		for (int i = 0; i < 20000; i++) {
			StringBuilder text = new StringBuilder();
			for (int k = random.nextInt(9); k >= 0; k--) {
				text.append(pieces[random.nextInt(pieces.length)]);
			}
			for (EscapeType type : EscapeType.values()) {
				assertNotNull(back(text.toString(), type));
				assertEquals(text.toString(), back(StringWorkerExtended.replaceSpecialWithEscapes(text.toString(), type), type));
			}
		}
	}
}
