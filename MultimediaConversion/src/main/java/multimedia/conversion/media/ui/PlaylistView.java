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
package multimedia.conversion.media.ui;

import gui.commons.guistyle.scale.UiScaleManager;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.DropMode;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.TransferHandler;

import multimedia.conversion.media.ui.PlayerButton.Glyph;
import various.common.light.i18n.I18n;

/** The queue beside the picture: multiple selection, drag to reorder, files dropped from outside, Delete to remove */
final class PlaylistView extends JPanel {

	private static final long serialVersionUID = 1L;

	private final transient Playlist playlist;
	private final DefaultListModel<Playlist.Entry> model = new DefaultListModel<Playlist.Entry>();
	final JList<Playlist.Entry> list = new JList<Playlist.Entry>(model);

	PlaylistView(Playlist playlist, IntConsumer play, Consumer<List<File>> addFiles, Runnable choose) {
		super(new BorderLayout());
		this.playlist = playlist;
		JPanel header = new JPanel(new BorderLayout());
		JLabel title = new JLabel(I18n.t("media.playlist"));
		title.setFont(UiScaleManager.derived(title.getFont()).deriveFont(Font.BOLD));
		title.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));
		header.add(title, BorderLayout.CENTER);
		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 2));
		buttons.add(new PlayerButton(Glyph.ADD, "media.add_files", 28, choose));
		buttons.add(new PlayerButton(Glyph.REMOVE, "media.remove_from_queue", 28, this::removeSelected));
		buttons.add(new PlayerButton(Glyph.CLEAR, "media.clear_queue", 28, () -> {
			playlist.clear();
			reload();
		}));
		header.add(buttons, BorderLayout.EAST);
		add(header, BorderLayout.NORTH);
		add(new JScrollPane(list), BorderLayout.CENTER);

		list.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
		list.setDragEnabled(true);
		list.setDropMode(DropMode.INSERT);
		list.setTransferHandler(new Handler(addFiles));
		list.setFixedCellHeight(26);
		list.setCellRenderer(new DefaultListCellRenderer() {
			private static final long serialVersionUID = 1L;

			@Override
			public Component getListCellRendererComponent(JList<?> l, Object value, int index, boolean selected, boolean focus) {
				Playlist.Entry entry = (Playlist.Entry) value;
				boolean on = entry == playlist.current();
				super.getListCellRendererComponent(l, (on ? "▶  " : "     ") + entry, index, selected, focus);
				setFont(getFont().deriveFont(on ? Font.BOLD : Font.PLAIN));
				setToolTipText(entry.file.getAbsolutePath());
				return this;
			}
		});
		list.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent e) {
				int index = list.locationToIndex(e.getPoint());
				if (e.getClickCount() == 2 && index >= 0 && list.getCellBounds(index, index).contains(e.getPoint())) {
					play.accept(index);
				}
			}
		});
		bind(KeyEvent.VK_DELETE, "media.remove", this::removeSelected);
		bind(KeyEvent.VK_ENTER, "media.playSelected", () -> {
			if (list.getSelectedIndex() >= 0) {
				play.accept(list.getSelectedIndex());
			}
		});
	}

	private void bind(int key, String name, Runnable action) {
		list.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(key, 0), name);
		list.getActionMap().put(name, new AbstractAction() {
			private static final long serialVersionUID = 1L;

			@Override
			public void actionPerformed(ActionEvent e) {
				action.run();
			}
		});
	}

	void removeSelected() {
		int[] selected = list.getSelectedIndices();
		if (selected.length > 0) {
			playlist.remove(selected);
			reload();
		}
	}

	void reload() {
		model.clear();
		for (Playlist.Entry entry : playlist.entries()) {
			model.addElement(entry);
		}
		list.repaint();
	}

	private final class Handler extends TransferHandler {
		private static final long serialVersionUID = 1L;

		private final transient Consumer<List<File>> addFiles;
		private int[] dragged;

		Handler(Consumer<List<File>> addFiles) {
			this.addFiles = addFiles;
		}

		@Override
		public int getSourceActions(JComponent c) {
			return MOVE;
		}

		@Override
		protected Transferable createTransferable(JComponent c) {
			dragged = list.getSelectedIndices();
			return new StringSelection("");
		}

		@Override
		protected void exportDone(JComponent source, Transferable data, int action) {
			dragged = null;
		}

		@Override
		public boolean canImport(TransferSupport support) {
			return support.isDataFlavorSupported(DataFlavor.javaFileListFlavor) || dragged != null;
		}

		@Override
		@SuppressWarnings("unchecked")
		public boolean importData(TransferSupport support) {
			if (dragged != null && support.isDrop()) {
				int count = dragged.length;
				int first = playlist.move(dragged, ((JList.DropLocation) support.getDropLocation()).getIndex());
				dragged = null;
				reload();
				list.setSelectionInterval(first, first + count - 1);
				return true;
			}
			try {
				addFiles.accept((List<File>) support.getTransferable().getTransferData(DataFlavor.javaFileListFlavor));
				return true;
			} catch (Exception e) {
				return false;
			}
		}
	}
}
