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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.junit.Assume.assumeTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import javax.swing.JTextArea;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import various.common.light.files.om.DeleteFilesByExtensionDTO;
import various.common.light.utility.string.StringWorker.EOL;

/**
 * File read/write/copy/delete helpers of {@link FileWorker}. Everything happens inside a JUnit TemporaryFolder.
 */
public class FileWorkerTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private File work;

	@Before
	public void createWorkFolder() throws IOException {
		work = tmp.newFolder("work dir");
	}

	private static File write(File f, String text) throws IOException {
		Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
		return f;
	}

	private static String read(File f) throws IOException {
		return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
	}

	private static List<String> sortedNames(File dir) {
		List<String> names = new ArrayList<String>(Arrays.asList(dir.list()));
		Collections.sort(names);
		return names;
	}

	// ---------------------------------------------------------------- reading

	@Test
	public void readFileNormalizesLineEndingsAndAppendsOneTerminator() throws IOException {
		File f = write(new File(work, "mixed.txt"), "a\r\nb\rc\nd");
		assertEquals("a\nb\nc\nd\n", FileWorker.readFileAsString(f, "UTF-8", EOL.LF));
		assertEquals("a\r\nb\r\nc\r\nd\r\n", FileWorker.readFileAsString(f, "UTF-8", EOL.CRLF));
		assertEquals("a" + EOL.defaultEol.eol + "b" + EOL.defaultEol.eol + "c" + EOL.defaultEol.eol + "d" + EOL.defaultEol.eol,
				FileWorker.readFileAsString(f, "UTF-8"));
	}

	@Test
	public void readFileDoesNotPreserveTheMissingFinalNewLine_legacy() throws IOException {
		assertEquals("a\n", FileWorker.readFileAsString(write(new File(work, "1.txt"), "a"), "UTF-8", EOL.LF));
		assertEquals("a\n", FileWorker.readFileAsString(write(new File(work, "2.txt"), "a\n"), "UTF-8", EOL.LF));
		assertEquals("a\n\n", FileWorker.readFileAsString(write(new File(work, "3.txt"), "a\n\n"), "UTF-8", EOL.LF));
	}

	@Test
	public void readEmptyAndNewLineOnlyFiles() throws IOException {
		assertEquals("", FileWorker.readFileAsString(write(new File(work, "empty.txt"), ""), "UTF-8", EOL.LF));
		assertEquals("\n", FileWorker.readFileAsString(write(new File(work, "nl.txt"), "\n"), "UTF-8", EOL.LF));
	}

	@Test
	public void readFileWithEncodings() throws IOException {
		File f = write(new File(work, "unicode ü.txt"), "café 中文");
		assertEquals("café 中文\n", FileWorker.readFileAsString(f, "UTF-8", EOL.LF));
		// the same bytes read as ISO-8859-1 give mojibake, not an error
		assertNotNullAndDifferent("café 中文\n", FileWorker.readFileAsString(f, "ISO-8859-1", EOL.LF));
	}

	private static void assertNotNullAndDifferent(String notExpected, String actual) {
		assertNotNull(actual);
		assertFalse(notExpected.equals(actual));
	}

	@Test
	public void readFileWithUnknownEncodingFallsBackToTheDefaultOne() throws IOException {
		File f = write(new File(work, "ascii.txt"), "plain ascii");
		assertEquals("plain ascii\n", FileWorker.readFileAsString(f, "no-such-encoding", EOL.LF));
		assertEquals("plain ascii\n", FileWorker.readFileAsString(f, null, EOL.LF));
	}

	@Test
	public void readMissingOrNullFileIsAnIoError() {
		for (File f : new File[] { null, new File(work, "missing.txt") }) {
			try {
				FileWorker.readFileAsString(f);
				fail("IOException expected for " + f);
			} catch (IOException expected) {
				// ok
			}
		}
	}

	@Test
	public void moreThanNLines() throws IOException {
		File three = write(new File(work, "three.txt"), "1\n2\n3");
		assertTrue(FileWorker.checkIfHasMoreThanNLines(three, 2));
		assertFalse(FileWorker.checkIfHasMoreThanNLines(three, 3));
		assertFalse(FileWorker.checkIfHasMoreThanNLines(three, 4));
		assertTrue(FileWorker.checkIfHasMoreThanNLines(three, 0));
		File empty = write(new File(work, "empty.txt"), "");
		assertFalse(FileWorker.checkIfHasMoreThanNLines(empty, 0));
		assertFalse(FileWorker.checkIfHasMoreThanNLines(null, 0));
		assertFalse(FileWorker.checkIfHasMoreThanNLines(new File(work, "missing.txt"), 0));
		File crlf = write(new File(work, "crlf.txt"), "1\r\n2\r\n3\r\n4\r\n");
		assertTrue(FileWorker.checkIfHasMoreThanNLines(crlf, 3));
		assertFalse(FileWorker.checkIfHasMoreThanNLines(crlf, 4));
	}

	@Test
	public void textAreaComparedWithFileContent() throws IOException {
		File f = write(new File(work, "cmp.txt"), "hello");
		assertTrue(FileWorker.isTextAreaEqualToFileContent(new JTextArea("hello" + EOL.defaultEol.eol), f));
		assertFalse(FileWorker.isTextAreaEqualToFileContent(new JTextArea("hello"), f));
		assertFalse(FileWorker.isTextAreaEqualToFileContent(null, f));
		assertFalse(FileWorker.isTextAreaEqualToFileContent(new JTextArea("x"), null));
		assertFalse(FileWorker.isTextAreaEqualToFileContent(new JTextArea("x"), new File(work, "missing")));
	}

	// ---------------------------------------------------------------- writing

	/** Some network disks refuse the sync: the save goes on */
	@Test
	public void aDiskThatRefusesTheSyncIsNotAnError() throws IOException {
		File device = new File(File.separatorChar == '\\' ? "NUL" : "/dev/null");
		try (java.io.FileOutputStream out = new java.io.FileOutputStream(device)) {
			try {
				out.getFD().sync();
				org.junit.Assume.assumeTrue("this system accepts it", false);
			} catch (java.io.SyncFailedException refused) {
				FileWorker.sync(out, new File(work, "x"));
			}
		}
	}

	@Test
	public void writeStringToNewFile() throws IOException {
		File f = new File(work, "out file.txt");
		assertTrue(FileWorker.writeStringToFile("hello é", f, false));
		assertEquals("hello é", FileWorker.readFileAsString(f, System.getProperty("file.encoding"), EOL.LF).replace("\n", ""));
	}

	@Test
	public void writeStringOverwritesWhenAskedTo() throws IOException {
		File f = write(new File(work, "o.txt"), "old content that is longer");
		assertTrue(FileWorker.writeStringToFile("new", f, true));
		assertEquals("new", read(f));
		assertEquals(Arrays.asList("o.txt"), sortedNames(work));
	}

	@Test
	public void writeStringWithoutOverwriteKeepsTheOriginalAndCreatesANumberedFile() throws IOException {
		File f = write(new File(work, "o.txt"), "keep me");
		assertTrue(FileWorker.writeStringToFile("second", f, false));
		assertEquals("keep me", read(f));
		assertEquals(Arrays.asList("o(1).txt", "o.txt"), sortedNames(work));
		assertEquals("second", read(new File(work, "o(1).txt")));
	}

	@Test
	public void writeStringConvertsLineEndings() throws IOException {
		File f = new File(work, "eol.txt");
		assertTrue(FileWorker.writeStringToFile("a\nb\r\nc", f, true, EOL.CRLF));
		assertEquals("a\r\nb\r\nc", read(f));
		assertTrue(FileWorker.writeStringToFile("a\r\nb", f, true, EOL.LF));
		assertEquals("a\nb", read(f));
		assertTrue(FileWorker.writeStringToFile("a\r\nb", f, true, (EOL) null));
		assertEquals("a\r\nb", read(f));
	}

	@Test
	public void writeEmptyStringCreatesEmptyFile() throws IOException {
		File f = new File(work, "empty.txt");
		assertTrue(FileWorker.writeStringToFile("", f, true));
		assertTrue(f.exists());
		assertEquals(0, f.length());
	}

	@Test
	public void writeIntoMissingFolderFails() {
		try {
			FileWorker.writeStringToFile("x", new File(work, "no/such/dir/x.txt"), true);
			fail("IOException expected");
		} catch (IOException expected) {
			// ok
		}
		assertFalse(new File(work, "no").exists());
	}

	@Test
	public void appendString() throws IOException {
		File f = write(new File(work, "app.txt"), "a");
		assertTrue(FileWorker.appendStringToFile("b", f, false, null));
		assertEquals("ab", read(f));
		assertTrue(FileWorker.appendStringToFile("\nc\r\nd", f, false, EOL.LF));
		assertEquals("ab\nc\nd", read(f));
	}

	@Test
	public void appendStringCreatesMissingFileOnlyWhenAllowed() throws IOException {
		File f = new File(work, "new.txt");
		assertFalse(FileWorker.appendStringToFile("x", f, false, null));
		assertFalse(f.exists());
		assertTrue(FileWorker.appendStringToFile("x", f, true, null));
		assertEquals("x", read(f));
		assertFalse(FileWorker.appendStringToFile("x", null, true, null));
		assertFalse(FileWorker.appendStringToFile("x", new File(work, "no dir/x.txt"), true, null));
	}

	// ---------------------------------------------------------------- copy

	@Test
	public void copyFileCreatesTheDestinationFolders() throws IOException {
		File src = write(new File(work, "src.txt"), "content");
		File dest = new File(work, "a/b/c/dest copy.txt");
		assertEquals(dest, FileWorker.copyFile(src, dest, false));
		assertEquals("content", read(dest));
		assertEquals("content", read(src));
	}

	@Test
	public void copyFileOverwritesOrRenames() throws IOException {
		File src = write(new File(work, "src.txt"), "new");
		File dest = write(new File(work, "dest.txt"), "old");
		File result = FileWorker.copyFile(src, dest, false);
		assertEquals(new File(work, "dest(1).txt"), result);
		assertEquals("old", read(dest));
		assertEquals("new", read(result));
		assertEquals(dest, FileWorker.copyFile(src, dest, true));
		assertEquals("new", read(dest));
	}

	@Test
	public void copyOfMissingSourceReturnsNull() {
		assertNull(FileWorker.copyFile(new File(work, "missing.txt"), new File(work, "d.txt"), false));
	}

	@Test
	public void renameJavaObjFile() throws IOException {
		File fresh = new File(work, "fresh.txt");
		assertEquals(fresh, FileWorker.renameJavaObjFile(fresh));
		write(fresh, "x");
		File first = FileWorker.renameJavaObjFile(fresh);
		assertEquals(new File(work, "fresh(1).txt"), first);
		write(first, "x");
		assertEquals(new File(work, "fresh(2).txt"), FileWorker.renameJavaObjFile(fresh));
		assertFalse(new File(work, "fresh(2).txt").exists());
		// a numbered name counts from its base name
		assertEquals(new File(work, "fresh(2).txt"), FileWorker.renameJavaObjFile(first));
	}

	@Test
	public void renameJavaObjFileLooksOnlyAtTheName() throws IOException {
		File dotted = new File(work, "parent.with.dots");
		File folder = new File(dotted, "docs");
		folder.mkdirs();
		// no extension: no trailing dot, and the dots of the parent stay where they are
		assertEquals(new File(dotted, "docs(1)"), FileWorker.renameJavaObjFile(folder));
		File hidden = new File(dotted, ".gitignore");
		write(hidden, "x");
		assertEquals(new File(dotted, ".gitignore(1)"), FileWorker.renameJavaObjFile(hidden));
		File archive = new File(dotted, "data.tar.gz");
		write(archive, "x");
		assertEquals(new File(dotted, "data.tar(1).gz"), FileWorker.renameJavaObjFile(archive));
	}

	/** The backup of the updater goes to a folder that does not exist yet: it stopped every update */
	@Test
	public void copyDirectoryContentsCreatesTheDestination() throws IOException {
		File src = tmp.newFolder("from");
		write(new File(src, "a.txt"), "a");
		File dest = new File(tmp.getRoot(), "backup");
		FileWorker.copyDirectoryContents(src, dest);
		assertEquals("a", read(new File(dest, "a.txt")));
	}

	@Test
	public void copyDirectoryContentsTellsWhatWasNotCopied() throws IOException {
		File src = tmp.newFolder("news");
		write(new File(src, "a.txt"), "a");
		write(new File(src, "z.txt"), "z");
		File dest = tmp.newFolder("installed");
		assertTrue(new File(dest, "a.txt").mkdir()); // a folder in its place: the copy cannot succeed on any system
		try {
			FileWorker.copyDirectoryContents(src, dest);
			org.junit.Assert.fail("a partial copy was taken for a good one");
		} catch (IOException e) {
			assertTrue(e.getMessage(), e.getMessage().contains("a.txt"));
		}
		assertEquals("the others are copied anyway", "z", read(new File(dest, "z.txt")));
	}

	@Test
	public void theExtensionFilterIgnoresTheCase() throws IOException {
		File src = tmp.newFolder("photos");
		write(new File(src, "A.PNG"), "a");
		File dest = tmp.newFolder("vault");
		assertEquals("who imports tells when there was nothing", 0, FileWorker.copyDirectoryContents(src, dest, true, "none"));
		assertTrue(FileWorker.copyDirectoryContents(src, dest, true, "png") > 0);
		assertEquals("a", read(new File(dest, "A.PNG")));
	}

	@Test
	public void theHistoryForgetsTheFilesThatAreGone() throws IOException {
		FileHistory history = new FileHistory(10);
		File[] files = new File[4];
		for (int i = 0; i < files.length; i++) {
			files[i] = tmp.newFile("img" + i);
			history.addToHistory(files[i]);
		}
		assertTrue(files[0].delete());
		assertTrue(files[3].delete());
		history.removeUnexistingFromHistory();
		history.addToHistory(tmp.newFile("last"));
	}

	@Test
	public void copyDirectoryContentsCopiesFilesAndFolders() throws IOException {
		File src = tmp.newFolder("src");
		write(new File(src, "a.txt"), "a");
		File sub = new File(src, "sub");
		assertTrue(sub.mkdir());
		write(new File(sub, "b.txt"), "b");
		File dest = tmp.newFolder("dest");
		write(new File(dest, "a.txt"), "old");
		FileWorker.copyDirectoryContents(src, dest);
		assertEquals("a", read(new File(dest, "a.txt")));
		assertEquals("b", read(new File(dest, "sub/b.txt")));
	}

	@Test
	public void copyDirectoryContentsFilteredByExtension() throws IOException {
		assumeTrue("uses a backslash separator", File.separatorChar == '\\');
		File src = tmp.newFolder("src2");
		write(new File(src, "a.txt"), "a");
		write(new File(src, "b.log"), "b");
		File dest = tmp.newFolder("dest2");
		FileWorker.copyDirectoryContents(src, dest, true, "txt");
		assertEquals(Arrays.asList("a.txt"), sortedNames(dest));
		FileWorker.copyDirectoryContents(src, dest, false, "");
		assertEquals(Arrays.asList("a(1).txt", "a.txt", "b.log"), sortedNames(dest));
	}

	@Test
	public void copyDirStructureCopiesOnlyFolders() throws IOException {
		File src = tmp.newFolder("tree");
		assertTrue(new File(src, "x/y").mkdirs());
		assertTrue(new File(src, "z").mkdirs());
		write(new File(src, "x/file.txt"), "f");
		File dest = tmp.newFolder("dest");
		assertTrue(FileWorker.copyDirStructure(src, dest, true));
		File copy = new File(dest, "tree");
		assertTrue(new File(copy, "x/y").isDirectory());
		assertTrue(new File(copy, "z").isDirectory());
		assertFalse(new File(copy, "x/file.txt").exists());
		assertTrue(FileWorker.copyDirStructure(src, dest, true));
		assertTrue("second copy gets a unique root", new File(dest, "tree(1)/x/y").isDirectory());
	}

	@Test
	public void copyDirStructureRejectsMissingSourceAndDestinationInsideSource() throws IOException {
		File src = tmp.newFolder("tree2");
		try {
			FileWorker.copyDirStructure(new File(work, "missing"), work, true);
			fail();
		} catch (IOException expected) {
			// ok
		}
		File inside = new File(src, "inner");
		assertTrue(inside.mkdir());
		try {
			FileWorker.copyDirStructure(src, inside, true);
			fail();
		} catch (IOException expected) {
			// ok: infinite recursion avoided
		}
	}

	@Test
	public void copyFileIntoDirOverwriting() throws IOException {
		File src = write(new File(work, "doc.txt"), "v2");
		File dest = tmp.newFolder("target");
		write(new File(dest, "doc.txt"), "v1");
		File result = FileWorker.copyFileIntoDir(src, dest, true, tmp.newFolder("temp").getPath() + File.separator);
		assertEquals(new File(dest.getAbsolutePath(), "doc.txt"), result);
		assertEquals("v2", read(new File(dest, "doc.txt")));
	}

	@Test
	public void copyFileIntoDirKeepingTheExistingFile() throws IOException {
		File src = write(new File(work, "doc.txt"), "v2");
		File dest = tmp.newFolder("target2");
		write(new File(dest, "doc.txt"), "v1");
		File result = FileWorker.copyFileIntoDir(src, dest, false, tmp.newFolder("temp2").getPath() + File.separator);
		assertNotNull(result);
		assertEquals("v1", read(new File(dest, "doc.txt")));
		assertEquals("v2", read(new File(dest, "doc(1).txt")));
		assertEquals(new File(dest.getAbsolutePath(), "doc(1).txt"), result);
	}

	@Test
	public void copyFileIntoDirCreatesTheDestinationAndRejectsInvalidInput() throws IOException {
		File src = write(new File(work, "doc.txt"), "v");
		File dest = new File(work, "new target");
		assertNotNull(FileWorker.copyFileIntoDir(src, dest, true, work.getPath() + File.separator));
		assertEquals("v", read(new File(dest, "doc.txt")));
		assertNull(FileWorker.copyFileIntoDir(null, dest, true, ""));
		assertNull(FileWorker.copyFileIntoDir(src, null, true, ""));
		assertNull(FileWorker.copyFileIntoDir(new File(work, "missing"), dest, true, ""));
	}

	@Test
	public void moveDirectory() throws IOException {
		File src = tmp.newFolder("to move");
		write(new File(src, "f.txt"), "f");
		File target = new File(tmp.getRoot(), "moved");
		FileWorker.moveDirectory(src, target, StandardCopyOption.ATOMIC_MOVE);
		assertFalse(src.exists());
		assertEquals("f", read(new File(target, "f.txt")));
	}

	// ---------------------------------------------------------------- delete

	private File treeWithFilesAndFolders(String name) throws IOException {
		File root = tmp.newFolder(name);
		write(new File(root, "a.txt"), "a");
		write(new File(root, "b.log"), "b");
		File sub = new File(root, "sub");
		assertTrue(sub.mkdir());
		write(new File(sub, "c.txt"), "c");
		assertTrue(new File(sub, "deeper").mkdir());
		write(new File(sub, "deeper/d.log"), "d");
		return root;
	}

	@Test
	public void deleteRecursiveKeepsTheRootFolder() throws IOException {
		File root = treeWithFilesAndFolders("del1");
		assertTrue(FileWorker.deleteDirContentRecursive(root));
		assertTrue(root.isDirectory());
		assertEquals(0, root.list().length);
	}

	@Test
	public void deleteIncludingRootRemovesEverything() throws IOException {
		File root = treeWithFilesAndFolders("del2");
		assertTrue(FileWorker.deleteDirContentInclRoot(root));
		assertFalse(root.exists());
	}

	@Test
	public void deleteOfMissingFolderIsHarmless() {
		assertTrue(FileWorker.deleteDirContentRecursive(new File(work, "missing")));
		assertTrue(FileWorker.deleteDirContentInclRoot(new File(work, "missing")));
		assertTrue(FileWorker.deleteDirContent(new File(work, "missing")));
	}

	@Test
	public void deleteDirContentRemovesFilesButNotFolders() throws IOException {
		File root = treeWithFilesAndFolders("del3");
		assertTrue(FileWorker.deleteDirContent(root));
		assertEquals(Arrays.asList("sub"), sortedNames(root));
		assertTrue(new File(root, "sub/c.txt").exists());
	}

	@Test
	public void emptyDirContentFolderOnly() throws IOException {
		File root = treeWithFilesAndFolders("del4");
		assertTrue(FileWorker.emptyDirContentFolderOnly(root));
		assertEquals(Arrays.asList("sub"), sortedNames(root));
		assertTrue(new File(root, "sub/deeper").isDirectory());
		assertEquals(0, new File(root, "sub/deeper").list().length);
		assertFalse(FileWorker.emptyDirContentFolderOnly(new File(work, "missing")));
	}

	@Test
	public void emptyDirContentByExtensionDeletesRecursively() throws IOException {
		File root = treeWithFilesAndFolders("del5");
		DeleteFilesByExtensionDTO result = FileWorker.emptyDirContentByExt(root, "log");
		assertTrue(result.isEsit());
		assertFalse(result.isNothingFound());
		assertFalse(new File(root, "b.log").exists());
		assertFalse(new File(root, "sub/deeper/d.log").exists());
		assertTrue(new File(root, "a.txt").exists());
		assertTrue(new File(root, "sub/c.txt").exists());
	}

	@Test
	public void emptyDirContentByExtensionIgnoresTheCase() throws IOException {
		File root = treeWithFilesAndFolders("del5b");
		File photo = new File(root, "sub/PHOTO.JPG");
		File other = new File(root, "sub/notJPG");
		assertTrue(photo.createNewFile() && other.createNewFile());
		assertFalse(FileWorker.emptyDirContentByExt(root, "jpg, LOG").isNothingFound());
		assertFalse(photo.exists());
		assertFalse(new File(root, "b.log").exists());
		assertTrue("a name that only ends with those letters", other.exists());
		assertTrue(new File(root, "a.txt").exists());
	}

	@Test
	public void emptyDirContentByExtensionReportsWhatWasNotFound() throws IOException {
		File root = treeWithFilesAndFolders("del6");
		DeleteFilesByExtensionDTO result = FileWorker.emptyDirContentByExt(root, "zzz");
		assertTrue(result.isNothingFound());
		assertTrue(result.getNotFoundExtensionResult().contains("zzz"));
		assertEquals(Arrays.asList("a.txt", "b.log", "sub"), sortedNames(root));
	}

	/** Found in a folder and not in another one: it was found */
	@Test
	public void anExtensionFoundInOneFolderOnlyIsNotReportedAsMissing() throws IOException {
		File root = treeWithFilesAndFolders("del6b");
		assertTrue(new File(root, "empty/deeper").mkdirs());
		DeleteFilesByExtensionDTO result = FileWorker.emptyDirContentByExt(root, "txt, zzz");
		assertFalse(result.isNothingFound());
		assertEquals(Arrays.asList("zzz"), new java.util.ArrayList<String>(result.getNotFoundExtensionResult()));
	}

	@Test
	public void emptyDirContentByExtensionSupportsListsWithSpaces() throws IOException {
		File root = treeWithFilesAndFolders("del7");
		DeleteFilesByExtensionDTO result = FileWorker.emptyDirContentByExt(root, " txt , log ");
		assertFalse(result.isNothingFound());
		assertFalse(new File(root, "a.txt").exists());
		assertFalse(new File(root, "b.log").exists());
		assertFalse(new File(root, "sub/c.txt").exists());
	}

	@Test
	public void emptyDirContentByExtensionRejectsMissingRoot() {
		assertFalse(FileWorker.emptyDirContentByExt(null, "txt").isEsit());
		assertFalse(FileWorker.emptyDirContentByExt(new File(work, "missing"), "txt").isEsit());
	}

	// ---------------------------------------------------------------- listing / misc

	@Test
	public void allContentListsFilesOfEverySubfolder() throws IOException {
		File root = treeWithFilesAndFolders("list1");
		List<String> names = new ArrayList<String>();
		for (File f : FileWorker.getAllContent(root, CustomFileFilters.ALL_FOUND)) {
			names.add(f.getName());
		}
		Collections.sort(names);
		assertEquals(Arrays.asList("a.txt", "b.log", "c.txt", "d.log"), names);
		assertEquals(4, FileWorker.getAllContent(root, CustomFileFilters.FILE_ONLY).size());
		assertEquals("a pure directory filter never accepts files", 0, FileWorker.getAllContent(root, CustomFileFilters.DIR_ONLY).size());
	}

	@Test
	public void mkDirsAndCleanup() throws IOException {
		String a = new File(work, "m1/inner").getPath();
		String b = new File(work, "m 2").getPath();
		FileWorker.mkDirs(a, b);
		FileWorker.mkDirs((String[]) null);
		assertTrue(new File(a).isDirectory());
		assertTrue(new File(b).isDirectory());
		write(new File(a, "x.txt"), "x");
		write(new File(b, "y.txt"), "y");
		FileWorker.cleanupDirs(b);
		FileWorker.cleanupDirs((String[]) null);
		assertEquals(0, new File(b).list().length);
		assertTrue("not cleaned", new File(a, "x.txt").exists());
		assertArrayEquals(new String[0], new File(b).list());
	}

	// ---------------------------------------------------------------- never lose data

	@Test
	public void aFailedOverwriteLeavesTheOldContent() throws IOException {
		File f = write(new File(work, "keep.txt"), "precious");
		try {
			FileWorker.writeStringToFileEncoded("new", f, true, "no-such-charset");
			fail("IOException expected");
		} catch (IOException expected) {
			// ok
		}
		assertEquals("precious", read(f));
		assertEquals(Arrays.asList("keep.txt"), sortedNames(work));
	}

	@Test
	public void aWriteCutInTheMiddleLeavesACompleteCopy() throws IOException {
		File f = write(new File(work, "doc.txt"), "old");
		FileWorker.Opener real = FileWorker.overwriteOpener;
		FileWorker.overwriteOpener = target -> new java.io.FileOutputStream(target) {
			@Override
			public void write(byte[] b) throws IOException {
				super.write(b, 0, 2);
				throw new IOException("disk full");
			}
		};
		try {
			FileWorker.writeStringToFile("new content", f, true);
			fail("IOException expected: a cut file must never be reported as saved");
		} catch (IOException expected) {
			// ok
		} finally {
			FileWorker.overwriteOpener = real;
		}
		assertEquals("new content", read(new File(work, "doc.txt~.tmp")));
	}

	@Test
	public void aRefusedWriteLeavesTheFileAndNoCopy() throws IOException {
		File f = write(new File(work, "busy.txt"), "old");
		FileWorker.Opener real = FileWorker.overwriteOpener;
		FileWorker.overwriteOpener = target -> {
			throw new IOException("in use");
		};
		try {
			FileWorker.writeStringToFile("new", f, true);
			fail("IOException expected");
		} catch (IOException expected) {
			// ok
		} finally {
			FileWorker.overwriteOpener = real;
		}
		assertEquals("old", read(f));
		assertEquals(Arrays.asList("busy.txt"), sortedNames(work));
	}

	@Test
	public void overwritingAReadOnlyFileKeepsItReadOnly() throws IOException {
		File f = write(new File(work, "ro.txt"), "old and longer");
		assertTrue(f.setWritable(false));
		try {
			assertTrue(FileWorker.writeStringToFile("new", f, true));
			assertEquals("new", read(f));
			assertFalse(f.canWrite());
		} finally {
			f.setWritable(true);
		}
		assertEquals(Arrays.asList("ro.txt"), sortedNames(work));
	}

	@Test
	public void overwritingKeepsTheSameFileOnDisk() throws IOException {
		File f = write(new File(work, "one.txt"), "old");
		File hardLink = new File(work, "two.txt");
		java.nio.file.Files.createLink(hardLink.toPath(), f.toPath());
		assertTrue(FileWorker.writeStringToFile("new", f, true));
		assertEquals("the file is written, not replaced: links and permissions stay", "new", read(hardLink));
	}

	@Test
	public void copyOverItselfOrFromNothingKeepsTheDestination() throws IOException {
		File f = write(new File(work, "key.png"), "key");
		assertEquals(f, FileWorker.copyFile(f, f, true));
		assertEquals("key", read(f));
		assertNull(FileWorker.copyFile(new File(work, "missing.png"), f, true));
		assertEquals("key", read(f));
	}

	/** "Move here" deletes the original when it gets a file back: over itself it must get nothing */
	@Test
	public void aCopyIntoItsOwnFolderIsNotACopy() throws IOException {
		File f = write(new File(work, "only.txt"), "the only one");
		assertNull(FileWorker.copyFileIntoDir(f, work, true, work.getPath() + File.separator));
		assertEquals("the only one", read(f));
		assertEquals(new File(work, "only(1).txt"), FileWorker.copyFileIntoDir(f, work, false, work.getPath() + File.separator));
		assertEquals(Arrays.asList("only(1).txt", "only.txt"), sortedNames(work));
	}

	@Test
	public void aFailedCopyLeavesTheDestinationAndNoEmptyFile() throws Exception {
		assumeTrue(File.separatorChar == '\\');
		File source = write(new File(work, "source.txt"), "new"), other = tmp.newFolder("other");
		File old = write(new File(other, "source.txt"), "old");
		assertEquals(0, new ProcessBuilder("icacls", source.getPath(), "/deny", "*S-1-1-0:(RD)").start().waitFor()); // no permission to read it
		try {
			assertNull(FileWorker.copyFile(source, old, true));
			assertNull(FileWorker.copyFile(source, new File(other, "fresh.txt"), true));
			assertNull(FileWorker.copyFileIntoDir(source, other, true, work.getPath() + File.separator));
			assertNull("an empty copy taken for good would delete the original", FileWorker.copyFileIntoDir(source, other, false, work.getPath() + File.separator));
			try {
				FileWorker.copyDirectoryContents(work, other, true, "");
				fail("IOException expected");
			} catch (IOException expected) {
				// ok
			}
		} finally {
			new ProcessBuilder("icacls", source.getPath(), "/remove:d", "*S-1-1-0").start().waitFor();
		}
		assertEquals("old", read(old));
		assertEquals(Arrays.asList("source.txt"), sortedNames(other));
	}

	@Test
	public void aDestinationInUseIsNotReplacedAndNothingIsLeft() throws IOException {
		assumeTrue(File.separatorChar == '\\');
		File source = write(new File(work, "a.txt"), "new"), dest = write(new File(tmp.newFolder("busy"), "b.txt"), "old");
		try (java.nio.channels.FileChannel busy = java.nio.channels.FileChannel.open(dest.toPath(), java.nio.file.StandardOpenOption.READ,
				com.sun.nio.file.ExtendedOpenOption.NOSHARE_WRITE, com.sun.nio.file.ExtendedOpenOption.NOSHARE_DELETE)) {
			assertNull(FileWorker.copyFile(source, dest, true));
		}
		assertEquals("old", read(dest));
		assertEquals(Arrays.asList("b.txt"), sortedNames(dest.getParentFile()));
	}

	@Test
	public void copyReplacesAReadOnlyFile() throws IOException {
		File source = write(new File(work, "a.txt"), "new"), dest = write(new File(work, "b.txt"), "old");
		assertTrue(source.setLastModified(1000000000000L) && dest.setWritable(false));
		assertEquals(dest, FileWorker.copyFile(source, dest, true));
		assertEquals("new", read(dest));
		assertEquals(1000000000000L, dest.lastModified());
	}

	@Test(timeout = 20000)
	public void aLinkToItsOwnParentIsNotFollowedForEver() throws Exception {
		File root = treeWithFilesAndFolders("loop"), link = new File(root, "sub/back");
		if (File.separatorChar == '\\') {
			assertEquals(0, new ProcessBuilder("cmd", "/c", "mklink", "/J", link.getPath(), root.getPath()).inheritIO().start().waitFor());
		} else {
			java.nio.file.Files.createSymbolicLink(link.toPath(), root.toPath());
		}
		assertEquals(4, FileWorker.getAllContent(root, CustomFileFilters.ALL_FOUND).size());
		File copy = tmp.newFolder("structure");
		assertTrue(FileWorker.copyDirStructure(root, copy, true));
		assertEquals(Arrays.asList("deeper"), sortedNames(new File(copy, "loop/sub")));
		assertTrue(FileWorker.deleteDirContentInclRoot(root));
	}

	@Test
	public void settingsThatCannotBeProducedLeaveTheOldFile() throws IOException {
		File f = write(new File(work, "settings.ini"), "old");
		try {
			FileWorker.saveSafely(f, out -> {
				out.write(1);
				throw new IOException("half way");
			});
			fail("IOException expected");
		} catch (IOException expected) {
			// ok
		}
		assertEquals("old", read(f));
		FileWorker.saveSafely(f, out -> out.write("new".getBytes()));
		assertEquals("new", read(f));
		FileWorker.saveSafely(new File(work, "fresh.ini"), out -> out.write("x".getBytes()));
		assertEquals(Arrays.asList("fresh.ini", "settings.ini"), sortedNames(work));
	}

	/** A shared folder where the files can be changed but not added */
	/** Windows: a part of the file locked by another program lets it be neither replaced nor written */
	@Test
	public void aFileLockedByAnotherProgramKeepsItsContent() throws Exception {
		org.junit.Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
		File target = tmp.newFile("locked.txt"), source = tmp.newFile("source.txt");
		java.nio.file.Files.write(target.toPath(), "old content".getBytes());
		java.nio.file.Files.write(source.toPath(), "the new content is longer".getBytes());
		try (java.io.RandomAccessFile other = new java.io.RandomAccessFile(target, "rw")) {
			other.getChannel().lock();
			try {
				FileWorker.copyAndReplace(source, target);
				org.junit.Assert.fail();
			} catch (java.io.IOException expected) {
				// told
			}
			try {
				FileWorker.saveSafely(target, out -> out.write("new".getBytes()));
				org.junit.Assert.fail();
			} catch (java.io.IOException expected) {
				// told
			}
		}
		org.junit.Assert.assertEquals("old content", new String(java.nio.file.Files.readAllBytes(target.toPath())));
	}

	/** Windows: open in a program that lets nobody write it. It was told "damaged", and a copy stayed in the temporary folder at every try */
	@Test
	public void aFileThatCannotBeOpenedForWritingIsNotCalledDamaged() throws Exception {
		org.junit.Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
		File target = tmp.newFile("held.txt"), source = tmp.newFile("source.txt"), temp = new File(System.getProperty("java.io.tmpdir"));
		java.nio.file.Files.write(target.toPath(), "old content".getBytes());
		java.nio.file.Files.write(source.toPath(), "the new content".getBytes());
		java.util.Set<String> before = new java.util.HashSet<String>(java.util.Arrays.asList(temp.list((dir, name) -> name.startsWith("old"))));
		try (java.nio.channels.FileChannel other = java.nio.channels.FileChannel.open(target.toPath(), java.nio.file.StandardOpenOption.READ,
				com.sun.nio.file.ExtendedOpenOption.NOSHARE_WRITE, com.sun.nio.file.ExtendedOpenOption.NOSHARE_DELETE)) {
			for (boolean save : new boolean[] { true, false }) {
				try {
					if (save) {
						FileWorker.saveSafely(target, out -> out.write("new".getBytes()));
					} else {
						FileWorker.copyAndReplace(source, target);
					}
					org.junit.Assert.fail();
				} catch (java.io.IOException expected) {
					org.junit.Assert.assertFalse(expected.getMessage(), expected.getMessage().contains("damaged"));
				}
			}
		}
		org.junit.Assert.assertEquals("old content", new String(java.nio.file.Files.readAllBytes(target.toPath())));
		java.util.Set<String> after = new java.util.HashSet<String>(java.util.Arrays.asList(temp.list((dir, name) -> name.startsWith("old"))));
		after.removeAll(before);
		org.junit.Assert.assertTrue(after.toString(), after.isEmpty());
	}

	@Test
	public void aFolderWithoutNewFilesStillLetsTheOldOneBeOverwritten() throws Exception {
		File closed = tmp.newFolder("closed"), dest = write(new File(closed, "a.txt"), "old"), source = write(new File(work, "new.txt"), "new");
		boolean windows = File.separatorChar == '\\';
		if (windows) {
			assertEquals(0, new ProcessBuilder("icacls", closed.getPath(), "/deny", "*S-1-1-0:(WD,AD,DC)").start().waitFor());
		} else {
			assertTrue(closed.setWritable(false));
		}
		try {
			assumeTrue(!canCreateIn(closed)); // root can everywhere
			FileWorker.copyAndReplace(source, dest);
			assertEquals("new", read(dest));
			FileWorker.saveSafely(dest, out -> out.write("saved".getBytes()));
			assertEquals("saved", read(dest));
			try {
				FileWorker.copyAndReplace(new File(work, "missing.txt"), dest);
				fail("IOException expected");
			} catch (IOException expected) {
				assertEquals("the old content is still there", "saved", read(dest));
			}
			try {
				FileWorker.copyAndReplace(source, new File(closed, "another.txt"));
				fail("IOException expected");
			} catch (IOException expected) {
				assertEquals(Arrays.asList("a.txt"), sortedNames(closed));
			}
		} finally {
			if (windows) {
				new ProcessBuilder("icacls", closed.getPath(), "/remove:d", "*S-1-1-0").start().waitFor();
			} else {
				closed.setWritable(true);
			}
		}
	}

	private static boolean canCreateIn(File folder) {
		try {
			return File.createTempFile("try", null, folder).delete();
		} catch (IOException e) {
			return false;
		}
	}

	/** Another program is reading the file: on Windows it cannot be replaced, only written */
	@Test
	public void settingsInUseAreWrittenInPlace() throws IOException {
		File f = write(new File(work, "settings.ini"), "a longer old text");
		try (java.io.FileInputStream reader = new java.io.FileInputStream(f)) {
			FileWorker.saveSafely(f, out -> out.write("new".getBytes()));
		}
		assertEquals("new", read(f));
		assertEquals(Arrays.asList("settings.ini"), sortedNames(work));
	}

	@Test
	public void renameChangingOnlyTheCaseKeepsTheFile() throws IOException {
		File f = write(new File(work, "readme.txt"), "text");
		FileWorker.renameFile(f, new File(work, "README.txt"), false);
		assertEquals(Arrays.asList("README.txt"), sortedNames(work));
		assertEquals("text", read(new File(work, "README.txt")));
	}

	@Test
	public void renameNeverReplacesAFolder() throws IOException {
		File f = write(new File(work, "a"), "text");
		File folder = new File(work, "b");
		assertTrue(folder.mkdir());
		write(new File(folder, "inside.txt"), "x");
		try {
			FileWorker.renameFile(f, folder, true);
			fail("IOException expected");
		} catch (IOException expected) {
			// ok
		}
		assertEquals("text", read(f));
		assertTrue(new File(folder, "inside.txt").exists());
	}

	@Test
	public void anEmptyItemInTheExtensionsDoesNotDeleteEverything() throws IOException {
		File root = treeWithFilesAndFolders("ext1");
		write(new File(root, "notes"), "n");
		write(new File(root, "catalog"), "ends with log, but it is not a .log");
		FileWorker.emptyDirContentByExt(root, ",log, ,-");
		assertEquals(Arrays.asList("a.txt", "catalog", "notes", "sub"), sortedNames(root));
		FileWorker.emptyDirContentByExt(root, "*.txt");
		assertEquals(Arrays.asList("catalog", "notes", "sub"), sortedNames(root));
		FileWorker.emptyDirContentByExt(root, "");
		assertEquals("nothing specified: every file, as asked in the dialog", Arrays.asList("sub"), sortedNames(root));
	}

	@Test
	public void recursiveDeleteDoesNotFollowLinks() throws Exception {
		File outside = treeWithFilesAndFolders("outside");
		File root = tmp.newFolder("withLink");
		File link = new File(root, "link");
		if (File.separatorChar == '\\') {
			assertEquals(0, new ProcessBuilder("cmd", "/c", "mklink", "/J", link.getPath(), outside.getPath()).inheritIO().start().waitFor());
		} else {
			java.nio.file.Files.createSymbolicLink(link.toPath(), outside.toPath());
		}
		assertTrue(FileWorker.isFolderLink(link));
		assertFalse(FileWorker.isFolderLink(outside));
		FileWorker.emptyDirContentByExt(root, "txt");
		FileWorker.emptyDirContentFolderOnly(root);
		assertTrue(FileWorker.deleteDirContentInclRoot(root));
		assertFalse(root.exists());
		assertEquals(Arrays.asList("a.txt", "b.log", "sub"), sortedNames(outside));
		assertTrue(new File(outside, "sub/c.txt").exists());
	}

	/** Linux and Mac: what takes the place of a file is another file, it must not become readable by everybody or lose the right to run */
	@Test
	public void theReplacedFileKeepsItsPermissions() throws Exception {
		assumeTrue(java.nio.file.FileSystems.getDefault().supportedFileAttributeViews().contains("posix"));
		for (String permissions : new String[] { "rw-------", "rwxr-xr-x", "r--r--r--" }) {
			File source = write(new File(work, "source"), "new"), dest = write(new File(work, "dest"), "old");
			Files.setPosixFilePermissions(dest.toPath(), java.nio.file.attribute.PosixFilePermissions.fromString(permissions));
			FileWorker.copyAndReplace(source, dest);
			assertEquals("new", new String(Files.readAllBytes(dest.toPath()), StandardCharsets.UTF_8));
			String after = java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(dest.toPath()));
			assertEquals("a read only one becomes writable, as always", permissions.replaceFirst("^r-", "rw"), after);
			assertTrue(dest.delete());
		}
	}

	/** Windows does not let an open file be replaced: what could be overwritten before still can */
	@Test
	public void aFileOpenInAnotherProgramIsStillOverwritten() throws Exception {
		File source = write(new File(work, "new.log"), "new"), dest = write(new File(work, "open.log"), "old, longer");
		try (java.io.FileOutputStream open = new java.io.FileOutputStream(dest, true)) {
			FileWorker.copyAndReplace(source, dest);
		}
		assertEquals("new", new String(Files.readAllBytes(dest.toPath()), StandardCharsets.UTF_8));
		assertEquals("no copies left behind", 2, work.list().length);
	}

	@Test
	public void theTextAreaGetsExactlyTheLinesOfTheFile() throws Exception {
		String[][] cases = {{"a\nb", "a\nb"}, {"a\r\nb\r\n", "a\nb\n"}, {"a\rb\r\r\nc", "a\nb\n\nc"}, {"\n", "\n"}, {"", ""}, {"a\n\r\n", "a\n\n"}};
		for (String[] one : cases) {
			javax.swing.JTextArea area = new javax.swing.JTextArea();
			FileWorker.appendFileTxtArea(write(new File(work, "area.txt"), one[0]), area, true, EOL.LF, "UTF-8");
			assertEquals(one[1], area.getText());
		}
	}

	/** The old file was deleted before the new one was read */
	@Test
	public void aSourceThatCannotBeReadNeverCostsTheFileThatWasThere() throws Exception {
		assumeTrue(File.separatorChar == '\\');
		File source = write(new File(work, "key.png"), "new"), other = tmp.newFolder("other keys");
		File old = write(new File(other, "key.png"), "old");
		assertEquals(0, new ProcessBuilder("icacls", source.getPath(), "/deny", "*S-1-1-0:(RD)").start().waitFor()); // no permission to read it
		try {
			FileWorker.copyFile(source, old, true);
			assertTrue(old.isFile());
			assertEquals("old", read(old));
			FileWorker.copyFileIntoDir(source, other, true, work.getPath() + File.separator);
			assertTrue(old.isFile());
			assertEquals("old", read(old));
		} finally {
			new ProcessBuilder("icacls", source.getPath(), "/remove:d", "*S-1-1-0").start().waitFor();
		}
		assertEquals(Arrays.asList("key.png"), sortedNames(other));
	}
}
