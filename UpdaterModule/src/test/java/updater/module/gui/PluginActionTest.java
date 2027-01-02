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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import updater.module.plugins.PluginDTO;
import updater.module.plugins.PluginManager;
import various.common.light.gui.dialogs.msg.JOptionHelper;
import various.common.light.i18n.I18n;
import various.common.light.om.exception.ProgressBarInterruptedException;

/** The click on a plugin button, without windows: scripted dialogs and a plugin manager that only records what it is asked. */
public class PluginActionTest {

	/** Dialogs that answer from a script and remember what they said */
	static class ScriptedDialogs extends JOptionHelper {
		boolean yes = true;
		String choice = null;
		final List<String> shown = new ArrayList<String>();
		final List<String> questions = new ArrayList<String>();

		ScriptedDialogs() {
			super(null);
		}

		@Override
		public boolean yesOrNo(String msg) {
			questions.add(msg);
			return yes;
		}

		@Override
		public boolean yesOrNo(String msg, String title) {
			questions.add(msg + "|" + title);
			return yes;
		}

		@Override
		public String showYNMessageCommon(Object msg, String title, int msgType, boolean warningType, String[] optionsAvailable, int initialOptionIndex) {
			questions.add("choose:" + title);
			return choice;
		}

		@Override
		public void info(String msg, String title) {
			shown.add("info:" + msg);
		}

		@Override
		public void warn(String msg, String title) {
			shown.add("warn:" + msg);
		}

		@Override
		public void error(String msg, String title) {
			shown.add("error:" + msg);
		}
	}

	static class RecordingManager extends PluginManager {
		final List<String> calls = new ArrayList<String>();
		boolean removeResult = true;
		Throwable downloadFails = null;
		Throwable installFails = null;
		PluginDTO known;

		RecordingManager(PluginDTO known) {
			this.known = known;
		}

		@Override
		public PluginDTO retrieveFromCache(String name) {
			return known;
		}

		@Override
		public boolean removePlugin(PluginDTO plugin, boolean updateAfterDelete) {
			calls.add("remove:" + plugin.getName() + ":" + updateAfterDelete);
			return removeResult;
		}

		@Override
		public PluginDTO downloadPlugin(PluginDTO plugin) throws Throwable {
			calls.add("download:" + plugin.getName());
			if (downloadFails != null)
				throw downloadFails;
			return plugin;
		}

		@Override
		public PluginDTO installPlugin(PluginDTO plugin) throws Throwable {
			calls.add("install:" + plugin.getName());
			if (installFails != null)
				throw installFails;
			return plugin;
		}
	}

	static class FakeGui implements IPluginManagerGui {
		final RecordingManager manager;
		final PluginDTO plugin;
		final JTable table = new JTable(new DefaultTableModel(new Object[][] { { "PLUG.zip", "x" } }, new Object[] { "Name", "Action" }));
		boolean installing;
		volatile int restarts;
		boolean restartFails;
		final List<Boolean> installingHistory = new ArrayList<Boolean>();

		FakeGui(RecordingManager manager, PluginDTO plugin) {
			this.manager = manager;
			this.plugin = plugin;
		}

		public PluginManager getPluginManager() {
			return manager;
		}

		public PluginDTO getPluginDTO(String name) {
			return plugin;
		}

		public boolean isInstalling() {
			return installing;
		}

		public void setInstalling(boolean value) {
			installing = value;
			installingHistory.add(value);
		}

		public JFrame getFrame() {
			return null;
		}

		public JFrame getParentFrame() {
			return null;
		}

		public void refreshTable(boolean useCache) {
		}

		public void refreshGuiLibsAfterChange() {
		}

		public JTable getTable() {
			return table;
		}

		public void restart() throws Throwable {
			restarts++;
			if (restartFails)
				throw new TimeoutException("down");
		}
	}

	private final ScriptedDialogs dialogs = new ScriptedDialogs();
	private JOptionHelper savedDialogs;
	private String savedAppVersion;
	private RecordingManager manager;
	private JButton button;
	private final AtomicInteger resetClicks = new AtomicInteger();

	@Before
	public void setUp() {
		savedDialogs = PluginManagerGUI.dialogHelper;
		PluginManagerGUI.dialogHelper = dialogs;
		savedAppVersion = PluginManager.currentAppVersion;
		PluginManager.currentAppVersion = "9.9.9";
		button = new JButton();
		button.addActionListener(e -> resetClicks.incrementAndGet());
	}

	@After
	public void tearDown() {
		PluginManagerGUI.dialogHelper = savedDialogs;
		PluginManager.currentAppVersion = savedAppVersion;
	}

	private static PluginDTO notInstalled() {
		PluginDTO p = new PluginDTO("1.2.0", "http://x/PLUG.zip", "PLUG.zip", "00");
		p.installationCompleted = false;
		return p;
	}

	private static PluginDTO installed(String installedVersion) {
		PluginDTO p = new PluginDTO("1.2.0", "http://x/PLUG.zip", "PLUG.zip", "00");
		p.installationCompleted = true;
		p.installedVersion = installedVersion;
		return p;
	}

	private FakeGui run(PluginDTO plugin) {
		manager = new RecordingManager(plugin);
		FakeGui gui = new FakeGui(manager, plugin);
		new PluginAction(gui, button, "PLUG.zip").run();
		return gui;
	}

	@Test
	public void confirmedInstallDownloadsInstallsAndRestartsTheManager() {
		FakeGui gui = run(notInstalled());

		assertEquals("[download:PLUG.zip, install:PLUG.zip]", manager.calls.toString());
		assertEquals(1, gui.restarts);
		assertTrue(dialogs.shown.contains("info:" + I18n.t("msg.plugin_installed_restart")));
		assertFalse(gui.installing);
		assertTrue(button.isEnabled());
		assertEquals("no graphics reset when something was done", 0, resetClicks.get());
	}

	@Test
	public void aFileThatFailsVerificationIsReportedAndNothingElseIsAsked() {
		PluginDTO plugin = notInstalled();
		RecordingManager tampered = new RecordingManager(plugin);
		tampered.installFails = new updater.module.plugins.PluginVerificationException("PLUG");

		new PluginAction(new FakeGui(tampered, plugin), button, "PLUG.zip").run();

		assertEquals("[error:" + I18n.fmt("plug.hash_mismatch", "PLUG") + "]", dialogs.shown.toString());
		assertEquals("only the usual \"install it?\"", 1, dialogs.questions.size());
	}

	@Test
	public void aFileHeldByAnotherProgramIsNotCalledTampered() {
		PluginDTO plugin = notInstalled();
		RecordingManager held = new RecordingManager(plugin);
		held.installFails = new various.common.light.utility.hash.UnreadableFileException(new java.io.File("PLUG.zip"), null);

		new PluginAction(new FakeGui(held, plugin), button, "PLUG.zip").run();

		assertEquals("[error:" + I18n.fmt("editor.cannot_read_file", "PLUG.zip") + "]", dialogs.shown.toString());
	}

	@Test
	public void declinedInstallDoesNothingAndOnlyResetsTheButton() {
		dialogs.yes = false;

		FakeGui gui = run(notInstalled());

		assertTrue(manager.calls.isEmpty());
		assertEquals(0, gui.restarts);
		assertEquals(1, resetClicks.get());
		assertTrue(dialogs.shown.isEmpty());
		assertFalse(gui.installing);
	}

	@Test
	public void upToDatePluginIsOnlyRemoved() {
		FakeGui gui = run(installed("1.2.0"));

		assertEquals("[remove:PLUG.zip:false]", manager.calls.toString());
		assertTrue(dialogs.shown.contains("info:" + I18n.t("msg.plugin_uninstalled_restart")));
		assertEquals(1, gui.restarts);
	}

	@Test
	public void failedRemovalWarnsTheUser() {
		PluginDTO plugin = installed("1.2.0");
		RecordingManager failing = new RecordingManager(plugin);
		failing.removeResult = false;

		new PluginAction(new FakeGui(failing, plugin), button, "PLUG.zip").run();

		assertTrue(dialogs.shown.contains("warn:" + I18n.t("msg.plugin_removal_error")));
	}

	@Test
	public void outdatedPluginAsksAndUpdateKeepsTheFilesForTheRestart() {
		dialogs.choice = PluginAction.UPDATE_OPTION;

		FakeGui gui = run(installed("1.0.0"));

		assertEquals("[remove:PLUG.zip:true]", manager.calls.toString());
		assertEquals(1, gui.restarts);
		assertTrue(dialogs.questions.toString(), dialogs.questions.get(0).startsWith("choose:"));
	}

	@Test
	public void outdatedPluginCanBeUninstalledInstead() {
		dialogs.choice = PluginManagerGUI.BUTTON_UNINSTALL;

		run(installed("1.0.0"));

		assertEquals("[remove:PLUG.zip:false]", manager.calls.toString());
	}

	@Test
	public void closingTheChoiceDialogCancelsEverything() {
		dialogs.choice = null;

		FakeGui gui = run(installed("1.0.0"));

		assertTrue(manager.calls.isEmpty());
		assertEquals(0, gui.restarts);
		assertEquals(1, resetClicks.get());
	}

	@Test
	public void pluginForANewerScreeptAsksBeforeInstallingAndNoStopsIt() {
		PluginManager.currentAppVersion = "0.9.1";
		PluginDTO plugin = notInstalled();
		plugin.setMinAppVersion("0.9.87");
		ScriptedDialogs scripted = new ScriptedDialogs() {
			@Override
			public boolean yesOrNo(String msg) {
				return true; // "Install PLUG.zip ?"
			}

			@Override
			public boolean yesOrNo(String msg, String title) {
				questions.add(title);
				return false; // compatibility question
			}
		};
		PluginManagerGUI.dialogHelper = scripted;

		FakeGui gui = run(plugin);

		assertTrue(manager.calls.isEmpty());
		assertEquals(I18n.t("plug.compatibility_title"), scripted.questions.get(0));
		assertEquals(0, gui.restarts);
	}

	@Test
	public void pluginForANewerScreeptInstallsWhenTheUserInsists() {
		PluginManager.currentAppVersion = "0.9.1";
		PluginDTO plugin = notInstalled();
		plugin.setMinAppVersion("0.9.87");

		run(plugin);

		assertEquals("[download:PLUG.zip, install:PLUG.zip]", manager.calls.toString());
		assertTrue(dialogs.questions.toString(), dialogs.questions.get(1).endsWith("|" + I18n.t("plug.compatibility_title")));
	}

	@Test
	public void warningsAreShownInTheQuestionAndNoStopsTheDownload() {
		PluginDTO plugin = notInstalled();
		plugin.getWarnings().add("Needs a separate program");
		dialogs.yes = false;

		run(plugin);

		assertEquals(1, dialogs.questions.size());
		assertTrue(dialogs.questions.get(0), dialogs.questions.get(0).contains("<li>Needs a separate program</li>"));
		assertTrue(manager.calls.isEmpty());
	}

	@Test
	public void theIncompatibilityIsNotRepeatedAmongTheWarnings() {
		PluginManager.currentAppVersion = "0.9.1";
		PluginDTO plugin = notInstalled();
		plugin.setMinAppVersion("0.9.87");
		String problem = PluginManager.compatibilityProblem(plugin);
		plugin.getWarnings().add(problem);
		plugin.getWarnings().add("Other note");

		run(plugin);

		assertTrue(dialogs.questions.toString(), dialogs.questions.get(0).contains("Other note"));
		assertFalse(dialogs.questions.get(0).contains(problem));
		assertTrue(dialogs.questions.get(1).startsWith(problem));
	}

	@Test
	public void installErrorsAreExplainedAndTheManagerStillRestarts() {
		PluginDTO plugin = notInstalled();
		RecordingManager m = new RecordingManager(plugin);
		FakeGui gui = new FakeGui(m, plugin);

		m.downloadFails = new TimeoutException("slow");
		new PluginAction(gui, button, "PLUG.zip").run();
		assertEquals("error:" + I18n.t("msg.server_unreachable"), dialogs.shown.get(0));

		m.downloadFails = new ProgressBarInterruptedException("stop");
		new PluginAction(gui, button, "PLUG.zip").run();
		assertEquals("info:" + I18n.t("msg.installation_interrupted"), dialogs.shown.get(1));

		m.downloadFails = new IllegalStateException("boom");
		new PluginAction(gui, button, "PLUG.zip").run();
		assertEquals("error:" + I18n.t("msg.installation_error"), dialogs.shown.get(2));

		assertEquals(3, gui.restarts);
		assertFalse(gui.installing);
	}

	@Test
	public void aFailingRestartIsSwallowedAndTheTableIsStillRefreshed() {
		PluginDTO plugin = notInstalled();
		RecordingManager m = new RecordingManager(plugin);
		FakeGui gui = new FakeGui(m, plugin);
		gui.restartFails = true;

		new PluginAction(gui, button, "PLUG.zip").run();

		assertEquals(1, gui.restarts);
		assertFalse(gui.installing);
		assertTrue(button.isEnabled());
	}

	// ------------------------------------------------------------------ button look and cell editor

	@Test
	public void actionStyleFollowsThePluginState() {
		assertEquals(PluginActionStyle.Action.INSTALL, PluginActionStyle.of(null));
		assertEquals(PluginActionStyle.Action.INSTALL, PluginActionStyle.of(notInstalled()));
		assertEquals(PluginActionStyle.Action.UNINSTALL, PluginActionStyle.of(installed("1.2.0")));
		assertEquals(PluginActionStyle.Action.UPDATE, PluginActionStyle.of(installed("1.0.0")));

		JButton b = new JButton();
		PluginActionStyle.apply(b, notInstalled());
		assertEquals("Install", b.getText());
		assertEquals(PluginActionStyle.GREEN, b.getBackground());
		assertTrue(b.getToolTipText().contains("PLUG.zip"));
		assertEquals(Color.WHITE, b.getForeground());
		assertEquals(PluginActionStyle.BUTTON_SIZE, b.getPreferredSize());

		PluginActionStyle.apply(b, installed("1.2.0"));
		assertEquals("Uninstall", b.getText());
		assertEquals(PluginActionStyle.RED, b.getBackground());

		PluginActionStyle.apply(b, installed("1.0.0"));
		assertEquals("Update / Uninstall", b.getText());
		assertEquals(PluginActionStyle.BLUE, b.getBackground());

		PluginActionStyle.apply(b, null);
		assertEquals("Install", b.getText());
	}

	@Test
	public void buttonStringNamesTheActionAndOptionallyThePlugin() {
		assertEquals("Install PLUG.zip", ButtonEditor.getButtonString(notInstalled(), false));
		assertEquals("Uninstall ", ButtonEditor.getButtonString(installed("1.2.0"), true));
		assertEquals("Uninstall/Update PLUG.zip", ButtonEditor.getButtonString(installed("1.0.0"), false));
	}

	@Test
	public void onlyALeftClickOnTheButtonStartsAnEdit() {
		PluginDTO plugin = notInstalled();
		FakeGui gui = new FakeGui(new RecordingManager(plugin), plugin);
		JTable table = gui.table;
		table.setSize(new Dimension(600, 100));
		table.setRowHeight(60);
		table.getColumnModel().getColumn(0).setPreferredWidth(300);
		table.getColumnModel().getColumn(1).setPreferredWidth(300);
		table.getColumnModel().getColumn(0).setWidth(300);
		table.getColumnModel().getColumn(1).setWidth(300);
		ButtonEditor editor = new ButtonEditor(gui);

		java.awt.Rectangle cell = table.getCellRect(0, 1, false);
		Point center = new Point(cell.x + cell.width / 2, cell.y + cell.height / 2);
		Point corner = new Point(cell.x + 2, cell.y + 2);
		Point outside = new Point(10, 90);

		assertTrue(editor.isCellEditable(click(table, center, MouseEvent.BUTTON1)));
		assertFalse("right click", editor.isCellEditable(click(table, center, MouseEvent.BUTTON3)));
		assertFalse("empty part of the cell", editor.isCellEditable(click(table, corner, MouseEvent.BUTTON1)));
		assertFalse("below the rows", editor.isCellEditable(click(table, outside, MouseEvent.BUTTON1)));
	}

	@Test
	public void editorGivesBackTheButtonStyledForTheClickedPlugin() throws Exception {
		PluginDTO plugin = installed("1.2.0");
		FakeGui gui = new FakeGui(new RecordingManager(plugin), plugin);
		ButtonEditor editor = new ButtonEditor(gui);
		Runnable action = editor.getActionOnClick("PLUG.zip");
		assertTrue(action instanceof PluginAction);

		gui.table.setSize(600, 100);
		java.awt.Component c = editor.getTableCellEditorComponent(gui.table, "x", false, 0, 1);

		assertSame(editor.editorPanel, c);
		assertEquals("Uninstall", editor.button.getText());
		assertEquals("Uninstall PLUG.zip", editor.getCellEditorValue());
		editor.cancelCellEditing();
		// that value starts the action on a thread of its own: left running, its question went to the dialogs of the next test
		for (int i = 0; i < 1000 && gui.restarts == 0; i++) {
			Thread.sleep(10);
		}
		assertEquals("the click did its work", 1, gui.restarts);
		assertEquals("[Uninstall PLUG.zip ?]", dialogs.questions.toString());
	}

	private static MouseEvent click(JTable table, Point p, int button) {
		return new MouseEvent(table, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(),
				button == MouseEvent.BUTTON1 ? MouseEvent.BUTTON1_DOWN_MASK : MouseEvent.BUTTON3_DOWN_MASK, p.x, p.y, 1, false, button);
	}
}
