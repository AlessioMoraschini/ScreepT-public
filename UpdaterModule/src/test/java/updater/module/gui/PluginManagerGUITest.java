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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.Frame;
import java.awt.event.MouseEvent;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import updater.module.plugins.PluginDTO;
import updater.module.plugins.PluginManager;
import various.common.light.gui.dialogs.msg.JOptionHelper;

/** The plugin manager window built on a list of fake plugins: table, summary, filter, renderers, closing and refresh. */
public class PluginManagerGUITest {

	static class ListedManager extends PluginManager {
		volatile boolean serverAway;
		final Map<String, PluginDTO> plugins = new HashMap<String, PluginDTO>();
		final AtomicInteger discoveries = new AtomicInteger();
		final List<String> refreshed = new ArrayList<String>();

		void add(PluginDTO p) {
			plugins.put(p.getName().replaceAll("\\.zip$", ""), p);
		}

		volatile boolean readOnTheUiThread;
		volatile CountDownLatch answer;

		@Override
		public ArrayList<PluginDTO> discoverLatestPlugins() {
			discoveries.incrementAndGet();
			readOnTheUiThread = SwingUtilities.isEventDispatchThread();
			CountDownLatch slow = answer;
			if (slow != null) {
				try {
					slow.await(20, TimeUnit.SECONDS);
				} catch (InterruptedException e) {
					throw new IllegalStateException(e);
				}
			}
			if (serverAway)
				throw new IllegalStateException("server away");
			return new ArrayList<PluginDTO>(plugins.values());
		}

		@Override
		public ArrayList<PluginDTO> retrieveAllFromCache() {
			return new ArrayList<PluginDTO>(plugins.values());
		}

		@Override
		public PluginDTO retrieveFromCacheByNameNoExtension(String name) {
			return plugins.get(name);
		}

		@Override
		public void refreshCache(String... names) {
			refreshed.addAll(Arrays.asList(names));
		}
	}

	static class AskingDialogs extends PluginActionTest.ScriptedDialogs {
		int asked;

		@Override
		public Boolean showYNOrNullDialogWarn(String msg, String title) {
			asked++;
			return yes;
		}
	}

	private static PluginDTO plugin(String name, String description, String installedVersion, boolean installed) {
		PluginDTO p = new PluginDTO("1.2.0", "http://x/" + name, name, "00");
		p.setDescription(description);
		p.installationCompleted = installed;
		p.installedVersion = installedVersion;
		return p;
	}

	private ListedManager manager;
	private PluginManagerGUI gui;
	private final AtomicInteger exits = new AtomicInteger();
	private JOptionHelper savedDialogs;
	private AskingDialogs dialogs;

	@Before
	public void setUp() throws Exception {
		savedDialogs = PluginManagerGUI.dialogHelper;
		dialogs = new AskingDialogs();
		PluginManagerGUI.dialogHelper = dialogs;
		manager = new ListedManager();
		manager.add(plugin("Alpha.zip", "first plugin", "1.2.0", true));
		manager.add(plugin("Beta.zip", "second plugin", "1.0.0", true));
		PluginDTO gamma = plugin("Gamma.zip", "third plugin", "", false);
		gamma.setWarnings(new ArrayList<String>(Arrays.asList("needs Java 11")));
		manager.add(gamma);
		build();
	}

	private void build() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			gui = new PluginManagerGUI(new JFrame(), manager, () -> { });
			gui.setAfterExitAction(exits::incrementAndGet);
		});
	}

	@After
	public void tearDown() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			for (Frame f : Frame.getFrames()) {
				if (f instanceof PluginManagerGUI || f.getTitle().isEmpty()) {
					f.dispose();
				}
			}
		});
		PluginManagerGUI.dialogHelper = savedDialogs;
		PluginManagerGUI.active = false;
	}

	private static <T extends Component> List<T> find(Container root, Class<T> type) {
		List<T> found = new ArrayList<T>();
		for (Component c : root.getComponents()) {
			if (type.isInstance(c))
				found.add(type.cast(c));
			if (c instanceof Container)
				found.addAll(find((Container) c, type));
		}
		return found;
	}

	private JTextField filterField() {
		return find(gui.getContentPane(), JTextField.class).get(0);
	}

	private JButton refreshButton() {
		for (JButton b : find(gui.getContentPane(), JButton.class)) {
			if (b.getIcon() != null)
				return b;
		}
		throw new AssertionError("refresh button not found");
	}

	private static void flushEdt() throws Exception {
		SwingUtilities.invokeAndWait(() -> { });
	}

	private List<String> viewNames() {
		List<String> names = new ArrayList<String>();
		for (int r = 0; r < gui.getTable().getRowCount(); r++)
			names.add((String) PluginManagerGUI.cell(gui.getTable(), r, 0));
		return names;
	}

	// ------------------------------------------------------------------ table

	@Test
	public void theTableListsEveryPluginWithItsActionButtonText() {
		JTable table = gui.getTable();
		assertEquals(3, table.getRowCount());
		assertEquals(6, table.getColumnCount());
		assertTrue(viewNames().containsAll(Arrays.asList("Alpha", "Beta", "Gamma")));
		for (int r = 0; r < 3; r++) {
			String name = (String) PluginManagerGUI.cell(table, r, 0);
			String action = ((JButton) PluginManagerGUI.cell(table, r, 3)).getText();
			if ("Alpha".equals(name))
				assertTrue(action, action.contains("Uninstall") && !action.contains("Update"));
			if ("Beta".equals(name))
				assertTrue(action, action.contains("Update"));
			if ("Gamma".equals(name))
				assertTrue(action, action.startsWith("Install"));
		}
		assertEquals("Description", table.getColumnName(table.convertColumnIndexToView(1)));
	}

	@Test
	public void theSummaryCountsPluginsInstalledAndToUpdate() {
		JLabel summary = null;
		for (JLabel l : find(gui.getContentPane(), JLabel.class)) {
			if (l.getText() != null && l.getText().startsWith("3"))
				summary = l;
		}
		assertNotNull("summary not found", summary);
		assertTrue(summary.getText(), summary.getText().contains("2") && summary.getText().contains("1"));
	}

	@Test
	public void typingInTheFilterNarrowsTheRowsByNameDescriptionOrStatus() throws Exception {
		JTextField field = filterField();

		field.setText("alp");
		assertEquals(Arrays.asList("Alpha"), viewNames());

		field.setText("third");
		assertEquals(Arrays.asList("Gamma"), viewNames());

		field.setText("ALPHA|beta");
		assertEquals("case insensitive regex", 2, gui.getTable().getRowCount());

		field.setText("");
		assertEquals(3, gui.getTable().getRowCount());
	}

	@Test
	public void aBrokenRegexKeepsTheCurrentFilter() throws Exception {
		JTextField field = filterField();
		field.setText("alp");
		// typed, not replaced: the text goes through "alp(" (broken)
		field.getDocument().insertString(field.getDocument().getLength(), "(", null);
		assertEquals(Arrays.asList("Alpha"), viewNames());
	}

	@Test
	public void everyCellRendersEvenForAPluginTheCacheDoesNotKnow() {
		JTable table = gui.getTable();
		manager.plugins.remove("Gamma");
		for (int r = 0; r < table.getRowCount(); r++) {
			for (int c = 0; c < table.getColumnCount(); c++) {
				Component comp = table.prepareRenderer(table.getCellRenderer(r, c), r, c);
				assertNotNull(comp);
			}
		}
	}

	@Test
	public void theWarningColumnShowsTheWarningsOfThePlugin() {
		JTable table = gui.getTable();
		int gammaRow = viewNames().indexOf("Gamma");
		JLabel warn = (JLabel) table.prepareRenderer(table.getCellRenderer(gammaRow, table.convertColumnIndexToView(4)), gammaRow, table.convertColumnIndexToView(4));
		assertNotNull(warn.getIcon());
		assertTrue(warn.getToolTipText(), warn.getToolTipText().contains("needs Java 11"));

		int alphaRow = viewNames().indexOf("Alpha");
		JLabel none = (JLabel) table.prepareRenderer(table.getCellRenderer(alphaRow, table.convertColumnIndexToView(4)), alphaRow, table.convertColumnIndexToView(4));
		assertEquals(null, none.getIcon());
	}

	@Test
	public void onlyTheNameAndActionCellsCanBeEdited() {
		JTable table = gui.getTable();
		assertFalse(table.getModel().isCellEditable(0, 0) && table.getModel().isCellEditable(0, 2));
		assertTrue(table.getModel().isCellEditable(0, 3));
	}

	// ------------------------------------------------------------------ closing

	@Test
	public void closingRunsTheExitActionOnce() {
		gui.pack();
		gui.dispatchEvent(new WindowEvent(gui, WindowEvent.WINDOW_CLOSING));
		assertFalse(gui.isDisplayable());
		assertEquals(1, exits.get());
		assertFalse(PluginManagerGUI.active);
	}

	@Test
	public void escClosesTheWindowLikeTheTitleBar() {
		AbstractAction esc = (AbstractAction) gui.getRootPane().getActionMap().get("close-plugin-manager");
		assertNotNull(esc);
		esc.actionPerformed(null);
		assertEquals(1, exits.get());
	}

	@Test
	public void closingWhileInstallingAsksAndNoKeepsTheWindow() {
		gui.setInstalling(true);
		dialogs.yes = false;
		gui.pack();

		gui.dispatchEvent(new WindowEvent(gui, WindowEvent.WINDOW_CLOSING));

		assertTrue("still open", gui.isDisplayable());
		assertEquals(1, dialogs.asked);
		assertEquals("exit action not run", 0, exits.get());
		assertTrue(PluginManagerGUI.active);
	}

	@Test
	public void closingWhileInstallingAsksAndYesClosesIt() {
		gui.setInstalling(true);
		dialogs.yes = true;

		gui.dispatchEvent(new WindowEvent(gui, WindowEvent.WINDOW_CLOSING));

		assertEquals(1, dialogs.asked);
		assertEquals(1, exits.get());
		assertFalse(PluginManagerGUI.active);
	}

	// ------------------------------------------------------------------ installing state, refresh

	@Test
	public void whileInstallingTheTableAndRefreshAreDisabledOnMouseMove() {
		gui.setInstalling(true);
		gui.getTable().dispatchEvent(new MouseEvent(gui.getTable(), MouseEvent.MOUSE_MOVED, 0, 0, 5, 5, 0, false));
		assertFalse(gui.getTable().isEnabled());
		assertFalse(refreshButton().isEnabled());

		gui.setInstalling(false);
		gui.getTable().dispatchEvent(new MouseEvent(gui.getTable(), MouseEvent.MOUSE_MOVED, 0, 0, 5, 5, 0, false));
		assertTrue(gui.getTable().isEnabled());
		assertTrue(refreshButton().isEnabled());
	}

	@Test
	public void refreshTableDoesNothingWhileInstalling() throws Throwable {
		JTable before = gui.getTable();
		gui.setInstalling(true);
		gui.refreshTable(false);
		assertTrue(before == gui.getTable());
		assertEquals(1, manager.discoveries.get());
	}

	@Test
	public void refreshTableRebuildsTheWindowContent() throws Throwable {
		manager.add(plugin("Delta.zip", "fourth", "", false));
		gui.refreshTable(false);
		assertEquals(4, gui.getTable().getRowCount());
	}

	@Test
	public void refreshFromCacheUsesNoDiscovery() throws Throwable {
		int discoveriesBefore = manager.discoveries.get();
		gui.refreshTableOnly(true);
		assertEquals(discoveriesBefore, manager.discoveries.get());
		assertEquals(3, gui.getTable().getRowCount());
	}

	@Test
	public void restartDiscoversAgainAndOpensAFreshWindowKeepingTheExitAction() throws Throwable {
		gui.restart();
		int windows = 0;
		for (int wait = 0; wait < 50 && windows == 0; wait++) {
			flushEdt();
			for (Frame f : Frame.getFrames()) {
				if (f instanceof PluginManagerGUI && f != gui && f.isDisplayable())
					windows++;
			}
			if (windows == 0)
				Thread.sleep(100);
		}
		assertEquals(1, windows);
		assertEquals("discovery of restart + the one of the new window", 3, manager.discoveries.get());
		assertEquals("no exit action fired by restarting", 0, exits.get());
	}

	@Test
	public void restartIsIgnoredWhileInstalling() throws Throwable {
		gui.setInstalling(true);
		gui.restart();
		assertEquals(1, manager.discoveries.get());
	}

	/** With a slow server the whole application was blocked until the timeout */
	@Test
	public void theRefreshButtonReadsTheServerOffTheUiThread() throws Exception {
		int before = manager.discoveries.get();
		manager.serverAway = true;
		SwingUtilities.invokeAndWait(() -> refreshButton().doClick(0));
		for (int wait = 0; wait < 50 && (manager.discoveries.get() == before || !refreshButton().isEnabled()); wait++) {
			Thread.sleep(50);
			flushEdt();
		}
		assertEquals(before + 1, manager.discoveries.get());
		assertFalse(manager.readOnTheUiThread);
		assertTrue("can be tried again", refreshButton().isEnabled());
		assertTrue("the window stays", PluginManagerGUI.active);
	}

	/** Starts a refresh, does something while the server is silent, then lets it answer; how many other windows are there after */
	private int refreshAndMeanwhile(Runnable meanwhile) throws Exception {
		int before = manager.discoveries.get();
		CountDownLatch answer = manager.answer = new CountDownLatch(1);
		SwingUtilities.invokeAndWait(() -> refreshButton().doClick(0));
		for (int wait = 0; wait < 100 && manager.discoveries.get() == before; wait++) {
			Thread.sleep(20);
		}
		assertEquals("refresh started", before + 1, manager.discoveries.get());
		SwingUtilities.invokeAndWait(meanwhile);
		manager.answer = null;
		answer.countDown();
		Thread.sleep(1500);
		flushEdt();
		int others = 0;
		for (Frame f : Frame.getFrames()) {
			if (f instanceof PluginManagerGUI && f != gui && f.isDisplayable())
				others++;
		}
		return others;
	}

	@Test
	public void aWindowClosedDuringTheRefreshDoesNotComeBack() throws Exception {
		assertEquals(0, refreshAndMeanwhile(() -> gui.dispatchEvent(new WindowEvent(gui, WindowEvent.WINDOW_CLOSING))));
		assertFalse(PluginManagerGUI.active);
	}

	@Test
	public void anInstallationStartedDuringTheRefreshKeepsItsWindow() throws Exception {
		SwingUtilities.invokeAndWait(gui::pack);
		assertEquals(0, refreshAndMeanwhile(() -> gui.setInstalling(true)));
		assertTrue("still there", gui.isDisplayable());
		assertFalse("no refresh during the installation", refreshButton().isEnabled());
	}

	@Test
	public void theMouseDoesNotGiveBackTheButtonDuringTheRefresh() throws Exception {
		refreshAndMeanwhile(() -> {
			for (Component c : new Component[] { gui.getTable(), refreshButton() }) {
				for (java.awt.event.MouseMotionListener l : c.getMouseMotionListeners())
					l.mouseMoved(new MouseEvent(c, MouseEvent.MOUSE_MOVED, 0, 0, 5, 5, 0, false));
				assertFalse(refreshButton().isEnabled());
			}
		});
	}

	@Test
	public void afterARefreshTheWindowInUseIsTheNewOne() throws Exception {
		assertEquals(1, refreshAndMeanwhile(() -> { }));
		assertTrue(PluginManagerGUI.current() != gui && PluginManagerGUI.current().isDisplayable());
	}

	// ------------------------------------------------------------------ lookups

	@Test
	public void pluginLookupAsksTheManagerToRefreshItsCacheWhenMissing() {
		assertNotNull(gui.getPluginDTO("Alpha"));
		assertEquals(0, manager.refreshed.size());

		assertEquals(null, gui.getPluginDTO("Unknown"));
		assertEquals(Arrays.asList("Unknown"), manager.refreshed);
	}

	@Test
	public void gettersExposeTheCollaborators() {
		assertTrue(manager == gui.getPluginManager());
		assertNotNull(gui.getParentFrame());
		assertTrue(gui == gui.getFrame());
		assertFalse(gui.isInstalling());
	}
}
