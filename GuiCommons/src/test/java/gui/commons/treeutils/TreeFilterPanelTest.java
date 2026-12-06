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
package gui.commons.treeutils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.GraphicsEnvironment;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreeModel;

import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import gui.commons.treeutils.om.FileTreeNamedModel;
import various.common.light.files.om.FileNamed;
import various.common.light.i18n.I18n;

/** The filter bar of the file tree: typing filters the real model in the background, clear and ESC give the whole tree back */
public class TreeFilterPanelTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private File root;
	private JTree tree;
	private TreeFilterPanel panel;
	private final AtomicReference<String> saved = new AtomicReference<>();

	@Before
	public void tree() throws Exception {
		Assume.assumeFalse(GraphicsEnvironment.isHeadless());
		root = tmp.newFolder("project");
		touch("src/main/App.java");
		touch("src/main/Util.java");
		touch("docs/readme.md");
		touch("build.gradle");
		onEdt(() -> {
			tree = new JTree(new FileTreeNamedModel(new FileNamed(root, true)));
			panel = new TreeFilterPanel(tree, () -> "", saved::set);
			return null;
		});
	}

	@Test
	public void typingFiltersTheTreeAndOpensTheWayToTheMatches() throws Exception {
		onEdt(() -> {
			panel.open();
			return null;
		});
		assertTrue(onEdt(panel::isOpen));
		type("app");
		waitStatus(I18n.fmt("tree.filter_matches", 1));
		assertEquals(java.util.Arrays.asList("src"), childrenOf(model().getRoot()));
		Object src = model().getChild(model().getRoot(), 0);
		Object main = model().getChild(src, 0);
		assertEquals(java.util.Arrays.asList("App.java"), childrenOf(main));
		assertTrue("branch opened", onEdt(() -> tree.isExpanded(new javax.swing.tree.TreePath(new Object[] { model().getRoot(), src, main }))));

		// a longer text refines, a wildcard searches again
		type("app.j");
		waitStatus(I18n.fmt("tree.filter_matches", 1));
		type("*.JAVA");
		waitStatus(I18n.fmt("tree.filter_matches", 2));
		type("nothing-like-this");
		waitStatus(I18n.t("tree.filter_none"));

		onEdt(() -> {
			panel.clearFilter();
			return null;
		});
		assertEquals("", onEdt(panel::statusText));
		assertEquals(3, childrenOf(model().getRoot()).size());
		assertTrue(onEdt(() -> panel.isIndexed(root)));
		onEdt(() -> {
			panel.releaseIndexes();
			return null;
		});
		assertFalse(onEdt(() -> panel.isIndexed(root)));
	}

	@Test
	public void escapeClearsTheTextThenClosesAndEnterAppliesAtOnce() throws Exception {
		onEdt(() -> {
			panel.open();
			panel.getField().setText("readme");
			return null;
		});
		key(KeyEvent.VK_ENTER);
		waitStatus(I18n.fmt("tree.filter_matches", 1));
		assertEquals("readme", onEdt(panel::getQuery));
		key(KeyEvent.VK_ESCAPE);
		assertEquals("", onEdt(panel::getQuery));
		assertEquals(3, childrenOf(model().getRoot()).size());
		assertTrue(onEdt(panel::isOpen));
		key(KeyEvent.VK_ESCAPE);
		assertFalse(onEdt(panel::isOpen));
	}

	@Test
	public void newModelGetsTheFilterAgain() throws Exception {
		type("util");
		waitStatus(I18n.fmt("tree.filter_matches", 1));
		touch("src/UtilTwo.java");
		onEdt(() -> {
			tree.setModel(new FileTreeNamedModel(new FileNamed(root, true)));
			panel.reapply();
			return null;
		});
		// the reloaded root is refreshed in the background; the next search sees the new file
		waitFor(() -> childrenOf(model().getRoot()).equals(java.util.Arrays.asList("src")));
		type("util");
		waitStatus(I18n.fmt("tree.filter_matches", 2));
	}

	@Test
	public void changedRulesAreSavedAndTheIndexIsMadeAgain() throws Exception {
		type("gradle");
		waitStatus(I18n.fmt("tree.filter_matches", 1));
		onEdt(() -> {
			panel.rulesEditor = (owner, rules) -> null; // cancelled
			panel.editRules();
			return null;
		});
		assertNull(saved.get());
		onEdt(() -> {
			panel.rulesEditor = (owner, rules) -> {
				rules.setMasterOn(false);
				return rules;
			};
			panel.editRules();
			return null;
		});
		assertNotNull(saved.get());
		assertFalse(TreeFilterRules.parse(saved.get()).isMasterOn());
		waitStatus(I18n.fmt("tree.filter_matches", 1));
		onEdt(() -> {
			panel.applyColors(java.awt.Color.DARK_GRAY);
			panel.setSize(300, 60);
			panel.doLayout();
			BufferedImage image = new BufferedImage(300, 60, BufferedImage.TYPE_INT_ARGB);
			panel.setVisible(true);
			panel.printAll(image.getGraphics());
			return null;
		});
	}

	@Test
	public void treeWithoutFilesIsNotFiltered() throws Exception {
		onEdt(() -> {
			tree.setModel(new DefaultTreeModel(new DefaultMutableTreeNode("plain")));
			panel.getField().setText("x");
			return null;
		});
		key(KeyEvent.VK_ENTER);
		assertEquals("", onEdt(panel::statusText));
		onEdt(() -> {
			panel.close();
			return null;
		});
		assertFalse(onEdt(panel::isOpen));
	}

	////////// HELPERS ////////////////

	private void touch(String relative) throws Exception {
		File f = new File(root, relative);
		f.getParentFile().mkdirs();
		Files.write(f.toPath(), new byte[1]);
	}

	private TreeModel model() throws Exception {
		return onEdt(tree::getModel);
	}

	private List<String> childrenOf(Object node) throws Exception {
		return onEdt(() -> {
			List<String> names = new ArrayList<>();
			TreeModel m = tree.getModel();
			for (int i = 0; i < m.getChildCount(node); i++) {
				names.add(((FileNamed) m.getChild(node, i)).getFile().getName());
			}
			return names;
		});
	}

	private void type(String text) throws Exception {
		onEdt(() -> {
			panel.getField().setText(text);
			return null;
		});
	}

	private void key(int code) throws Exception {
		onEdt(() -> {
			KeyEvent e = new KeyEvent(panel.getField(), KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, code, KeyEvent.CHAR_UNDEFINED);
			for (KeyListener l : panel.getField().getKeyListeners()) {
				l.keyPressed(e);
			}
			return null;
		});
	}

	private void waitStatus(String expected) throws Exception {
		waitFor(() -> expected.equals(panel.statusText()));
	}

	private static void waitFor(Callable<Boolean> condition) throws Exception {
		long end = System.currentTimeMillis() + 10000;
		while (!onEdt(condition)) {
			assertTrue("timed out", System.currentTimeMillis() < end);
			Thread.sleep(30);
		}
	}

	private static <T> T onEdt(Callable<T> task) throws Exception {
		if (SwingUtilities.isEventDispatchThread()) {
			return task.call();
		}
		AtomicReference<T> result = new AtomicReference<>();
		AtomicReference<Exception> error = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> {
			try {
				result.set(task.call());
			} catch (Exception e) {
				error.set(e);
			}
		});
		if (error.get() != null) {
			throw error.get();
		}
		return result.get();
	}
}
