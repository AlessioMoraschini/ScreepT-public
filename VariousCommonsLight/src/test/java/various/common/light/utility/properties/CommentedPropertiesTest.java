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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.Arrays;
import java.util.Collections;
import java.util.Properties;

import org.junit.Test;

public class CommentedPropertiesTest {

	private static final String NL = System.lineSeparator();
	private static final Charset CS = Charset.defaultCharset();

	private static CommentedProperties load(String text) throws IOException {
		CommentedProperties cp = new CommentedProperties();
		cp.load(new ByteArrayInputStream(text.getBytes(CS)));
		return cp;
	}

	private static String store(CommentedProperties cp) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		cp.store(out, "ignored header");
		return new String(out.toByteArray(), CS);
	}

	private static String lines(String... lines) {
		StringBuilder b = new StringBuilder();
		for (String l : lines) {
			b.append(l).append(NL);
		}
		return b.toString();
	}

	@Test
	public void commentsBlankLinesAndOrderSurviveTheRoundTrip() throws IOException {
		String text = lines("# top", "z=1", "", "   ", "! bang comment", "  # indented", "a=2");
		CommentedProperties cp = load(text);
		assertEquals("1", cp.getProperty("z"));
		assertEquals("2", cp.getProperty("a"));
		assertEquals(text, store(cp));
		assertEquals(Arrays.asList("", "z", "", "", "", "", "a"), cp.keyData);
		assertEquals(Arrays.asList("# top", "", "", "   ", "! bang comment", "  # indented", ""), cp.lineData);
	}

	@Test
	public void everySeparatorAndSpacingIsUnderstood() throws IOException {
		CommentedProperties cp = load(lines("a=1", "b:2", "c 3", "  d  =  4  ", "e", "f=", "g\t=\tx y", "h = = x"));
		assertEquals("1", cp.getProperty("a"));
		assertEquals("2", cp.getProperty("b"));
		assertEquals("3", cp.getProperty("c"));
		assertEquals("trailing spaces of a value are kept", "4  ", cp.getProperty("d"));
		assertEquals("", cp.getProperty("e"));
		assertEquals("", cp.getProperty("f"));
		assertEquals("x y", cp.getProperty("g"));
		assertEquals("= x", cp.getProperty("h"));
	}

	@Test
	public void escapesAndContinuationLinesAreDecoded() throws IOException {
		CommentedProperties cp = load(lines("path=C:\\\\dir\\\\file", "multi=one \\", "    two \\", "  three", "tab=a\\tb\\nc", "uni=caf\\u00e9",
				"key\\ with\\ spaces=v", "key\\=eq=w", "even=ends with slash\\\\", "next=n"));
		assertEquals("C:\\dir\\file", cp.getProperty("path"));
		assertEquals("one two three", cp.getProperty("multi"));
		assertEquals("a\tb\nc", cp.getProperty("tab"));
		assertEquals("caf\u00e9", cp.getProperty("uni"));
		assertEquals("v", cp.getProperty("key with spaces"));
		assertEquals("w", cp.getProperty("key=eq"));
		assertEquals("an even number of slashes does not continue", "ends with slash\\", cp.getProperty("even"));
		assertEquals("n", cp.getProperty("next"));
		assertEquals("one logical line, one entry", 8, cp.keyData.size());
	}

	@Test
	public void aContinuationAtTheEndOfTheFileIsIgnored() throws IOException {
		CommentedProperties cp = load("last=value\\");
		assertEquals("value", cp.getProperty("last"));
	}

	@Test
	public void aMalformedUnicodeEscapeIsKeptAsAnOpaqueLine() throws IOException {
		CommentedProperties cp = load(lines("bad=\\u00zz", "ok=1"));
		assertFalse(cp.containsKey("bad"));
		assertEquals("1", cp.getProperty("ok"));
		assertEquals(lines("bad=\\u00zz", "ok=1"), store(cp));
	}

	@Test
	public void valuesAreWrittenEscapedAndReadBackEqual() throws IOException {
		CommentedProperties cp = new CommentedProperties();
		cp.add("key with spaces", "  leading spaces, inner ones");
		cp.add("specials", "a=b:c#d!e\\f");
		cp.add("controls", "line1\nline2\r\tx\f");
		cp.add("unicode", "caf\u00e9 \u20ac \u0001");
		cp.add("empty", "");
		String text = store(cp);
		assertTrue(text, text.contains("key\\ with\\ spaces=\\ \\ leading spaces, inner ones"));
		assertTrue(text, text.contains("specials=a\\=b\\:c\\#d\\!e\\\\f"));
		assertTrue(text, text.contains("controls=line1\\nline2\\r\\tx\\f"));
		assertTrue(text, text.contains("unicode=caf\\u00e9 \\u20ac \\u0001"));
		CommentedProperties back = load(text);
		for (String k : new String[] {"key with spaces", "specials", "controls", "unicode", "empty"}) {
			assertEquals(k, cp.getProperty(k), back.getProperty(k));
		}
		Properties standard = new Properties();
		standard.load(new ByteArrayInputStream(text.getBytes(CS)));
		assertEquals("the JDK reads the same values", cp, standard);
	}

	@Test
	public void changedRemovedAndNewKeysAreStored() throws IOException {
		CommentedProperties cp = load(lines("# c", "a=1", "b=2", "c=3"));
		cp.put("a", "10");
		cp.remove("b");
		cp.setProperty("zz", "new, never in the file");
		cp.setProperty("mm", "also new");
		cp.add("added", "x");
		assertEquals(lines("# c", "a=10", "c=3", "added=x", "mm=also new", "zz=new, never in the file"), store(cp));
	}

	@Test
	public void aKeyRepeatedInTheFileIsWrittenOnce() throws IOException {
		CommentedProperties cp = load(lines("k=1", "# between", "k=2"));
		assertEquals("the last value wins, as in Properties", "2", cp.getProperty("k"));
		assertEquals(lines("k=2", "# between"), store(cp));
	}

	@Test
	public void keysAreEnumeratedInOrder() throws IOException {
		CommentedProperties cp = load(lines("b=1", "c=1", "a=1"));
		assertEquals(Arrays.asList("a", "b", "c"), Collections.list(cp.keys()));
	}

	@Test
	public void addedLinesAreWrittenAsTheyAre() throws IOException {
		CommentedProperties cp = new CommentedProperties();
		cp.addLine("# first");
		cp.addLine("");
		cp.add("k", "v");
		assertEquals(lines("# first", "", "k=v"), store(cp));
		assertEquals(lines(), store(new CommentedProperties()));
	}

	@Test
	public void continuationNeedsAnOddNumberOfBackslashes() {
		assertFalse(CommentedProperties.endsWithContinuation(""));
		assertFalse(CommentedProperties.endsWithContinuation("a"));
		assertTrue(CommentedProperties.endsWithContinuation("a\\"));
		assertFalse(CommentedProperties.endsWithContinuation("a\\\\"));
		assertTrue(CommentedProperties.endsWithContinuation("\\\\\\"));
		assertEquals("k=v", CommentedProperties.propertyLine("k", "v"));
	}
}
