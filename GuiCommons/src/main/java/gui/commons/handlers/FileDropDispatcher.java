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
package gui.commons.handlers;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dialog;
import java.awt.Point;
import java.awt.Window;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetContext;
import java.awt.dnd.DropTargetDragEvent;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.dnd.DropTargetEvent;
import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import javax.swing.SwingUtilities;

/**
 * Gives files to the drop target under a point of a window, with the same events of a drop made by AWT: the components
 * (DropTarget, TransferHandler, FileDrop) do not know that the files came another way. Only public API, Java 8 to 21.
 */
final class FileDropDispatcher {

	/** Actions offered by the Windows file manager */
	private static final int SOURCE_ACTIONS = DnDConstants.ACTION_COPY_OR_MOVE | DnDConstants.ACTION_LINK;

	private FileDropDispatcher() {
	}

	/**
	 * On the EDT.
	 *
	 * @param at point of the window, in its coordinates
	 * @param action DnDConstants action asked by the user
	 * @return true if a component took the files
	 */
	static boolean drop(Window window, Point at, List<File> files, int action) {
		if (files.isEmpty() || !window.isShowing() || isBlocked(window)) {
			return false;
		}
		Component component = targetAt(window, at.x, at.y);
		if (component == null) {
			return false;
		}
		DropTarget target = component.getDropTarget();
		DropTargetContext context = target.getDropTargetContext();
		Point location = SwingUtilities.convertPoint(window, at, component);
		Transferable data = new Files(files);

		// the drag events come first: the handlers decide there if they want the files and where
		Drag enter = new Drag(context, location, action, data);
		target.dragEnter(enter);
		Drag over = new Drag(context, location, action, data);
		over.accepted = enter.accepted;
		target.dragOver(over);
		if (!over.accepted) {
			target.dragExit(new DropTargetEvent(context));
			return false;
		}
		Drop drop = new Drop(context, location, action, data);
		target.drop(drop);
		return !drop.rejected;
	}

	/** The deepest component with an active drop target, searched like AWT does: a component without one does not hide those behind it */
	static Component targetAt(Component component, int x, int y) {
		if (!component.isVisible() || !component.contains(x, y)) {
			return null;
		}
		if (component instanceof Container) {
			for (Component child : ((Container) component).getComponents()) {
				Component found = targetAt(child, x - child.getX(), y - child.getY());
				if (found != null) {
					return found;
				}
			}
		}
		DropTarget target = component.getDropTarget();
		return target != null && target.isActive() ? component : null;
	}

	/** A modal dialog stops the drops on the windows it blocks */
	static boolean isBlocked(Window window) {
		for (Window other : Window.getWindows()) {
			if (other instanceof Dialog && other.isShowing() && !isOwnerOrSelf(other, window) && blocks((Dialog) other, window)) {
				return true;
			}
		}
		return false;
	}

	private static boolean blocks(Dialog dialog, Window window) {
		switch (dialog.getModalityType()) {
		case MODELESS:
			return false;
		case DOCUMENT_MODAL:
			return root(dialog) == root(window);
		default:
			return window.getModalExclusionType() == Dialog.ModalExclusionType.NO_EXCLUDE;
		}
	}

	private static boolean isOwnerOrSelf(Window owner, Window window) {
		for (Window w = window; w != null; w = w.getOwner()) {
			if (w == owner) {
				return true;
			}
		}
		return false;
	}

	private static Window root(Window window) {
		Window w = window;
		while (w.getOwner() != null) {
			w = w.getOwner();
		}
		return w;
	}

	private static final class Files implements Transferable {
		private final List<File> files;

		Files(List<File> files) {
			this.files = Collections.unmodifiableList(files);
		}

		@Override
		public DataFlavor[] getTransferDataFlavors() {
			return new DataFlavor[] { DataFlavor.javaFileListFlavor };
		}

		@Override
		public boolean isDataFlavorSupported(DataFlavor flavor) {
			return DataFlavor.javaFileListFlavor.equals(flavor);
		}

		@Override
		public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
			if (!isDataFlavorSupported(flavor)) {
				throw new UnsupportedFlavorException(flavor);
			}
			return files;
		}
	}

	/** The context has no native peer here: what the superclass asks to it is answered by the event */
	private static final class Drag extends DropTargetDragEvent {
		private static final long serialVersionUID = 1L;

		private final transient Transferable data;
		private boolean accepted = true;

		Drag(DropTargetContext context, Point location, int action, Transferable data) {
			super(context, location, action, SOURCE_ACTIONS);
			this.data = data;
		}

		@Override
		public void acceptDrag(int dragOperation) {
			accepted = (dragOperation & SOURCE_ACTIONS) != 0;
		}

		@Override
		public void rejectDrag() {
			accepted = false;
		}

		@Override
		public DataFlavor[] getCurrentDataFlavors() {
			return data.getTransferDataFlavors();
		}

		@Override
		public List<DataFlavor> getCurrentDataFlavorsAsList() {
			return Arrays.asList(data.getTransferDataFlavors());
		}

		@Override
		public boolean isDataFlavorSupported(DataFlavor flavor) {
			return data.isDataFlavorSupported(flavor);
		}

		@Override
		public Transferable getTransferable() {
			return data;
		}
	}

	private static final class Drop extends DropTargetDropEvent {
		private static final long serialVersionUID = 1L;

		private final transient Transferable data;
		private boolean rejected;

		Drop(DropTargetContext context, Point location, int action, Transferable data) {
			super(context, location, action, SOURCE_ACTIONS, false);
			this.data = data;
		}

		@Override
		public void acceptDrop(int dropAction) {
			rejected = false;
		}

		@Override
		public void rejectDrop() {
			rejected = true;
		}

		@Override
		public void dropComplete(boolean success) {
			// nobody to tell: the source gave the files and went on
		}

		@Override
		public DataFlavor[] getCurrentDataFlavors() {
			return data.getTransferDataFlavors();
		}

		@Override
		public List<DataFlavor> getCurrentDataFlavorsAsList() {
			return Arrays.asList(data.getTransferDataFlavors());
		}

		@Override
		public boolean isDataFlavorSupported(DataFlavor flavor) {
			return data.isDataFlavorSupported(flavor);
		}

		@Override
		public Transferable getTransferable() {
			return data;
		}
	}
}
