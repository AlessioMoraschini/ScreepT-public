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
package various.common.light.files.watcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.Callable;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Real file system events: every check is repeated until the expected change shows up (or a timeout) */
public class FileChangeMonitorTest {

	private static final long TIMEOUT_MS = 10000;

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private File root;
	private final ArrayList<FileChangeMonitor> monitors = new ArrayList<FileChangeMonitor>();

	@Before
	public void root() throws IOException {
		root = tmp.newFolder("watched").getCanonicalFile();
	}

	@After
	public void closeWatchers() throws IOException {
		for (FileChangeMonitor m : monitors) {
			if (m.watchService != null) {
				m.watchService.close();
			}
		}
	}

	private FileChangeMonitor monitor(ArrayList<File> initial) {
		FileChangeMonitor m = new FileChangeMonitor(root, initial);
		monitors.add(m);
		return m;
	}

	private static ArrayList<File> list(File... files) {
		return new ArrayList<File>(Arrays.asList(files));
	}

	private File file(String name, String text) throws IOException {
		File f = new File(root, name);
		Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
		return f;
	}

	/** Accumulates the checks until the condition holds or the time is over */
	private ChangeDTO collect(Callable<ChangeDTO> check, java.util.function.Predicate<ChangeDTO> done) throws Exception {
		ChangeDTO all = new ChangeDTO();
		long end = System.currentTimeMillis() + TIMEOUT_MS;
		while (System.currentTimeMillis() < end) {
			all.update(check.call());
			if (done.test(all)) {
				break;
			}
			Thread.sleep(50);
		}
		return all;
	}

	@Test
	public void changesCreationsAndDeletionsOfAMonitoredFileAreReportedOnce() throws Exception {
		File a = file("a.txt", "1");
		FileChangeMonitor m = monitor(list(a));
		file("a.txt", "22");
		ChangeDTO changed = collect(m::checkForEverithing, c -> !c.changedFiles.isEmpty());
		assertEquals(Collections.singletonList(a), changed.changedFiles);

		assertTrue(a.delete());
		ChangeDTO removed = collect(m::checkForEverithing, c -> !c.removedFiles.isEmpty());
		assertEquals(Collections.singletonList(a), removed.removedFiles);
		assertFalse("a deleted file is not monitored any more", m.monitoredFileList.contains(a));
	}

	@Test
	public void filesNotMonitoredAreIgnored() throws Exception {
		File a = file("a.txt", "1");
		FileChangeMonitor m = monitor(list(a));
		file("other.txt", "x");
		file("a.txt", "2");
		ChangeDTO changes = collect(m::checkForEverithing, c -> !c.changedFiles.isEmpty());
		assertEquals(Collections.singletonList(a), changes.changedFiles);
		assertTrue("the creation of other.txt is not reported: " + changes, changes.addedFiles.isEmpty());
	}

	@Test
	public void everythingInsideAMonitoredFolderCountsAndCreationsAreNotRepeated() throws Exception {
		file("one.txt", "1");
		file("two.txt", "2");
		FileChangeMonitor m = monitor(new ArrayList<File>());
		assertTrue(m.addFileToMonitorList(root));
		File created = file("new.png", "img");
		ChangeDTO changes = collect(m::checkForEverithing, c -> !c.addedFiles.isEmpty());
		assertEquals(Collections.singletonList(created), changes.addedFiles);
		assertTrue(new File(root, "one.txt").delete());
		ChangeDTO removed = collect(m::checkForEverithing, c -> !c.removedFiles.isEmpty());
		assertEquals(Collections.singletonList(new File(root, "one.txt")), removed.removedFiles);
	}

	@Test
	public void anEmptyListReportsNothing() throws Exception {
		FileChangeMonitor m = monitor(null);
		assertTrue(m.monitoredFileList.isEmpty());
		file("x.txt", "1");
		Thread.sleep(300);
		ChangeDTO changes = m.checkForEverithing();
		assertTrue(changes.toString(), changes.addedFiles.isEmpty() && changes.changedFiles.isEmpty());
	}

	@Test
	public void flagsTurnOffKinds() throws Exception {
		File a = file("a.txt", "1");
		FileChangeMonitor m = new FileChangeMonitor(root, list(root), false, true, false);
		monitors.add(m);
		assertFalse(m.isDEL_FLAG());
		assertTrue(m.isMOD_FLAG());
		assertFalse(m.isNEW_FLAG());
		file("created.txt", "c");
		file("a.txt", "2");
		ChangeDTO changes = collect(m::checkForEverithing, c -> c.changedFiles.contains(a));
		assertTrue(changes.toString(), changes.addedFiles.isEmpty());
		assertTrue(changes.changedFiles.contains(a));
		m.setMOD_FLAG(false);
		m.setNEW_FLAG(true);
		m.setDEL_FLAG(true);
		assertTrue(m.isNEW_FLAG() && m.isDEL_FLAG() && !m.isMOD_FLAG());
		file("a.txt", "3");
		Thread.sleep(300);
		assertTrue("events of a kind turned off after the start are ignored", m.checkForEverithing().changedFiles.isEmpty());
	}

	@Test
	public void oneFileIsCheckedWhateverTheMonitoredList() throws Exception {
		File target = file("t.txt", "1");
		FileChangeMonitor m = monitor(null);
		file("t.txt", "2");
		file("noise.txt", "n");
		ChangeDTO changes = collect(() -> m.checkForFile(new File(root, "./t.txt")), c -> !c.changedFiles.isEmpty());
		assertEquals(Collections.singletonList(target), changes.changedFiles);
		assertTrue(changes.addedFiles.isEmpty());
		assertTrue(target.delete());
		assertTrue(collect(() -> m.checkForFile(target), c -> !c.removedFiles.isEmpty()).isRemoved(target));
		file("t.txt", "back");
		assertTrue(collect(() -> m.checkForFile(target), c -> !c.addedFiles.isEmpty()).isAdded(target));
		assertTrue(m.checkForFile(null).changedFiles.isEmpty());
	}

	@Test
	public void aMissingRootCannotBeWatchedAndReportsNothing() throws Exception {
		FileChangeMonitor m = new FileChangeMonitor(new File(root, "missing"), null);
		assertNull(m.watchKeyAll);
		assertTrue(m.checkForEverithing().addedFiles.isEmpty());
		assertTrue(m.checkForFile(new File(root, "missing/x")).changedFiles.isEmpty());
	}

	@Test
	public void initialFoldersBringTheirContent() throws IOException {
		File sub = new File(root, "sub/deeper");
		assertTrue(sub.mkdirs());
		File inner = new File(sub, "f.txt");
		assertTrue(inner.createNewFile());
		FileChangeMonitor m = monitor(list(new File(root, "sub")));
		assertTrue(m.monitoredFileList.containsAll(Arrays.asList(new File(root, "sub"), sub, inner)));
		m.addFolderContent(null);
		m.addFolderContent(inner);
		assertEquals(3, m.monitoredFileList.size());
	}

	@Test
	public void theMonitoredListIsEdited() {
		FileChangeMonitor m = monitor(null);
		File a = new File(root, "a");
		File b = new File(root, "b");
		assertFalse(m.addFileToMonitorList(null));
		assertTrue(m.addFileToMonitorList(a));
		assertFalse("already there", m.addFileToMonitorList(a));
		assertTrue(m.addFileToMonitorList(b));
		assertFalse(m.removeFromListener((File) null));
		assertTrue(m.removeFromListener(a));
		assertTrue("not there: still fine", m.removeFromListener(a));
		assertEquals(Collections.singletonList(b), m.monitoredFileList);
		assertFalse(m.removeFromListener((java.util.Collection<File>) null));
		assertFalse(m.removeFromListener(new ArrayList<File>()));
		assertTrue(m.removeFromListener(Arrays.asList(b)));
		assertTrue(m.monitoredFileList.isEmpty());
		m.addFileToMonitorList(a);
		assertTrue(m.removeAllFromListener());
		assertTrue(m.monitoredFileList.isEmpty());
	}

	@Test
	public void aFileIsCleanedFromEveryKindOfChange() {
		File f = new File("f");
		ChangeDTO c = new ChangeDTO();
		c.changedFiles.add(f);
		c.addedFiles.add(f);
		c.removedFiles.add(f);
		c.changedFiles.add(new File("g"));
		assertSame(c, FileChangeMonitor.cleanDtoFromFile(c, f));
		assertEquals(Collections.singletonList(new File("g")), c.changedFiles);
		assertTrue(c.addedFiles.isEmpty() && c.removedFiles.isEmpty());
	}

	@Test
	public void aClosedMonitorReportsNothingAndNeverFails() throws Exception {
		File a = new File(root, "a.txt");
		FileChangeMonitor m = monitor(new ArrayList<File>(Collections.singletonList(a)));
		assertFalse(m.isClosed());
		m.close();
		m.close();
		assertTrue(m.isClosed());
		assertFalse("the system watch is given back", m.watchKeyAll.isValid());
		Files.write(a.toPath(), "x".getBytes(StandardCharsets.UTF_8));
		assertTrue(m.checkForFile(a).addedFiles.isEmpty());
		assertTrue(m.checkForEverithing().addedFiles.isEmpty());
	}

	@Test
	public void canonicalFallsBackToTheAbsolutePath() {
		assertEquals(new File("bad\u0000name").getAbsoluteFile(), FileChangeMonitor.canonical(new File("bad\u0000name")));
		assertEquals(root, FileChangeMonitor.canonical(new File(root, "x/..")));
	}
}
