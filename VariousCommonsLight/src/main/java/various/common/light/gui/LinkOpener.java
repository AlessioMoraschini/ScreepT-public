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
package various.common.light.gui;

import java.awt.Desktop;
import java.io.File;
import java.net.URI;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Opens the links found inside documents. The system does not only show what it is given: a {@code file:} link to a program, a script
 * or a shared folder of the Internet would run it. Web pages, mail and local documents open, everything else is refused.
 */
public final class LinkOpener {

	private static final Set<String> DOCUMENTS = new HashSet<String>(Arrays.asList("html", "htm", "xhtml", "txt", "md", "markdown", "log", "csv", "json",
			"xml", "pdf", "png", "jpg", "jpeg", "gif", "bmp", "webp", "svg", "ico", "mp3", "wav", "ogg", "mp4", "webm"));

	private LinkOpener() {
	}

	public static boolean isSafe(String link) {
		try {
			URI uri = new URI(link);
			String scheme = String.valueOf(uri.getScheme()).toLowerCase(Locale.ROOT);
			if ("http".equals(scheme) || "https".equals(scheme) || "mailto".equals(scheme)) {
				return true;
			}
			if (!"file".equals(scheme) || uri.getPath() == null || uri.getAuthority() != null && !uri.getAuthority().isEmpty()) {
				return false;
			}
			String path = uri.getPath().replace('\\', '/');
			if (path.startsWith("//")) {
				return false; // a folder of another computer
			}
			String name = path.substring(path.lastIndexOf('/') + 1);
			return new File(path).isDirectory() ? !name.toLowerCase(Locale.ROOT).endsWith(".app")
					: DOCUMENTS.contains(name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT));
		} catch (Exception e) {
			return false;
		}
	}

	/** @return false if the link was refused; an exception if the system could not open it */
	public static boolean open(String link) throws Exception {
		if (!isSafe(link)) {
			return false;
		}
		Desktop.getDesktop().browse(new URI(link));
		return true;
	}
}
