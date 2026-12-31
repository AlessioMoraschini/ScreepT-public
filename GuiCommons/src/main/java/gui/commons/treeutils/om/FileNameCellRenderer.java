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
package gui.commons.treeutils.om;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.io.File;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTree;
import javax.swing.border.EmptyBorder;
import javax.swing.tree.TreeCellRenderer;

import org.apache.log4j.Logger;

import gui.commons.general.MyFileView;
import gui.commons.guistyle.scale.UiScaleManager;
import gui.commons.treeutils.TreeUtils;
import various.common.light.files.om.FileNamed;
import various.common.light.gui.Fonts;
import various.common.light.i18n.I18n;

public class FileNameCellRenderer implements TreeCellRenderer {

	public static Font fileFont = Fonts.of("Segoe UI", Font.PLAIN, 14);

	static Logger logger = Logger.getLogger(FileNameCellRenderer.class);

	public JLabel iconContainer;
	public JPanel container;

	public JTree treeRef;

	public int hoveringRow = -1;

	private final MyFileView fileView = new MyFileView();

	public FileNameCellRenderer() {
		container = new JPanel(new BorderLayout());

		treeRef = new JTree();

		iconContainer = I18n.userContent(new JLabel());
		iconContainer.putClientProperty(UiScaleManager.EXCLUDE_PROPERTY, true); // scaled below, at every row
		iconContainer.setForeground(Color.LIGHT_GRAY);
		container.add(iconContainer);
    }

    @Override
	public Component getTreeCellRendererComponent(final JTree tree, Object value, final boolean selected, boolean expanded,
                                                  boolean leaf, int row, boolean hasFocus) {

    	treeRef = tree;

        if (iconContainer != null && container != null && value != null) {

			if (value instanceof FileNamed) {

				// custom icon setter: no access to the disk here, a row is painted many times
				FileNamed nodeFileObj = (FileNamed) value;
				File selectedFile = nodeFileObj.mFile;
				boolean directory = nodeFileObj.isDirectory();

				iconContainer.setIcon(fileView.getIcon(selectedFile, directory));
				String name = selectedFile.getName();
				iconContainer.setText(name.isEmpty() ? selectedFile.getPath() : name);
				iconContainer.setFont(UiScaleManager.scaled(fileFont));
				container.setToolTipText(selectedFile.getAbsolutePath());

			}

			// the tree paints the row highlight and the level guides: the cell is transparent and its colors follow the tree
			// background, so every theme (light or dark) reads well
			container.setOpaque(false);
			iconContainer.setOpaque(false);
			Color background = tree.getBackground();
			Color strong = TreeUtils.textOn(background);
			boolean folder = value instanceof FileNamed && ((FileNamed) value).isDirectory();
			Color text = selected || hoveringRow == row ? strong : TreeUtils.blend(strong, background, folder ? 0.08f : 0.2f);
			iconContainer.setBorder(new EmptyBorder(0, 3, 0, 8));
			iconContainer.setForeground(text);
			container.setForeground(text);
		}
		return container;
    }

    public Object getTreeCellRendererComponent() {
    	return container;
    }

}
