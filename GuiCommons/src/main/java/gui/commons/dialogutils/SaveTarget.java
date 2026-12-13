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
package gui.commons.dialogutils;

import java.awt.Component;
import java.io.File;

import javax.swing.JOptionPane;

import various.common.light.i18n.I18n;

/** What to do when the file chosen for saving is already there: overwrite, keep both with a number, or give up */
public final class SaveTarget {

	private SaveTarget() {
	}

	/** @return the file to write, or null if the user gave up */
	public static File confirm(Component parent, File target) {
		if (!target.exists()) {
			return target;
		}
		File other = unique(target);
		Object[] options = { I18n.t("misc.overwrite"), I18n.fmt("gui.save_as_other", other.getName()), I18n.t("common.cancel") };
		int choice = JOptionPane.showOptionDialog(parent, I18n.fmt("msg.file_already_there", target.getName()),
				I18n.t("common.file_exists"), JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[1]);
		return choice == 0 ? target : choice == 1 ? other : null;
	}

	/** The first of "name (1).ext", "name (2).ext"... that does not exist; a free name stays as it is */
	public static File unique(File target) {
		if (!target.exists()) {
			return target;
		}
		String name = target.getName();
		int dot = name.lastIndexOf('.');
		String base = dot > 0 ? name.substring(0, dot) : name;
		String extension = dot > 0 ? name.substring(dot) : "";
		// a number already there counts on, instead of piling up
		base = base.replaceFirst(" \\(\\d+\\)$", "");
		for (int i = 1;; i++) {
			File candidate = new File(target.getParentFile(), base + " (" + i + ")" + extension);
			if (!candidate.exists()) {
				return candidate;
			}
		}
	}
}
