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
package various.common.light.files.om;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class FileNamedTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	@Test
	public void namesAndPathsOfAFile() throws IOException {
		File f = tmp.newFile("a.txt");
		FileNamed fn = new FileNamed(f.getPath());
		assertEquals(f, fn.getFile());
		assertEquals(f, fn.mFile);
		assertEquals("a.txt", fn.getFileName());
		assertEquals("a.txt", fn.toString());
		assertEquals(f.getAbsolutePath(), fn.getFileAbsPath());
		assertEquals(f.getCanonicalPath(), fn.getCanonicalAbsPath());
		assertFalse(fn.isDirectory());
	}

	@Test
	public void aMissingFileReadsAsNullFile() throws IOException {
		FileNamed none = new FileNamed((File) null);
		assertEquals("null_file", none.getFileName());
		assertEquals("null_file", none.getFileAbsPath());
		assertEquals("null_file", none.getCanonicalAbsPath());
		assertEquals("null_file", none.toString());
		assertFalse(none.isDirectory());
		assertEquals(0, none.listFiles().length);
		assertEquals(0, none.hashCode());
	}

	@Test
	public void folderFlagIsReadOnceOrGiven() throws IOException {
		File dir = tmp.newFolder("d");
		FileNamed fn = new FileNamed(dir);
		assertTrue(fn.isDirectory());
		assertTrue(dir.delete());
		assertTrue("cached after the first read", fn.isDirectory());
		assertTrue(new FileNamed(new File("not/there"), true).isDirectory());
		assertFalse(new FileNamed(tmp.getRoot(), false).isDirectory());
	}

	@Test
	public void equalityFollowsTheFile() {
		FileNamed a = new FileNamed(new File("x/a.txt"));
		assertEquals(a, a);
		assertEquals(a, new FileNamed("x/a.txt"));
		assertEquals(a.hashCode(), new FileNamed("x/a.txt").hashCode());
		assertNotEquals(a, new FileNamed("x/b.txt"));
		assertNotEquals(a, "x/a.txt");
		assertNotEquals(a, null);
		assertNotEquals(a, new FileNamed((File) null));
		assertNotEquals(new FileNamed((File) null), a);
		assertEquals(new FileNamed((File) null), new FileNamed((File) null));
	}

	@Test
	public void listingWrapsTheChildren() throws IOException {
		File dir = tmp.newFolder("list");
		assertArrayEquals(new FileNamed[0], new FileNamed(dir).listFiles());
		File child = new File(dir, "c.txt");
		assertTrue(child.createNewFile());
		assertArrayEquals(new FileNamed[] {new FileNamed(child)}, new FileNamed(dir).listFiles());
		assertNull("a file has no children", new FileNamed(child).listFiles());
	}

	@Test
	public void fileListsSkipNulls() {
		List<FileNamed> list = FileNamed.fromFileList(Arrays.asList(new File("a"), null, new File("b")));
		assertEquals(Arrays.asList(new FileNamed("a"), new FileNamed("b")), list);
		assertEquals(Collections.emptyList(), FileNamed.fromFileList(null));
	}

	/** In the menu of the last workspaces it was an entry without text */
	@Test
	public void aDiskIsShownWithItsPath() {
		File disk = File.listRoots()[0];
		assertEquals(disk.getPath(), new FileNamed(disk).toString());
		assertEquals("a.txt", new FileNamed(new File(disk, "a.txt")).toString());
	}
}
