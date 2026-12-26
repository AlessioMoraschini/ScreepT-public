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
package various.common.light.gui;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;

import org.junit.Test;

public class LinkOpenerTest {

	@Test
	public void pagesMailAndDocumentsOpen() {
		for (String ok : new String[] { "https://example.org/a?b=c", "HTTP://example.org", "mailto:a@example.org", "file:/C:/docs/page.HTML", "file:///home/a/b.pdf",
				new File(System.getProperty("java.io.tmpdir")).toURI().toString() }) {
			assertTrue(ok, LinkOpener.isSafe(ok));
		}
	}

	@Test
	public void programsAndOtherComputersDoNot() {
		for (String bad : new String[] { "file:/C:/Windows/System32/calc.exe", "file:///C:/a/page.html.lnk", "file://server/share/page.html", "file:////server/share/a.pdf",
				"file:/C:/a/script", "file:/C:/a/x.jar", "javascript:alert(1)", "ms-settings:about", "search-ms:query=a", "notes.txt", "", null }) {
			assertFalse(String.valueOf(bad), LinkOpener.isSafe(bad));
		}
	}
}
