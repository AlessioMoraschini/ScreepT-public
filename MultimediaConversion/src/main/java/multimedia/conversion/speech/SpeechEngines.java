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
package multimedia.conversion.speech;

/** The speech engine in use: the one of the plugin, none when it is not installed */
public final class SpeechEngines {

	private static volatile SpeechEngine current;
	private static IPluginSpeech source;

	private SpeechEngines() {
	}

	/** The plugins are searched more than once: the engine already there, that may be working, is kept */
	public static synchronized void register(IPluginSpeech plugin) {
		if (current == null) {
			current = plugin.createSpeechEngine();
			source = plugin;
		}
	}

	/** An engine for a long work: it can be stopped, and works at the same time, without touching the shared one. Null without the plugin. */
	public static synchronized SpeechEngine another() {
		return source == null ? null : source.createSpeechEngine();
	}

	/** Null without the plugin */
	public static SpeechEngine get() {
		return current;
	}
}
