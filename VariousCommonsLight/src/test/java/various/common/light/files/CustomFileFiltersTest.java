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
package various.common.light.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.FileFilter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.attribute.DosFileAttributeView;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class CustomFileFiltersTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private File file;
	private File dir;
	private File hiddenFile;
	private File hiddenDir;
	private File missing;

	private File hide(File f) throws IOException {
		DosFileAttributeView dos = Files.getFileAttributeView(f.toPath(), DosFileAttributeView.class);
		if (dos != null) {
			dos.setHidden(true);
		}
		return f;
	}

	@Before
	public void files() throws IOException {
		file = tmp.newFile("Visible.TXT");
		dir = tmp.newFolder("folder.txt");
		// a dot makes them hidden on Unix, the attribute on Windows
		hiddenFile = hide(tmp.newFile(".hidden.txt"));
		hiddenDir = hide(tmp.newFolder(".hiddendir"));
		missing = new File(tmp.getRoot(), "missing.txt");
		assertTrue(hiddenFile.isHidden());
		assertTrue(hiddenDir.isHidden());
	}

	private String accepted(FileFilter filter) {
		StringBuilder b = new StringBuilder();
		for (File f : new File[] {file, dir, hiddenFile, hiddenDir, missing}) {
			b.append(filter.accept(f) ? "1" : "0");
		}
		return b.toString();
	}

	@Test
	public void everyTypeAcceptsItsKindAndVisibility() {
		// order: file, dir, hidden file, hidden dir, missing
		assertEquals("11110", accepted(CustomFileFilters.customTypeFilter(CustomFileFilters.ALL_FOUND)));
		assertEquals("00110", accepted(CustomFileFilters.customTypeFilter(CustomFileFilters.ALL_FOUND_HIDDEN)));
		assertEquals("11000", accepted(CustomFileFilters.customTypeFilter(CustomFileFilters.ALL_FOUND_VISIBLE)));
		assertEquals("10100", accepted(CustomFileFilters.customTypeFilter(CustomFileFilters.FILE_ONLY)));
		assertEquals("00100", accepted(CustomFileFilters.customTypeFilter(CustomFileFilters.FILE_ONLY_HIDDEN)));
		assertEquals("10000", accepted(CustomFileFilters.customTypeFilter(CustomFileFilters.FILE_ONLY_VISIBLE)));
		assertEquals("01010", accepted(CustomFileFilters.customTypeFilter(CustomFileFilters.DIR_ONLY)));
		assertEquals("00010", accepted(CustomFileFilters.customTypeFilter(CustomFileFilters.DIR_ONLY_HIDDEN)));
		assertEquals("01000", accepted(CustomFileFilters.customTypeFilter(CustomFileFilters.DIR_ONLY_VISIBLE)));
		assertEquals("00000", accepted(CustomFileFilters.customTypeFilter("UNKNOWN")));
		assertEquals("00000", accepted(CustomFileFilters.customTypeFilter(null)));
	}

	@Test
	public void extensionsAreCheckedWithOrWithoutCase() {
		assertEquals("11100", accepted(CustomFileFilters.customTypeFilter(CustomFileFilters.ALL_FOUND, ".txt", false)));
		assertEquals("01100", accepted(CustomFileFilters.customTypeFilter(CustomFileFilters.ALL_FOUND, ".txt", true)));
		assertEquals("10000", accepted(CustomFileFilters.customTypeFilter(CustomFileFilters.FILE_ONLY_VISIBLE, ".TXT", true)));
		assertEquals("00000", accepted(CustomFileFilters.customTypeFilter(CustomFileFilters.FILE_ONLY, ".md", false)));
		assertEquals("null extension = any name", "10100", accepted(CustomFileFilters.customTypeFilter(CustomFileFilters.FILE_ONLY, null, true)));
	}

	@Test
	public void typesTellWhetherTheyGiveFilesOrFolders() {
		for (String t : new String[] {CustomFileFilters.ALL_FOUND, CustomFileFilters.ALL_FOUND_HIDDEN, CustomFileFilters.ALL_FOUND_VISIBLE}) {
			assertTrue(CustomFileFilters.fileAccepted(t));
			assertTrue(CustomFileFilters.dirAccepted(t));
		}
		assertTrue(CustomFileFilters.fileAccepted(CustomFileFilters.FILE_ONLY_HIDDEN));
		assertFalse(CustomFileFilters.dirAccepted(CustomFileFilters.FILE_ONLY));
		assertTrue(CustomFileFilters.dirAccepted(CustomFileFilters.DIR_ONLY_VISIBLE));
		assertFalse(CustomFileFilters.fileAccepted(CustomFileFilters.DIR_ONLY));
		assertFalse(CustomFileFilters.fileAccepted(null));
		assertFalse(CustomFileFilters.dirAccepted(null));
	}
}
