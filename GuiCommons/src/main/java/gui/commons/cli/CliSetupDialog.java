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
 *	 http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the
 * License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language governing permissions
 * and limitations under the License.
 */
package gui.commons.cli;

import java.awt.Dialog;
import java.awt.Window;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import gui.commons.frameutils.frame.arch.ToolStyle;
import gui.commons.help.GuideAnchors;
import gui.commons.help.GuideHelp;
import gui.commons.imagestudio.DialogFit;
import net.miginfocom.swing.MigLayout;
import os.commons.cli.CliPathManager;
import various.common.light.cli.CliTool;
import various.common.light.cli.Scpt;
import various.common.light.i18n.I18n;

/**
 * Window of the Shell: puts the {@code scpt} command in the PATH of the user (or takes it out) and opens the guide of the
 * command line. The work (PowerShell on Windows, a few files elsewhere) runs off the event thread.
 */
public class CliSetupDialog extends JDialog {
	private static final long serialVersionUID = 1L;

	/** The window while it is open: modeless (the guide must stay usable), so one at a time */
	private static CliSetupDialog opened;

	private final CliPathManager manager;
	private final ToolStyle.Badge badge = ToolStyle.badge();
	private final JLabel folder = ToolStyle.mutedLabel("");
	private final JLabel message = ToolStyle.mutedLabel("");
	private final JButton add = ToolStyle.button(I18n.t("cli.add"), null, I18n.t("cli.add_tip"));
	private final JButton remove = ToolStyle.button(I18n.t("cli.remove"), null, I18n.t("cli.remove_tip"));

	public CliSetupDialog(Window owner, CliPathManager manager) {
		super(owner, I18n.t("cli.title"), Dialog.ModalityType.MODELESS);
		this.manager = manager;

		JPanel content = new JPanel(new MigLayout("insets 16 18 14 18, wrap 1, gapy 8, hidemode 3", "[grow,fill,420:n:n]", ""));
		content.add(ToolStyle.header(I18n.t("cli.title"), I18n.t("cli.subtitle")), "gapbottom 4");
		content.add(badge);
		content.add(ToolStyle.mutedLabel(I18n.t("cli.folder") + ":"), "gaptop 4");
		content.add(folder, "gapleft 6, wmin 0");

		JLabel tryIt = ToolStyle.mutedLabel(I18n.t("cli.try_it"));
		JLabel sample = new JLabel("scpt --help");
		sample.setFont(ToolStyle.mono(0f));
		content.add(tryIt, "gaptop 6");
		content.add(sample, "gapleft 6");
		content.add(ToolStyle.mutedLabel(I18n.t("cli.howto")), "gaptop 6");
		content.add(howTo(), "gapleft 6");
		content.add(ToolStyle.mutedLabel(wrap(I18n.t("cli.reopen_note"))), "gaptop 6, wmin 0");
		content.add(message, "wmin 0");

		JButton guide = ToolStyle.button(I18n.t("cli.guide"), null, null);
		JButton close = ToolStyle.button(I18n.t("common.close"), null, null);
		JPanel buttons = new JPanel(new MigLayout("insets 0, gapx 8", "[][]push[][]", ""));
		buttons.setOpaque(false);
		buttons.add(add);
		buttons.add(remove);
		buttons.add(guide);
		buttons.add(close);
		content.add(buttons, "gaptop 8, growx");

		add.addActionListener(e -> run(true));
		remove.addActionListener(e -> run(false));
		guide.addActionListener(e -> GuideHelp.open(getOwner(), GuideAnchors.CLI));
		close.addActionListener(e -> dispose()); // closed by user
		getRootPane().setDefaultButton(close);
		ToolStyle.bindKey(this, javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0), "closeCli", this::dispose);

		setContentPane(content);
		showChecking();
		DialogFit.apply(this, owner);
		setLocationRelativeTo(owner);
		refresh();
	}

	/** One button for each tool of scpt: its section of the guide, with examples */
	private JPanel howTo() {
		JPanel tools = new JPanel(new MigLayout("insets 0, gap 6 6, wrap 4", "[fill,sg][fill,sg][fill,sg][fill,sg]", ""));
		tools.setOpaque(false);
		for (CliTool tool : Scpt.tools()) {
			JButton button = I18n.userContent(ToolStyle.button(tool.name(), null, tool.summary())); // a word to type: "scpt search" in every language
			button.addActionListener(e -> GuideHelp.open(getOwner(), GuideAnchors.cliTool(tool.name())));
			tools.add(button);
		}
		// the Shell window itself, where this window is opened from
		JButton shell = I18n.userContent(ToolStyle.button("shell", null, I18n.t("gui.interactive_terminal_a_real_shell_with")));
		shell.addActionListener(e -> GuideHelp.open(getOwner(), GuideAnchors.SHELL));
		tools.add(shell);
		return tools;
	}

	/** Opens the window for the ScreepT that is running (the launchers next to its jar) */
	public static void open(Window owner) {
		if (opened != null && opened.isDisplayable()) {
			opened.toFront();
			return;
		}
		opened = new CliSetupDialog(owner, new CliPathManager(CliPathManager.defaultBinDir()));
		opened.setVisible(true);
	}

	private void showChecking() {
		badge.setStatus(I18n.t("cli.checking"), null, ToolStyle.muted());
		folder.setText(manager.getBinDir() == null ? "-" : manager.getBinDir().getPath());
		add.setEnabled(false);
		remove.setEnabled(false);
	}

	/** Reads the state (off the event thread: on Windows it asks the registry) and shows it */
	private void refresh() {
		new Thread(() -> {
			CliPathManager.Status status = manager.status();
			SwingUtilities.invokeLater(() -> show(status));
		}, "cli-path-status").start();
	}

	private void show(CliPathManager.Status status) {
		switch (status.state) {
		case INSTALLED:
			badge.setStatus(I18n.t("cli.status_installed"), null, ToolStyle.GREEN);
			add.setEnabled(false);
			remove.setEnabled(true);
			add.setText(I18n.t("cli.add"));
			break;
		case OTHER_FOLDER:
			badge.setStatus(I18n.t("cli.status_other"), null, ToolStyle.ORANGE);
			add.setText(I18n.t("cli.update"));
			add.setEnabled(true);
			remove.setEnabled(true);
			message.setText(status.folder == null ? "" : status.folder);
			break;
		case NOT_INSTALLED:
			badge.setStatus(I18n.t("cli.status_missing"), null, ToolStyle.BLUE);
			add.setText(I18n.t("cli.add"));
			add.setEnabled(true);
			remove.setEnabled(false);
			break;
		case ERROR:
			badge.setStatus(I18n.fmt("cli.status_error", status.detail), null, ToolStyle.RED);
			add.setEnabled(false);
			remove.setEnabled(false);
			break;
		default:
			badge.setStatus(I18n.t("cli.status_unavailable"), null, ToolStyle.RED);
			add.setEnabled(false);
			remove.setEnabled(false);
			break;
		}
		pack();
	}

	private void run(boolean install) {
		add.setEnabled(false);
		remove.setEnabled(false);
		message.setText("");
		new Thread(() -> {
			CliPathManager.Result result = install ? manager.install() : manager.uninstall();
			CliPathManager.Status status = manager.status();
			SwingUtilities.invokeLater(() -> {
				show(status);
				message.setText(wrap(describe(result)));
				message.setForeground(result.isOk() ? ToolStyle.muted() : ToolStyle.RED);
				pack();
			});
		}, "cli-path-change").start();
	}

	/** Text that wraps inside the width of the window */
	private static String wrap(String text) {
		return "<html><body style='width: 390px'>" + text.replace("&", "&amp;").replace("<", "&lt;") + "</body></html>";
	}

	private static String describe(CliPathManager.Result r) {
		switch (r.outcome) {
		case INSTALLED:
		case UPDATED:
			return I18n.t("cli.done_added") + (r.detail == null ? "" : "  " + I18n.fmt("cli.done_rc", r.detail));
		case ALREADY_INSTALLED:
			return I18n.t("cli.status_installed");
		case REMOVED:
			return I18n.t("cli.done_removed");
		case NOT_INSTALLED:
			return I18n.t("cli.status_missing");
		case FOREIGN_FILE:
			return I18n.fmt("cli.foreign", r.detail);
		case UNAVAILABLE:
			return I18n.t("cli.status_unavailable");
		default:
			return I18n.fmt("cli.error", r.detail);
		}
	}
}
