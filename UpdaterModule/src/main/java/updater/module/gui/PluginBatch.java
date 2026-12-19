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
package updater.module.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeoutException;

import updater.module.plugins.PluginDTO;
import updater.module.plugins.PluginManager;
import various.common.light.i18n.I18n;
import various.common.light.om.exception.ProgressBarInterruptedException;
import various.common.light.utility.log.SafeLogger;

/**
 * Several plugins in one go (install, update, remove): every plugin is done on its own, so one that fails
 * (network, hash, files in use, not compatible) is reported and the others go on. The changes take effect at the next start.
 */
final class PluginBatch {

	private static final SafeLogger logger = new SafeLogger(PluginBatch.class);

	enum Op { INSTALL, UPDATE, REMOVE }

	enum Outcome { DONE, FAILED, INCOMPATIBLE, SKIPPED }

	static final class Result {
		final String name;
		final Op op;
		final Outcome outcome;
		final String detail;

		Result(String name, Op op, Outcome outcome, String detail) {
			this.name = name;
			this.op = op;
			this.outcome = outcome;
			this.detail = detail == null ? "" : detail;
		}
	}

	private PluginBatch() {
	}

	/** What ticking a plugin means: install if missing, update if old, remove if already up to date. */
	static Op opFor(PluginDTO plugin) {
		return !plugin.installationCompleted ? Op.INSTALL : !plugin.isUpToDate() ? Op.UPDATE : Op.REMOVE;
	}

	static String opName(Op op) {
		return I18n.t(op == Op.INSTALL ? "plug.op_install" : op == Op.UPDATE ? "plug.op_update" : "plug.op_remove");
	}

	/** Runs the plugins one after the other; never throws: each problem becomes a {@link Result}. */
	static List<Result> run(PluginManager manager, List<PluginDTO> plugins) {
		List<Result> results = new ArrayList<Result>();
		boolean stopped = false;
		for (PluginDTO clicked : plugins) {
			Op op = opFor(clicked);
			String name = PluginManager.displayName(clicked);
			if (stopped) {
				results.add(new Result(name, op, Outcome.SKIPPED, ""));
				continue;
			}
			try {
				PluginDTO cached = manager.retrieveFromCache(clicked.getName());
				PluginDTO plugin = cached != null ? cached : clicked;
				if (op != Op.REMOVE) {
					String problem = PluginManager.compatibilityProblem(plugin);
					if (problem != null) {
						results.add(new Result(name, op, Outcome.INCOMPATIBLE, problem));
						continue;
					}
				}
				boolean ok = true;
				if (op == Op.REMOVE) {
					ok = manager.removePlugin(plugin, false);
				} else if (op == Op.UPDATE) {
					ok = manager.removePlugin(plugin, true);
				} else {
					manager.installPlugin(manager.downloadPlugin(plugin));
				}
				results.add(new Result(name, op, ok ? Outcome.DONE : Outcome.FAILED, ok ? "" : I18n.t("msg.plugin_removal_error")));
			} catch (ProgressBarInterruptedException e) {
				results.add(new Result(name, op, Outcome.SKIPPED, ""));
				stopped = true; // the user stopped the download: the rest is not started
			} catch (Throwable e) {
				logger.error("Plugin " + name + " failed in the batch", e);
				String why = e instanceof TimeoutException ? I18n.t("msg.server_unreachable") : String.valueOf(e.getMessage());
				results.add(new Result(name, op, Outcome.FAILED, why));
			}
		}
		return results;
	}

	/** The outcome as one text (HTML list) and whether everything went well. */
	static String report(List<Result> results) {
		StringBuilder sb = new StringBuilder("<html><body width='460'>");
		int done = 0;
		for (Result r : results) {
			if (r.outcome == Outcome.DONE) {
				done++;
			}
		}
		sb.append(I18n.fmt("plug.batch_done", done, results.size())).append("<ul>");
		for (Result r : results) {
			String line;
			switch (r.outcome) {
			case DONE:
				line = I18n.fmt("plug.batch_ok", opName(r.op), r.name);
				break;
			case INCOMPATIBLE:
				line = I18n.fmt("plug.batch_incompatible", opName(r.op), r.name, r.detail);
				break;
			case SKIPPED:
				line = I18n.fmt("plug.batch_skipped", opName(r.op), r.name);
				break;
			default:
				line = I18n.fmt("plug.batch_failed", opName(r.op), r.name, r.detail);
				break;
			}
			sb.append("<li>").append(line.replace("&", "&amp;").replace("<", "&lt;")).append("</li>");
		}
		return sb.append("</ul></body></html>").toString();
	}

	static boolean allDone(List<Result> results) {
		for (Result r : results) {
			if (r.outcome != Outcome.DONE) {
				return false;
			}
		}
		return true;
	}
}
