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
package various.common.light.cli;

import java.io.OutputStream;
import java.io.PrintStream;

/**
 * One tool of the command line: {@code scpt <name> [options]}. Tools live in the module that owns their engine and are found
 * by {@link Scpt} through their class name, so a tool that is not on the class path simply is not listed.
 * Rules for every tool: data on {@code out} (UTF-8), messages on {@code err}, exit code 0 = done, 1 = nothing found / negative
 * answer, 2 = error or wrong usage; secrets never come from the arguments.
 */
public interface CliTool {

	/** The word after {@code scpt}: lower case, no spaces */
	String name();

	/** One line for {@code scpt --help} */
	String summary();

	/** Runs the tool; never calls {@code System.exit}. {@code --help} is handled by the tool itself. */
	int run(String[] args, OutputStream out, PrintStream err);
}
