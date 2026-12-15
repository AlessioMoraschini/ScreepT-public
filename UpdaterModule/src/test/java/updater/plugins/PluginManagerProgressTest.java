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
package updater.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The general bar of a multiple plugin download counts the finished plugins only. */
public class PluginManagerProgressTest {

	@Test
	public void theGeneralBarIsNeverFullWhileAPluginIsDownloading() throws Exception {
		java.lang.reflect.Method percent = updater.module.plugins.PluginManager.class.getDeclaredMethod("overallPercentBefore", int.class, int.class);
		percent.setAccessible(true);

		assertEquals("a single plugin starts from zero", 0, percent.invoke(null, 1, 1));
		assertEquals(0, percent.invoke(null, 1, 4));
		assertEquals(25, percent.invoke(null, 2, 4));
		assertEquals(75, percent.invoke(null, 4, 4));
		for (int total = 1; total <= 20; total++) {
			for (int position = 1; position <= total; position++) {
				assertTrue((int) percent.invoke(null, position, total) < 100);
			}
		}
	}
}
