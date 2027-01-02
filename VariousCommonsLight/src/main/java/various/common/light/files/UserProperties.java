/**
 *
 * =========================================================================================
 *  Copyright (C) 2019-2027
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

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Properties;

/** Lists of the user kept in a properties file: a file that is damaged, or cannot be read now, is never written over. */
public final class UserProperties {

	private UserProperties() {
	}

	/**
	 * @return what the file holds, nothing if there is no file, null if the file is damaged (empty or filled with zeros by a crash, or broken by hand)
	 * @throws IOException if it cannot be read now, for example because another program holds it
	 */
	public static Properties read(File file) throws IOException {
		Properties p = new Properties();
		if (!file.exists()) {
			return p;
		}
		byte[] bytes = Files.readAllBytes(file.toPath());
		boolean damaged = bytes.length == 0;
		for (byte b : bytes) {
			damaged |= b == 0;
		}
		if (damaged) {
			return null;
		}
		try {
			p.load(new ByteArrayInputStream(bytes));
			return p;
		} catch (IllegalArgumentException e) { // a broken unicode escape
			return null;
		}
	}

	/** Writes the file; a damaged one is first copied beside. If the file there cannot be read now nothing is written. */
	public static void save(File file, Properties p, String comment) throws IOException {
		if (read(file) == null && file.length() > 0) {
			Files.copy(file.toPath(), new File(file.getAbsoluteFile().getParentFile(), file.getName() + ".unreadable-" + System.currentTimeMillis()).toPath());
		}
		FileWorker.saveSafely(file, out -> p.store(out, comment));
	}
}
