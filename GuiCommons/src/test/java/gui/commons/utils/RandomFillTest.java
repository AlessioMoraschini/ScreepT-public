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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Filling a text with random characters, as the password generator does. */
public class RandomFillTest {

	/** With these as the filling every run met them */
	@Test
	public void dollarAndBackslashAreCharactersLikeTheOthers() {
		assertEquals("$$$$ciao", StringWorkerExtended.forceLength("ciao", 8, new char[] { '$' }));
		assertEquals("\\\\\\\\ciao", StringWorkerExtended.forceLength("ciao", 8, new char[] { '\\' }));
	}

	@Test
	public void noLengthFails() {
		for (int i = 0; i < 300; i++) {
			String text = StringWorkerExtended.forceLength("ciao", 64);
			assertEquals(64, text.length());
			assertTrue(text, text.endsWith("ciao"));
			assertFalse(text, text.contains(" "));
		}
	}

	@Test(timeout = 5000)
	public void theTextToReplaceIsNotAnExpression() {
		assertEquals("axxb", StringWorkerExtended.replaceOccurrencesWithRandom("a..b", ".", new char[] { 'x' }));
	}
}
