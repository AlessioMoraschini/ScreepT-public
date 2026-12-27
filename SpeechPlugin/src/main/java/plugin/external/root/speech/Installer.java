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

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import multimedia.conversion.media.MediaEngine.CancelledException;
import multimedia.conversion.media.MediaEngine.ProgressSink;

/** Downloads the parts, checks them and makes them ready for the engine */
final class Installer {

	private final File home;

	Installer(File home) {
		this.home = home;
	}

	void install(List<Catalogue.Part> parts, ProgressSink sink) throws IOException {
		long total = 0;
		for (Catalogue.Part part : parts) {
			total += part.bytes;
		}
		long[] done = { 0 };
		for (Catalogue.Part part : parts) {
			for (Catalogue.Item item : part.items) {
				File target = new File(home, item.path);
				Files.createDirectories(target.getParentFile().toPath());
				File partial = new File(target.getPath() + ".part");
				try {
					fetch(item, partial, done, total, sink);
					Files.move(partial.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
				} finally {
					Files.deleteIfExists(partial.toPath());
				}
			}
			prepare(part);
			Files.write(Catalogue.marker(home, part).toPath(), part.name.getBytes(StandardCharsets.UTF_8));
		}
	}

	private static void fetch(Catalogue.Item item, File target, long[] done, long total, ProgressSink sink) throws IOException {
		MessageDigest digest;
		try {
			digest = MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException e) {
			throw new IOException(e);
		}
		HttpURLConnection connection = (HttpURLConnection) new URL(item.url).openConnection();
		connection.setConnectTimeout(20_000);
		connection.setReadTimeout(60_000);
		connection.setRequestProperty("User-Agent", "ScreepT");
		if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
			throw new IOException("HTTP " + connection.getResponseCode() + " " + item.url);
		}
		try (InputStream in = connection.getInputStream(); OutputStream out = Files.newOutputStream(target.toPath())) {
			byte[] buffer = new byte[65536];
			int read;
			while ((read = in.read(buffer)) >= 0) {
				if (sink.isCancelled()) {
					throw new CancelledException();
				}
				out.write(buffer, 0, read);
				digest.update(buffer, 0, read);
				done[0] += read;
				sink.progress(Math.min(1, (double) done[0] / total));
			}
		}
		StringBuilder actual = new StringBuilder();
		for (byte b : digest.digest()) {
			actual.append(String.format("%02x", b));
		}
		if (!item.sha256.contentEquals(actual)) {
			throw new IOException("SHA-256 mismatch: " + item.url);
		}
	}

	private void prepare(Catalogue.Part part) throws IOException {
		String first = part.items.get(0).path;
		if (first.equals(Catalogue.ENGINE_JAR)) {
			unpackLibraries(new File(home, Catalogue.NATIVE_JAR), new File(home, "engine"));
		} else if (first.equals(Catalogue.ESPEAK_MSI)) {
			unpackMsi(new File(home, first));
		} else if (first.startsWith("voices/")) {
			prepareVoice(new File(home, first).getParentFile(), first.split("/")[1].substring(0, 2));
		}
	}

	/** Only the libraries, by their name: the paths inside the archive are not trusted */
	static void unpackLibraries(File jar, File folder) throws IOException {
		try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(jar.toPath()))) {
			ZipEntry entry;
			while ((entry = zip.getNextEntry()) != null) {
				String name = entry.getName().substring(entry.getName().lastIndexOf('/') + 1);
				if (name.matches("[\\w-]+\\.(dll|so|dylib)")) {
					Files.copy(zip, new File(folder, name).toPath(), StandardCopyOption.REPLACE_EXISTING);
				}
			}
		}
		Files.delete(jar.toPath());
	}

	/**
	 * "Administrative" extraction of Windows Installer: it only writes the files in the folder, nothing is installed and no rights are
	 * asked. Through a script that finds its own folder: msiexec wants the quotes inside the argument, that Java cannot write, and
	 * without them a path with spaces opens its help window and waits.
	 */
	private static void unpackMsi(File msi) throws IOException {
		File folder = msi.getParentFile();
		File script = new File(folder, "unpack.cmd");
		Files.write(script.toPath(), ("@start \"\" /wait msiexec /a \"%~dp0" + msi.getName() + "\" /qn TARGETDIR=\"%~dp0files\"\r\n@exit %errorlevel%\r\n")
				.getBytes(StandardCharsets.US_ASCII));
		Process process = new ProcessBuilder("cmd", "/c", ".\\" + script.getName()).directory(folder).redirectErrorStream(true)
				.redirectOutput(new File(folder, "unpack.log")).start();
		try {
			if (!process.waitFor(3, TimeUnit.MINUTES)) {
				process.destroy();
				throw new IOException("msiexec does not answer");
			}
			if (process.exitValue() != 0) {
				throw new IOException("msiexec: error " + process.exitValue());
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException(e);
		}
		if (!new File(folder, "files/eSpeak NG/espeak-ng.exe").isFile()) {
			throw new IOException("eSpeak NG not found in the downloaded package");
		}
		Files.delete(msi.toPath());
		Files.delete(script.toPath());
	}

	/** The voices of Piper become the format sherpa-onnx reads: a list of symbols, and what it wants to know written in the model */
	static void prepareVoice(File folder, String language) throws IOException {
		boolean chinese = language.equals("zh");
		String config = new String(Files.readAllBytes(new File(folder, "voice.json").toPath()), StandardCharsets.UTF_8);
		Files.write(new File(folder, "tokens.txt").toPath(), tokens(config, !chinese).getBytes(StandardCharsets.UTF_8));
		Path model = new File(folder, "download.onnx").toPath();
		Files.write(model, metadata("model_type", "vits", "comment", "piper", "language", chinese ? "Chinese" : language, "voice", language,
				"has_espeak", chinese ? "0" : "1", "n_speakers", "1", "sample_rate", number(config, "sample_rate")), StandardOpenOption.APPEND);
		Files.move(model, new File(folder, "model.onnx").toPath(), StandardCopyOption.REPLACE_EXISTING);
		if (chinese) {
			try (InputStream lexicon = Installer.class.getResourceAsStream("/speech/lexicon-zh.txt")) {
				Files.copy(lexicon, new File(folder, "lexicon.txt").toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
		}
	}

	private static String number(String json, String key) throws IOException {
		Matcher matcher = Pattern.compile("\"" + key + "\"\\s*:\\s*(\\d+)").matcher(json);
		if (!matcher.find()) {
			throw new IOException("No " + key + " in the voice");
		}
		return matcher.group(1);
	}

	/** "symbol id" lines. With phonemes a symbol made of more letters gets a single character of its own, see {@link Phonemes#CLUSTERS} */
	static String tokens(String json, boolean phonemes) throws IOException {
		int start = json.indexOf('{', json.indexOf("\"phoneme_id_map\""));
		int end = json.indexOf('}', start);
		if (start < 0 || end < 0) {
			throw new IOException("No phonemes in the voice");
		}
		StringBuilder result = new StringBuilder();
		Matcher entry = Pattern.compile("\"((?:\\\\.|[^\"\\\\])+)\"\\s*:\\s*\\[\\s*(\\d+)").matcher(json.substring(start, end));
		while (entry.find()) {
			String symbol = unescape(entry.group(1));
			if (phonemes && symbol.codePointCount(0, symbol.length()) > 1) {
				int cluster = Phonemes.CLUSTERS.indexOf(symbol);
				if (cluster < 0) {
					continue;
				}
				symbol = Phonemes.symbolOf(cluster);
			}
			result.append(symbol).append(' ').append(entry.group(2)).append('\n');
		}
		return result.toString();
	}

	private static String unescape(String json) {
		Matcher matcher = Pattern.compile("\\\\(u([0-9a-fA-F]{4})|.)").matcher(json);
		StringBuffer result = new StringBuffer();
		while (matcher.find()) {
			String value = matcher.group(2) != null ? String.valueOf((char) Integer.parseInt(matcher.group(2), 16)) : matcher.group(1);
			matcher.appendReplacement(result, Matcher.quoteReplacement(value));
		}
		return matcher.appendTail(result).toString();
	}

	/** Entries of "metadata_props" (field 14 of an ONNX model): protobuf lets them be added at the end of the file */
	static byte[] metadata(String... keysAndValues) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		for (int i = 0; i < keysAndValues.length; i += 2) {
			byte[] key = keysAndValues[i].getBytes(StandardCharsets.UTF_8);
			byte[] value = keysAndValues[i + 1].getBytes(StandardCharsets.UTF_8);
			out.write(14 << 3 | 2);
			out.write(key.length + value.length + 4); // all shorter than 128 bytes: one byte is enough
			out.write(1 << 3 | 2);
			out.write(key.length);
			out.write(key, 0, key.length);
			out.write(2 << 3 | 2);
			out.write(value.length);
			out.write(value, 0, value.length);
		}
		return out.toByteArray();
	}
}
