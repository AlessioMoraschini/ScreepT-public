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
package various.common.light.runtime.javascript;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class JsRunnerTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();
	private final JsRunner runner = new JsRunner();

	@Before
	public void engine() {
		Assume.assumeTrue("no JavaScript in this Java", runner.engine != null);
	}

	@Test
	public void theScriptsOfTheFolderRun() throws Exception {
		Files.write(tmp.newFile("lib.js").toPath(), "var loaded = 'yes';".getBytes("UTF-8"));
		runner.initRunnerFromFolderLib(tmp.getRoot().getPath());
		assertEquals("yes", runner.engine.get("loaded"));
	}

	/** It ran every file of the folder in use: the one of a user who started ScreepT from there */
	@Test
	public void withoutTheFolderNothingRuns() throws Exception {
		Path here = Files.createTempFile(Paths.get(""), "jsrunner", ".js");
		try {
			Files.write(here, "var stranger = 'ran';".getBytes("UTF-8"));
			File missing = new File(tmp.getRoot(), "missing");
			runner.initRunnerFromFolderLib(missing);
			runner.initRunnerFromFolderLib(missing.getPath());
			runner.initRunnerFromFolderLib(here.toFile()); // a file is not a folder
			assertNull(runner.engine.get("stranger"));
			runner.initRunnerFromFolderLib((File) null);
			runner.initRunnerFromFolderLib((String) null);
			assertNull(runner.engine.get("stranger"));
		} finally {
			Files.delete(here);
		}
	}
}
