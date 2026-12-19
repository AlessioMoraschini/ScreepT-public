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
package updater.module.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

import updater.module.gui.PluginBatch.Op;
import updater.module.gui.PluginBatch.Outcome;
import updater.module.gui.PluginBatch.Result;
import updater.module.plugins.PluginDTO;
import updater.module.plugins.PluginManager;

/** Several plugins in one go: one that fails must not stop or undo the others. */
public class PluginBatchTest {

	static class FlakyManager extends PluginManager {
		final Map<String, PluginDTO> known = new HashMap<String, PluginDTO>();
		final List<String> calls = new ArrayList<String>();

		@Override
		public PluginDTO retrieveFromCache(String name) {
			return known.get(name);
		}

		@Override
		public boolean removePlugin(PluginDTO plugin, boolean updateAfterDelete) {
			calls.add("remove:" + plugin.getName() + ":" + updateAfterDelete);
			if (plugin.getName().startsWith("Locked")) {
				throw new IllegalStateException("file in use");
			}
			return !plugin.getName().startsWith("Refused");
		}

		@Override
		public PluginDTO downloadPlugin(PluginDTO plugin) throws Throwable {
			calls.add("download:" + plugin.getName());
			if (plugin.getName().startsWith("Offline")) {
				throw new java.io.IOException("no network");
			}
			return plugin;
		}

		@Override
		public PluginDTO installPlugin(PluginDTO plugin) throws Throwable {
			calls.add("install:" + plugin.getName());
			return plugin;
		}
	}

	private static PluginDTO plugin(String name, boolean installed, String installedVersion) {
		PluginDTO p = new PluginDTO("1.2.0", "http://x/" + name + ".zip", name + ".zip", "00");
		p.installationCompleted = installed;
		if (installed) {
			p.installedVersion = installedVersion;
		}
		return p;
	}

	@Test
	public void eachPluginIsDoneOnItsOwnAndAFailureDoesNotStopTheOthers() {
		FlakyManager m = new FlakyManager();
		List<PluginDTO> list = Arrays.asList(
				plugin("New", false, null),
				plugin("Offline", false, null),
				plugin("Old", true, "1.0.0"),
				plugin("Locked", true, "1.2.0"),
				plugin("Refused", true, "1.2.0"),
				plugin("Fine", true, "1.2.0"));
		for (PluginDTO p : list) {
			m.known.put(p.getName(), p);
		}
		List<Result> r = PluginBatch.run(m, list);
		assertEquals(6, r.size());
		assertEquals(Outcome.DONE, r.get(0).outcome);
		assertEquals(Op.INSTALL, r.get(0).op);
		assertEquals(Outcome.FAILED, r.get(1).outcome);
		assertTrue(r.get(1).detail, r.get(1).detail.contains("no network"));
		assertEquals(Outcome.DONE, r.get(2).outcome);
		assertEquals(Op.UPDATE, r.get(2).op);
		assertEquals(Outcome.FAILED, r.get(3).outcome);
		assertEquals(Outcome.FAILED, r.get(4).outcome);
		assertEquals(Outcome.DONE, r.get(5).outcome);
		assertEquals(Op.REMOVE, r.get(5).op);
		assertTrue(m.calls.contains("install:New.zip"));
		assertTrue(m.calls.contains("remove:Old.zip:true")); // an update = remove, the new version comes at the next start
		assertTrue(m.calls.contains("remove:Fine.zip:false"));
		assertFalse(PluginBatch.allDone(r));
		assertTrue(PluginBatch.report(r).contains("FAILED"));
	}

	@Test
	public void nothingToDoIsAnEmptyReport() {
		List<Result> r = PluginBatch.run(new FlakyManager(), new ArrayList<PluginDTO>());
		assertTrue(r.isEmpty());
		assertTrue(PluginBatch.allDone(r));
	}
}
