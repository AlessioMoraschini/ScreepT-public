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
package plugin.external.root.media;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import multimedia.conversion.media.MediaEngine;

/** Finds ffmpeg and ffprobe, or downloads them from their publishers checking the SHA-256 they publish */
final class FfmpegTools {

	static final String DIR_PROPERTY = "screept.ffmpeg.dir";

	private static final String GYAN = "https://www.gyan.dev/ffmpeg/builds/ffmpeg-release-essentials.zip";
	private static final String BTBN = "https://github.com/BtbN/FFmpeg-Builds/releases/download/latest/";
	private static final boolean WINDOWS = os().startsWith("windows");

	private FfmpegTools() {
	}

	private static String os() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
	}

	static File home() {
		return new File(System.getProperty("user.home"), ".screept/ffmpeg");
	}

	/** The program, or null. Order: the folder given, ours, the PATH, the usual places of macOS and Linux. */
	static File find(String name) {
		String file = WINDOWS ? name + ".exe" : name;
		List<String> folders = new ArrayList<String>();
		folders.add(System.getProperty(DIR_PROPERTY));
		folders.add(home().getPath());
		String path = System.getenv("PATH");
		if (path != null) {
			folders.addAll(Arrays.asList(path.split(File.pathSeparator)));
		}
		if (!WINDOWS) {
			folders.addAll(Arrays.asList("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin"));
		}
		for (String folder : folders) {
			if (folder != null && !folder.trim().isEmpty()) {
				File candidate = new File(folder.replace("\"", ""), file);
				if (candidate.isFile()) {
					return candidate;
				}
			}
		}
		return null;
	}

	static boolean available() {
		return find("ffmpeg") != null && find("ffprobe") != null;
	}

	/** True where there is a publisher to download from (not on macOS) */
	static boolean canDownload() {
		return WINDOWS && System.getProperty("os.arch", "").contains("64") || os().contains("linux");
	}

	static void download(MediaEngine.ProgressSink sink) throws IOException {
		File home = home();
		Files.createDirectories(home.toPath());
		String url;
		String expected;
		if (WINDOWS) {
			url = GYAN;
			expected = text(GYAN + ".sha256").trim().split("\\s+")[0];
		} else {
			boolean arm = System.getProperty("os.arch", "").contains("aarch64");
			String name = "ffmpeg-master-latest-linux" + (arm ? "arm64" : "64") + "-gpl.tar.xz";
			url = BTBN + name;
			expected = checksumOf(text(BTBN + "checksums.sha256"), name);
		}
		File archive = File.createTempFile("download", WINDOWS ? ".zip" : ".tar.xz", home);
		try {
			String actual = fetch(url, archive, sink);
			if (!actual.equalsIgnoreCase(expected)) {
				throw new IOException("SHA-256 mismatch: " + actual);
			}
			if (WINDOWS) {
				unzip(archive, home);
			} else {
				untar(archive, home);
			}
		} finally {
			Files.deleteIfExists(archive.toPath());
		}
		if (find("ffmpeg") == null || find("ffprobe") == null) {
			throw new IOException("ffmpeg not found in the downloaded archive");
		}
	}

	static String checksumOf(String list, String name) throws IOException {
		for (String line : list.split("\n")) {
			String[] parts = line.trim().split("\\s+");
			if (parts.length == 2 && parts[1].equals(name)) {
				return parts[0];
			}
		}
		throw new IOException("No checksum published for " + name);
	}

	private static HttpURLConnection connect(String url) throws IOException {
		HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
		connection.setConnectTimeout(20_000);
		connection.setReadTimeout(60_000);
		connection.setRequestProperty("User-Agent", "ScreepT");
		if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
			throw new IOException("HTTP " + connection.getResponseCode() + " " + url);
		}
		return connection;
	}

	private static String text(String url) throws IOException {
		StringBuilder result = new StringBuilder();
		try (BufferedReader reader = new BufferedReader(
				new InputStreamReader(connect(url).getInputStream(), StandardCharsets.UTF_8))) {
			String line;
			while ((line = reader.readLine()) != null) {
				result.append(line).append('\n');
			}
		}
		return result.toString();
	}

	/** Writes the file and returns its SHA-256 */
	private static String fetch(String url, File target, MediaEngine.ProgressSink sink) throws IOException {
		MessageDigest digest;
		try {
			digest = MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException e) {
			throw new IOException(e);
		}
		HttpURLConnection connection = connect(url);
		long total = connection.getContentLengthLong();
		try (InputStream in = connection.getInputStream(); OutputStream out = new FileOutputStream(target)) {
			byte[] buffer = new byte[65536];
			long done = 0;
			int read;
			while ((read = in.read(buffer)) >= 0) {
				if (sink.isCancelled()) {
					throw new MediaEngine.CancelledException();
				}
				out.write(buffer, 0, read);
				digest.update(buffer, 0, read);
				done += read;
				sink.progress(total > 0 ? (double) done / total : -1);
			}
		}
		StringBuilder hex = new StringBuilder();
		for (byte b : digest.digest()) {
			hex.append(String.format("%02x", b));
		}
		return hex.toString();
	}

	/** Only the two programs, by their name: the paths inside the archive are not trusted */
	static void unzip(File archive, File home) throws IOException {
		try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(archive.toPath()))) {
			ZipEntry entry;
			while ((entry = zip.getNextEntry()) != null) {
				String name = entry.getName().substring(entry.getName().lastIndexOf('/') + 1);
				if (name.equals("ffmpeg.exe") || name.equals("ffprobe.exe")) {
					Files.copy(zip, new File(home, name).toPath(), StandardCopyOption.REPLACE_EXISTING);
				}
			}
		}
	}

	/** Java has no xz: the tar of the system does the job */
	private static void untar(File archive, File home) throws IOException {
		File work = Files.createTempDirectory(home.toPath(), "unpack").toFile();
		try {
			Process process = new ProcessBuilder("tar", "-xJf", archive.getPath(), "-C", work.getPath())
					.redirectErrorStream(true).redirectOutput(new File(work, "tar.log")).start();
			if (process.waitFor() != 0) {
				throw new IOException("tar failed: is xz installed?");
			}
			for (File folder : work.listFiles(File::isDirectory)) {
				for (String name : new String[] { "ffmpeg", "ffprobe" }) {
					File program = new File(folder, "bin/" + name);
					if (program.isFile()) {
						File target = new File(home, name);
						Files.move(program.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
						target.setExecutable(true);
					}
				}
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException(e);
		} finally {
			try (java.util.stream.Stream<java.nio.file.Path> paths = Files.walk(work.toPath())) {
				paths.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
			}
		}
	}
}
