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
package plugin.external.root.speech;

import java.util.ArrayList;
import java.util.List;

import javax.swing.ImageIcon;

import multimedia.conversion.speech.IPluginSpeech;
import multimedia.conversion.speech.SpeechEngine;
import plugin.external.arch.PluginAbstractParent;

/** Reading aloud and dictation for the file editor of ScreepT */
public class SpeechPlugin extends PluginAbstractParent implements IPluginSpeech {

	@Override
	public SpeechEngine createSpeechEngine() {
		return new SherpaEngine();
	}

	@Override
	public String getVersion() {
		return "2.0.0";
	}

	@Override
	public boolean isTestPlugin() {
		return false;
	}

	@Override
	public String getPluginZipName() {
		return "TextToSpeech.zip";
	}

	@Override
	public String getPluginName() {
		return "Speech Plugin";
	}

	@Override
	public String getDescription() {
		return "Reads texts aloud and writes down what you say, in 7 languages and without sending anything to the internet: file editor, Tools menu";
	}

	@Override
	public List<String> getWarnings() {
		List<String> warnings = new ArrayList<String>();
		warnings.add("This plugin is only compatible from ScreepT version 0.9.129");
		warnings.add("Voices and models are downloaded on request, each with its own free license");
		return warnings;
	}

	@Override
	public ImageIcon getMenuIcon() {
		return null;
	}
}
