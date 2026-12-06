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
package various.common.light.files.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import various.common.light.files.om.FileSearchDTO;
import various.common.light.files.search.FileNameSearchAdvanced.SearchType;

public class FileNameSearchAdvancedTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private File root;

	/**
	 * root/
	 *   Report.txt, notes.md
	 *   a/ alpha.txt, report-old.txt, report/ (folder), deep/ report.log
	 *   b/ beta.TXT
	 *   c/ (empty)
	 */
	@Before
	public void tree() throws IOException {
		root = tmp.newFolder("root");
		file("Report.txt");
		file("notes.md");
		file("a/alpha.txt");
		file("a/report-old.txt");
		new File(root, "a/report").mkdirs();
		file("a/deep/report.log");
		file("b/beta.TXT");
		new File(root, "c").mkdirs();
	}

	private File file(String path) throws IOException {
		File f = new File(root, path);
		f.getParentFile().mkdirs();
		assertTrue(f.createNewFile());
		return f;
	}

	private List<String> names(List<File> files) {
		List<String> out = new ArrayList<String>();
		for (File f : files) {
			out.add(root.toPath().relativize(f.toPath()).toString().replace('\\', '/'));
		}
		Collections.sort(out);
		return out;
	}

	private List<String> deep(String text, boolean exact, SearchType type, boolean ignoreCase, boolean wildcard) {
		return names(FileNameSearchAdvanced.findByMatch(root, text, exact, type, true, ignoreCase, wildcard));
	}

	@Test
	public void deepSearchFindsEveryMatchOfTheKind() {
		assertEquals(Arrays.asList("a/deep/report.log", "a/report", "a/report-old.txt"), deep("report", false, SearchType.ALL, false, false));
		assertEquals(Arrays.asList("Report.txt", "a/deep/report.log", "a/report", "a/report-old.txt"), deep("REPORT", false, SearchType.ALL, true, false));
		assertEquals(Arrays.asList("Report.txt", "a/deep/report.log", "a/report-old.txt"), deep("report", false, SearchType.FILE_ONLY, true, false));
		assertEquals(Arrays.asList("a/report"), deep("report", false, SearchType.FOLDERS_ONLY, true, false));
		assertEquals("null type is ALL", deep("report", false, SearchType.ALL, true, false), deep("report", false, null, true, false));
	}

	@Test
	public void exactMatchWantsTheWholeName() {
		assertEquals(Arrays.asList("a/report"), deep("report", true, SearchType.ALL, false, false));
		assertEquals(Arrays.asList("Report.txt"), deep("report.TXT", true, SearchType.ALL, true, false));
		assertEquals(Collections.emptyList(), deep("report.TXT", true, SearchType.ALL, false, false));
	}

	@Test
	public void wildcardsMatchTheWholeNameOrFallBackToTheTextMatch() {
		assertEquals(Arrays.asList("Report.txt", "a/alpha.txt", "a/report-old.txt"), deep("*.txt", true, SearchType.FILE_ONLY, false, true));
		assertEquals(Arrays.asList("Report.txt", "a/alpha.txt", "a/report-old.txt", "b/beta.TXT"), deep("*.txt", true, SearchType.FILE_ONLY, true, true));
		assertEquals(Arrays.asList("b/beta.TXT"), deep("b?ta.*", true, SearchType.ALL, false, true));
		assertEquals("without exact match the plain text match still counts", Arrays.asList("notes.md"), deep("note", false, SearchType.ALL, false, true));
	}

	@Test
	public void firstLevelWithAMatchWins() {
		assertEquals("the root has a match: sub folders are not searched", Arrays.asList("Report.txt"),
				names(FileNameSearchAdvanced.findAllByMatch(root, "report", false, false, true, false, Long.MAX_VALUE)));
		assertEquals("no match in the root: the first sub folder tree with one", Arrays.asList("a/alpha.txt"),
				names(FileNameSearchAdvanced.findOnlyFilesByMatch(root, "alpha", false, false, true, false, Long.MAX_VALUE)));
		assertEquals("stops at the first level of the sub tree", Arrays.asList("a/report-old.txt"),
				names(FileNameSearchAdvanced.findOnlyFilesByMatch(root, "report", false, false, false, false, Long.MAX_VALUE)));
		assertEquals(Arrays.asList("a/deep/report.log"), names(FileNameSearchAdvanced.findOnlyFilesByMatch(root, ".log", false, false, false, false, 5)));
		assertEquals(Arrays.asList("b/beta.TXT"), names(FileNameSearchAdvanced.findOnlyFilesByMatch(root, "beta", false, false, false, false, 5)));
		assertEquals(Arrays.asList("a/deep"), names(FileNameSearchAdvanced.findOnlyFoldersByMatch(root, "deep", true, false, false, false, 5)));
		assertEquals(Collections.emptyList(), names(FileNameSearchAdvanced.findOnlyFoldersByMatch(root, "zzz", false, false, false, false, 5)));
	}

	@Test
	public void deepSearchStopsOnceTheLimitIsExceededAfterASubFolder() throws IOException {
		for (int i = 0; i < 3; i++) {
			file("x" + i + "/hit" + i + ".txt");
		}
		file("hit-root.txt");
		List<File> limited = FileNameSearchAdvanced.findOnlyFilesByMatch(root, "hit", false, true, false, false, 1);
		assertEquals("the root match + the first sub folder, then it stops", 2, limited.size());
		assertEquals(4, FileNameSearchAdvanced.findOnlyFilesByMatch(root, "hit", false, true, false, false, -1).size());
		assertEquals(4, FileNameSearchAdvanced.findByMatch(root, "hit", false, SearchType.FILE_ONLY, true, false, false, 10).size());
	}

	@Test
	public void noRootNoTextOrAFileAsRootFindNothing() throws IOException {
		assertTrue(FileNameSearchAdvanced.findByMatch(null, "a", false, SearchType.ALL, true, false, false).isEmpty());
		assertTrue(FileNameSearchAdvanced.findByMatch(new File(root, "missing"), "a", false, SearchType.ALL, true, false, false).isEmpty());
		assertTrue(FileNameSearchAdvanced.findByMatch(new File(root, "notes.md"), "a", false, SearchType.ALL, true, false, false).isEmpty());
		assertTrue(FileNameSearchAdvanced.findByMatch(root, null, false, SearchType.ALL, true, true, false).isEmpty());
		assertEquals("an empty text is contained in every name", 11, FileNameSearchAdvanced.findByMatch(root, "", false, SearchType.ALL, true, false, false).size());
	}

	@Test
	public void searchDescriptionObjectGivesTheSameResult() {
		FileSearchDTO dto = new FileSearchDTO(root, "report", false, SearchType.FILE_ONLY, true, true, false);
		assertEquals(Arrays.asList("Report.txt", "a/deep/report.log", "a/report-old.txt"), names(FileNameSearchAdvanced.findByMatch(dto)));
		assertEquals(FileNameSearchAdvanced.findByMatch(dto), FileNameSearchAdvanced.findByMatch(dto, Long.MAX_VALUE));
	}

	@Test
	public void filtersTellFilesFromFolders() throws IOException {
		File f = new File(root, "notes.md");
		File d = new File(root, "a");
		assertTrue(FileNameSearchAdvanced.filesOnly().accept(f));
		assertTrue(!FileNameSearchAdvanced.filesOnly().accept(d));
		assertTrue(FileNameSearchAdvanced.foldersOnly().accept(d));
		assertTrue(!FileNameSearchAdvanced.foldersOnly().accept(f));
	}
}
