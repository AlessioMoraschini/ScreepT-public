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
package gui.commons.tabs;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;

import org.junit.Test;

public class HtmlViewerTabTest {

	private static String readable(String html) throws Exception {
		File f = File.createTempFile("page", ".html");
		Files.write(f.toPath(), html.getBytes("UTF-8"));
		return HtmlViewerTab.readable(f);
	}

	@Test
	public void aPageCannotCreateObjectsNorCallOtherComputers() throws Exception {
		String out = readable("<html><head><base href='file://evil/'><link rel=stylesheet href='//evil/a.css'><style>@import 'file://evil/b.css';</style></head>"
				+ "<body background='\\\\evil\\c.png'><object classid='javax.swing.JButton'></object><iframe src='file://evil/d'></iframe>"
				+ "<img src='file://evil/e.png'><img src=' //evil/f.png'><p style=\"background:url('file://evil/g.png')\">text</p></body></html>");
		assertFalse(out, out.contains("evil"));
		assertFalse(out, out.contains("classid"));
		assertTrue(out, out.contains("text"));
	}

	@Test
	public void ordinaryPagesStayWhole() throws Exception {
		String out = readable("<html><head><link rel=stylesheet href='css/a.css'><style>p{color:red}</style></head><body><img src='img/a.png'><img src='file:/C:/b.png'>"
				+ "<img src='https://example.org/c.png'><p style='color:blue'>perch\u00e9</p></body></html>");
		for (String part : new String[] { "css/a.css", "color:red", "img/a.png", "file:/C:/b.png", "example.org/c.png", "color:blue", "perch\u00e9" }) {
			assertTrue(part + " in " + out, out.contains(part));
		}
	}

	@Test
	public void absurdSpansAreLimitedAndOrdinaryOnesStay() throws Exception {
		String out = readable("<table><tr><td rowspan=99999 colspan=99999>a</td></tr><tr><td rowspan=x colspan=3>b</td></tr></table>");
		assertFalse(out, out.contains("99999"));
		assertTrue(out, out.contains("rowspan=\"2\" colspan=\"100\""));
		assertTrue(out, out.contains("<td colspan=\"3\">"));
	}

	@Test
	public void theSourceIsReadWithTheCharsetOfThePage() throws Exception {
		File f = File.createTempFile("page", ".html");
		Files.write(f.toPath(), "<html><head><meta charset=windows-1252></head><body>perch\u00e9</body></html>".getBytes("windows-1252"));
		java.lang.reflect.Field source = HtmlViewerTab.class.getDeclaredField("source");
		source.setAccessible(true);
		assertTrue(((javax.swing.JTextArea) source.get(new HtmlViewerTab(f))).getText().contains("perch\u00e9"));
		assertTrue(f.delete());
	}
}
