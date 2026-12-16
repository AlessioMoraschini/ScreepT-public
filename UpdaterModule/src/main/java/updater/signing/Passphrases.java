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

import java.awt.GraphicsEnvironment;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.util.Arrays;

import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPasswordField;

/** How the passphrase of a signing key is asked to the author. It is never stored, printed or taken from arguments. */
public interface Passphrases {

	int MIN_LENGTH = 10;

	/** @return the passphrase of this key file, null if the author gave up */
	char[] ask(File keyFile, boolean wrongBefore);

	/** @return the passphrase to protect this key with from now on, null if the author gave up */
	char[] choose(File keyFile);

	Passphrases DIALOGS = new Passphrases() {
		private boolean unavailable() {
			return GraphicsEnvironment.isHeadless() || System.getProperty("screept.signing.noPrompt") != null;
		}

		@Override
		public char[] ask(File keyFile, boolean wrongBefore) {
			if (unavailable()) {
				return null;
			}
			JPasswordField field = new JPasswordField(24);
			String text = (wrongBefore ? "Passphrase sbagliata. " : "") + "Passphrase della chiave " + keyFile.getName();
			JOptionPane pane = new JOptionPane(new Object[] { new JLabel(text), field }, JOptionPane.QUESTION_MESSAGE, JOptionPane.OK_CANCEL_OPTION);
			JDialog dialog = pane.createDialog("Firma ScreepT");
			dialog.setAlwaysOnTop(true);
			dialog.addWindowFocusListener(new WindowAdapter() {
				@Override
				public void windowGainedFocus(WindowEvent e) {
					field.requestFocusInWindow();
				}
			});
			dialog.setVisible(true);
			dialog.dispose();
			return Integer.valueOf(JOptionPane.OK_OPTION).equals(pane.getValue()) ? field.getPassword() : null;
		}

		@Override
		public char[] choose(File keyFile) {
			if (unavailable()) {
				return null;
			}
			JPasswordField first = new JPasswordField(24);
			JPasswordField second = new JPasswordField(24);
			String problem = " ";
			while (true) {
				Object[] form = { "Chiave: " + keyFile.getName(), "Usane una diversa per la chiave di lavoro e per la riserva.",
						"Nuova passphrase (almeno " + MIN_LENGTH + " caratteri):", first, "Ripetila:", second,
						"Se la dimentichi le chiavi non si recuperano.", problem };
				if (JOptionPane.showConfirmDialog(null, form, "Passphrase delle chiavi di firma", JOptionPane.OK_CANCEL_OPTION,
						JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
					return null;
				}
				char[] a = first.getPassword(), b = second.getPassword();
				boolean same = Arrays.equals(a, b);
				Arrays.fill(b, '\0');
				if (same && a.length >= MIN_LENGTH) {
					return a;
				}
				Arrays.fill(a, '\0');
				problem = same ? "Troppo corta." : "Le due non coincidono.";
			}
		}
	};
}
