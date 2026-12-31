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
package markdown.viewer;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Opening and saving a document must not change what the user did not touch */
public class TextFileTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	@Test
	public void theFileKeepsEncodingMarkAndLineEndings() throws Exception {
		String[][] cases = {
				{ "# Citt\u00E0\nuno\n", "UTF-8" },
				{ "# Citt\u00E0\r\nuno\r\n", "UTF-8" },
				{ "no line end, perch\u00E9", "UTF-8" },
				{ "\uFEFF# Citt\u00E0\r\n", "UTF-8" },
				{ "# Citt\u00E0 perch\u00E9 \u20AC\r\nuno\r\n", "windows-1252" },
				{ "\uFEFFuno \u65E5\u672C\r\n", "UTF-16LE" },
				{ "\uFEFFuno \u65E5\u672C\n", "UTF-16BE" },
		};
		for (String[] one : cases) {
			File file = tmp.newFile();
			byte[] before = one[0].getBytes(one[1]);
			Files.write(file.toPath(), before);
			TextFile text = new TextFile();
			String read = text.read(file);
			assertEquals(one[0].replace("\uFEFF", "").replace("\r\n", "\n"), read);
			text.write(read, file);
			assertArrayEquals(one[1] + " " + one[0], before, Files.readAllBytes(file.toPath()));
		}
	}

	@Test
	public void aCharacterTheEncodingDoesNotHaveIsNotLost() throws Exception {
		File file = tmp.newFile();
		Files.write(file.toPath(), "citt\u00E0".getBytes("windows-1252"));
		TextFile text = new TextFile();
		text.write(text.read(file) + " \u65E5\u672C", file);
		assertEquals("citt\u00E0 \u65E5\u672C", new TextFile().read(file));
	}

	@Test
	public void theChangesOfAnotherProgramAreNoticed() throws Exception {
		File file = tmp.newFile();
		TextFile text = new TextFile();
		text.read(file);
		assertFalse(text.changedOutside(file));
		text.write("mine", file);
		assertFalse(text.changedOutside(file));
		Files.write(file.toPath(), "from another program".getBytes("UTF-8"));
		assertTrue(text.changedOutside(file));
		assertFalse("another file", text.changedOutside(tmp.newFile()));
	}
}
