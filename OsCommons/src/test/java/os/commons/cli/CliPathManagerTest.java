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
 *	 http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the
 * License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language governing permissions
 * and limitations under the License.
 */
package os.commons.cli;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import os.commons.cli.CliPathManager.Outcome;
import os.commons.cli.CliPathManager.State;

/** The PATH manager on fake backends: never the real registry or the real startup files of the user */
public class CliPathManagerTest {

	/** "No answer" read as "no PATH" would write the PATH again with our entry only */
	@Test
	public void onlyAnExplicitAnswerOfPowerShellIsBelieved() throws Exception {
		assertEquals("NONE", CliPathManager.PowerShellEnv.answer("#< CLIXML\nscpt>NONE\n<Objs/>"));
		assertEquals("REG_SZ:QQ==", CliPathManager.PowerShellEnv.answer("scpt>REG_SZ:QQ=="));
		for (String none : new String[] { "", "NONE", "#< CLIXML", "Cannot invoke method. Only core types are supported: NONE" }) {
			try {
				CliPathManager.PowerShellEnv.answer(none);
				org.junit.Assert.fail(none);
			} catch (java.io.IOException expected) {
				// the PATH is not touched
			}
		}
	}

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	/** A registry in memory */
	static class FakeEnv implements CliPathManager.WindowsEnv {
		String type, path, var;
		int writes;

		FakeEnv(String type, String path) {
			this.type = type;
			this.path = path;
		}

		@Override
		public String[] readPath() throws IOException {
			return path == null ? null : new String[] { type, path };
		}

		@Override
		public String readVar(String name) {
			return var;
		}

		@Override
		public void write(String pathType, String pathValue, String varName, String varValue) {
			type = pathType;
			path = pathValue;
			var = varValue;
			writes++;
		}
	}

	private CliPathManager win(File bin, FakeEnv env) throws IOException {
		return new CliPathManager(bin, true, false, env, tmp.newFolder("homeWin" + System.nanoTime()), null, null);
	}

	private File bin() throws IOException {
		File root = tmp.newFolder("ScreepT root" + System.nanoTime());
		File bin = new File(root, "bin");
		assertTrue(bin.mkdirs());
		return bin;
	}

	@Test
	public void windowsInstallKeepsOtherEntriesAndAddsOnlyTheVariable() throws Exception {
		File bin = bin();
		FakeEnv env = new FakeEnv("REG_EXPAND_SZ", "C:\\Tools;%USERPROFILE%\\bin;C:\\Java\\bin");
		CliPathManager m = win(bin, env);
		assertEquals(State.NOT_INSTALLED, m.status().state);

		assertEquals(Outcome.INSTALLED, m.install().outcome);
		assertEquals("C:\\Tools;%USERPROFILE%\\bin;C:\\Java\\bin;%SCREEPT_CLI%", env.path);
		assertEquals("REG_EXPAND_SZ", env.type);
		assertEquals(bin.getAbsolutePath(), env.var);
		assertEquals(State.INSTALLED, m.status().state);

		// idempotent: no second write
		int writes = env.writes;
		assertEquals(Outcome.ALREADY_INSTALLED, m.install().outcome);
		assertEquals(writes, env.writes);
	}

	@Test
	public void windowsMovedFolderIsReportedAndUpdated() throws Exception {
		File bin = bin();
		FakeEnv env = new FakeEnv("REG_EXPAND_SZ", "C:\\Tools;%SCREEPT_CLI%");
		env.var = "D:\\OldScreepT\\bin";
		CliPathManager m = win(bin, env);
		assertEquals(State.OTHER_FOLDER, m.status().state);
		assertEquals("D:\\OldScreepT\\bin", m.status().folder);

		assertEquals(Outcome.UPDATED, m.install().outcome);
		assertEquals("C:\\Tools;%SCREEPT_CLI%", env.path);
		assertEquals(bin.getAbsolutePath(), env.var);
	}

	@Test
	public void windowsRemoveTouchesOnlyOurEntry() throws Exception {
		File bin = bin();
		FakeEnv env = new FakeEnv("REG_EXPAND_SZ", "C:\\Tools;%SCREEPT_CLI%;%JAVA_HOME%\\bin");
		env.var = bin.getAbsolutePath();
		CliPathManager m = win(bin, env);

		assertEquals(Outcome.REMOVED, m.uninstall().outcome);
		assertEquals("C:\\Tools;%JAVA_HOME%\\bin", env.path);
		assertNull(env.var);
		assertEquals(Outcome.NOT_INSTALLED, m.uninstall().outcome);
	}

	@Test
	public void windowsPlainStringPathGetsTheLiteralFolderAndKeepsItsType() throws Exception {
		File bin = bin();
		FakeEnv env = new FakeEnv("REG_SZ", "C:\\Tools;C:\\100%real");
		CliPathManager m = win(bin, env);

		assertEquals(Outcome.INSTALLED, m.install().outcome);
		assertEquals("REG_SZ", env.type);
		assertEquals("C:\\Tools;C:\\100%real;" + bin.getAbsolutePath(), env.path);
		assertNull(env.var);
		assertEquals(State.INSTALLED, m.status().state);
		assertEquals(Outcome.REMOVED, m.uninstall().outcome);
		assertEquals("C:\\Tools;C:\\100%real", env.path);
	}

	@Test
	public void windowsPlainStringPathWithoutPercentBecomesExpandable() throws Exception {
		File bin = bin();
		FakeEnv env = new FakeEnv("REG_SZ", "C:\\Tools;C:\\Java");
		assertEquals(Outcome.INSTALLED, win(bin, env).install().outcome);
		assertEquals("REG_EXPAND_SZ", env.type);
		assertEquals("C:\\Tools;C:\\Java;%SCREEPT_CLI%", env.path);
		assertEquals(bin.getAbsolutePath(), env.var);
	}

	@Test
	public void windowsMissingPathIsCreated() throws Exception {
		FakeEnv env = new FakeEnv(null, null);
		CliPathManager m = win(bin(), env);
		assertEquals(Outcome.INSTALLED, m.install().outcome);
		assertEquals("%SCREEPT_CLI%", env.path);
		assertEquals("REG_EXPAND_SZ", env.type);
	}

	@Test
	public void windowsDuplicatesAndCaseAreRecognised() throws Exception {
		File bin = bin();
		FakeEnv env = new FakeEnv("REG_SZ", bin.getAbsolutePath().toUpperCase() + "\\");
		assertEquals(State.INSTALLED, win(bin, env).status().state);
	}

	// ============================================================ Linux and macOS

	private CliPathManager posix(File bin, File home, String shell, String path, boolean mac) {
		return new CliPathManager(bin, false, mac, null, home, shell, path);
	}

	@Test
	public void posixInstallWritesWrapperAndBlockOnlyWhenLocalBinIsMissingFromPath() throws Exception {
		File bin = bin();
		File home = tmp.newFolder("home1");
		File zshrc = new File(home, ".zshrc");
		Files.write(zshrc.toPath(), "export A=1".getBytes(StandardCharsets.UTF_8));
		CliPathManager m = posix(bin, home, "/bin/zsh", "/usr/bin:/bin", false);

		CliPathManager.Result r = m.install();
		assertEquals(Outcome.INSTALLED, r.outcome);
		assertEquals(zshrc.getPath(), r.detail);
		File wrapper = new File(home, ".local/bin/scpt");
		assertTrue(wrapper.isFile());
		String w = new String(Files.readAllBytes(wrapper.toPath()), StandardCharsets.UTF_8);
		assertFalse(w.contains("\r"));
		assertTrue(w.startsWith("#!/bin/sh\n# scpt-wrapper"));
		assertTrue(w.contains("exec sh '" + new File(bin, "scpt").getPath() + "' \"$@\""));
		String rc = new String(Files.readAllBytes(zshrc.toPath()), StandardCharsets.UTF_8);
		assertTrue(rc.startsWith("export A=1\n# >>> scpt (ScreepT) >>>\n"));
		assertEquals(State.INSTALLED, m.status().state);

		// second time: nothing is added twice (the PATH of the test still lacks ~/.local/bin)
		m.install();
		rc = new String(Files.readAllBytes(zshrc.toPath()), StandardCharsets.UTF_8);
		assertEquals(rc.indexOf("# >>> scpt"), rc.lastIndexOf("# >>> scpt"));

		// uninstall: wrapper gone, the rest of the file as it was
		assertEquals(Outcome.REMOVED, m.uninstall().outcome);
		assertFalse(wrapper.exists());
		assertEquals("export A=1\n", new String(Files.readAllBytes(zshrc.toPath()), StandardCharsets.UTF_8));
		assertEquals(Outcome.NOT_INSTALLED, m.uninstall().outcome);
	}

	@Test
	public void posixDoesNotTouchStartupFilesWhenPathAlreadyHasLocalBin() throws Exception {
		File bin = bin();
		File home = tmp.newFolder("home2");
		CliPathManager m = posix(bin, home, "/bin/bash", "/usr/bin" + File.pathSeparator + home.getPath() + "/.local/bin", false);
		CliPathManager.Result r = m.install();
		assertEquals(Outcome.INSTALLED, r.outcome);
		assertNull(r.detail);
		assertFalse(new File(home, ".bashrc").exists());
	}

	@Test
	public void posixRefusesToOverwriteAForeignScpt() throws Exception {
		File bin = bin();
		File home = tmp.newFolder("home3");
		File wrapper = new File(home, ".local/bin/scpt");
		assertTrue(wrapper.getParentFile().mkdirs());
		Files.write(wrapper.toPath(), "#!/bin/sh\necho mine\n".getBytes(StandardCharsets.UTF_8));
		CliPathManager m = posix(bin, home, "/bin/bash", "", false);

		assertEquals(Outcome.FOREIGN_FILE, m.install().outcome);
		assertEquals(Outcome.FOREIGN_FILE, m.uninstall().outcome);
		assertEquals("#!/bin/sh\necho mine\n", new String(Files.readAllBytes(wrapper.toPath()), StandardCharsets.UTF_8));
	}

	@Test
	public void posixOtherFolderIsDetectedAndUpdated() throws Exception {
		File oldBin = bin(), newBin = bin();
		File home = tmp.newFolder("home4");
		String path = "/usr/bin" + File.pathSeparator + home.getPath() + "/.local/bin";
		assertEquals(Outcome.INSTALLED, posix(oldBin, home, "/bin/bash", path, false).install().outcome);
		CliPathManager m = posix(newBin, home, "/bin/bash", path, false);
		assertEquals(State.OTHER_FOLDER, m.status().state);
		assertEquals(Outcome.UPDATED, m.install().outcome);
		assertEquals(State.INSTALLED, m.status().state);
	}

	@Test
	public void posixShellPicksTheStartupFile() throws Exception {
		File home = tmp.newFolder("home5");
		File bin = bin();
		assertEquals(new File(home, ".zshrc"), posix(bin, home, "/usr/bin/zsh", "", false).rcFile());
		assertEquals(new File(home, ".bashrc"), posix(bin, home, "/bin/bash", "", false).rcFile());
		assertEquals(new File(home, ".bash_profile"), posix(bin, home, "/bin/bash", "", true).rcFile());
		assertEquals(new File(home, ".config/fish/conf.d/scpt.fish"), posix(bin, home, "/usr/bin/fish", "", false).rcFile());
		assertEquals(new File(home, ".profile"), posix(bin, home, "/bin/dash", "", false).rcFile());
		assertEquals(new File(home, ".profile"), posix(bin, home, null, "", false).rcFile());
	}

	@Test
	public void unreadableRegistryIsAnErrorWithItsReason() throws Exception {
		FakeEnv broken = new FakeEnv("REG_SZ", "C:\\x") {
			@Override
			public String[] readPath() throws IOException {
				throw new IOException("PowerShell failed: blocked");
			}
		};
		CliPathManager.Status s = win(bin(), broken).status();
		assertEquals(State.ERROR, s.state);
		assertEquals("PowerShell failed: blocked", s.detail);
	}

	@Test
	public void withoutLaunchersNothingIsDone() throws Exception {
		CliPathManager m = new CliPathManager(null, true, false, new FakeEnv("REG_SZ", "C:\\x"), tmp.newFolder("h6"), null, null);
		assertEquals(State.UNAVAILABLE, m.status().state);
		assertEquals(Outcome.UNAVAILABLE, m.install().outcome);
	}

	/** The startup file of the shell belongs to the user: a full disk or a crash must not cut it */
	@Test
	public void posixReplacesTheStartupFileAndNeverWritesItInPlace() throws Exception {
		File home = tmp.newFolder("home7"), rc = new File(home, ".bashrc"), link = new File(tmp.getRoot(), "link"); // the link changes too when the file is written in place
		Files.write(rc.toPath(), "export A=1\n".getBytes(StandardCharsets.UTF_8));
		Files.createLink(link.toPath(), rc.toPath());
		assertEquals(Outcome.INSTALLED, posix(bin(), home, "/bin/bash", "/usr/bin", false).install().outcome);
		assertTrue(new String(Files.readAllBytes(rc.toPath()), StandardCharsets.UTF_8).startsWith("export A=1\n# >>> scpt"));
		assertEquals("export A=1\n", new String(Files.readAllBytes(link.toPath()), StandardCharsets.UTF_8));
	}
}
