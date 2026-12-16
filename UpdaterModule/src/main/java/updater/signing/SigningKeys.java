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
import java.io.InputStream;
import java.io.OutputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

/**
 * The private side of {@link UpdateTrust}, used only by the publishing tools: key files live in {@code ~/.screept-signing}
 * (override: system property {@code screept.signing.dir}). A key file is either protected with Windows DPAPI (readable
 * only by the Windows user that made it) or plain (the reserve key, meant to live on a USB stick).
 */
public final class SigningKeys {

	public static final String DIR_PROPERTY = "screept.signing.dir";
	public static final String EXTENSION = ".screept-key";

	private SigningKeys() {
	}

	public static File directory() {
		String override = System.getProperty(DIR_PROPERTY);
		return override != null ? new File(override) : new File(System.getProperty("user.home"), ".screept-signing");
	}

	/**
	 * Creates a key pair and writes it to {@code target} (never overwritten). The private key is not returned nor printed.
	 *
	 * @return the public key, base64
	 */
	public static String generate(File target, boolean dpapi) throws IOException, GeneralSecurityException {
		if (target.exists()) {
			throw new IOException("A key exists already, it will not be overwritten: " + target);
		}
		KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
		generator.initialize(new ECGenParameterSpec("secp256r1"), new SecureRandom());
		KeyPair pair = generator.generateKeyPair();
		String secret = Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded());
		String publicKey = Base64.getEncoder().encodeToString(pair.getPublic().getEncoded());
		String stored = dpapi ? dpapi(true, secret) : secret;
		if (dpapi && !secret.equals(dpapi(false, stored))) {
			throw new IOException("DPAPI round trip failed, no key written");
		}
		target.getAbsoluteFile().getParentFile().mkdirs();
		String text = "# ScreepT update signing key. SECRET: never put it on a server, in git or in a synced folder.\n"
				+ "format=" + (dpapi ? "dpapi" : "plain") + "\npublic=" + publicKey.replace("=", "\\=") + "\nprivate="
				+ stored.replace("=", "\\=") + "\n";
		File partial = new File(target.getPath() + ".partial");
		Files.write(partial.toPath(), text.getBytes(StandardCharsets.UTF_8));
		Files.move(partial.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE);
		return publicKey;
	}

	static PrivateKey load(File file) throws IOException, GeneralSecurityException {
		Properties props = new Properties();
		try (Reader in = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
			props.load(in);
		}
		String stored = props.getProperty("private", "");
		String secret = "dpapi".equals(props.getProperty("format")) ? dpapi(false, stored) : stored;
		return KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(secret)));
	}

	static byte[] sign(byte[] content, PrivateKey key) throws GeneralSecurityException {
		Signature signer = Signature.getInstance(UpdateTrust.ALGORITHM);
		signer.initSign(key);
		signer.update(content);
		return (Base64.getEncoder().encodeToString(signer.sign()) + "\n").getBytes(StandardCharsets.US_ASCII);
	}

	/**
	 * The first key of {@code dir} whose signatures are accepted by {@code publicKeys}: it is tried for real, the public
	 * key written in the file is not believed. Null if there is none.
	 */
	public static PrivateKey findUsable(File dir, List<String> publicKeys) {
		File[] files = dir.listFiles((d, name) -> name.endsWith(EXTENSION));
		if (files == null) {
			return null;
		}
		List<File> sorted = new ArrayList<File>(Arrays.asList(files));
		Collections.sort(sorted);
		byte[] probe = "ScreepT signing probe".getBytes(StandardCharsets.UTF_8);
		for (File file : sorted) {
			try {
				PrivateKey key = load(file);
				if (UpdateTrust.isSignedBy(probe, sign(probe, key), publicKeys)) {
					return key;
				}
			} catch (IOException | GeneralSecurityException | RuntimeException e) {
				// unreadable (another Windows user, damaged file): the next one is tried
			}
		}
		return null;
	}

	/** Protects or unprotects a base64 text with DPAPI, through PowerShell; the secret travels on stdin only */
	private static String dpapi(boolean protect, String input) throws IOException {
		String op = protect ? "Protect" : "Unprotect";
		String script = "$ErrorActionPreference='Stop';Add-Type -AssemblyName System.Security;"
				+ "$b=[Convert]::FromBase64String([Console]::In.ReadLine());"
				+ "[Console]::Out.Write([Convert]::ToBase64String([System.Security.Cryptography.ProtectedData]::" + op
				+ "($b,$null,'CurrentUser')))";
		ProcessBuilder builder = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-Command", script);
		File errors = File.createTempFile("screept-dpapi", ".log");
		builder.redirectError(errors);
		Process process = builder.start();
		try {
			try (OutputStream out = process.getOutputStream()) {
				out.write((input + "\n").getBytes(StandardCharsets.US_ASCII));
			}
			StringBuilder result = new StringBuilder();
			try (InputStream in = process.getInputStream()) {
				byte[] buffer = new byte[4096];
				for (int n; (n = in.read(buffer)) > 0;) {
					result.append(new String(buffer, 0, n, StandardCharsets.US_ASCII));
				}
			}
			if (!process.waitFor(60, TimeUnit.SECONDS) || process.exitValue() != 0 || result.length() == 0) {
				throw new IOException("Windows DPAPI could not " + op.toLowerCase() + " the key");
			}
			return result.toString().trim();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException("Interrupted while using DPAPI", e);
		} finally {
			process.destroy();
			errors.delete();
		}
	}
}
