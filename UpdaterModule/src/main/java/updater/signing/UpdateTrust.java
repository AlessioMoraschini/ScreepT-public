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
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Properties;

import various.common.light.network.utils.DownloadUtils;

/**
 * What ScreepT believes of an update server: a manifest is used only if the file {@code <manifest>.sig} next to it is a
 * valid ECDSA P-256 signature of its exact bytes, made with one of the keys below. The hashes of everything that is
 * downloaded afterwards come from the verified manifest.
 */
public final class UpdateTrust {

	public static final String SIGNATURE_SUFFIX = ".sig";
	static final String ALGORITHM = "SHA256withECDSA";

	/** Public keys (X.509, base64): the working key and the reserve one, kept offline */
	private static final List<String> EMBEDDED = Collections.unmodifiableList(Arrays.asList(
			"MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEeoNVrnBZXoKfQPiQxcVq8OKC5Sjz59yZN+4xiqzK6dVmxbepZ4UVQh22f5reE1wVHPDXiD5ew88IvnIMWQU0Sg==",
			"MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEyZl5qTEd2NP4k8ZZ6ApuSfiXfBq6HG+wsHdXUMlIuk6XWzhv1nsXyH3VwyQ9QPu2NDQWDxKKJ2UpfuCucg58Pw=="));

	private static volatile List<String> trusted = EMBEDDED;

	private UpdateTrust() {
	}

	public static List<String> embeddedKeys() {
		return EMBEDDED;
	}

	public static List<String> trustedKeys() {
		return trusted;
	}

	/** For tests only; null goes back to the embedded keys */
	public static void useKeysForTests(List<String> keys) {
		trusted = keys == null ? EMBEDDED : Collections.unmodifiableList(new ArrayList<String>(keys));
	}

	/** True if {@code signatureFile} (base64 text) signs {@code content} with one of {@code keys}. Never throws. */
	public static boolean isSignedBy(byte[] content, byte[] signatureFile, List<String> keys) {
		if (content == null || signatureFile == null || keys == null) {
			return false;
		}
		byte[] signature;
		try {
			signature = Base64.getDecoder().decode(new String(signatureFile, StandardCharsets.US_ASCII).trim());
		} catch (IllegalArgumentException e) {
			return false;
		}
		for (String key : keys) {
			try {
				Signature verifier = Signature.getInstance(ALGORITHM);
				verifier.initVerify(parsePublic(key));
				verifier.update(content);
				if (verifier.verify(signature)) {
					return true;
				}
			} catch (GeneralSecurityException | RuntimeException e) {
				// malformed key or signature: it does not verify with this key
			}
		}
		return false;
	}

	static PublicKey parsePublic(String base64) throws GeneralSecurityException {
		return KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(base64)));
	}

	/**
	 * Reads a downloaded manifest, after checking its signature (downloaded from {@code manifestUrl + ".sig"}). The
	 * properties are parsed from the very bytes that were verified.
	 *
	 * @throws UpdateSignatureException if the signature is missing or wrong
	 */
	public static Properties readVerified(File manifest, URL manifestUrl) throws UpdateSignatureException, IOException {
		File signatureFile = new File(manifest.getPath() + SIGNATURE_SUFFIX);
		Files.deleteIfExists(signatureFile.toPath());
		byte[] signature;
		try {
			URL url = new URL(manifestUrl.toExternalForm() + SIGNATURE_SUFFIX);
			signature = Files.readAllBytes(DownloadUtils.downloadFile(true, url, signatureFile.getPath(), null).toPath());
		} catch (Exception e) {
			throw new UpdateSignatureException(refusal("the signature of " + manifestUrl + " could not be downloaded"));
		} finally {
			Files.deleteIfExists(signatureFile.toPath());
		}
		byte[] content = Files.readAllBytes(manifest.toPath());
		if (!isSignedBy(content, signature, trusted)) {
			throw new UpdateSignatureException(refusal("the signature of " + manifestUrl + " is not valid"));
		}
		Files.write(signatureFile.toPath(), signature); // kept: the updater checks it again before installing
		Properties props = new Properties();
		props.load(new ByteArrayInputStream(content));
		return props;
	}

	private static String refusal(String why) {
		return "<html><body style='width:340px'><b>Download refused: it is not signed by the author of ScreepT.</b><br><br>"
				+ "Nothing was installed. It can be a publication still in progress (retry in a few minutes) or a server that "
				+ "has been tampered with: do not install anything from it by hand.<br><br>(" + why + ")</body></html>";
	}
}
