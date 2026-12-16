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
package gui.commons.office;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.KeyStroke;
import javax.swing.SwingWorker;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableModel;

import various.common.light.gui.ShortcutKeys;
import various.common.light.i18n.I18n;

/** One office file on screen: documents and spreadsheets to read, csv and tsv also to edit */
final class OfficePanel extends JPanel {

	private static final long serialVersionUID = 1L;

	private final File file;
	CsvTable csv;
	JTable table;
	private transient Runnable changeListener = () -> {
	};

	OfficePanel(File file) {
		super(new BorderLayout());
		this.file = file;
		add(centered(I18n.t("office.loading")), BorderLayout.CENTER);
		new SwingWorker<Object, Void>() {
			@Override
			protected Object doInBackground() throws Exception {
				return load(file);
			}

			@Override
			protected void done() {
				removeAll();
				try {
					add(view(get()), BorderLayout.CENTER);
				} catch (ExecutionException e) {
					add(centered(I18n.fmt("office.cannot_read", String.valueOf(e.getCause().getMessage()))), BorderLayout.CENTER);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
				revalidate();
				repaint();
			}
		}.execute();
	}

	static String extension(File file) {
		String name = file.getName();
		int dot = name.lastIndexOf('.');
		return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
	}

	static Object load(File file) throws IOException {
		switch (extension(file)) {
		case "csv":
		case "tsv":
			return CsvTable.load(file);
		case "xlsx":
		case "xlsm":
		case "ods":
			return OfficeReader.readSpreadsheet(file);
		default:
			return OfficeReader.readDocumentHtml(file);
		}
	}

	private static JComponent centered(String text) {
		JLabel label = new JLabel(text, JLabel.CENTER);
		label.setBorder(BorderFactory.createEmptyBorder(30, 30, 30, 30));
		return label;
	}

	private JComponent view(Object content) {
		if (content instanceof CsvTable) {
			return editor((CsvTable) content);
		}
		if (content instanceof List) {
			@SuppressWarnings("unchecked")
			List<OfficeReader.Sheet> sheets = (List<OfficeReader.Sheet>) content;
			return workbook(sheets);
		}
		JEditorPane page = new JEditorPane("text/html", (String) content);
		page.setEditable(false);
		page.setCaretPosition(0);
		page.setBorder(BorderFactory.createEmptyBorder(16, 26, 16, 26));
		return withNote(new JScrollPane(page), I18n.t("office.read_only"));
	}

	private static JComponent withNote(JComponent main, String note) {
		JPanel panel = new JPanel(new BorderLayout());
		panel.add(main, BorderLayout.CENTER);
		JLabel label = new JLabel(note);
		label.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
		label.setEnabled(false);
		panel.add(label, BorderLayout.SOUTH);
		return panel;
	}

	/** A, B, ... Z, AA: the column names of a spreadsheet */
	static String columnName(int index) {
		StringBuilder out = new StringBuilder();
		for (int n = index; n >= 0; n = n / 26 - 1) {
			out.insert(0, (char) ('A' + n % 26));
		}
		return out.toString();
	}

	private static JTable grid(TableModel model) {
		JTable grid = new JTable(model);
		grid.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
		grid.setCellSelectionEnabled(true);
		grid.getTableHeader().setReorderingAllowed(false);
		grid.setRowHeight(Math.max(grid.getRowHeight(), grid.getFontMetrics(grid.getFont()).getHeight() + 6));
		for (int i = 0; i < grid.getColumnCount(); i++) {
			grid.getColumnModel().getColumn(i).setPreferredWidth(120);
		}
		return grid;
	}

	private JComponent workbook(List<OfficeReader.Sheet> sheets) {
		JTabbedPane tabs = new JTabbedPane(JTabbedPane.BOTTOM, JTabbedPane.SCROLL_TAB_LAYOUT);
		boolean truncated = false;
		for (OfficeReader.Sheet sheet : sheets) {
			truncated |= sheet.truncated;
			int width = 1;
			for (List<String> row : sheet.rows) {
				width = Math.max(width, row.size());
			}
			final int columns = width;
			tabs.addTab(sheet.name, new JScrollPane(grid(new AbstractTableModel() {
				private static final long serialVersionUID = 1L;

				@Override
				public int getRowCount() {
					return sheet.rows.size();
				}

				@Override
				public int getColumnCount() {
					return columns;
				}

				@Override
				public String getColumnName(int column) {
					return columnName(column);
				}

				@Override
				public Object getValueAt(int row, int column) {
					List<String> line = sheet.rows.get(row);
					return column < line.size() ? line.get(column) : "";
				}
			})));
		}
		return withNote(tabs, I18n.t(truncated ? "office.truncated" : "office.read_only"));
	}

	private JComponent editor(CsvTable model) {
		csv = model;
		model.onChange(() -> changeListener.run());
		table = grid(model);
		table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
		JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
		bar.add(button("office.save", this::save));
		bar.add(button("office.add_row", () -> model.insertRow(table.getSelectedRow() < 0 ? model.getRowCount() : table.getSelectedRow() + 1)));
		bar.add(button("office.delete_rows", () -> model.deleteRows(table.getSelectedRows())));
		bar.add(button("office.add_column", () -> {
			int at = table.getSelectedColumn() < 0 ? model.getColumnCount() : table.getSelectedColumn() + 1;
			model.insertColumn(at);
			resetWidths();
		}));
		bar.add(button("office.delete_columns", () -> {
			model.deleteColumns(table.getSelectedColumns());
			resetWidths();
		}));
		JScrollPane scroll = new JScrollPane(table);
		JPanel panel = new JPanel(new BorderLayout());
		panel.add(bar, BorderLayout.NORTH);
		panel.add(scroll, BorderLayout.CENTER);
		panel.getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
				.put(KeyStroke.getKeyStroke(KeyEvent.VK_S, ShortcutKeys.MENU_DOWN_MASK), "office-save");
		panel.getActionMap().put("office-save", new AbstractAction() {
			private static final long serialVersionUID = 1L;

			@Override
			public void actionPerformed(ActionEvent e) {
				save();
			}
		});
		return panel;
	}

	private void resetWidths() {
		for (int i = 0; i < table.getColumnCount(); i++) {
			table.getColumnModel().getColumn(i).setPreferredWidth(120);
		}
	}

	private static JButton button(String id, Runnable action) {
		JButton b = new JButton(I18n.t(id));
		b.addActionListener(e -> action.run());
		return b;
	}

	void setChangeListener(Runnable listener) {
		changeListener = listener;
	}

	File file() {
		return file;
	}

	boolean isModified() {
		return csv != null && (csv.isModified() || table.isEditing());
	}

	boolean save() {
		if (csv == null) {
			return true;
		}
		if (table.isEditing()) {
			table.getCellEditor().stopCellEditing();
		}
		try {
			csv.save(file);
			return true;
		} catch (IOException e) {
			JOptionPane.showMessageDialog(this, I18n.fmt("office.cannot_save", String.valueOf(e.getMessage())), I18n.t("office.title"),
					JOptionPane.ERROR_MESSAGE);
			return false;
		}
	}

	/** Asks about unsaved changes; false = stay here */
	boolean confirmClose(Component parent) {
		if (table != null && table.isEditing()) {
			table.getCellEditor().stopCellEditing();
		}
		if (csv == null || !csv.isModified()) {
			return true;
		}
		int answer = JOptionPane.showConfirmDialog(parent, I18n.fmt("office.unsaved_question", file.getName()), I18n.t("office.title"),
				JOptionPane.YES_NO_CANCEL_OPTION);
		if (answer == JOptionPane.YES_OPTION) {
			return save();
		}
		return answer == JOptionPane.NO_OPTION;
	}
}
