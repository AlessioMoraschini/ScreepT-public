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
package os.commons.om;

import java.util.Locale;

/** Operating system the application runs on, read from the system properties (or given, for tests). */
public class OSinfo {

	private final String osArch;
	private final String osName;
	private final String osNameShort;
	private final String osVersion;
	private final OSenum osEnum;

	public OSinfo() {
		this(System.getProperty("os.name"), System.getProperty("os.arch"), System.getProperty("os.version"));
	}

	/** An OS described by its name ("Windows 11", "Linux", "Mac OS X"...), architecture and version */
	public OSinfo(String osName, String osArch, String osVersion) {
		this.osName = osName;
		this.osArch = osArch;
		this.osVersion = osVersion;
		this.osNameShort = (osName == null ? "generic" : osName).toLowerCase(Locale.ENGLISH);
		this.osEnum = osEnumOf(osNameShort);
	}

	public boolean isWindows() {
		return osEnum == OSenum.Windows;
	}

	public boolean isLinux() {
		return osEnum == OSenum.Linux;
	}

	public boolean isMac() {
		return osEnum == OSenum.MacOS;
	}

	public boolean isOther() {
		return osEnum == OSenum.OTHER;
	}

	/** "darwin" contains "win": the Mac check comes first */
	static OSenum osEnumOf(String lowerName) {
		if (lowerName.contains("mac") || lowerName.contains("darwin")) {
			return OSenum.MacOS;
		} else if (lowerName.contains("win")) {
			return OSenum.Windows;
		} else if (lowerName.contains("nux")) {
			return OSenum.Linux;
		}
		return OSenum.OTHER;
	}

	public String getOsArch() {
		return osArch;
	}

	public String getOsName() {
		return osName;
	}

	public String getOsVersion() {
		return osVersion;
	}

	public String getOsNameShort() {
		return osNameShort;
	}

	public OSenum getOsEnum() {
		return osEnum;
	}
}
