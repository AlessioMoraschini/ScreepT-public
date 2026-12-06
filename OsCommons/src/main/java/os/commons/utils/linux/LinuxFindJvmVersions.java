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
package os.commons.utils.linux;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import various.common.light.utility.log.SafeLogger;

/**
 * @author amoraschini
 *
 */
public class LinuxFindJvmVersions {
	
	private static SafeLogger logger = new SafeLogger(LinuxFindJvmVersions.class);

	private static final String[] LIST_ALTERNATIVES = { "update-alternatives", "--list", "java" };
	private static final int TIMEOUT_SECONDS = 5;

	/**
	 * Homes of the Java alternatives of the system. Only the non interactive "--list" is used ("--config" waits for a choice on its
	 * input and never ends), with a time limit: looking for Java must never block the start. The usual folders are searched by
	 * {@code JvmLocator} anyway.
	 */
	public static ArrayList<String> CommandLineJavaAlternativesPaths() throws IOException{

		logger.info("Searching linux java alternatives with native command: " + String.join(" ", LIST_ALTERNATIVES));

		File output = File.createTempFile("screept-java-alternatives", ".txt");
		Process finder = null;
		try {
			ProcessBuilder builder = new ProcessBuilder(LIST_ALTERNATIVES);
			builder.redirectErrorStream(true);
			builder.redirectOutput(output);
			finder = builder.start();
			finder.getOutputStream().close();
			if (!finder.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
				logger.error("Java alternatives search timed out: skipped");
				return new ArrayList<>();
			}
			return homesFromList(Files.readAllLines(output.toPath(), Charset.defaultCharset()));

		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return new ArrayList<>();

		} finally {
			if (finder != null) {
				finder.destroy();
			}
			output.delete();
		}
	}

	/** Java homes of the lines ending with "/bin/java" (error messages and other lines are ignored), without duplicates */
	public static ArrayList<String> homesFromList(List<String> lines) {
		ArrayList<String> homes = new ArrayList<>();
		for (String line : lines) {
			String path = line.trim();
			if (!path.startsWith("/") || !path.endsWith("/bin/java")) {
				continue;
			}
			String home = path.substring(0, path.length() - "/bin/java".length());
			if (!home.isEmpty() && !homes.contains(home)) {
				homes.add(home);
			}
		}
		return homes;
	}
}
