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

import java.awt.Desktop;
import java.awt.GraphicsEnvironment;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JOptionPane;

/**
 * Part of the uploader: before anything is sent to the server it makes sure that there is a private key whose signature
 * will be accepted by the ScreepT that the users have now (the keys of the last published release), and it signs the
 * manifest with it.
 */
public final class UploadSigner {

	/** Keys trusted by the last published release, one per line, kept next to the private keys */
	static final String PUBLISHED_KEYS_FILE = "published-public-keys.txt";

	public enum Choice {
		RETRY, OPEN_FOLDER, ABORT
	}

	/** How the problem is shown to the author */
	public interface Prompt {
		Choice ask(String message);

		void openFolder(File dir);
	}

	private final File dir;
	private final List<String> buildKeys;
	private final Prompt prompt;
	private final Passphrases passphrases;

	public UploadSigner(File dir, List<String> buildKeys, Prompt prompt) {
		this(dir, buildKeys, prompt, Passphrases.DIALOGS);
	}

	UploadSigner(File dir, List<String> buildKeys, Prompt prompt, Passphrases passphrases) {
		this.passphrases = passphrases;
		this.dir = dir;
		this.buildKeys = buildKeys;
		this.prompt = prompt;
	}

	public UploadSigner() {
		this(SigningKeys.directory(), UpdateTrust.trustedKeys(), new DialogPrompt());
	}

	/** The keys the users' ScreepT accepts: those of the last published release, or of this build before the first one */
	List<String> keysOfLastRelease() throws IOException {
		File file = new File(dir, PUBLISHED_KEYS_FILE);
		if (!file.isFile()) {
			return buildKeys;
		}
		List<String> keys = new ArrayList<String>();
		for (String line : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
			if (!line.trim().isEmpty() && !line.startsWith("#")) {
				keys.add(line.trim());
			}
		}
		return keys;
	}

	/**
	 * Waits until a usable private key is there, asking the author to retry or give up.
	 *
	 * @return the key, or null if the author gave up: nothing must be uploaded
	 */
	public PrivateKey requireKey() {
		while (true) {
			String problem;
			try {
				List<String> released = keysOfLastRelease();
				PrivateKey key = SigningKeys.findUsable(dir, released, passphrases);
				if (key != null) {
					return key;
				}
				problem = "Nessuna chiave privata in\n" + dir + "\ncorrisponde alla chiave pubblica dell'ultimo rilascio,\noppure la sua passphrase non e' stata inserita.";
			} catch (IOException e) {
				problem = "Non riesco a leggere le chiavi dell'ultimo rilascio:\n" + e;
			}
			String message = problem + "\n\nSe pubblichi cosi, gli utenti NON potranno fare l'aggiornamento automatico.\n"
					+ "Non e' stato caricato nulla.\n\nMetti la chiave giusta (file " + SigningKeys.EXTENSION + ") nella cartella e premi Riprova.";
			Choice choice = prompt.ask(message);
			if (choice == Choice.OPEN_FOLDER) {
				dir.mkdirs();
				prompt.openFolder(dir);
			} else if (choice != Choice.RETRY) {
				return null;
			}
		}
	}

	/** Writes {@code <manifest>.sig} and verifies it with the keys of the last release */
	public File sign(File manifest, PrivateKey key) throws IOException, GeneralSecurityException {
		byte[] content = Files.readAllBytes(manifest.toPath());
		byte[] signature = SigningKeys.sign(content, key);
		if (!UpdateTrust.isSignedBy(content, signature, keysOfLastRelease())) {
			throw new GeneralSecurityException("The signature just made is not accepted by the last release");
		}
		File out = new File(manifest.getAbsolutePath() + UpdateTrust.SIGNATURE_SUFFIX);
		Files.write(out.toPath(), signature);
		return out;
	}

	/** After a complete upload of the updates: from now on the users have a ScreepT that trusts the keys of this build */
	public void rememberPublishedKeys() throws IOException {
		StringBuilder text = new StringBuilder("# public keys trusted by the last published ScreepT, written by the uploader\n");
		for (String key : buildKeys) {
			text.append(key).append('\n');
		}
		dir.mkdirs();
		File partial = new File(dir, PUBLISHED_KEYS_FILE + ".partial");
		Files.write(partial.toPath(), text.toString().getBytes(StandardCharsets.UTF_8));
		Files.move(partial.toPath(), new File(dir, PUBLISHED_KEYS_FILE).toPath(), StandardCopyOption.REPLACE_EXISTING);
	}

	static final class DialogPrompt implements Prompt {
		@Override
		public Choice ask(String message) {
			System.err.println(message);
			if (GraphicsEnvironment.isHeadless() || System.getProperty("screept.signing.noPrompt") != null) {
				return Choice.ABORT;
			}
			Object[] options = { "Riprova", "Apri cartella chiave", "Annulla" };
			int answer = JOptionPane.showOptionDialog(null, message + "\n\nApri cartella chiave: inserisci qui la tua chiave .screept-signing",
					"Firma degli aggiornamenti", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
			return answer == 0 ? Choice.RETRY : answer == 1 ? Choice.OPEN_FOLDER : Choice.ABORT;
		}

		@Override
		public void openFolder(File dir) {
			try {
				Desktop.getDesktop().open(dir);
			} catch (IOException | RuntimeException e) {
				System.err.println("Cannot open " + dir + ": " + e);
			}
		}
	}
}
