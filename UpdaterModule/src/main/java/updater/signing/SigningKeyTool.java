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

/**
 * {@code java -cp updater.jar updater.signing.SigningKeyTool} creates the two update signing keys, once (only paths and
 * public keys are printed). With the arguments {@code sign <manifest.properties>} it writes the {@code .sig} of a manifest
 * that is published by hand, like the one of the plugins.
 */
public final class SigningKeyTool {

	public static final String WORK_FILE = "screept-update-lavoro" + SigningKeys.EXTENSION;
	public static final String RESERVE_DIR = "RISERVA-da-spostare-su-chiavetta";
	public static final String RESERVE_FILE = "screept-update-riserva" + SigningKeys.EXTENSION;

	private SigningKeyTool() {
	}

	public static void main(String[] args) throws Exception {
		File dir = SigningKeys.directory();
		if (args.length == 2 && "sign".equals(args[0])) {
			UploadSigner signer = new UploadSigner();
			java.security.PrivateKey key = signer.requireKey();
			if (key == null) {
				System.exit(1);
			}
			System.out.println("signature: " + signer.sign(new File(args[1]), key));
			return;
		}
		if (args.length == 1 && "passphrase".equals(args[0])) {
			setPassphrase(dir, Passphrases.DIALOGS);
			System.exit(0);
		}
		if (args.length == 3 && "app".equals(args[0])) {
			// signs the program files of an Application folder: app <folder> <version>
			UploadSigner signer = new UploadSigner();
			java.security.PrivateKey key = signer.requireKey();
			if (key == null) {
				System.exit(1);
			}
			File appDir = new File(args[1]);
			AppIntegrity.write(appDir, args[2], key);
			AppIntegrity.Report report = AppIntegrity.verify(appDir);
			System.out.println("signed " + report.files + " files, verification: " + report.status);
			System.exit(report.status == AppIntegrity.Status.AUTHENTIC ? 0 : 1);
		}
		File work = new File(dir, WORK_FILE);
		File reserve = new File(new File(dir, RESERVE_DIR), RESERVE_FILE);
		if (work.exists() || reserve.exists()) {
			throw new IllegalStateException("Keys exist already in " + dir + ": nothing done");
		}
		String workPublic = SigningKeys.generate(work, true);
		String reservePublic = SigningKeys.generate(reserve, false);
		System.out.println("work key    : " + work);
		System.out.println("work public : " + workPublic);
		System.out.println("reserve key : " + reserve);
		System.out.println("reserve pub : " + reservePublic);
	}

	/** Puts a passphrase, asked for separately, on the work key and on the reserve key, those of the two that are on this disk */
	static void setPassphrase(File dir, Passphrases passphrases) {
		StringBuilder report = new StringBuilder();
			for (File file : new File[] { new File(dir, WORK_FILE), new File(new File(dir, RESERVE_DIR), RESERVE_FILE) }) {
				if (!file.isFile()) {
					report.append(file.getName()).append(": non trovata, saltata\n");
					continue;
				}
				char[] chosen = passphrases.choose(file);
				if (chosen == null) {
					report.append(file.getName()).append(": annullata, non modificata\n");
					continue;
				}
				try {
					SigningKeys.protect(file, chosen, passphrases);
					report.append(file.getName()).append(": protetta\n");
				} catch (java.io.IOException | java.security.GeneralSecurityException e) {
					report.append(file.getName()).append(": NON modificata (").append(e.getMessage()).append(")\n");
				} finally {
					java.util.Arrays.fill(chosen, '\0');
				}
			}
		System.out.println(report);
		if (!java.awt.GraphicsEnvironment.isHeadless() && System.getProperty("screept.signing.noPrompt") == null) {
			javax.swing.JOptionPane.showMessageDialog(null, report.toString());
		}
	}
}
