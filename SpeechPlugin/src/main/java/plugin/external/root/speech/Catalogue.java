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

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import multimedia.conversion.speech.SpeechEngine.Choice;
import multimedia.conversion.speech.SpeechEngine.Download;
import multimedia.conversion.speech.SpeechEngine.Task;

/**
 * What can be downloaded, from whom and with which license. Every file is pinned to a version and to its SHA-256.
 * <p>
 * The voices are the ones trained again on free data only (piper-voices, October 2026 onwards). Not to be replaced with the ones
 * packed by sherpa-onnx or with older commits: those come from a base voice whose data are not free for every use.
 */
final class Catalogue {

	private static final String SHERPA = "https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/";
	private static final String VOICES = "https://huggingface.co/rhasspy/piper-voices/resolve/6992629d6fdfcf57cbf19cae34e747a532a390f6/";
	private static final String ESPEAK = "https://github.com/espeak-ng/espeak-ng/releases/download/1.52.0/espeak-ng.msi";
	/** The voices they were trained from: the license of these too has to be told */
	private static final String HIFI = "; from Hi-Fi TTS, CC BY 4.0";
	private static final String RDH = "; from RDH, CC0";

	static final String ENGINE_JAR = "engine/sherpa-onnx.jar";
	static final String NATIVE_JAR = "engine/native.jar";
	static final String ESPEAK_MSI = "espeak/espeak-ng.msi";

	/** A file of a part: where it comes from, where it goes (inside the folder of the engine), its SHA-256 */
	static final class Item {
		final String url;
		final String path;
		final String sha256;

		Item(String url, String path, String sha256) {
			this.url = url;
			this.path = path;
			this.sha256 = sha256;
		}
	}

	static final class Part extends Download {
		final List<Item> items;

		Part(String name, String license, String source, long bytes, Item... items) {
			super(name, license, source, bytes);
			this.items = Arrays.asList(items);
		}
	}

	static final class Voice {
		/** Starts with the code of the language: "it-paola" */
		final String id;
		/** Name of the language for eSpeak NG, null for the voice that reads pinyin */
		final String espeak;
		final Choice choice;
		final Part part;
		/** How much the sound and the length of the phonemes vary, as suggested by who made the voice */
		final float noise;
		final float noiseLength;

		Voice(String id, String espeak, Choice choice, Part part, float noise, float noiseLength) {
			this.id = id;
			this.espeak = espeak;
			this.choice = choice;
			this.part = part;
			this.noise = noise;
			this.noiseLength = noiseLength;
		}

		String folder() {
			return "voices/" + id + "/";
		}
	}

	private static final Map<String, Voice> VOICES_BY_ID = new LinkedHashMap<String, Voice>();
	private static final Map<String, Part> MODELS = new LinkedHashMap<String, Part>();

	static {
		voice("en-ljspeech", "en", "LJSpeech", "female", "en/en_US/ljspeech/high/en_US-ljspeech-high", "public domain", 114199011L,
				"5d4f08ba6a2a48c44592eed3ce56bf85e9de3dd4e20df90541ae68a8310c029a", "7e1f4634af596d83cca997fb7a931ba80b70f8a316a2655ee69c55365e0ace14", 0.667f, 0.333f);
		voice("en-norman", "en", "Norman", "male", "en/en_US/norman/medium/en_US-norman-medium", "public domain", 63531379L,
				"b9739443232a80a59c7d18810dd856899bf16a7964725f5ab81ea49b1351cb71", "6c2db7f558a4a8deb9fe822583c1c5105f6c4e834dd0f9de8ad17a888ee9fe1d", 0.667f, 0.8f);
		voice("en-kristin", "en", "Kristin", "female", "en/en_US/kristin/medium/en_US-kristin-medium", "public domain", 63531379L,
				"5849957f929cbf720c258f8458692d6103fff2f0e3d3b19c8259474bb06a18d4", "5681426d4aead22195de70531eeeeddb46493cfaffc5764b2ea3db73428b651c", 0.667f, 0.8f);
		voice("en-john", "en", "John", "male", "en/en_US/john/medium/en_US-john-medium", "public domain", 63531379L,
				"789c6c875726e627ddee93d51d8727859abe9c091c3d141591f4b83c2072e988", "af60f177b6b550f3d7a302720c0fb89e7f94a82b5dca464775ef63b1c69ba09a", 0.667f, 0.8f);
		voice("en-cori", "en-gb-x-rp", "Cori", "female_uk", "en/en_GB/cori/medium/en_GB-cori-medium", "CC BY 4.0 (Hi-Fi TTS, NVIDIA)", 63221984L,
				"2e0a55e140de672aa19b182602b407607bd2e6c35fc6020c0b1516053c02e995", "7204f5ead17759278419129290e51ebb414f09f7ac6cd0e567532592956bbbac", 0.5f, 0.333f);
		voice("it-paola", "it", "Paola", "female", "it/it_IT/paola/medium/it_IT-paola-medium", "CC0" + HIFI, 63221984L,
				"f9b8658aa8c01f8280aa88488f6e7643a639b6225a81514c40440a01f6364a20", "10e46e8534dd2d4051f1534ba6542f189f854454acea44a6d45ff464a83260fa", 0.5f, 0.333f);
		voice("it-serena", "it", "Serena", "female_synthetic", "it/it_IT/serena/high/it_IT-serena-high", "CC BY 4.0 (committa/serena-synthetic-it-27h)", 114204024L,
				"7462fbdf03727fb4c0c161286ad538fe6436b7e4b1c3059ef52930032475955f", "60597bac737a20766591fe24d1315df9a3811dc3509e69bc394cdee19eccbae7", 0.6f, 0.4f);
		voice("es-davefx", "es", "DaveFX", "male", "es/es_ES/davefx/medium/es_ES-davefx-medium", "CC0" + HIFI, 63221984L,
				"d2c9224e122321aac3c33343957fff4d0f465226cb74c66b0f520ca3f8c0dd07", "7d82d069eccca0f87963bd23c33166fe1ef6d24a6b231543931bfe692397f256", 0.5f, 0.333f);
		voice("es-ald", "es-419", "Ald", "male_mx", "es/es_MX/ald/medium/es_MX-ald-medium", "Unlicense" + RDH, 63221984L,
				"6ca4b9bc22b3fa19792c212822186fa0f34cb73c1bdced6be83e4038aa946e10", "94bd0137c7736b2b13ec5c04943e4a0a121b2793ad4bf20c64d625365839edc9", 0.5f, 0.333f);
		voice("fr-siwis", "fr", "SIWIS", "female", "fr/fr_FR/siwis/medium/fr_FR-siwis-medium", "CC BY 4.0 (SIWIS database, University of Edinburgh)" + HIFI, 63221984L,
				"b1d946fd68d0347155fa59bce0a018924abbef3c1561181db45ca463d83963ef", "3b3efdbcdcae930c40d8255527170ec5c87bf05e510b67f53d75fd028df40f43", 0.5f, 0.333f);
		voice("fr-gilles", "fr", "Gilles", "male", "fr/fr_FR/gilles/medium/fr_FR-gilles-medium", "CC0" + RDH, 63221984L,
				"a1708d16f17f16739921c50bec68178483f5e345d2b98109e3e7043843825cd5", "e52bc9064a48cea72e32c638b43e761b51160a915dd34be3e63057836e576e8b", 0.5f, 0.333f);
		voice("de-thorsten", "de", "Thorsten", "male", "de/de_DE/thorsten/medium/de_DE-thorsten-medium", "CC0" + HIFI, 63221984L,
				"fd270eb3d1ebf91d763f8a0f949b1b1bebdfefaea18c3aaf8577dd34536e064f", "e5bb7410dcbbcc0be6f4544f6bc66612b315ab5cb3099ec44bb46d860bc7cca9", 0.5f, 0.333f);
		voice("de-kerstin", "de", "Kerstin", "female", "de/de_DE/kerstin/medium/de_DE-kerstin-medium", "CC0" + HIFI, 63221984L,
				"c56d70475fb99248a20e60dafbcd107475e60d7e01deec18ba65201d288d015d", "cf620f4fa16400f7e49d16b08fda3979d50f12d245870c0657e3b2e7ebf05081", 0.5f, 0.333f);
		voice("pt-faber", "pt-br", "Faber", "male", "pt/pt_BR/faber/medium/pt_BR-faber-medium", "CC0" + HIFI, 63221984L,
				"75e913eb463db0b6ac7ddf68d3e4c9ac19ace36dc3b710a81039b448352b8ffc", "6b6801319e5a70aa4d75c63343515f55d1cd671ecd1ac511586bc16216812261", 0.5f, 0.333f);
		voice("pt-cadu", "pt-br", "Cadu", "male", "pt/pt_BR/cadu/medium/pt_BR-cadu-medium", "CC0" + RDH, 63221984L,
				"d5a662e3f606d5a49dd29ba9ce90c304ae45dd9543f8b0c773bcb0de282499de", "28c27ae86debf5e304176c5be533bbb3a483e456f42272eeb7dbfede48dae741", 0.5f, 0.333f);
		voice("pt-jeff", "pt-br", "Jeff", "male", "pt/pt_BR/jeff/medium/pt_BR-jeff-medium", "CC0" + RDH, 63221984L,
				"82ddcdb01a0342f078bd89ce2815eda27185818d15e15f06fb9a72ac3bce94e1", "8dc6e33760a02bc217ae83f8a8ede973c08b0e46c240f48f7f9fb9f0dbe45e0b", 0.5f, 0.333f);
		voice("zh-chaowen", null, "Chaowen", "female", "zh/zh_CN/chaowen/medium/zh_CN-chaowen-medium", "CC0" + HIFI, 63221984L,
				"83a5268616ad0aa2d3e2b67158824b5e23b24e0973473ce28859c059457b824e", "48477042ba5f07dc1f10ac535a25f21bb6a0f9c40581d2f6d0ce5f51a1d347a6", 0.5f, 0.333f);
		model("small", "8f3c18b358db4d1f2fc1eae49d75cd20989e4309", 375_485_327L, "4cbe7b22fa9026b843b60a68640c747de05bafb1a11b57edc0e66c232d9f33a9",
				"acad50b5c782696e91b55914cc5ab4f756f1532f76e22aa6fc615f39fb69a8ee");
		model("base", "bb53ee204431c90d314c1cc08d28d23e5b7927cc", 160_609_290L, "0b8fb1304b6109976038efff5ace81720e00386f3ff6b54ee8c75291ca0a1e11",
				"9759d217388a01b3a4c7c15533201067b48ae819c4daafc8624e64b9409dc02d");
	}

	static final Part ESPEAK_WINDOWS = new Part("eSpeak NG 1.52", "GPL 3", "github.com/espeak-ng/espeak-ng", 12_765_862L,
			new Item(ESPEAK, ESPEAK_MSI, "7f673c709ea5dd579d3b5ebb98688cc575328a6ab7438d2bc405b88cedaeafb9"));

	private Catalogue() {
	}

	private static void voice(String id, String espeak, String name, String description, String path, String license, long bytes, String modelHash,
			String configHash, float noise, float noiseLength) {
		String folder = "voices/" + id + "/";
		Part part = new Part(name + " (" + id.substring(0, 2) + ")", license, "huggingface.co/rhasspy/piper-voices", bytes,
				new Item(VOICES + path + ".onnx", folder + "download.onnx", modelHash),
				new Item(VOICES + path + ".onnx.json", folder + "voice.json", configHash));
		VOICES_BY_ID.put(id, new Voice(id, espeak, new Choice(id, name, "speech.voice_" + description), part, noise, noiseLength));
	}

	private static void model(String size, String commit, long bytes, String encoderHash, String decoderHash) {
		String source = "huggingface.co/csukuangfj/sherpa-onnx-whisper-" + size;
		String url = "https://" + source + "/resolve/" + commit + "/" + size + "-";
		String folder = "whisper/" + size + "/";
		MODELS.put(size, new Part("Whisper " + size, "MIT", source, bytes, new Item(url + "encoder.int8.onnx", folder + "encoder.onnx", encoderHash),
				new Item(url + "decoder.int8.onnx", folder + "decoder.onnx", decoderHash),
				new Item(url + "tokens.txt", folder + "tokens.txt", "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126")));
	}

	static List<String> languages() {
		Set<String> result = new LinkedHashSet<String>();
		for (String id : VOICES_BY_ID.keySet()) {
			result.add(id.substring(0, 2));
		}
		return new ArrayList<String>(result);
	}

	static List<Choice> voices(String language) {
		List<Choice> result = new ArrayList<Choice>();
		for (Voice voice : VOICES_BY_ID.values()) {
			if (voice.id.startsWith(language + "-")) {
				result.add(voice.choice);
			}
		}
		return result;
	}

	static List<Choice> models() {
		List<Choice> result = new ArrayList<Choice>();
		for (String id : MODELS.keySet()) {
			result.add(new Choice(id, MODELS.get(id).name, "speech.model_" + id));
		}
		return result;
	}

	static Voice voice(String id) {
		Voice voice = VOICES_BY_ID.get(id);
		if (voice == null) {
			throw new IllegalArgumentException("Unknown voice: " + id);
		}
		return voice;
	}

	/** Name of this computer in the files of sherpa-onnx, null when there is none for it */
	static String platform(String os, String arch) {
		String system = os.toLowerCase(Locale.ROOT);
		boolean arm = arch.equals("aarch64") || arch.equals("arm64");
		if (!arm && !arch.equals("amd64") && !arch.equals("x86_64")) {
			return null; // also a 32 bit Java on a 64 bit system
		}
		if (system.startsWith("windows")) {
			return arm ? "win-arm64" : "win-x64";
		}
		if (system.contains("mac")) {
			return arm ? "osx-aarch64" : "osx-x64";
		}
		return system.contains("linux") ? arm ? "linux-aarch64" : "linux-x64" : null;
	}

	static Part engine(String platform) {
		String hash;
		long bytes;
		switch (platform) {
		case "win-x64":
			hash = "016f0c7b3412e7d0e701b96bf5cad6ceb01192759ef0e56ad03e872959a1e804";
			bytes = 8_784_831L;
			break;
		case "win-arm64":
			hash = "7dbc53ed8c919f129a4717adb9f0074586ca43080d0dbb199b47af7d36755ceb";
			bytes = 8_352_549L;
			break;
		case "linux-x64":
			hash = "86cf220f4020e0a921066a6cc0b20b35d706d560f1ef1b6071da0f72f7662fbf";
			bytes = 11_421_286L;
			break;
		case "linux-aarch64":
			hash = "f0f7859d78879f06a7628ee847a68de7e77382f90dc7618ee3887af15d9fec63";
			bytes = 14_073_429L;
			break;
		case "osx-x64":
			hash = "5c64dd17d85b87c76269a09be6d543fe2ffa083ed14824f218d880fdc829c574";
			bytes = 11_650_054L;
			break;
		case "osx-aarch64":
			hash = "6c5236d7304ccbd48440b415e5da5e8e9f38b0f1be46a297e703ed2399202b92";
			bytes = 10_254_320L;
			break;
		default:
			throw new IllegalArgumentException(platform);
		}
		return new Part("sherpa-onnx 2.0.4", "Apache 2.0 (ONNX Runtime: MIT)", "github.com/k2-fsa/sherpa-onnx", bytes + 202_123L,
				new Item(SHERPA + "sherpa-onnx-jvm-2.0.4.jar", ENGINE_JAR, "fcafcfc2f038d3b6837f6169fb1a1ff58fa67d75dc1461b0045a9f40669df899"),
				new Item(SHERPA + "sherpa-onnx-native-lib-" + platform + "-2.0.4.jar", NATIVE_JAR, hash));
	}

	/** Everything the task needs with that voice or model, downloaded or not */
	static List<Part> needed(Task task, String choice, String platform) {
		List<Part> parts = new ArrayList<Part>();
		parts.add(engine(platform));
		if (task == Task.DICTATE) {
			parts.add(MODELS.get(choice));
			return parts;
		}
		Voice voice = voice(choice);
		if (voice.espeak != null && platform.startsWith("win")) {
			parts.add(ESPEAK_WINDOWS);
		}
		parts.add(voice.part);
		return parts;
	}

	/** Written when the part is downloaded, checked and ready: without it the part is downloaded again */
	static File marker(File home, Part part) {
		String first = part.items.get(0).path;
		return new File(home, first.substring(0, first.lastIndexOf('/')) + "/" + part.items.get(0).sha256.substring(0, 12) + ".ok");
	}
}
