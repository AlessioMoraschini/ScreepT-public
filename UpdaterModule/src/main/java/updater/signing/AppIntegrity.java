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
package updater.signing;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.util.ArrayList;
import java.util.Collections;
import java.util.concurrent.ConcurrentHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Says whether the program files of an installation are the ones the author signed: the hashes of everything that is
 * executed (the jars of the application folder, the code and scripts under Resources_ScreepT/lib) are listed in
 * {@link #FILE_NAME}, which is signed with one of the keys of {@link UpdateTrust}.
 */
public final class AppIntegrity {

	public static final String FILE_NAME = "ScreepT_authenticity.txt";
	static final String HEADER = "# ScreepT authenticity v1";
	private static final String VERSION_KEY = "version=";
	private static final String LIB = "Resources_ScreepT/lib";
	private static final String CODE = ".*\\.(jar|class|dll|so|dylib|jnilib|exe|bat|cmd|ps1|sh|js)";

	public enum Status {
		AUTHENTIC, UNSIGNED, BAD_SIGNATURE, ALTERED
	}

	public static final class Report {
		public final Status status;
		public final String version;
		public final int files;
		public final List<String> modified = new ArrayList<String>();
		public final List<String> missing = new ArrayList<String>();
		public final List<String> added = new ArrayList<String>();
		/** Code under lib that is not in the signed list: plugins put their libraries there. Listed, not verified */
		public final List<String> unchecked = new ArrayList<String>();

		Report(Status status, String version, int files) {
			this.status = status;
			this.version = version;
			this.files = files;
		}
	}

	private AppIntegrity() {
	}

	/** Relative path (with /) to file, of everything the signature is about */
	static Map<String, File> covered(File appDir) {
		Map<String, File> out = new TreeMap<String, File>();
		File[] top = appDir.listFiles();
		if (top != null) {
			for (File file : top) {
				// updater.jar is downloaded (and verified) at every update and stays here until the launcher removes it
				if (file.isFile() && file.getName().toLowerCase(Locale.ROOT).endsWith(".jar") && !"updater.jar".equals(file.getName())) {
					out.put(file.getName(), file);
				}
			}
		}
		collect(new File(appDir, LIB), LIB, out);
		return out;
	}

	private static void collect(File dir, String path, Map<String, File> out) {
		File[] children = dir.listFiles();
		if (children == null) {
			return;
		}
		for (File child : children) {
			String name = path + "/" + child.getName();
			if (child.isDirectory() && !Files.isSymbolicLink(child.toPath())) {
				collect(child, name, out);
			} else if (child.isFile() && child.getName().toLowerCase(Locale.ROOT).matches(CODE)) {
				out.put(name, child);
			}
		}
	}

	static String sha256(File file) throws IOException {
		MessageDigest digest;
		try {
			digest = MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
		try (InputStream in = Files.newInputStream(file.toPath())) {
			byte[] buffer = new byte[65536];
			for (int n; (n = in.read(buffer)) > 0;) {
				digest.update(buffer, 0, n);
			}
		}
		StringBuilder out = new StringBuilder();
		for (byte b : digest.digest()) {
			out.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
		}
		return out.toString();
	}

	/** Hash of each file with one of these names, computed in parallel: this check is part of every start */
	private static Map<String, String> hashes(Set<String> names, Map<String, File> present) throws IOException {
		Map<String, String> out = new ConcurrentHashMap<String, String>();
		try {
			names.parallelStream().filter(present::containsKey).forEach(name -> {
				try {
					out.put(name, sha256(present.get(name)));
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			});
		} catch (UncheckedIOException e) {
			throw e.getCause();
		}
		return out;
	}

	/** Lists and signs the program files of {@code appDir}, writing {@link #FILE_NAME} and its signature there */
	static void write(File appDir, String version, PrivateKey key) throws IOException, GeneralSecurityException {
		Map<String, File> files = covered(appDir);
		if (files.isEmpty()) {
			throw new IOException("No program files in " + appDir);
		}
		StringBuilder text = new StringBuilder(HEADER).append('\n').append(VERSION_KEY).append(version).append('\n');
		for (Map.Entry<String, File> entry : files.entrySet()) {
			text.append(sha256(entry.getValue())).append("  ").append(entry.getKey()).append('\n');
		}
		byte[] content = text.toString().getBytes(StandardCharsets.UTF_8);
		byte[] signature = SigningKeys.sign(content, key);
		Files.write(new File(appDir, FILE_NAME).toPath(), content);
		Files.write(new File(appDir, FILE_NAME + UpdateTrust.SIGNATURE_SUFFIX).toPath(), signature);
	}

	public static Report verify(File appDir) throws IOException {
		File list = new File(appDir, FILE_NAME);
		File sig = new File(appDir, FILE_NAME + UpdateTrust.SIGNATURE_SUFFIX);
		if (!list.isFile() || !sig.isFile()) {
			return new Report(Status.UNSIGNED, null, 0);
		}
		byte[] content = Files.readAllBytes(list.toPath());
		if (!UpdateTrust.isSignedBy(content, Files.readAllBytes(sig.toPath()), UpdateTrust.trustedKeys())) {
			return new Report(Status.BAD_SIGNATURE, null, 0);
		}
		String[] lines = new String(content, StandardCharsets.UTF_8).split("\n");
		if (lines.length < 3 || !HEADER.equals(lines[0]) || !lines[1].startsWith(VERSION_KEY)) {
			return new Report(Status.BAD_SIGNATURE, null, 0);
		}
		Map<String, String> signed = new TreeMap<String, String>();
		for (int i = 2; i < lines.length; i++) {
			int gap = lines[i].indexOf("  ");
			if (gap != 64) {
				return new Report(Status.BAD_SIGNATURE, null, 0);
			}
			signed.put(lines[i].substring(gap + 2), lines[i].substring(0, gap));
		}
		Map<String, File> present = covered(appDir);
		List<String> modified = new ArrayList<String>(), missing = new ArrayList<String>(), added = new ArrayList<String>();
		List<String> unchecked = new ArrayList<String>();
		Map<String, String> found = hashes(signed.keySet(), present);
		for (Map.Entry<String, String> entry : signed.entrySet()) {
			if (!present.containsKey(entry.getKey())) {
				missing.add(entry.getKey());
			} else if (!entry.getValue().equals(found.get(entry.getKey()))) {
				modified.add(entry.getKey());
			}
		}
		for (String name : present.keySet()) {
			if (!signed.containsKey(name)) {
				(mayComeFromAPlugin(name) ? unchecked : added).add(name);
			}
		}
		boolean clean = modified.isEmpty() && missing.isEmpty() && added.isEmpty();
		Report report = new Report(clean ? Status.AUTHENTIC : Status.ALTERED, lines[1].substring(VERSION_KEY.length()), signed.size());
		report.modified.addAll(modified);
		report.missing.addAll(missing);
		report.added.addAll(added);
		Collections.sort(report.added);
		report.unchecked.addAll(unchecked);
		return report;
	}

	/** Program files named by the list in {@code appDir}, whatever its signature: to be read before an update replaces it */
	public static Set<String> listed(File appDir) {
		Set<String> out = new HashSet<String>();
		File list = new File(appDir, FILE_NAME);
		if (!list.isFile()) {
			return out;
		}
		try {
			for (String line : new String(Files.readAllBytes(list.toPath()), StandardCharsets.UTF_8).split("\n")) {
				if (line.indexOf("  ") == 64) {
					out.add(line.substring(66));
				}
			}
		} catch (IOException e) {
			out.clear();
		}
		return out;
	}

	/**
	 * To be called after an update was copied in: deletes the program files of the previous version that the new one no
	 * longer has, which would otherwise look like files added by somebody. Does nothing unless the new list is signed.
	 *
	 * @param previous what {@link #listed} returned before the copy
	 */
	public static void removeLeftovers(File appDir, Set<String> previous) throws IOException {
		Status status = verify(appDir).status;
		if (status != Status.AUTHENTIC && status != Status.ALTERED) {
			return;
		}
		Set<String> current = listed(appDir);
		for (Map.Entry<String, File> entry : covered(appDir).entrySet()) {
			if (previous.contains(entry.getKey()) && !current.contains(entry.getKey())) {
				entry.getValue().delete();
			}
		}
	}

	/** Plugins unpack libraries into lib. Its batch and js folders belong to the application alone */
	private static boolean mayComeFromAPlugin(String path) {
		return path.startsWith(LIB + "/") && !path.startsWith(LIB + "/batch/") && !path.startsWith(LIB + "/js/")
				&& path.toLowerCase(Locale.ROOT).matches(".*\\.(jar|class|dll|so|dylib|jnilib)");
	}
}
