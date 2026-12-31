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
package gui.commons.panel.options;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import javax.swing.JCheckBox;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextField;

import org.junit.Before;
import org.junit.Test;

/** The tree and the page follow the search and each other (components never shown) */
public class OptionsTreeTest {

	private final OptionsPanel panel = new OptionsPanel();
	private final JTextField size = new JTextField();
	private final JTextField margin = new JTextField();
	private final JCheckBox brackets = new JCheckBox("Close brackets");
	private final JCheckBox colors = new JCheckBox("Colors");
	private OptionSection look;
	private OptionSection editor;
	private OptionSection editing;
	private OptionSection display;
	private OptionsTree tree;

	@Before
	public void build() {
		look = panel.addSection("Look", null).addRow("Size", size);
		editor = panel.addSection("Editor", "Everything about writing").addRow("Margin", margin);
		editing = editor.addSubsection("Editing", null).addCheckBoxes(brackets);
		display = editor.addSubsection("Display", null).addCheckBoxes(colors);
		JSplitPane split = (JSplitPane) panel.withTree();
		tree = (OptionsTree) ((JScrollPane) split.getLeftComponent()).getViewport().getView();
	}

	@Test
	public void aPageAtATime() {
		assertEquals("[Look, Editor, Editing, Display] > Look", state());
		assertTrue(look.isVisible());
		assertFalse(editor.isVisible());

		tree.setSelectionRow(1);
		assertFalse(look.isVisible());
		assertTrue(shown(editor) && shown(margin) && shown(brackets) && shown(colors));

		tree.setSelectionRow(2);
		assertTrue(shown(brackets));
		assertFalse("only the subsection", shown(margin) || shown(colors));
		assertEquals("[Look, Editor, Editing, Display] > Editing", state());

		tree.setSelectionRow(1);
		assertTrue("everything comes back", shown(margin) && shown(colors));
	}

	/** After Nimbus and back to the dark theme the names were on white boxes */
	@Test
	public void theNamesArePaintedOnTheColorOfTheTree() {
		tree.setBackground(java.awt.Color.BLACK);
		javax.swing.tree.DefaultTreeCellRenderer renderer = (javax.swing.tree.DefaultTreeCellRenderer) tree.getCellRenderer();
		renderer.setBackgroundNonSelectionColor(java.awt.Color.WHITE);
		renderer.getTreeCellRendererComponent(tree, tree.getPathForRow(1).getLastPathComponent(), false, false, true, 1, false);
		assertEquals(java.awt.Color.BLACK, renderer.getBackgroundNonSelectionColor());
	}

	@Test
	public void theSearchFiltersTheTreeAndThePage() {
		panel.filter("COLO");
		assertEquals("[Editor, Display] > Editor", state());
		assertTrue(shown(colors));
		assertFalse(shown(margin) || shown(brackets) || look.isVisible());

		panel.filter("colors nowhere");
		assertEquals("[] > null", state());

		panel.filter("");
		assertEquals("the page of before the search", "[Look, Editor, Editing, Display] > Look", state());
	}

	@Test
	public void theChosenPageComesBackAfterTheSearch() {
		panel.select(display);
		panel.filter("size");
		assertEquals("[Look] > Look", state());
		panel.filter("");
		assertEquals("[Look, Editor, Editing, Display] > Display", state());
	}

	@Test
	public void aFoundTitleShowsWhatItIsAbout() {
		panel.filter("writing");
		assertEquals("[Editor, Editing, Display] > Editor", state());
		assertTrue(shown(margin) && shown(brackets) && shown(colors));

		panel.filter("edit");
		assertEquals("the subsections only when they match too", "[Editor, Editing] > Editor", state());
		assertTrue(shown(margin) && shown(brackets));
		assertFalse(shown(colors));
	}

	@Test
	public void aCollapsedSectionOpensWhenChosen() {
		editing.setCollapsed(true);
		panel.select(editor);
		assertFalse(shown(brackets));
		panel.select(editing);
		assertTrue(shown(brackets));
	}

	@Test
	public void theWindowHasRoomForTheBiggestPage() {
		int height = panel.getPreferredScrollableViewportSize().height;
		assertTrue(height > look.getPreferredSize().height + 60);
		panel.select(editor);
		assertEquals("the same from one page to the other", height, panel.getPreferredScrollableViewportSize().height, 2);
	}

	/** Entries of the tree and the selected one */
	private String state() {
		StringBuilder names = new StringBuilder();
		for (int row = 0; row < tree.getRowCount(); row++) {
			names.append(row == 0 ? "" : ", ").append(title(tree.getPathForRow(row).getLastPathComponent()));
		}
		return "[" + names + "] > " + (tree.getSelectionPath() == null ? null : title(tree.getLastSelectedPathComponent()));
	}

	private static String title(Object node) {
		return ((OptionSection) ((javax.swing.tree.DefaultMutableTreeNode) node).getUserObject()).title();
	}

	/** Visible with all its containers up to the panel */
	private boolean shown(java.awt.Component component) {
		for (java.awt.Component c = component; c != panel; c = c.getParent()) {
			if (!c.isVisible()) {
				return false;
			}
		}
		return true;
	}
}
