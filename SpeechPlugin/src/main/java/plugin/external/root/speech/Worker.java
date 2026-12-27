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

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * The engine, in a Java of its own: hundreds of MB of models stay out of ScreepT, and a crash of the native code cannot take the
 * unsaved work of the user with it. It answers on its output to the requests on its input, and ends with it. The working folder is
 * the one of the engine and all paths are relative to it: a user name with accents never reaches the native code.
 */
public final class Worker {

	static final byte SPEAK = 1;
	static final byte TRANSCRIBE = 2;
	static final byte DONE = 0;
	static final byte FAILED = 1;

	private static final int THREADS = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2));

	private String loadedVoice;
	private Object voice;
	private String symbols;
	private String loadedRecognizer;
	private Object recognizer;

	public static void main(String[] args) throws IOException {
		DataInputStream in = new DataInputStream(new BufferedInputStream(System.in));
		DataOutputStream out = new DataOutputStream(new BufferedOutputStream(System.out));
		System.setOut(System.err); // only the answers go there
		Worker worker = new Worker();
		boolean loaded = false;
		while (true) {
			byte request;
			try {
				request = in.readByte();
			} catch (EOFException e) {
				return;
			}
			try {
				if (request == SPEAK) {
					String text = readText(in);
					String folder = readText(in);
					String espeakVoice = readText(in);
					String espeak = readText(in);
					float speed = in.readFloat();
					float noise = in.readFloat();
					float noiseLength = in.readFloat();
					loaded = load(loaded);
					worker.speak(text, folder, espeakVoice, espeak, speed, noise, noiseLength, out);
				} else {
					String folder = readText(in);
					String language = readText(in);
					float[] samples = new float[in.readInt()];
					for (int i = 0; i < samples.length; i++) {
						samples[i] = in.readShort() / 32768f;
					}
					int rate = in.readInt();
					loaded = load(loaded);
					String text = worker.transcribe(samples, rate, folder, language);
					out.writeByte(DONE);
					writeText(out, text);
				}
			} catch (IOException | RuntimeException | LinkageError e) {
				out.writeByte(FAILED);
				writeText(out, e.getMessage() == null ? e.toString() : e.getMessage());
			}
			out.flush();
		}
	}

	private static boolean load(boolean loaded) throws IOException {
		if (!loaded) {
			Sherpa.load(new File("engine"));
		}
		return true;
	}

	private void speak(String text, String folder, String espeakVoice, String espeak, float speed, float noise, float noiseLength,
			DataOutputStream out) throws IOException {
		boolean lexicon = espeakVoice.isEmpty();
		String wanted = folder + " " + noise + " " + noiseLength;
		if (!wanted.equals(loadedVoice)) {
			release(voice);
			voice = null;
			loadedVoice = null;
			symbols = symbols(new File(folder, "tokens.txt"));
			voice = Sherpa.voice(folder, lexicon, noise, noiseLength, THREADS);
			loadedVoice = wanted;
		}
		int[][] phonemes = lexicon ? null : Phonemes.of(text, espeakVoice, new File(espeak), symbols);
		if (phonemes != null && phonemes.length == 0) {
			out.writeByte(DONE);
			out.writeInt(22050);
			out.writeInt(0);
			return;
		}
		Object audio = Sherpa.speak(voice, text, phonemes, speed);
		float[] samples = (float[]) Sherpa.call(audio, "getSamples");
		out.writeByte(DONE);
		out.writeInt((Integer) Sherpa.call(audio, "getSampleRate"));
		out.writeInt(samples.length);
		for (float sample : samples) {
			out.writeShort(Math.round(Math.max(-1f, Math.min(1f, sample)) * 32767));
		}
	}

	private String transcribe(float[] samples, int rate, String folder, String language) throws IOException {
		String wanted = folder + " " + language;
		if (!wanted.equals(loadedRecognizer)) {
			release(recognizer);
			recognizer = null;
			loadedRecognizer = null;
			recognizer = Sherpa.recognizer(folder, language, THREADS);
			loadedRecognizer = wanted;
		}
		return Sherpa.transcribe(recognizer, samples, rate);
	}

	private static void release(Object model) throws IOException {
		if (model != null) {
			Sherpa.call(model, "release");
		}
	}

	/** The first character of every line of the list of symbols (the space is one of them) */
	static String symbols(File tokens) throws IOException {
		StringBuilder result = new StringBuilder();
		for (String line : Files.readAllLines(tokens.toPath(), StandardCharsets.UTF_8)) {
			if (!line.isEmpty()) {
				result.appendCodePoint(line.codePointAt(0));
			}
		}
		return result.toString();
	}

	static void writeText(DataOutputStream out, String text) throws IOException {
		byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
		out.writeInt(bytes.length);
		out.write(bytes);
	}

	static String readText(DataInputStream in) throws IOException {
		byte[] bytes = new byte[in.readInt()];
		in.readFully(bytes);
		return new String(bytes, StandardCharsets.UTF_8);
	}
}
