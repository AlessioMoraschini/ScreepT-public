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

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import updater.UpdatesManager;
import various.common.light.utility.hash.ChecksumHasher;
import various.common.light.utility.hash.HashingFunction;

/**
 * The last check before an update is copied over the installation. The download was verified when it arrived, but it
 * can wait on disk for a long time: signature, hashes and the extracted files are checked again, right before the copy.
 */
public final class DownloadedUpdate {

	private static final String MANIFEST = "manifest.properties";

	private DownloadedUpdate() {
	}

	/**
	 * @param updatesFolder the extracted update ({@code UPDATES/updates}); the manifest and the zip are next to it
	 * @param signatureRequired false only for betas, whose older versions did not keep the signature of the manifest
	 * @return null if everything is what the author signed, otherwise what is wrong
	 */
	public static String problem(File updaterJar, File updatesFolder, boolean signatureRequired) {
		File dir = updatesFolder.getAbsoluteFile().getParentFile();
		File manifest = new File(dir, MANIFEST);
		boolean olderClient = false;
		if (!manifest.isFile() && new File(dir, "tempManifest.properties").isFile()) {
			// where the application up to 0.9.117 leaves it, and without a signature: the program files must then be the signed ones
			manifest = new File(dir, "tempManifest.properties");
			olderClient = true;
		}
		File signature = new File(dir, MANIFEST + UpdateTrust.SIGNATURE_SUFFIX);
		File zip = new File(dir, "updates.zip");
		try {
			if (!manifest.isFile()) {
				return "the manifest of the update is missing";
			}
			byte[] content = Files.readAllBytes(manifest.toPath());
			if (signature.isFile()) {
				if (!UpdateTrust.isSignedBy(content, Files.readAllBytes(signature.toPath()), UpdateTrust.trustedKeys())) {
					return "the signature of the manifest is not valid";
				}
			} else if (signatureRequired && !olderClient) {
				return "the signature of the manifest is missing";
			}
			Properties props = new Properties();
			props.load(new ByteArrayInputStream(content));
			for (File file : new File[] { updaterJar, zip }) {
				String expected = props.getProperty(file.getName(), "").trim();
				if (expected.isEmpty()) {
					return "the manifest has no hash for " + file.getName();
				}
				if (!expected.equalsIgnoreCase(hash(file, HashingFunction.SHA512))) {
					return file.getName() + " is not the file signed by the author";
				}
			}
			String different = compareWithZip(zip, updatesFolder);
			if (different == null && olderClient && signatureRequired && AppIntegrity.verify(updatesFolder).status != AppIntegrity.Status.AUTHENTIC) {
				return "the program files of the update are not the ones signed by the author";
			}
			return different;
		} catch (IOException | RuntimeException e) {
			return "the update cannot be checked (" + e + ")";
		}
	}

	private static String compareWithZip(File zipFile, File folder) throws IOException {
		Set<String> expected = new HashSet<String>();
		try (ZipFile zip = new ZipFile(zipFile)) {
			for (Enumeration<? extends ZipEntry> entries = zip.entries(); entries.hasMoreElements();) {
				ZipEntry entry = entries.nextElement();
				if (entry.isDirectory()) {
					continue;
				}
				String name = entry.getName().replace('\\', '/');
				expected.add(name);
				File file = new File(folder, name);
				if (!file.isFile()) {
					return name + " is missing from the extracted update";
				}
				String inZip;
				try (InputStream in = zip.getInputStream(entry)) {
					inZip = hex(in, "SHA-256");
				}
				if (!inZip.equalsIgnoreCase(hash(file, HashingFunction.SHA256))) {
					return name + " was changed after the download";
				}
			}
		}
		return extraFile(folder, "", expected, 0);
	}

	private static String extraFile(File dir, String path, Set<String> expected, int depth) throws IOException {
		File[] children = dir.listFiles();
		if (children == null || depth > 300) {
			return "the extracted update cannot be read";
		}
		for (File child : children) {
			String name = path + child.getName();
			if (child.isDirectory()) {
				String problem = extraFile(child, name + "/", expected, depth + 1);
				if (problem != null) {
					return problem;
				}
			} else if (!expected.contains(name)) {
				return name + " was added after the download";
			}
		}
		return null;
	}

	/** @throws IOException if the file is missing or still in use after a while: it is not said to be a wrong one */
	private static String hash(File file, HashingFunction algorithm) throws IOException {
		try {
			return ChecksumHasher.getReadableFileHash(file, algorithm, UpdatesManager.READ_WAIT_MILLIS);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private static String hex(InputStream in, String algorithm) throws IOException {
		MessageDigest digest;
		try {
			digest = MessageDigest.getInstance(algorithm);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
		DigestInputStream digesting = new DigestInputStream(in, digest);
		byte[] buffer = new byte[65536];
		while (digesting.read(buffer) >= 0) {
			// the digest is updated while reading
		}
		StringBuilder out = new StringBuilder();
		for (byte b : digest.digest()) {
			out.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
		}
		return out.toString();
	}
}
