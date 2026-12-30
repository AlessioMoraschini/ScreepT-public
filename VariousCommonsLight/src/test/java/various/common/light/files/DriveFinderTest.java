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
package various.common.light.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Folders stand for the disks: the real Google Drive is never touched */
public class DriveFinderTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private File drive;
	private File other;

	@Before
	public void disks() throws Exception {
		drive = tmp.newFolder("H");
		other = tmp.newFolder("D");
		assertTrue(new File(drive, "Il mio Drive/Work/notes").mkdirs());
		assertTrue(new File(drive, ".shortcut-targets-by-id/newcode/Band/Tabs").mkdirs());
		assertTrue(new File(other, "Il mio Drive/Work/only here").mkdirs());
	}

	private File find(String path) {
		return DriveFinder.findBelow(path, new File[] { other, drive });
	}

	@Test
	public void theSamePathIsFoundWhereTheDiskIsNow() {
		assertEquals(new File(drive, "Il mio Drive/Work/notes"), find("Il mio Drive\\Work\\notes"));
		assertNull("a disk that is not Google Drive is not tried", find("Il mio Drive\\Work\\only here"));
		assertNull(find("Il mio Drive\\Work\\gone"));
	}

	@Test
	public void theMainFolderCanHaveTheNameOfAnotherLanguage() {
		assertEquals(new File(drive, "Il mio Drive/Work"), find("My Drive\\Work"));
	}

	@Test
	public void aSharedFolderIsFoundUnderAnotherCode() {
		assertEquals(new File(drive, ".shortcut-targets-by-id/newcode/Band/Tabs"), find(".shortcut-targets-by-id\\oldcode\\Band\\Tabs"));
	}

	@Test
	public void anExistingFileIsItself() {
		assertEquals(drive, DriveFinder.find(drive));
		assertNull(DriveFinder.find(null));
		assertFalse(DriveFinder.isAway(drive));
	}

	@Test
	public void onlyAMissingDiskIsAway() {
		String home = "C:\\Users\\me";
		assertFalse("deleted from the disk of the user", DriveFinder.isAway("C:\\gone\\folder", home));
		assertFalse(DriveFinder.isAway("/home/me/gone/folder", "/home/me"));
		assertTrue(DriveFinder.isAway("/media/me/usb-that-is-not-there/folder", "/home/me"));
		if (File.separatorChar == '\\') {
			String free = null;
			for (char letter = 'Z'; letter > 'D' && free == null; letter--) {
				free = new File(letter + ":\\").exists() ? null : letter + ":\\";
			}
			assertTrue(DriveFinder.isAway(free + "Il mio Drive\\Work", home));
		}
	}
}
