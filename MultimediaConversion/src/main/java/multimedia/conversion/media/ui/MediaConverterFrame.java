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

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.table.AbstractTableModel;

import gui.commons.dialogutils.NativeFileChooser;
import gui.commons.imagestudio.DialogFit;
import multimedia.conversion.media.BatchConverter;
import multimedia.conversion.media.MediaEngine;
import multimedia.conversion.media.MediaEngines;
import multimedia.conversion.media.OutputFormat;
import various.common.light.i18n.I18n;

/** Converts one file or many to another format */
public class MediaConverterFrame extends JFrame {

	private static final long serialVersionUID = 1L;

	private static final class Item {
		final File file;
		String status = "";

		Item(File file) {
			this.file = file;
		}
	}

	private final transient List<Item> items = new ArrayList<Item>();
	private final Model model = new Model();
	private final JTable table = new JTable(model) {
		private static final long serialVersionUID = 1L;

		/** An empty table does not say what to do */
		@Override
		protected void paintComponent(Graphics graphics) {
			super.paintComponent(graphics);
			if (getRowCount() > 0) {
				return;
			}
			Graphics2D g = (Graphics2D) graphics.create();
			Object hints = java.awt.Toolkit.getDefaultToolkit().getDesktopProperty("awt.font.desktophints");
			if (hints instanceof java.util.Map) {
				g.addRenderingHints((java.util.Map<?, ?>) hints);
			}
			g.setColor(UIManager.getColor("Label.disabledForeground"));
			g.setFont(getFont());
			String hint = I18n.t("media.drop_hint");
			g.drawString(hint, Math.max(8, (getWidth() - g.getFontMetrics().stringWidth(hint)) / 2), getHeight() / 2);
			g.dispose();
		}
	};
	private final JComboBox<OutputFormat> format = new JComboBox<OutputFormat>();
	private final JTextField folder = new JTextField(24);
	private final JButton add = new JButton(I18n.t("media.add"));
	private final JButton remove = new JButton(I18n.t("media.remove"));
	private final JButton browse = new JButton("...");
	private final JButton start = new JButton(I18n.t("media.start"));
	private final JButton cancel = new JButton(I18n.t("media.cancel"));
	private final JProgressBar progress = new JProgressBar(0, 1000);
	private transient SwingWorker<Void, Integer> worker;
	private volatile boolean cancelled;

	public MediaConverterFrame() {
		super(I18n.t("media.converter"));
		setName("MediaConverterFrame");
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		build();
		refresh();
	}

	/** Opens the converter, with a first file if there is one */
	public static MediaConverterFrame open(Component owner, File file) {
		MediaEngines.refresh();
		MediaConverterFrame frame = new MediaConverterFrame();
		if (file != null) {
			List<File> first = new ArrayList<File>();
			first.add(file);
			frame.addFiles(first);
		}
		Window window = owner == null ? null
				: owner instanceof Window ? (Window) owner : SwingUtilities.getWindowAncestor(owner);
		DialogFit.apply(frame, window, 760, 460);
		frame.setVisible(true);
		return frame;
	}

	private void build() {
		JPanel content = new JPanel(new BorderLayout(0, 8));
		content.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

		table.setFillsViewportHeight(true);
		table.getColumnModel().getColumn(0).setPreferredWidth(460);
		table.getColumnModel().getColumn(1).setPreferredWidth(240);
		table.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "media.remove");
		table.getActionMap().put("media.remove", new javax.swing.AbstractAction() {
			private static final long serialVersionUID = 1L;

			@Override
			public void actionPerformed(java.awt.event.ActionEvent e) {
				removeSelected();
			}
		});
		JScrollPane scroll = new JScrollPane(table);
		scroll.setPreferredSize(new Dimension(720, 260));
		content.add(scroll, BorderLayout.CENTER);

		JPanel bottom = new JPanel();
		bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));
		bottom.add(row(add, remove, new JLabel(I18n.t("media.format")), format));
		folder.setToolTipText(I18n.t("media.same_folder"));
		bottom.add(row(new JLabel(I18n.t("media.output_folder")), folder, browse, new JLabel(I18n.t("media.same_folder"))));
		bottom.add(row(start, cancel));
		bottom.add(progress);
		content.add(bottom, BorderLayout.SOUTH);
		setContentPane(content);

		add.addActionListener(e -> chooseFiles());
		remove.addActionListener(e -> removeSelected());
		browse.addActionListener(e -> chooseFolder());
		start.addActionListener(e -> convert());
		cancel.addActionListener(e -> cancelled = true);
		((JComponent) getContentPane()).setTransferHandler(new FileDrop(this::addFiles));
		table.setTransferHandler(new FileDrop(this::addFiles));
	}

	private static JPanel row(Component... components) {
		JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 3));
		for (Component component : components) {
			row.add(component);
		}
		return row;
	}

	/** Folders and files already in the list are skipped */
	public void addFiles(List<File> files) {
		// an engine refused once is not proposed again for each of the other files
		Set<MediaEngine> refused = new LinkedHashSet<MediaEngine>();
		for (File file : files) {
			boolean present = !file.isFile();
			for (Item item : items) {
				present |= item.file.equals(file);
			}
			if (!present) {
				Item item = new Item(file);
				MediaEngine engine = MediaEngines.forFile(file);
				if (engine != null && !refused.contains(engine) && !MediaEngines.ensureReady(this, file)) {
					refused.add(engine);
				}
				if (engine == null || refused.contains(engine)) {
					item.status = I18n.t("media.unsupported");
				}
				items.add(item);
			}
		}
		model.fireTableDataChanged();
		refresh();
	}

	private void chooseFiles() {
		NativeFileChooser chooser = new NativeFileChooser();
		chooser.setMultiSelectionEnabled(true);
		chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
		if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
			addFiles(java.util.Arrays.asList(chooser.getSelectedFiles()));
		}
	}

	private void chooseFolder() {
		NativeFileChooser chooser = new NativeFileChooser();
		chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
		if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
			folder.setText(chooser.getSelectedFile().getAbsolutePath());
		}
	}

	private void removeSelected() {
		if (worker != null) {
			return;
		}
		int[] rows = table.getSelectedRows();
		for (int i = rows.length - 1; i >= 0; i--) {
			items.remove(table.convertRowIndexToModel(rows[i]));
		}
		model.fireTableDataChanged();
		refresh();
	}

	/** The formats of the combo are the ones at least one file can become */
	private void refresh() {
		boolean running = worker != null;
		if (!running) {
			Set<OutputFormat> formats = new LinkedHashSet<OutputFormat>();
			for (Item item : items) {
				for (MediaEngine engine : MediaEngines.all()) {
					if (engine.canRead(item.file)) {
						formats.addAll(engine.outputsFor(item.file));
					}
				}
			}
			Object selected = format.getSelectedItem();
			format.setModel(new DefaultComboBoxModel<OutputFormat>(formats.toArray(new OutputFormat[0])));
			if (selected != null && formats.contains(selected)) {
				format.setSelectedItem(selected);
			}
		}
		add.setEnabled(!running);
		remove.setEnabled(!running);
		format.setEnabled(!running);
		folder.setEnabled(!running);
		browse.setEnabled(!running);
		start.setEnabled(!running && format.getItemCount() > 0);
		cancel.setEnabled(running);
		progress.setStringPainted(running || progress.getValue() > 0);
	}

	void convert() {
		final OutputFormat target = (OutputFormat) format.getSelectedItem();
		if (target == null || worker != null) {
			return;
		}
		final File outputDir = folder.getText().trim().isEmpty() ? null : new File(folder.getText().trim());
		final List<Item> queue = new ArrayList<Item>(items);
		cancelled = false;
		progress.setValue(0);
		worker = new SwingWorker<Void, Integer>() {
			@Override
			protected Void doInBackground() {
				for (int i = 0; i < queue.size() && !cancelled; i++) {
					convertOne(queue.get(i), i, queue.size());
				}
				return null;
			}

			private void convertOne(Item item, final int index, final int count) {
				if (BatchConverter.engineFor(item.file, target) == null) {
					show(item, I18n.t("media.skipped"));
					return;
				}
				show(item, I18n.t("media.converting"));
				try {
					File written = BatchConverter.convert(item.file, outputDir, target, new MediaEngine.ProgressSink() {
						@Override
						public void progress(double fraction) {
							publish((int) ((index + Math.max(0, fraction)) * 1000 / count));
						}

						@Override
						public boolean isCancelled() {
							return cancelled;
						}
					});
					show(item, I18n.fmt("media.done", written.getName()));
				} catch (MediaEngine.CancelledException e) {
					show(item, I18n.t("media.cancelled"));
				} catch (Exception | OutOfMemoryError e) { // one huge file does not stop the others
					show(item, I18n.fmt("media.failed", e.getMessage()));
				}
				publish((index + 1) * 1000 / count);
			}

			@Override
			protected void process(List<Integer> values) {
				progress.setValue(values.get(values.size() - 1));
			}

			@Override
			protected void done() {
				worker = null;
				refresh();
			}
		};
		refresh();
		worker.execute();
	}

	private void show(final Item item, final String status) {
		SwingUtilities.invokeLater(() -> {
			item.status = status;
			int row = items.indexOf(item);
			if (row >= 0) {
				model.fireTableRowsUpdated(row, row); // keeps the selection
			}
		});
	}

	@Override
	public void dispose() {
		cancelled = true;
		super.dispose();
	}

	private final class Model extends AbstractTableModel {
		private static final long serialVersionUID = 1L;

		@Override
		public int getRowCount() {
			return items.size();
		}

		@Override
		public int getColumnCount() {
			return 2;
		}

		@Override
		public String getColumnName(int column) {
			return I18n.t(column == 0 ? "media.file" : "media.status");
		}

		@Override
		public Object getValueAt(int row, int column) {
			Item item = items.get(row);
			return column == 0 ? item.file.getAbsolutePath() : item.status;
		}
	}
}
