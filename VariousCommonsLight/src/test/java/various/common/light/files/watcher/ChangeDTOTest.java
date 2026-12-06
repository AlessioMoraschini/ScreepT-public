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
import java.util.Arrays;

import org.junit.Test;

public class ChangeDTOTest {

	private final File a = new File("dir/a.txt");
	private final File b = new File("dir/b.txt");
	private final File c = new File("dir/c.txt");

	private ChangeDTO dto() {
		ChangeDTO d = new ChangeDTO();
		d.changedFiles.add(a);
		d.addedFiles.add(b);
		d.removedFiles.add(c);
		return d;
	}

	@Test
	public void filesAreFoundByTheirCanonicalPathWhateverTheSpelling() throws IOException {
		ChangeDTO d = dto();
		File aOtherSpelling = new File("dir/../dir/./a.txt");
		assertSame(a, d.findChangedFile(aOtherSpelling));
		assertSame(b, d.findAddeddFile(b.getAbsoluteFile()));
		assertSame(c, d.findRemovedFile(c));
		assertTrue(d.isChanged(aOtherSpelling));
		assertTrue(d.isAdded(b));
		assertTrue(d.isRemoved(c));
		assertFalse(d.isChanged(b));
		assertFalse(d.isAdded(c));
		assertFalse(d.isRemoved(a));
		assertNull(d.findChangedFile(b));
		assertNull(d.findAddeddFile(null));
		assertFalse(d.isChanged(null));
	}

	@Test
	public void anyChangeTypeLooksAtTheThreeLists() throws IOException {
		ChangeDTO d = dto();
		assertTrue(d.isAnyChangeType(a));
		assertTrue(d.isAnyChangeType(b));
		assertTrue(d.isAnyChangeType(c));
		assertFalse(d.isAnyChangeType(new File("dir/none")));
	}

	@Test
	public void updateAddsOnlyWhatIsMissing() {
		ChangeDTO d = dto();
		ChangeDTO other = new ChangeDTO();
		other.changedFiles.addAll(Arrays.asList(a, b));
		other.addedFiles.add(b);
		other.removedFiles.addAll(Arrays.asList(a, c));
		d.update(other);
		assertEquals(Arrays.asList(a, b), d.changedFiles);
		assertEquals(Arrays.asList(b), d.addedFiles);
		assertEquals(Arrays.asList(c, a), d.removedFiles);
	}

	@Test
	public void textListsTheThreeKinds() {
		String text = dto().toString();
		assertTrue(text, text.contains("changedFiles=[" + a + "]"));
		assertTrue(text, text.contains("addedFiles=[" + b + "]"));
		assertTrue(text, text.contains("removedFiles=[" + c + "]"));
		assertEquals("ChangeDTO [changedFiles=[], addedFiles=[], removedFiles=[]]", new ChangeDTO().toString());
	}
}
