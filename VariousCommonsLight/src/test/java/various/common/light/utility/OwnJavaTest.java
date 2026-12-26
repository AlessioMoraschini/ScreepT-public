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
package various.common.light.utility;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;

import org.junit.Test;

public class OwnJavaTest {

	@Test(timeout = 30000)
	public void theRunningJavaIsUsedAndItsOutputNeverBlocksIt() throws Exception {
		assertTrue(new File(OwnJava.executable()).isAbsolute());
		assertEquals(0, OwnJava.start("-XX:+PrintFlagsFinal", "-version").waitFor()); // hundreds of lines nobody reads
		assertEquals("ends, without a window that waits", 1, OwnJava.start("-jar", "missing-file.jar").waitFor());
	}
}
