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
package gui.commons.guistyle.scale;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Font;

import javax.swing.JLabel;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.tree.DefaultMutableTreeNode;

import org.junit.Test;

public class UiScaleTreeTest {

	private Font cellFont = new Font(Font.DIALOG, Font.PLAIN, 14);

	/** A name measured with the small font was painted with the big one: "enc_u16.t..." */
	@Test
	public void theRowsOfATreeFollowTheSizeOfTheInterface() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			JTree tree = new JTree(new DefaultMutableTreeNode("a rather long name.txt"));
			tree.setCellRenderer((t, value, selected, expanded, leaf, row, focus) -> {
				JLabel label = new JLabel(String.valueOf(value));
				label.setFont(cellFont);
				return label;
			});
			tree.setRowHeight(24);
			int width = tree.getRowBounds(0).width;

			cellFont = cellFont.deriveFont(28f);
			UiScaleManager.remeasureRows(tree);
			assertTrue(tree.getRowBounds(0).width > width * 3 / 2);
			assertTrue(tree.getRowHeight() > 24);

			cellFont = cellFont.deriveFont(14f);
			UiScaleManager.remeasureRows(tree);
			assertEquals(width, tree.getRowBounds(0).width);
			assertEquals(24, tree.getRowHeight());
		});
	}
}
