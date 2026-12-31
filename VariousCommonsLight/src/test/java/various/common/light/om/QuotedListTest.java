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

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class QuotedListTest {

	private static void goesAndComesBack(String separator, String... values) {
		List<String> list = Arrays.asList(values);
		assertEquals(list, QuotedList.split(QuotedList.join(list, separator), separator));
	}

	@Test
	public void aValueWithTheSeparatorComesBackWhole() {
		goesAndComesBack(",", "C:\\a\\Rossi, Mario.txt", "C:\\b.txt");
		goesAndComesBack(",", "b.txt", "one,two,three", "c.txt");
		goesAndComesBack(",", ",", ",,", "a");
		goesAndComesBack(";", "C:\\a;b.txt", "x");
		goesAndComesBack(":;:;", "a:;:;b", "c");
	}

	@Test
	public void quotesPercentsAndSpacesComeBack() {
		goesAndComesBack(",", "\"quoted\"", "\"", "say \"hi\", you", "\",\"", "a\",", "100%2C", " x , y ");
	}

	@Test
	public void theOtherLinesAreWrittenAsAlways() {
		assertEquals("a.txt,b.txt", QuotedList.join(Arrays.asList("a.txt", "b.txt"), ","));
		assertEquals("", QuotedList.join(Arrays.<String>asList(), ","));
		assertEquals("\"x\",y", QuotedList.join(Arrays.asList("\"x\"", "y"), ","));
	}

	@Test
	public void theOldLinesAreReadAsBefore() {
		assertEquals(Arrays.asList("a", "", "b", ""), QuotedList.split("a,,b,", ","));
		assertEquals(Arrays.asList(""), QuotedList.split("", ","));
		assertEquals("quotes that nobody closes", Arrays.asList("\"a", "b"), QuotedList.split("\"a,b", ","));
		assertEquals("quotes that were not needed belong to the value", Arrays.asList("\"a\"", "b"), QuotedList.split("\"a\",b", ","));
		assertEquals(Arrays.asList("\"a\"x", "b"), QuotedList.split("\"a\"x,b", ","));
	}
}
