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

import java.io.OutputStream;
import java.io.PrintStream;

import various.common.light.cli.CliTool;

/** {@code scpt path}: puts the scpt command in the PATH of the user, or takes it out (the same as the CLI button of the Shell window) */
public class PathCliTool implements CliTool {

	static final String USAGE = String.join(System.lineSeparator(),
			"scpt path - add scpt to the PATH of your user, or remove it",
			"",
			"USAGE",
			"  scpt path status     is scpt in the PATH, and which ScreepT does it start",
			"  scpt path add        add it (no administrator rights; Windows: user PATH, Linux/macOS: ~/.local/bin)",
			"  scpt path remove     remove only what scpt path add wrote",
			"",
			"Terminals that are already open must be reopened to see the change.",
			"",
			"EXIT CODE",
			"  0 done, 1 nothing to do / not installed, 2 error",
			"");

	@Override
	public String name() {
		return "path";
	}

	@Override
	public String summary() {
		return "add scpt to the PATH of your user, or remove it";
	}

	@Override
	public int run(String[] args, OutputStream out, PrintStream err) {
		PrintStream o = new PrintStream(out, false);
		try {
			if (args.length == 0 || "-h".equals(args[0]) || "--help".equals(args[0])) {
				o.print(USAGE);
				return args.length == 0 ? 2 : 0;
			}
			CliPathManager manager = new CliPathManager(CliPathManager.defaultBinDir());
			switch (args[0]) {
			case "status": {
				CliPathManager.Status s = manager.status();
				switch (s.state) {
				case INSTALLED:
					o.println("scpt is in the PATH: " + s.folder);
					return 0;
				case OTHER_FOLDER:
					o.println("scpt is in the PATH but starts another ScreepT: " + s.folder + "  (scpt path add updates it)");
					return 1;
				case NOT_INSTALLED:
					o.println("scpt is not in the PATH (scpt path add)");
					return 1;
				case ERROR:
					err.println("scpt path: cannot read the PATH of your user: " + s.detail);
					return 2;
				default:
					err.println("scpt path: the launchers of ScreepT were not found: run it from an installed ScreepT");
					return 2;
				}
			}
			case "add":
				return report(manager.install(), o, err);
			case "remove":
				return report(manager.uninstall(), o, err);
			default:
				err.println("scpt path: unknown action \"" + args[0] + "\". Try scpt path --help");
				return 2;
			}
		} finally {
			o.flush();
		}
	}

	private static int report(CliPathManager.Result r, PrintStream out, PrintStream err) {
		switch (r.outcome) {
		case INSTALLED:
		case UPDATED:
			out.println("scpt added to the PATH" + (r.detail == null ? "" : " (" + r.detail + " changed)") + ". Reopen your terminals.");
			return 0;
		case ALREADY_INSTALLED:
			out.println("scpt is already in the PATH");
			return 1;
		case REMOVED:
			out.println("scpt removed from the PATH. Reopen your terminals.");
			return 0;
		case NOT_INSTALLED:
			out.println("scpt was not in the PATH");
			return 1;
		case FOREIGN_FILE:
			err.println("scpt path: " + r.detail + " is not a launcher of ScreepT: left untouched");
			return 2;
		case UNAVAILABLE:
			err.println("scpt path: the launchers of ScreepT were not found: run it from an installed ScreepT");
			return 2;
		default:
			err.println("scpt path: " + r.detail);
			return 2;
		}
	}
}
