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
import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import multimedia.conversion.media.MediaEngine.ProgressSink;
import multimedia.conversion.speech.SpeechEngine;
import various.common.light.i18n.I18n;

/** Piper voices and Whisper through sherpa-onnx, run by {@link Worker} */
final class SherpaEngine implements SpeechEngine {

	static final String DIR_PROPERTY = "screept.speech.dir";

	private final File home;
	private final String platform = Catalogue.platform(System.getProperty("os.name", ""), System.getProperty("os.arch", ""));
	/** Guards the process; the requests take turns on the engine itself */
	private final Object lock = new Object();
	private Process process;
	private DataInputStream in;
	private DataOutputStream out;
	private Timer idle;
	private volatile int idleMinutes = 5;

	SherpaEngine() {
		this(new File(System.getProperty(DIR_PROPERTY, new File(System.getProperty("user.home"), ".screept/speech").getPath())));
	}

	SherpaEngine(File home) {
		this.home = home;
	}

	@Override
	public List<String> languages() {
		return Catalogue.languages();
	}

	@Override
	public String problem(Task task, String language) {
		if (platform == null) {
			return I18n.t("speech.no_platform");
		}
		if (task == Task.READ && !platform.startsWith("win") && !language.equals("zh") && espeak() == null) {
			return I18n.t(platform.startsWith("osx") ? "speech.espeak_mac" : "speech.espeak_linux");
		}
		return null;
	}

	@Override
	public List<Choice> voices(String language) {
		return Catalogue.voices(language);
	}

	@Override
	public List<Choice> models() {
		return Catalogue.models();
	}

	@Override
	public List<Download> missing(Task task, String choice) {
		List<Download> result = new ArrayList<Download>();
		for (Catalogue.Part part : Catalogue.needed(task, choice, platform)) {
			if (!Catalogue.marker(home, part).isFile()) {
				result.add(part);
			}
		}
		return result;
	}

	@Override
	public void download(List<Download> parts, ProgressSink sink) throws IOException {
		close(); // on Windows the files in use cannot be replaced
		List<Catalogue.Part> known = new ArrayList<Catalogue.Part>();
		for (Download part : parts) {
			known.add((Catalogue.Part) part);
		}
		new Installer(home).install(known, sink);
	}

	/** eSpeak NG: ours on Windows, the one of the system elsewhere; null when it is not there */
	private File espeak() {
		if (platform.startsWith("win")) {
			return new File("espeak/files/eSpeak NG/espeak-ng.exe");
		}
		List<String> folders = new ArrayList<String>(Arrays.asList("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin"));
		String path = System.getenv("PATH");
		if (path != null) {
			folders.addAll(0, Arrays.asList(path.split(File.pathSeparator)));
		}
		for (String folder : folders) {
			File program = new File(folder, "espeak-ng");
			if (program.isFile()) {
				return program;
			}
		}
		return null;
	}

	@Override
	public synchronized Clip speak(String sentence, String voiceId, float speed, float expression) throws IOException {
		Catalogue.Voice voice = Catalogue.voice(voiceId);
		File espeak = voice.espeak == null ? null : espeak();
		return request((input, output) -> {
			output.writeByte(Worker.SPEAK);
			Worker.writeText(output, sentence);
			Worker.writeText(output, voice.folder());
			Worker.writeText(output, voice.espeak == null ? "" : voice.espeak);
			Worker.writeText(output, espeak == null ? "" : espeak.getPath());
			output.writeFloat(speed);
			output.writeFloat(voice.noise * expression);
			output.writeFloat(voice.noiseLength * expression);
			answer(input, output);
			int rate = input.readInt();
			short[] samples = new short[input.readInt()];
			for (int i = 0; i < samples.length; i++) {
				samples[i] = input.readShort();
			}
			return new Clip(samples, rate);
		});
	}

	@Override
	public synchronized String transcribe(float[] samples, String language, String model) throws IOException {
		return request((input, output) -> {
			output.writeByte(Worker.TRANSCRIBE);
			Worker.writeText(output, "whisper/" + model + "/");
			Worker.writeText(output, language);
			output.writeInt(samples.length);
			for (float sample : samples) {
				output.writeShort(Math.round(Math.max(-1f, Math.min(1f, sample)) * 32767));
			}
			output.writeInt(RECORDING_RATE);
			answer(input, output);
			String text = Worker.readText(input).trim();
			return language.equals("zh") ? simplified(text) : text;
		});
	}

	/** Whisper writes Chinese in either script: ScreepT speaks the simplified one */
	static String simplified(String text) throws IOException {
		Map<Integer, Integer> table = new HashMap<Integer, Integer>();
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(
				SherpaEngine.class.getResourceAsStream("/speech/traditional-simplified-zh.txt"), StandardCharsets.UTF_8))) {
			String line;
			while ((line = reader.readLine()) != null) {
				String[] pair = line.split("[\\t ]");
				if (pair.length > 1) {
					table.put(pair[0].codePointAt(0), pair[1].codePointAt(0));
				}
			}
		}
		StringBuilder result = new StringBuilder();
		text.codePoints().forEach(c -> result.appendCodePoint(table.getOrDefault(c, c)));
		return result.toString();
	}

	private interface Exchange<T> {
		T run(DataInputStream input, DataOutputStream output) throws IOException;
	}

	/** Sent: waits for the outcome */
	private static void answer(DataInputStream input, DataOutputStream output) throws IOException {
		output.flush();
		if (input.readByte() != Worker.DONE) {
			throw new RequestException(Worker.readText(input));
		}
	}

	/** The request failed but the worker is well */
	private static final class RequestException extends IOException {
		private static final long serialVersionUID = 1L;

		RequestException(String message) {
			super(message);
		}
	}

	private <T> T request(Exchange<T> exchange) throws IOException {
		DataInputStream input;
		DataOutputStream output;
		synchronized (lock) {
			if (idle != null) {
				idle.cancel();
				idle = null;
			}
			if (process == null || !process.isAlive()) {
				start();
			}
			input = in;
			output = out;
		}
		try {
			return exchange.run(input, output);
		} catch (RequestException e) {
			throw e;
		} catch (IOException e) {
			close();
			throw e instanceof EOFException ? new IOException(I18n.t("speech.engine_stopped"), e) : e;
		} finally {
			closeWhenIdle();
		}
	}

	private void start() throws IOException {
		File java = new File(System.getProperty("java.home"), platform.startsWith("win") ? "bin/java.exe" : "bin/java");
		String own;
		try {
			own = new File(Worker.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getAbsolutePath();
		} catch (URISyntaxException e) {
			throw new IOException(e);
		}
		process = new ProcessBuilder(java.isFile() ? java.getPath() : "java", "-Xmx512m", "-XX:ErrorFile=engine-crash.log",
				"-cp", own + File.pathSeparator + new File(home, Catalogue.ENGINE_JAR).getAbsolutePath(), Worker.class.getName())
				// its messages can hold pieces of the texts: they are not kept
				.directory(home).redirectError(new File(platform.startsWith("win") ? "NUL" : "/dev/null")).start();
		in = new DataInputStream(new BufferedInputStream(process.getInputStream()));
		out = new DataOutputStream(new BufferedOutputStream(process.getOutputStream()));
	}

	private void closeWhenIdle() {
		synchronized (lock) {
			if (process == null) {
				return;
			}
			if (idle != null) {
				idle.cancel();
			}
			Timer timer = new Timer("speech-idle", true);
			idle = timer;
			timer.schedule(new TimerTask() {
				@Override
				public void run() {
					synchronized (lock) {
						if (idle == timer) {
							close();
						}
					}
				}
			}, idleMinutes * 60_000L);
		}
	}

	@Override
	public void setIdleMinutes(int minutes) {
		idleMinutes = Math.max(1, minutes);
	}

	@Override
	public long diskSpace() {
		long[] bytes = { 0 };
		try (Stream<Path> files = Files.walk(home.toPath())) {
			files.forEach(file -> bytes[0] += file.toFile().isFile() ? file.toFile().length() : 0);
		} catch (IOException | UncheckedIOException e) {
			// not there yet, or changing right now: what was counted
		}
		return bytes[0];
	}

	/** Only our own folders: the home may have been chosen by the user and hold something else */
	@Override
	public void deleteDownloads() throws IOException {
		Process old = process;
		close();
		if (old != null) {
			try {
				old.waitFor(5, TimeUnit.SECONDS); // Windows keeps its files locked until it is gone
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}
		for (String name : new String[] { "engine", "espeak", "voices", "whisper" }) {
			File folder = new File(home, name);
			if (folder.isDirectory()) {
				List<Path> paths;
				try (Stream<Path> files = Files.walk(folder.toPath())) {
					paths = files.sorted(Comparator.reverseOrder()).collect(Collectors.toList());
				}
				for (Path path : paths) {
					Files.delete(path);
				}
			}
		}
	}

	@Override
	public void close() {
		synchronized (lock) {
			if (idle != null) {
				idle.cancel();
				idle = null;
			}
			if (process != null) {
				process.destroy();
				process = null;
			}
		}
	}
}
