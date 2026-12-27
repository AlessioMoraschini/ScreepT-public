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
import java.io.IOException;
import java.lang.reflect.Array;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * The few calls to sherpa-onnx, by reflection: its jar is downloaded by the user together with the engine, so ScreepT needs no new
 * library, not even to be compiled.
 */
final class Sherpa {

	private static final String PACKAGE = "com.k2fsa.sherpa.onnx.";

	private Sherpa() {
	}

	/** ONNX Runtime first and by its full path: Windows has an old one of its own, and would use that */
	static void load(File folder) throws IOException {
		String[] runtime = folder.list((dir, name) -> name.contains("onnxruntime"));
		if (runtime == null || runtime.length == 0) {
			throw new IOException("onnxruntime not found in " + folder);
		}
		System.load(new File(folder, runtime[0]).getAbsolutePath());
		System.load(new File(folder, System.mapLibraryName("sherpa-onnx-jni")).getAbsolutePath());
		try {
			Class.forName(PACKAGE + "LibraryLoader").getMethod("setAutoLoadEnabled", boolean.class).invoke(null, false);
		} catch (ReflectiveOperationException e) {
			throw new IOException(e);
		}
	}

	static Object voice(String folder, boolean lexicon, float noise, float noiseLength, int threads) throws IOException {
		Object vits = build("OfflineTtsVitsModelConfig", "setModel", folder + "model.onnx", "setTokens", folder + "tokens.txt",
				"setLexicon", lexicon ? folder + "lexicon.txt" : "", "setNoiseScale", noise, "setNoiseScaleW", noiseLength);
		Object model = build("OfflineTtsModelConfig", "setVits", vits, "setNumThreads", threads, "setDebug", false);
		return create("OfflineTts", build("OfflineTtsConfig", "setModel", model));
	}

	/** @param phonemes null when the voice reads the text by itself */
	static Object speak(Object voice, String text, int[][] phonemes, float speed) throws IOException {
		Object options = create("GenerationConfig", null);
		call(options, "setSpeed", speed);
		if (phonemes != null) {
			call(options, "setPhonemeCodepoints", new Object[] { phonemes });
		}
		return call(voice, "generateWithConfig", text, options);
	}

	static Object recognizer(String folder, String language, int threads) throws IOException {
		Object whisper = build("OfflineWhisperModelConfig", "setEncoder", folder + "encoder.onnx", "setDecoder", folder + "decoder.onnx",
				"setLanguage", language, "setTask", "transcribe");
		Object model = build("OfflineModelConfig", "setWhisper", whisper, "setTokens", folder + "tokens.txt", "setNumThreads", threads, "setDebug", false);
		return create("OfflineRecognizer", build("OfflineRecognizerConfig", "setOfflineModelConfig", model));
	}

	static String transcribe(Object recognizer, float[] samples, int rate) throws IOException {
		Object stream = call(recognizer, "createStream");
		try {
			call(stream, "acceptWaveform", samples, rate);
			call(recognizer, "decode", stream);
			return (String) call(call(recognizer, "getResult", stream), "getText");
		} finally {
			call(stream, "release");
		}
	}

	private static Object build(String type, Object... settersAndValues) throws IOException {
		try {
			Object builder = Class.forName(PACKAGE + type).getMethod("builder").invoke(null);
			for (int i = 0; i < settersAndValues.length; i += 2) {
				call(builder, (String) settersAndValues[i], settersAndValues[i + 1]);
			}
			return call(builder, "build");
		} catch (ReflectiveOperationException e) {
			throw failure(e);
		}
	}

	private static Object create(String type, Object argument) throws IOException {
		try {
			Class<?> clazz = Class.forName(PACKAGE + type);
			return argument == null ? clazz.getConstructor().newInstance() : clazz.getConstructor(argument.getClass()).newInstance(argument);
		} catch (ReflectiveOperationException e) {
			throw failure(e);
		}
	}

	static Object call(Object target, String name, Object... arguments) throws IOException {
		try {
			for (Method method : target.getClass().getMethods()) {
				if (method.getName().equals(name) && accepts(method.getParameterTypes(), arguments)) {
					return method.invoke(target, arguments);
				}
			}
			throw new NoSuchMethodException(target.getClass().getName() + "." + name);
		} catch (ReflectiveOperationException e) {
			throw failure(e);
		}
	}

	private static boolean accepts(Class<?>[] types, Object[] arguments) {
		if (types.length != arguments.length) {
			return false;
		}
		for (int i = 0; i < types.length; i++) {
			// the class of the values of a primitive type: the one of the elements of its array
			Class<?> type = types[i].isPrimitive() ? Array.get(Array.newInstance(types[i], 1), 0).getClass() : types[i];
			if (!type.isInstance(arguments[i])) {
				return false;
			}
		}
		return true;
	}

	private static IOException failure(ReflectiveOperationException e) {
		Throwable cause = e instanceof InvocationTargetException && e.getCause() != null ? e.getCause() : e;
		return cause instanceof IOException ? (IOException) cause : new IOException(cause);
	}
}
