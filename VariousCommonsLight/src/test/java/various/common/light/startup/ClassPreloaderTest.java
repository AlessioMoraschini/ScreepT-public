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
package various.common.light.startup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;

public class ClassPreloaderTest {

	static boolean initialized;

	static class Noisy {
		static {
			initialized = true;
		}
	}

	@Test
	public void missingNamesAreSkippedAndNothingIsInitialized() {
		int loaded = ClassPreloader.load(Arrays.asList("not.there.AnyMore", Noisy.class.getName(), "java.util.ArrayList"), new AtomicInteger(),
				getClass().getClassLoader());
		assertEquals(2, loaded);
		assertFalse("loading must not run the static code: the order of the start would change", initialized);
	}

	@Test
	public void aMissingListIsNotAProblem() {
		assertTrue(ClassPreloader.read("/startup/does-not-exist.txt", ClassPreloaderTest.class).isEmpty());
		ClassPreloader.start("/startup/does-not-exist.txt", ClassPreloaderTest.class);
	}
}
