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

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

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
		target.getAbsoluteFile().getParentFile().mkdirs();
		store(target, dpapi, null, publicKey, secret);
		return publicKey;
	}

	private static final String PASS_SUFFIX = "-passphrase";
	private static final int SALT_BYTES = 16;
	private static final int IV_BYTES = 12;
	static int iterations = 600000;

	/** Writes a key file in one step. With a passphrase the secret is encrypted first, and DPAPI (if any) goes around it. */
	private static void store(File target, boolean dpapi, char[] passphrase, String publicKey, String secret)
			throws IOException, GeneralSecurityException {
		String inner = passphrase == null ? secret : seal(secret, passphrase);
		String stored = dpapi ? dpapi(true, inner) : inner;
		if (dpapi && !inner.equals(dpapi(false, stored))) {
			throw new IOException("DPAPI round trip failed, no key written");
		}
		String text = "# ScreepT update signing key. SECRET: never put it on a server, in git or in a synced folder.\n"
				+ "format=" + (dpapi ? "dpapi" : "plain") + (passphrase == null ? "" : PASS_SUFFIX)
				+ "\npublic=" + publicKey.replace("=", "\\=") + "\nprivate=" + stored.replace("=", "\\=") + "\n";
		File partial = new File(target.getPath() + ".partial");
		Files.write(partial.toPath(), text.getBytes(StandardCharsets.UTF_8));
		Files.move(partial.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
	}

	private static Cipher cipher(int mode, char[] passphrase, int rounds, byte[] salt, byte[] iv) throws GeneralSecurityException {
		PBEKeySpec spec = new PBEKeySpec(passphrase, salt, rounds, 256);
		byte[] key = null;
		try {
			key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
			Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
			return cipher;
		} finally {
			spec.clearPassword();
			if (key != null) {
				Arrays.fill(key, (byte) 0);
			}
		}
	}

	/** base64 of: iterations, salt, iv, AES-GCM ciphertext */
	private static String seal(String secret, char[] passphrase) throws GeneralSecurityException {
		SecureRandom random = new SecureRandom();
		byte[] salt = new byte[SALT_BYTES], iv = new byte[IV_BYTES];
		random.nextBytes(salt);
		random.nextBytes(iv);
		byte[] sealed = cipher(Cipher.ENCRYPT_MODE, passphrase, iterations, salt, iv).doFinal(secret.getBytes(StandardCharsets.US_ASCII));
		return Base64.getEncoder().encodeToString(java.nio.ByteBuffer.allocate(4 + SALT_BYTES + IV_BYTES + sealed.length)
				.putInt(iterations).put(salt).put(iv).put(sealed).array());
	}

	/** @throws javax.crypto.AEADBadTagException if the passphrase is not the right one */
	private static String unseal(String text, char[] passphrase) throws GeneralSecurityException {
		java.nio.ByteBuffer in = java.nio.ByteBuffer.wrap(Base64.getDecoder().decode(text));
		if (in.remaining() < 4 + SALT_BYTES + IV_BYTES + 16) {
			throw new GeneralSecurityException("Damaged key file");
		}
		int rounds = in.getInt();
		if (rounds < 1 || rounds > 50000000) {
			throw new GeneralSecurityException("Damaged key file");
		}
		byte[] salt = new byte[SALT_BYTES], iv = new byte[IV_BYTES];
		in.get(salt).get(iv);
		byte[] sealed = new byte[in.remaining()];
		in.get(sealed);
		return new String(cipher(Cipher.DECRYPT_MODE, passphrase, rounds, salt, iv).doFinal(sealed), StandardCharsets.US_ASCII);
	}

	private static Properties properties(File file) throws IOException {
		Properties props = new Properties();
		try (Reader in = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
			props.load(in);
		}
		return props;
	}

	/** The base64 secret of a key file; the passphrase is asked for, up to three times, only if the file wants one */
	private static String secret(File file, Properties props, Passphrases passphrases) throws IOException, GeneralSecurityException {
		String format = props.getProperty("format", "");
		String stored = props.getProperty("private", "");
		if (format.startsWith("dpapi")) {
			stored = dpapi(false, stored);
		}
		if (!format.endsWith(PASS_SUFFIX)) {
			return stored;
		}
		for (int attempt = 0; attempt < 3 && passphrases != null; attempt++) {
			char[] typed = passphrases.ask(file, attempt > 0);
			if (typed == null) {
				break;
			}
			try {
				return unseal(stored, typed);
			} catch (javax.crypto.AEADBadTagException wrong) {
				// asked again
			} finally {
				Arrays.fill(typed, '\0');
			}
		}
		throw new GeneralSecurityException("The passphrase of " + file.getName() + " was not given");
	}

	static PrivateKey load(File file) throws IOException, GeneralSecurityException {
		return load(file, null);
	}

	static PrivateKey load(File file, Passphrases passphrases) throws IOException, GeneralSecurityException {
		String secret = secret(file, properties(file), passphrases);
		return KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(secret)));
	}

	/**
	 * Protects a key file with a new passphrase (the current one is asked for first, if it has one). The key itself does
	 * not change. The file is replaced only after the new content has been read back.
	 */
	public static void protect(File file, char[] newPassphrase, Passphrases passphrases) throws IOException, GeneralSecurityException {
		Properties props = properties(file);
		String secret = secret(file, props, passphrases);
		boolean dpapi = props.getProperty("format", "").startsWith("dpapi");
		File candidate = new File(file.getPath() + ".new");
		try {
			store(candidate, dpapi, newPassphrase, props.getProperty("public", ""), secret);
			Properties written = properties(candidate);
			String stored = written.getProperty("private", "");
			if (!secret.equals(unseal(dpapi ? dpapi(false, stored) : stored, newPassphrase))) {
				throw new GeneralSecurityException("The protected key does not read back, nothing changed");
			}
			Files.move(candidate.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(candidate.toPath());
		}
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
		return findUsable(dir, publicKeys, null);
	}

	public static PrivateKey findUsable(File dir, List<String> publicKeys, Passphrases passphrases) {
		File[] files = dir.listFiles((d, name) -> name.endsWith(EXTENSION));
		if (files == null) {
			return null;
		}
		List<File> sorted = new ArrayList<File>(Arrays.asList(files));
		Collections.sort(sorted);
		byte[] probe = "ScreepT signing probe".getBytes(StandardCharsets.UTF_8);
		for (File file : sorted) {
			try {
				Properties props = properties(file);
				if (props.getProperty("format", "").endsWith(PASS_SUFFIX) && !publicKeys.contains(props.getProperty("public"))) {
					continue; // no point in asking for the passphrase of a key that could not be used anyway
				}
				PrivateKey key = load(file, passphrases);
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
		Process process = null;
		try {
			process = builder.start();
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
			if (process != null) {
				process.destroy();
			}
			errors.delete();
		}
	}
}
