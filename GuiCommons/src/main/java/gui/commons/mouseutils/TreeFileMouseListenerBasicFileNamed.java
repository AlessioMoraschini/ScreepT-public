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
package gui.commons.mouseutils;

import various.common.light.i18n.I18n;
import various.common.light.gui.ShortcutKeys;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Vector;

import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JSeparator;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.UIDefaults;
import javax.swing.tree.TreePath;

import org.apache.log4j.Logger;

import gui.commons.dialogutils.JOptionHelperExtended;
import gui.commons.frameutils.frame.FilePropertiesFrame;
import gui.commons.frameutils.frame.HashCheckerFrame;
import gui.commons.frameutils.utils.GuiUtilsExtended;
import resources.GeneralConfig;
import resources.IconsPathConfigurator;
import various.common.light.files.FileVarious;
import various.common.light.files.FileWorker;
import various.common.light.files.om.FileNamed;
import various.common.light.gui.GuiUtils;
import various.common.light.gui.MenuSetter;
import various.common.light.utility.SystemClipboardUtils;
import various.common.light.utility.string.StringWorker;
import various.common.light.utility.string.StringWorker.EOL;

/**
 * This represents a basic extensible component, when each node is a File Object
 * @author Alessio Moraschini
 *
 */
public class TreeFileMouseListenerBasicFileNamed implements KeyListener {

	// KeyGenPanel logger
	static Logger logger = Logger.getLogger(TreeFileMouseListenerBasicFileNamed.class);

	// gui elements
	public JTree tree;
	public FileNamed selectedNode;
	public Vector<FileNamed> selectedNodes;

	public HashCheckerFrame hashCheckerFrame;

	public JFrame propertiesFrame = null;
	public Component parent;
	public JOptionHelperExtended dialogHelper;

	public JMenuItem itemLoadFile;
	public JMenuItem deleteItem;

	public TreeFileMouseListenerBasicFileNamed() {
		selectedNodes = new Vector<>();
		dialogHelper = new JOptionHelperExtended(null);
	}
	// constructor
	public TreeFileMouseListenerBasicFileNamed(Component parent) {
		selectedNodes = new Vector<>();
		this.parent = parent;
		dialogHelper = new JOptionHelperExtended(parent);
	}

	public TreeFileMouseListenerBasicFileNamed(JTree treeIn) {
		this(treeIn, true);
	}

	public TreeFileMouseListenerBasicFileNamed(JTree treeIn, boolean autoAddListeners) {
		selectedNodes = new Vector<>();
		tree = treeIn;
		if (autoAddListeners) {
			tree.setComponentPopupMenu(getPopUpMenu());
			tree.addMouseListener(getMouseListener());
		}
		dialogHelper = new JOptionHelperExtended(tree);
	}

	public MouseListener getMouseListener() {
	    return new MouseAdapter() {

	        @Override
	        public void mousePressed(MouseEvent arg0) {
	            if(arg0.getButton() == MouseEvent.BUTTON3){

		            TreePath pathForLocation = tree.getPathForLocation(arg0.getPoint().x, arg0.getPoint().y);
	                TreePath[] pathsSelection = tree.getSelectionPaths();
	                updateSelectedNodes(pathsSelection);
	                tree.setSelectionPaths(pathsSelection);

		            if(pathForLocation != null){
		            	selectedNode = (FileNamed) pathForLocation.getLastPathComponent();
		            } else{
		            	selectedNode = null;
		            }

		            super.mousePressed(arg0);
	            }
	        }
	    };
	}

	public Vector<FileNamed> updateSelectedNodes(TreePath[] selectionPaths) {
		selectedNodes = new Vector<>();
		try {
			for(TreePath curr : selectionPaths) {
				selectedNodes.add((FileNamed)curr.getLastPathComponent());
			}
		} catch (Exception e) {
		}

		return selectedNodes;
	}

	public JPopupMenu getPopUpMenu() {
	    JPopupMenu menu = new JPopupMenu();

	    JMenuItem sysExplorerItem = new JMenuItem(I18n.t("common.view_in_system_explorer"));
	    sysExplorerItem.setFont(GeneralConfig.DEFAULT_POP_UP_MENUS_FONT);
	    sysExplorerItem.addActionListener(openInSystemExplorer());
	    menu.add(sysExplorerItem);

	    itemLoadFile = new JMenuItem(I18n.t("common.open_file"));
	    itemLoadFile.setFont(GeneralConfig.DEFAULT_POP_UP_MENUS_FONT);
	    menu.add(itemLoadFile);

	    deleteItem = new JMenuItem(I18n.t("common.delete_selected_files"));
	    deleteItem.setFont(GeneralConfig.DEFAULT_POP_UP_MENUS_FONT);
	    deleteItem.addActionListener(getDeleteActionListener());
	    menu.add(deleteItem);

	    JMenuItem refreshItem = new JMenuItem(I18n.t("common.refresh_tree"));
	    refreshItem.setFont(GeneralConfig.DEFAULT_POP_UP_MENUS_FONT);
	    refreshItem.addActionListener(refreshListener());
	    menu.add(refreshItem);

	    JMenuItem propertiesItem = new JMenuItem(I18n.t("common.file_properties"));
	    propertiesItem.setFont(GeneralConfig.DEFAULT_POP_UP_MENUS_FONT);
	    propertiesItem.addActionListener(propertiesListener());
	    menu.add(propertiesItem);

	    // set menu icons
	    MenuSetter.setIconTextGap(menu, 12);

	    sysExplorerItem.setIcon(new ImageIcon(IconsPathConfigurator.iconFolderPath));
	    deleteItem.setIcon(new ImageIcon(IconsPathConfigurator.ICON_DELETE));
	    refreshItem.setIcon(new ImageIcon(IconsPathConfigurator.ICON_RELOAD_CONF));
	    propertiesItem.setIcon(new ImageIcon(IconsPathConfigurator.ICON_ABOUT));

	    return menu;
	}

	public ActionListener openInSystemExplorer() {
		return (e) -> {
			GuiUtilsExtended.openInFileSystem(selectedNode.mFile);
		};
	}

	public ActionListener getNewFolderActionListener() {
		return (e) -> {
			FileNamed node = tree.getSelectionPath() == null ? null : (FileNamed)tree.getSelectionPath().getLastPathComponent();
			if(node == null || node.mFile == null || !node.mFile.exists()) {
				return;
			}
			logger.info("getNewFolderActionListener() -> asking for creating new folder...");
			File targetDir = node.mFile.isDirectory()? node.mFile : node.mFile.getParentFile();
			File unexistant = new File(targetDir.getAbsolutePath() + File.separator + "new_folder");
			unexistant = FileVarious.uniqueJavaObjFile(unexistant);
			String newName = dialogHelper.askForStringNullable(I18n.t("gui.specify_the_name_of_the_folder"), I18n.t("gui.specify_folder_name"), unexistant.getName());

			if(newName == null) {
				return;
			}else if(!StringWorker.trimToEmpty(newName).equals("")){
				unexistant = FileVarious.uniqueJavaObjFile(new File(targetDir.getAbsolutePath() + File.separator + newName));
			}

			boolean result = unexistant.mkdirs();
			logger.info("getNewFolderActionListener() -> " + unexistant + " creation process had result: "+result);
			if (!result) {
				dialogHelper.error(I18n.t("app.dirs_mk_failed"));
			}
		};
	}

	public List<File> getSelectedFiles() {
		 TreePath[] treeSelArr = tree.getSelectionPaths();
		 ArrayList<File> files = new ArrayList<>();
		 if(treeSelArr == null)
			 return files;

		 for(TreePath path : treeSelArr) {
			 FileNamed node = (FileNamed)path.getLastPathComponent();
			 if (node != null) {
				try {
					files.add(node.mFile.getCanonicalFile());
				} catch (IOException e) {
					logger.error("Cannot retrieve file " + node, e);
				}
			}
		 }

		 return files;
	}

	public List<String> getSelectedFilesPaths() {
		TreePath[] treeSelArr = tree.getSelectionPaths();
		ArrayList<String> files = new ArrayList<>();
		for(TreePath path : treeSelArr) {
			FileNamed node = (FileNamed)path.getLastPathComponent();
			if (node != null) {
				try {
					files.add(node.mFile.getCanonicalPath());
				} catch (IOException e) {
					logger.error("Cannot retrieve file " + node, e);
				}
			}
		}

		return files;
	}

	public ActionListener getDeleteActionListener() {
	    return new ActionListener() {

	        @Override
	        public void actionPerformed(ActionEvent arg0) {

	            TreePath[] treeSelArr = tree.getSelectionPaths();
	            if (treeSelArr == null) {
	            	return;
	            }
	            String currFilesString = (treeSelArr.length == 1)? ((FileNamed)treeSelArr[0].getLastPathComponent()).toString() : I18n.fmt("msg.n_items", treeSelArr.length) ;
            	if(treeSelArr.length!= 0 && dialogHelper.confirmDelete(I18n.fmt("msg.delete_from_disk_q", currFilesString), I18n.t("msg.delete_title"))){
		            List<String> notDeleted = new ArrayList<>();
		            for(TreePath tp : treeSelArr) {

		            	FileNamed node = (FileNamed)tp.getLastPathComponent();
		            	File selectedFile = node.mFile;
		            	if(selectedFile.isFile()) {
		            		logger.info("getDeleteActionListener()"+node.mFile+"File -> Deleted: "+selectedFile.delete());
		            	}else {
		            		logger.info("getDeleteActionListener()"+node.mFile + "File -> Deleting folder content recursively...");
		            		FileWorker.deleteDirContentInclRoot(node.mFile);
		            		logger.info(node.mFile + "Emptied and Deleted!");
		            	}
		            	if (selectedFile.exists()) {
		            		notDeleted.add(selectedFile.getName());
		            	}
			        }
		            if (!notDeleted.isEmpty()) {
		            	dialogHelper.warn(I18n.fmt("diskusage.not_deleted", String.join(", ", notDeleted)));
		            }

	            }else {
	            	String msg = I18n.t("msg.skipped_by_user");
			    	logger.debug(msg);
			    	// cancelled by user: no message needed
	            }

            	refreshTree();
            	logger.info("getDeleteActionListener() -> Completed!");
	        }
	    };
	}

	public ActionListener refreshListener() {
		return new ActionListener() {

			@Override
			public void actionPerformed(ActionEvent e) {
				refreshTree();
			}
		};
	}

	public ActionListener selectAllListener() {
		return new ActionListener() {

			@Override
			public void actionPerformed(ActionEvent e) {
				try {
					tree.addSelectionInterval(0, tree.getRowCount());
				} catch (Exception e2) {
					logger.error("An error occurred while selecting all nodes!");
				}
			}
		};
	}

	public ActionListener hashingListener(File initialFile) {
		return new ActionListener() {

			@Override
			public void actionPerformed(ActionEvent e) {
				try {
					if (hashCheckerFrame == null || !hashCheckerFrame.isActive()) {
						hashCheckerFrame = new HashCheckerFrame(initialFile, null, null);
						hashCheckerFrame.setVisible(true);
						hashCheckerFrame.setAlwaysOnTop(true);
					} else {
						hashCheckerFrame.toFront();
						hashCheckerFrame.setVisible(true);
						hashCheckerFrame.setAlwaysOnTop(true);
					}
				} catch (Exception e1) {
					logger.error("An error occurred while opening hashing functions manager frame", e1);
				}
			}
		};
	}

	public ActionListener propertiesListener() {
		return new ActionListener() {
			@Override
			public void actionPerformed(ActionEvent e) {
				if (propertiesFrame == null || !propertiesFrame.isVisible()) {
					SwingUtilities.invokeLater(new Runnable() {
						@Override
						public void run() {
							try {
								if (selectedNode != null && selectedNode.mFile != null && selectedNode.mFile.exists()) {
								propertiesFrame = new FilePropertiesFrame(selectedNode.mFile, true);
								propertiesFrame.setLocationRelativeTo(parent);
								propertiesFrame.setTitle(selectedNode.mFile.getAbsolutePath());
								propertiesFrame.setVisible(true);
								}
							} catch (Exception e) {
								logger.error(e);
							}
						}
					});
				}else {
					propertiesFrame.toFront();
					propertiesFrame.setVisible(true);
				}
			}
		};
	}

	protected JMenuItem addMenuItem(JComponent menu, String label, Font font, boolean separatorBefore, boolean separatorAfter) {
		if (separatorBefore)
			menu.add(new JSeparator());

		JMenuItem item = new JMenuItem(label);
		item.setFont(GeneralConfig.DEFAULT_POP_UP_MENUS_FONT);
		menu.add(item);

		if (separatorAfter)
			menu.add(new JSeparator());

		return item;
	}

	public void changeTreeSelectionColor(Color color) {

		UIDefaults treeDefaults = new UIDefaults();
		treeDefaults.put("Tree.selectionBackground", color);

	    tree.putClientProperty("Nimbus.Overrides",treeDefaults);
	    tree.putClientProperty("Nimbus.Overrides.InheritDefaults", color == null);
	}


	/**
	 * Retrieve parent if a file is selected, or current selected if file itself is a directory
	 * @return
	 */
	protected File getCurrentDestinationDynamic(FileNamed selectedNode) {
		if(selectedNode != null && selectedNode.mFile != null) {
			if(selectedNode.mFile.isDirectory()) {
				return selectedNode.mFile;
			} else {
				return selectedNode.mFile.getParentFile();
			}
		} else {
			return null;
		}
	}

	// utility methods //

	public void refreshTree() {
		tree.setModel(tree.getModel());
		tree.revalidate();
		tree.repaint();
	}
	@Override
	public void keyTyped(KeyEvent e) {
		// TODO Auto-generated method stub

	}
	@Override
	public void keyPressed(KeyEvent e) {
		// TODO Auto-generated method stub

	}
	@Override
	public void keyReleased(KeyEvent event) {
		if(tree.hasFocus()) try {
			tree.setCursor(GuiUtils.CURSOR_WAIT);

			if (!event.isAltDown() && !ShortcutKeys.isCtrlDown(event) && !event.isShiftDown() && event.getKeyCode() == KeyEvent.VK_ENTER && tree.getSelectionCount() == 1) {
				if(itemLoadFile != null) {
					itemLoadFile.doClick(0);
				}
			} else if (!event.isAltDown() && !ShortcutKeys.isCtrlDown(event) && !event.isShiftDown() && event.getKeyCode() == 127 && tree.getSelectionCount() > 0) {
				if(deleteItem != null) {
					deleteItem.doClick(0);
				}
			} else if (!event.isAltDown() && ShortcutKeys.isCtrlDown(event) && !event.isShiftDown() && event.getKeyCode() == KeyEvent.VK_V && tree.getSelectionCount() == 1) {
				pasteFromClipboard();

			} else if(ShortcutKeys.isCtrlDown(event) && !event.isShiftDown() && !event.isAltDown() && event.getKeyCode() == KeyEvent.VK_C && tree.getSelectionCount() != 0) {
				copySelectedFilesToClipboard();
			}
		} catch (Exception e) {
			logger.error("An error occurred while processing file tree key event", e);
		} finally {
			tree.setCursor(GuiUtils.CURSOR_DEFAULT);
		}
	}

	protected void pasteFromClipboard() throws IOException {
		File destination = getCurrentDestinationDynamic(selectedNode);
		if(SystemClipboardUtils.pasteFilesFromClipboard(destination, null, dialogHelper))
			refreshTree();
	}

	protected void copySelectedFilesToClipboard() {
		List<File> files = getSelectedFiles();
		if(files != null && !files.isEmpty())
			SystemClipboardUtils.setClipobardFiles(getSelectedFiles());
	}

	protected void writeSelectedFilesPathIntoClipboard() {
		List<File> files = getSelectedFiles();
		if(files != null && !files.isEmpty())
			SystemClipboardUtils.setClipobardString(getSelectedFiles(), EOL.defaultEol);
	}
}
