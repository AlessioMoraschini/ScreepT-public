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

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Starts other Java programs of ScreepT with the Java that is running now: the one of the PATH can be missing (ScreepT comes with
 * its own "jre" folder) or too old.
 */
public final class OwnJava {

	private static final boolean WINDOWS = File.separatorChar == '\\';

	private OwnJava() {
	}

	/**
	 * The running Java, "java" when it cannot be found. Not "javaw": when it cannot start the program it shows a window and stays
	 * there for ever, while "java" ends (and started from here it opens no console).
	 */
	static String executable() {
		File java = new File(new File(System.getProperty("java.home"), "bin"), WINDOWS ? "java.exe" : "java");
		return java.isFile() ? java.getAbsolutePath() : "java";
	}

	/** Its output is thrown away: with a pipe that nobody reads the program would stop as soon as the pipe is full */
	public static Process start(String... arguments) throws IOException {
		List<String> command = new ArrayList<>(Arrays.asList(arguments));
		command.add(0, executable());
		return new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(new File(WINDOWS ? "NUL" : "/dev/null")).start();
	}
}
