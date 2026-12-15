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
package utility;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import various.common.light.utility.hash.ChecksumHasher;
import various.common.light.utility.hash.HashingFunction;

/** Checking a file must not lock it: a plugin zip just checked is overwritten by the next download. */
public class ChecksumHasherLockTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	@Test
	public void aHashedFileCanBeOverwrittenAndDeletedAtOnce() throws Exception {
		File file = tmp.newFile("plugin.zip");
		try (FileOutputStream out = new FileOutputStream(file)) {
			out.write("first".getBytes(StandardCharsets.UTF_8));
		}
		String first = ChecksumHasher.getFileHashBuffered(file, HashingFunction.SHA512, true);
		assertEquals(128, first.length());

		// on Windows this failed with "user-mapped section open" until the garbage collector ran
		try (FileOutputStream out = new FileOutputStream(file)) {
			out.write("second".getBytes(StandardCharsets.UTF_8));
		}
		assertEquals(false, first.equals(ChecksumHasher.getFileHashBuffered(file, HashingFunction.SHA512, true)));
		assertTrue(file.delete());
	}
}
