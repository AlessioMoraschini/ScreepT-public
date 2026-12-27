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
package gui.commons.help;

/** The ids of the headings of ReadMe.html that the windows open: a test checks that each of them exists */
public final class GuideAnchors {

	/** The command line, with all its tools */
	public static final String CLI = "cli";

	public static final String HOME = "funcHomeAssistant";
	public static final String EDITOR = "funcEditorToolbar";
	public static final String CRYPTER = "funcScreeptSubMenu";
	public static final String CREEPT_RESEARCH = "funcCreeptResearch";
	public static final String LOG_SEARCH = "funcLogSearch";
	public static final String FILE_SEARCH = "funcFileSearch";
	public static final String SHELL = "funcShellInteractive";
	public static final String QUICK_NOTES = "funcQuickNotes";
	public static final String PREFS_GRAPHICS = "prefsGraphics";
	public static final String PREFS_GENERAL = "prefsGeneral";
	public static final String CONFIG_MANAGER = "toolConfigManager";
	public static final String PASSWORD = "toolPassword";
	public static final String HASH = "toolHash";
	public static final String NETWORK = "toolNetwork";
	public static final String HARDWARE = "toolHardware";
	public static final String KEY_VAULT = "toolKeyVault";
	public static final String KEY_GEN = "toolKeyGen";
	public static final String IMAGE_STUDIO = "toolImageStudio";
	public static final String COLOR_PICKER = "toolColorPicker";

	public static final String PUBLIC_KEYS = "toolPublicKeys";

	/** How the Secure chat works and how to use it (one to one and groups) */
	public static final String SECURE_CHAT = "funcSecureChat";

	/** The two pages of the speech studio */
	public static final String SPEECH_TO_AUDIO = "speechToAudio";
	public static final String SPEECH_TO_TEXT = "speechToText";

	private GuideAnchors() {
	}

	/** The how-to of one tool of the scpt command */
	public static String cliTool(String name) {
		return CLI + "-" + name;
	}
}
