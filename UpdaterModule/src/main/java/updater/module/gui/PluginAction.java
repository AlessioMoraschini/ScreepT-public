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
package updater.module.gui;

import java.util.concurrent.TimeoutException;

import javax.swing.JButton;
import javax.swing.JOptionPane;

import updater.module.plugins.PluginDTO;
import updater.module.plugins.PluginManager;
import various.common.light.gui.dialogs.msg.JOptionHelper;
import various.common.light.i18n.I18n;
import various.common.light.om.exception.ProgressBarInterruptedException;
import various.common.light.utility.hash.UnreadableFileException;
import various.common.light.utility.log.SafeLogger;
import various.common.light.utility.string.StringWorker;

/**
 * What happens when the button of a plugin row is clicked: asks what to do (install, update, remove),
 * checks compatibility, runs the operation and tells the outcome. Dialogs go through {@link PluginManagerGUI#dialogHelper}.
 */
final class PluginAction implements Runnable {

	private static final SafeLogger logger = new SafeLogger(PluginAction.class);

	static final String UPDATE_OPTION = "Update";

	enum Decision { CANCEL, INSTALL, UPDATE, REMOVE }

	private final IPluginManagerGui gui;
	private final JButton button;
	private final String pluginName;
	/** Kept as a field so that an error while running the operation still counts as "confirmed" (the manager is restarted) */
	private Decision decided = Decision.CANCEL;

	PluginAction(IPluginManagerGui gui, JButton button, String pluginName) {
		this.gui = gui;
		this.button = button;
		this.pluginName = pluginName;
	}

	@Override
	public void run() {
		button.setEnabled(false);
		logger.info("Starting plugin installation: " + pluginName);

		if (!gui.isInstalling()) {
			gui.setInstalling(true);
			try {
				execute();
			} catch (Throwable e) {
				logger.error("An error occurred", e);
			}
		} else {
			logger.warn("Exiting, installation already in progress.");
			new JOptionHelper(gui.getFrame()).warn(I18n.t("msg.wait_installation"), I18n.t("msg.already_installing"));
		}

		finish(decided != Decision.CANCEL);
	}

	private void execute() {
		PluginDTO clicked = gui.getPluginDTO(pluginName);
		boolean installed = clicked.installationCompleted;
		PluginManager manager = gui.getPluginManager();
		PluginDTO plugin = manager.retrieveFromCache(clicked.getName());

		decided = decide(plugin, installed);
		switch (decided) {
		case REMOVE:
			remove(manager, plugin, false);
			break;
		case UPDATE:
			remove(manager, plugin, true);
			break;
		case INSTALL:
			install(manager, plugin);
			break;
		default:
			break;
		}
	}

	/** Asks the user: nothing to choose for a plugin to install or already up to date, install/update vs remove otherwise */
	private Decision decide(PluginDTO plugin, boolean installed) {
		String prefix = ButtonEditor.getButtonString(plugin, true);
		Decision decision;
		// a plugin that asks for a newer ScreepT has its own question below: not repeated among the warnings
		String problem = PluginManager.compatibilityProblem(plugin);
		String warnings = PluginManager.warningsHtml(plugin, problem);

		if (!installed || plugin.isUpToDate()) {
			String question = prefix + plugin.getName() + " ?";
			boolean confirm = PluginManagerGUI.dialogHelper.yesOrNo(installed ? question : withWarnings(question, warnings));
			decision = !confirm ? Decision.CANCEL : installed ? Decision.REMOVE : Decision.INSTALL;
		} else {
			String option = PluginManagerGUI.dialogHelper.showYNMessageCommon(
					withWarnings("Choose an option for " + plugin.getName(), warnings),
					"Update or remove " + plugin.getName(),
					JOptionPane.QUESTION_MESSAGE,
					false,
					new String[] { UPDATE_OPTION, PluginManagerGUI.BUTTON_UNINSTALL },
					0);
			decision = StringWorker.isEmpty(option) ? Decision.CANCEL
					: UPDATE_OPTION.equals(option) ? Decision.UPDATE : Decision.REMOVE;
		}

		// a plugin that asks for a newer ScreepT than this one: the user is told, and where to get it
		if (decision == Decision.INSTALL || decision == Decision.UPDATE) {
			if (problem != null
					&& !PluginManagerGUI.dialogHelper.yesOrNo(problem + " " + I18n.t("plug.continue_anyway"), I18n.t("plug.compatibility_title"))) {
				decision = Decision.CANCEL;
			}
		}
		return decision;
	}

	private static String withWarnings(String question, String warnings) {
		return warnings.isEmpty() ? question : "<html><body width='420'>" + question + "<br><br>" + warnings + "</body></html>";
	}

	private void remove(PluginManager manager, PluginDTO plugin, boolean updateAfterDelete) {
		if (manager.removePlugin(plugin, updateAfterDelete)) {
			String message = I18n.t("msg.plugin_uninstalled_restart");
			logger.info(message);
			PluginManagerGUI.dialogHelper.info(message, I18n.t("msg.plugin_uninstalled"));
		} else {
			String message = I18n.t("msg.plugin_removal_error");
			logger.warn(message);
			PluginManagerGUI.dialogHelper.warn(message, I18n.t("common.an_error_occurred"));
		}
	}

	private void install(PluginManager manager, PluginDTO plugin) {
		try {
			PluginDTO downloaded = manager.downloadPlugin(plugin);
			manager.installPlugin(downloaded);
			String message = I18n.t("msg.plugin_installed_restart");
			logger.info(message);
			PluginManagerGUI.dialogHelper.info(message, I18n.t("msg.plugin_installed"));
		} catch (updater.module.plugins.PluginVerificationException e) {
			logger.warn(e.getMessage());
			PluginManagerGUI.dialogHelper.error(e.getMessage(), I18n.t("msg.file_verification_failed"));
		} catch (UnreadableFileException e) {
			logger.error(e.getMessage(), e);
			PluginManagerGUI.dialogHelper.error(e.getMessage(), I18n.t("msg.file_verification_failed"));
		} catch (ProgressBarInterruptedException e) {
			String message = I18n.t("msg.installation_interrupted");
			logger.info(message);
			PluginManagerGUI.dialogHelper.info(message, I18n.t("msg.interrupted_by_user"));
		} catch (Throwable e) {
			String key = e instanceof TimeoutException ? "msg.server_unreachable" : "msg.installation_error";
			String message = I18n.t(key);
			logger.error(message, e);
			PluginManagerGUI.dialogHelper.error(message, I18n.t("common.an_error_occurred"));
		}
	}

	private void finish(boolean confirm) {
		logger.info("Refreshing elements...");
		button.setEnabled(true);
		gui.setInstalling(false);
		try {
			if (confirm) {
				gui.restart();
			} else {
				// Workaround to reset button graphics
				button.doClick();
			}
		} catch (Throwable e) {
			logger.error("Error restarting plugin manager");
		}
		gui.getTable().revalidate();
		gui.getTable().repaint(50);
		logger.info("Process completed, refresh completed!");
	}
}
