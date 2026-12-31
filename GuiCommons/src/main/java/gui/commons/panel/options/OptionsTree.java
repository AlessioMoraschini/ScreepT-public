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

import java.awt.Component;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JTree;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;

/** Index of the sections of an {@link OptionsPanel}: only those that answer to the search */
class OptionsTree extends JTree {

	private static final long serialVersionUID = 1L;

	private List<OptionSection> listed = new ArrayList<>();
	/** The selection is being changed by the panel, not by the user */
	private boolean updating;

	OptionsTree(Consumer<OptionSection> onSelect) {
		super(new DefaultTreeModel(new DefaultMutableTreeNode()));
		setRootVisible(false);
		setShowsRootHandles(true);
		setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
		OptionSection.enlargeFont(this);
		getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
		setCellRenderer(new Renderer());
		addTreeSelectionListener(e -> {
			if (!updating && getLastSelectedPathComponent() != null) {
				onSelect.accept(section(getLastSelectedPathComponent()));
			}
		});
	}

	/** The height of a row follows its text, whatever the look and feel */
	@Override
	public void updateUI() {
		super.updateUI();
		setRowHeight(0);
	}

	void show(List<OptionSection> sections, OptionSection selected) {
		updating = true;
		try {
			List<OptionSection> matching = new ArrayList<>();
			DefaultMutableTreeNode root = new DefaultMutableTreeNode();
			addMatching(sections, root, matching);
			// the same entries stay as they are, with the branches the user closed
			if (!matching.equals(listed)) {
				listed = matching;
				setModel(new DefaultTreeModel(root));
				for (int row = 0; row < getRowCount(); row++) {
					expandRow(row);
				}
			}
			select((DefaultMutableTreeNode) getModel().getRoot(), selected);
		} finally {
			updating = false;
		}
	}

	private static void addMatching(List<OptionSection> sections, DefaultMutableTreeNode parent, List<OptionSection> matching) {
		for (OptionSection section : sections) {
			if (section.isMatching()) {
				DefaultMutableTreeNode node = new DefaultMutableTreeNode(section);
				parent.add(node);
				matching.add(section);
				addMatching(section.subsections(), node, matching);
			}
		}
	}

	private void select(DefaultMutableTreeNode node, OptionSection section) {
		if (section != null && node.getUserObject() == section) {
			TreePath path = new TreePath(node.getPath());
			if (!path.equals(getSelectionPath())) {
				setSelectionPath(path);
				scrollPathToVisible(path);
			}
		}
		for (int i = 0; i < node.getChildCount(); i++) {
			select((DefaultMutableTreeNode) node.getChildAt(i), section);
		}
	}

	private static OptionSection section(Object node) {
		return (OptionSection) ((DefaultMutableTreeNode) node).getUserObject();
	}

	/** Names only, the main sections in bold */
	private static final class Renderer extends DefaultTreeCellRenderer {

		private static final long serialVersionUID = 1L;

		@Override
		public Component getTreeCellRendererComponent(JTree tree, Object value, boolean selected, boolean expanded, boolean leaf, int row,
				boolean hasFocus) {
			super.getTreeCellRendererComponent(tree, value, selected, expanded, leaf, row, hasFocus);
			DefaultMutableTreeNode node = (DefaultMutableTreeNode) value;
			if (node.getUserObject() != null) {
				setText(section(node).title());
			}
			setIcon(null);
			setBackgroundNonSelectionColor(tree.getBackground()); // the one of a previous look can stay in the renderer
			setFont(tree.getFont().deriveFont(node.getLevel() == 1 ? Font.BOLD : Font.PLAIN));
			setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 8));
			return this;
		}
	}
}
