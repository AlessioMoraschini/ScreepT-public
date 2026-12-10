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
package gui.commons.treeutils;

import java.util.Deque;
import java.util.ArrayDeque;
import java.awt.Color;
import java.awt.Rectangle;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.StringTokenizer;

import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreeModel;
import javax.swing.tree.TreeNode;
import javax.swing.tree.TreePath;

import various.common.light.files.om.FileNamed;

public class TreeUtils {
	
	public static final Color DEF_BACK_SELECTION = new Color(10, 102, 153, 40);
	public static final Color DEF_BACK_HOVER = new Color(0, 102, 153, 20);
	
	public static int MAX_EXPAND_ITERATIONS = 256;

	/** True when the color is dark (relative luminance under one half) */
	public static boolean isDark(Color color) {
		double lum = (0.299 * color.getRed() + 0.587 * color.getGreen() + 0.114 * color.getBlue()) / 255.0;
		return lum < 0.5;
	}

	/** A text color that reads well on the background, whatever the theme: light on dark, dark on light */
	public static Color textOn(Color background) {
		return isDark(background) ? new Color(0xE4, 0xE7, 0xEB) : new Color(0x1E, 0x22, 0x28);
	}

	/** Mix of two colors: 0 gives the first, 1 the second */
	public static Color blend(Color first, Color second, float amount) {
		float a = Math.max(0f, Math.min(1f, amount));
		return new Color(
				Math.round(first.getRed() + (second.getRed() - first.getRed()) * a),
				Math.round(first.getGreen() + (second.getGreen() - first.getGreen()) * a),
				Math.round(first.getBlue() + (second.getBlue() - first.getBlue()) * a));
	}
	
	public static TreePath getPath(TreeNode treeNode) {
		List<Object> nodes = new ArrayList<Object>();
		if (treeNode != null) {
			nodes.add(treeNode);
			treeNode = treeNode.getParent();
			while (treeNode != null) {
				nodes.add(0, treeNode);
				treeNode = treeNode.getParent();
			}
		}

		return nodes.isEmpty() ? null : new TreePath(nodes.toArray());
	}
	
	public static void enableTooltipsOnTree(JTree tree) {
		if(tree != null) {
			ToolTipManager.sharedInstance().registerComponent(tree);
		}
	}
	
	public static void scrollCenteredToCurrentSelection(JTree tree, boolean scrollLeft) {

		TreePath selectionPath = tree.getLeadSelectionPath();
		
		if (selectionPath != null) {
			
			tree.makeVisible(selectionPath);
			Rectangle bounds = tree.getPathBounds(selectionPath);
			
			if (bounds != null) {
				
				int firstVisibleRow = tree.getRowForLocation(0, bounds.y);
				int currentRow = tree.getLeadSelectionRow(); // This is the new half -> newfirst + half = current
				int rowHeight = tree.getRowHeight();
				int nRowsVisible = bounds.height / rowHeight;

				int half = nRowsVisible / 2;
				int newFirstRow = currentRow - half;
				
				// calculate the delta to apply to bounds
				int deltaRows = newFirstRow - firstVisibleRow;

				bounds.x = (scrollLeft) ? 0 : bounds.x;
				bounds.y += deltaRows;
				tree.scrollRectToVisible(bounds);
			} 
			
		}
	}
	
	public static void scrollToTreeCurrentRow(JTree tree, int row) {
		int nRows = tree.getRowCount();
		int currentRow = tree.getLeadSelectionRow();
		
		if (currentRow + 2 < nRows) {
			tree.scrollRowToVisible(tree.getLeadSelectionRow() + 2);
		} else {
			tree.scrollRowToVisible(tree.getLeadSelectionRow());
		}
	}
	
	public static TreePath getTreePathFromFile(FileNamed file, int levels) {
		File[] result = new File[levels];
		for (int i = levels-1; i >= 0; i--) {
			if (file != null) {
				result[i] = file.mFile;
				file = new FileNamed(file.mFile.getParentFile());
			}else {
				break;
			}
		}
		return new TreePath(result);
	}
	
	public static void expandNodeChildren(JTree tree, TreePath parent) {
	    try {
			if (tree != null && parent != null) {
				TreeNode node = (TreeNode) parent.getLastPathComponent();
				if (node.getChildCount() >= 0) {
					for (Enumeration<?> e = node.children(); e.hasMoreElements();) {
						TreeNode n = (TreeNode) e.nextElement();
						TreePath path = parent.pathByAddingChild(n);
						expandNodeChildren(tree, path);
					}
				}
				tree.expandPath(parent);
			} 
		} catch (Exception e) {
		}
	}
	
	/**
	 *  Recursively expand all  given path (This expands all child paths in the given tree). Implicit use of only one row, the selected one
	 * @param tree
	 * @param treePath
	 */
	public static void expandAllChildNodes(JTree tree, TreePath treePath){
		
		int startingIndex = tree.getRowForPath(treePath);
		expandAllChildNodes(tree, startingIndex);
	}
	
	/**
	 *  Recursively expand all  given path (This expands all child paths in the given tree). Implicit use of only one row, the selected one
	 * @param tree
	 * @param treePath
	 */
	public static void expandAllChildNodes(final JTree tree, final int startingIndex){
		final int rowCount = tree.getRowCount();
		
		tree.expandRow(startingIndex);
		
		if(tree.getRowCount()!=rowCount){
			SwingUtilities.invokeLater(new Runnable() {
				public void run() {
					// IF a folder is expandend rowcount increase, and this will be executed
					expandAllChildNodes(tree, startingIndex + 1, new Integer(rowCount - startingIndex), MAX_EXPAND_ITERATIONS);
				}
			});
		}
	}

	/**
	 * End distance is the number of rows after current at time of start (used to stop when current line is expanded)
	 * @param tree
	 * @param startingIndex
	 * @param endDistance
	 */
	private static void expandAllChildNodes(JTree tree, int startingIndex, Integer endDistance, int maxIterations){
		boolean stop = tree.getRowCount() - startingIndex -1 < endDistance;
		
		tree.expandRow(startingIndex);
		
		maxIterations --;
		
		try {
			if(!stop && maxIterations > 0){
				expandAllChildNodes(tree, startingIndex+1, endDistance, maxIterations);
			}
		} catch (Exception e) {
			e.printStackTrace();
		}
	}
	
	/**
	 *  Recursively expand all  given path (This expands all child paths in the given tree)
	 * @param tree
	 * @param treePath
	 */
	public static void expandAllChildNodes(JTree tree, int startingIndex, int rowCount){
	    for(int i=startingIndex;i<rowCount;++i){
	        tree.expandRow(i);
	    }

	    if(tree.getRowCount()!=rowCount){
	    	expandAllChildNodes(tree, rowCount, tree.getRowCount());
	    }
	}
	
	public static void expandRoot(JTree tree) {
		DefaultMutableTreeNode root = (DefaultMutableTreeNode)tree.getModel().getRoot();
		tree.expandPath(new TreePath(root.getPath()));
	}

	public static void expandNode(JTree tree, DefaultMutableTreeNode node) {
		tree.expandPath(new TreePath(node.getPath()));
	}
	
	/**
	 *  Recursively expand the given path (This does not expand child paths in the given tree)
	 * @param tree
	 * @param treePath
	 */
    public static void expandAllRecursively(JTree tree, TreePath treePath)
    {
        TreeModel model = tree.getModel();
        Object lastPathComponent = treePath.getLastPathComponent();
        int childCount = model.getChildCount(lastPathComponent);
        if (childCount == 0)
        {
            return;
        }
        tree.setExpandsSelectedPaths(true);
        tree.setSelectionPath(treePath);
        tree.expandPath(treePath);
        for (int i=0; i<childCount; i++)
        {
            Object child = model.getChild(lastPathComponent, i);
            int grandChildCount = model.getChildCount(child);
            if (grandChildCount > 0)
            {
                class LocalTreePath extends TreePath
                {
                    private static final long serialVersionUID = 0;
                    public LocalTreePath(
                        TreePath parent, Object lastPathComponent)
                    {
                        super(parent, lastPathComponent);
                    }
                }
                TreePath nextTreePath = new LocalTreePath(treePath, child);
                expandAllRecursively(tree, nextTreePath);
            }
        }
    }

    /**
	 * Close each single expanded node that is descendant of selected one
	 */
	public static void collapseTreeSelectionChildren(JTree tree, int row) {
		try {
			TreePath startingPath = tree.getPathForRow(row);
			for (int i = tree.getRowCount(); i >= row; i--) {
				TreePath son = tree.getPathForRow(row);
				if(startingPath.isDescendant(son) || startingPath.equals(son)) {
					try {
						tree.collapseRow(i);
					} catch (Exception e) {
					}
				}
			}
		} catch (Exception e) {
		}
	}

	/**
	 * Close each single node from bottom to top
	 */
	public static void collapseTree(JTree tree) {
		try {
			for (int i = tree.getRowCount(); i >= 0; i--) {
				tree.collapseRow(i);
			}
		} catch (Exception e) {
		}
	}
	
	/**
	 * Use this method to retrieve and select a node contained in the root of given tree.
	 * 
	 * This method is meant for jtree models that use only name of file as label for the node.
	 * 
	 * If check existance is true, then seletion will be performed only if file exists
	 * @param fileToSelect
	 * @param root
	 * @param tree
	 * @throws IOException 
	 */
	public static TreePath selectFileInNamedFileTree(File fileToSelect, JTree tree, boolean checkExistance) throws IOException{
		
		TreePath nodePath;
		try {
			nodePath = null;
			boolean error = fileToSelect == null 
					|| tree == null 
					|| tree.getModel() == null 
					|| tree.getModel().getRoot() == null 
					|| (checkExistance && !fileToSelect.exists());
			
			if(error) {
				return nodePath;
			}
			
			nodePath = pathOf(tree.getModel(), fileToSelect);
			if (nodePath != null) {
				tree.setExpandsSelectedPaths(true);
				tree.setSelectionPath(nodePath);
				tree.expandPath(nodePath);
			}
			return nodePath;
		} catch (Exception e) {
			return tree.getPathForRow(0);
		} finally {
			scrollToVisible(tree, true);
		}

	}

	/** Path of the node of a file in a named file tree, matching whole names folder by folder; null when it is not there */
	public static TreePath pathOf(TreeModel model, File file) throws IOException {
		Object root = model.getRoot();
		File rootFile = ((FileNamed) root).mFile.getCanonicalFile();
		Deque<String> names = new ArrayDeque<String>();
		File current = file.getCanonicalFile();
		while (current != null && !current.equals(rootFile)) {
			names.push(current.getName());
			current = current.getParentFile();
		}
		if (current == null) {
			return null;
		}
		TreePath path = new TreePath(root);
		for (String name : names) {
			Object parent = path.getLastPathComponent();
			Object found = null;
			for (int i = 0; i < model.getChildCount(parent) && found == null; i++) {
				FileNamed child = (FileNamed) model.getChild(parent, i);
				// File equality follows the case rules of the file system
				if (new File(child.mFile.getName()).equals(new File(name))) {
					found = child;
				}
			}
			if (found == null) {
				return null;
			}
			path = path.pathByAddingChild(found);
		}
		return path;
	}

	/** Open folders of a named file tree, to open them again after a change of model or order (rows may move) */
	public static List<File> getExpandedFiles(JTree tree) {
		List<File> open = new ArrayList<File>();
		Object root = tree.getModel() == null ? null : tree.getModel().getRoot();
		if (root instanceof FileNamed) {
			Enumeration<TreePath> paths = tree.getExpandedDescendants(new TreePath(root));
			while (paths != null && paths.hasMoreElements()) {
				open.add(((FileNamed) paths.nextElement().getLastPathComponent()).mFile);
			}
		}
		return open;
	}

	public static void expandFiles(JTree tree, List<File> folders) {
		for (File folder : folders) {
			try {
				TreePath path = pathOf(tree.getModel(), folder);
				if (path != null) {
					tree.expandPath(path);
				}
			} catch (IOException e) {
				// that folder stays closed
			}
		}
	}

	public static void scrollToVisible(JTree tree, boolean scrollLeft) {
		tree.scrollRowToVisible(tree.getLeadSelectionRow());
		if (scrollLeft) {
			Rectangle rect = tree.getVisibleRect();
			tree.scrollRectToVisible(new Rectangle(0, rect.y, rect.width, rect.height));
		}
	}
	
    public static boolean isDescendant(TreePath path1, TreePath path2){
        int count1 = path1.getPathCount();
        int count2 = path2.getPathCount();
        if(count1<=count2)
            return false;
        while(count1!=count2){
            path1 = path1.getParentPath();
            count1--;
        }
        return path1.equals(path2);
    }
    
    public static String[] getExpansionStates(JTree tree) {
    	if(tree == null) {return new String[0];}
    	
    	String[] rowsSelectionBack = new String[tree.getRowCount()];
    	for(int i = 0; i< tree.getRowCount(); i++) {
    		rowsSelectionBack[i] = getExpansionState(tree, i);
    	}
    	return rowsSelectionBack;
    }
    
    public static void restoreExpansionStates(JTree tree, String[] selectionBackup) {
    	if(selectionBackup == null || tree == null) {return;}
    	
    	int sourcesNum = selectionBackup.length;
    	for(int i = 0; i< sourcesNum; i++) {
    		restoreExpanstionState(tree, i, selectionBackup[i]);
    	}
    }
 
    public static String getExpansionState(JTree tree, int row){
        TreePath rowPath = tree.getPathForRow(row);
        StringBuffer buf = new StringBuffer();
        int rowCount = tree.getRowCount();
        for(int i=row; i<rowCount; i++){
            TreePath path = tree.getPathForRow(i);
            if(i==row || isDescendant(path, rowPath)){
                if(tree.isExpanded(path))
                    buf.append(","+String.valueOf(i-row));
            }else
                break;
        }
        return buf.toString();
    }
 
    public static void restoreExpanstionState(JTree tree, int row, String expansionState){
        StringTokenizer stok = new StringTokenizer(expansionState, ",");
        while(stok.hasMoreTokens()){
            int token = row + Integer.parseInt(stok.nextToken());
            tree.expandRow(token);
        }
    }

	public static void setTreeExpandedState(JTree tree, boolean expanded) {
		DefaultMutableTreeNode node = (DefaultMutableTreeNode) tree.getModel().getRoot();
		setNodeExpandedState(tree, node, expanded);
	}

	@SuppressWarnings("unchecked")
	public static void setNodeExpandedState(JTree tree, DefaultMutableTreeNode node, boolean expanded) {
		ArrayList<DefaultMutableTreeNode> list = Collections.list(node.children());
		for (DefaultMutableTreeNode treeNode : list) {
			setNodeExpandedState(tree, treeNode, expanded);
		}
		if (!expanded && node.isRoot()) {
			return;
		}
		TreePath path = new TreePath(node.getPath());
		if (expanded) {
			tree.expandPath(path);
		} else {
			tree.collapsePath(path);
		}
	}
}
