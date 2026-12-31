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
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Rectangle;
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
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JViewport;
import javax.swing.KeyStroke;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableModel;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.StyleSheet;

import various.common.light.gui.ShortcutKeys;
import gui.commons.guistyle.laf.DarkColorAdapter;
import gui.commons.frameutils.frame.arch.ToolStyle;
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
		return document((String) content);
	}

	/** A text document as a sheet of paper on a desk, with or without automatic line breaks */
	private JComponent document(String html) {
		Desk desk = new Desk(html);
		JScrollPane scroll = new JScrollPane(desk);
		scroll.setBorder(null);
		scroll.getVerticalScrollBar().setUnitIncrement(18);
		scroll.getHorizontalScrollBar().setUnitIncrement(18);
		JCheckBox wrap = new JCheckBox(I18n.t("office.wrap"), wrapDocuments);
		wrap.addActionListener(e -> {
			wrapDocuments = wrap.isSelected();
			desk.setWrap(wrapDocuments);
		});
		JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 5));
		bar.add(wrap);
		JPanel panel = new JPanel(new BorderLayout());
		panel.add(bar, BorderLayout.NORTH);
		panel.add(withNote(scroll, I18n.t("office.read_only")), BorderLayout.CENTER);
		return panel;
	}

	/** Remembered while the application runs */
	static boolean wrapDocuments = true;

	/** The colors follow the look and feel, also when it changes with the document open: a page as dark as the window has light text */
	static final class Desk extends JPanel implements Scrollable {
		private static final long serialVersionUID = 1L;
		static final int GAP = 18;
		static final int MAX_PAGE_WIDTH = 920;

		final JEditorPane page;
		private final String html;
		private boolean wrap;

		Desk(String html) {
			super(null);
			this.html = html;
			page = new JEditorPane();
			page.putClientProperty(DarkColorAdapter.EXCLUDE_PROPERTY, Boolean.TRUE); // its colors are already the right ones
			putClientProperty(DarkColorAdapter.EXCLUDE_PROPERTY, Boolean.TRUE);
			page.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.FALSE);
			page.setEditable(false);
			applyColors();
			add(page);
			wrap = wrapDocuments;
		}

		@Override
		public void updateUI() {
			super.updateUI();
			if (page != null) {
				SwingUtilities.invokeLater(this::applyColors); // after the page too has the new look and feel
			}
		}

		private void applyColors() {
			boolean dark = ToolStyle.isDark();
			Color content = UIManager.getColor("TextField.background");
			Color paper = !dark ? Color.WHITE : content != null && ToolStyle.luminance(content) < 0.2 ? content : new Color(30, 31, 34);
			Color ink = dark ? new Color(223, 225, 229) : new Color(35, 39, 46);
			Color title = dark ? new Color(134, 182, 245) : new Color(31, 78, 121);
			setBackground(dark ? blend(paper, Color.WHITE, 0.09f) : new Color(222, 225, 230));
			HTMLEditorKit kit = new HTMLEditorKit();
			StyleSheet css = new StyleSheet();
			css.addStyleSheet(kit.getStyleSheet());
			css.addRule("body { font-family: Segoe UI; font-size: 12pt; color: " + hex(ink) + "; }");
			css.addRule("p { margin-top: 3px; margin-bottom: 7px; }");
			css.addRule("h1 { font-size: 20pt; color: " + hex(title) + "; }");
			css.addRule("h2 { font-size: 16pt; color: " + hex(title) + "; }");
			css.addRule("h3 { font-size: 14pt; color: " + hex(title) + "; }");
			css.addRule("td { padding: 4px; }");
			HTMLEditorKit styled = new HTMLEditorKit() {
				private static final long serialVersionUID = 1L;

				@Override
				public StyleSheet getStyleSheet() {
					return css;
				}
			};
			page.setEditorKit(styled);
			page.setText(html);
			page.setCaretPosition(0);
			page.setBackground(paper);
			page.setForeground(ink); // also the borders of the tables
			page.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(ToolStyle.withAlpha(ink, 40)),
					BorderFactory.createEmptyBorder(30, 46, 40, 46)));
		}

		private static String hex(Color color) {
			return String.format("#%06x", color.getRGB() & 0xFFFFFF);
		}

		void setWrap(boolean value) {
			wrap = value;
			revalidate();
			repaint();
		}

		private int viewportWidth() {
			return getParent() instanceof JViewport ? getParent().getWidth() : MAX_PAGE_WIDTH + 2 * GAP;
		}

		private Dimension pageSize() {
			int room = Math.min(MAX_PAGE_WIDTH, Math.max(240, viewportWidth() - 2 * GAP));
			if (!wrap) {
				page.setSize(Short.MAX_VALUE, Short.MAX_VALUE);
				Dimension free = page.getPreferredSize();
				return new Dimension(Math.max(room, free.width), free.height);
			}
			page.setSize(room, Short.MAX_VALUE);
			return new Dimension(room, page.getPreferredSize().height);
		}

		@Override
		public void doLayout() {
			Dimension size = pageSize();
			page.setBounds(Math.max(GAP, (getWidth() - size.width) / 2), GAP, size.width, size.height);
		}

		@Override
		public Dimension getPreferredSize() {
			Dimension size = pageSize();
			return new Dimension(size.width + 2 * GAP, size.height + 2 * GAP);
		}

		@Override
		public Dimension getPreferredScrollableViewportSize() {
			return new Dimension(MAX_PAGE_WIDTH + 2 * GAP, 640);
		}

		@Override
		public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
			return 18;
		}

		@Override
		public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
			return orientation == SwingConstants.VERTICAL ? visible.height : visible.width;
		}

		@Override
		public boolean getScrollableTracksViewportWidth() {
			return wrap || getPreferredSize().width <= viewportWidth();
		}

		@Override
		public boolean getScrollableTracksViewportHeight() {
			return getParent() instanceof JViewport && getPreferredSize().height < getParent().getHeight();
		}
	}

	private static JComponent withNote(JComponent main, String note) {
		JPanel panel = new JPanel(new BorderLayout());
		panel.add(main, BorderLayout.CENTER);
		JLabel label = new JLabel(note) {
			private static final long serialVersionUID = 1L;

			@Override
			public void updateUI() {
				super.updateUI();
				setForeground(ToolStyle.muted());
			}
		};
		label.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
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
		JTable grid = new JTable(model) {
			private static final long serialVersionUID = 1L;

			@Override
			public void updateUI() {
				super.updateUI();
				setGridColor(blend(getBackground(), getForeground(), 0.18f));
				setRowHeight(Math.max(getRowHeight(), getFontMetrics(getFont()).getHeight() + 6));
			}

			@Override
			public Component prepareRenderer(TableCellRenderer renderer, int row, int column) {
				Component cell = super.prepareRenderer(renderer, row, column);
				if (isCellSelected(row, column)) {
					cell.setForeground(getSelectionForeground());
				} else {
					cell.setForeground(getForeground());
					Color base = getBackground();
					cell.setBackground(row % 2 == 0 ? base : blend(base, getForeground(), 0.05f));
				}
				return cell;
			}
		};
		I18n.userContent(grid);
		// a cell is a text also when it starts with <html>: as a page it could download images
		((JComponent) grid.getDefaultRenderer(Object.class)).putClientProperty("html.disable", Boolean.TRUE);
		((JComponent) grid.getDefaultRenderer(Object.class)).putClientProperty(DarkColorAdapter.EXCLUDE_PROPERTY, Boolean.TRUE);
		grid.setShowGrid(true);
		grid.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
		grid.setCellSelectionEnabled(true);
		grid.getTableHeader().setReorderingAllowed(false);
		for (int i = 0; i < grid.getColumnCount(); i++) {
			grid.getColumnModel().getColumn(i).setPreferredWidth(120);
		}
		return grid;
	}

	static Color blend(Color a, Color b, float amount) {
		return new Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * amount), Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * amount),
				Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * amount));
	}

	/** The table in a scroll pane, with the row numbers of a spreadsheet on the left */
	private static JScrollPane numbered(JTable grid) {
		JScrollPane scroll = new JScrollPane(grid);
		JComponent numbers = new JComponent() {
			private static final long serialVersionUID = 1L;

			@Override
			public Dimension getPreferredSize() {
				int digits = String.valueOf(Math.max(1, grid.getRowCount())).length();
				return new Dimension(18 + digits * grid.getFontMetrics(grid.getFont()).charWidth('0'), grid.getPreferredSize().height);
			}

			@Override
			protected void paintComponent(Graphics g) {
				Rectangle clip = g.getClipBounds();
				int height = grid.getRowHeight();
				FontMetrics fm = g.getFontMetrics(grid.getFont());
				g.setFont(grid.getFont());
				g.setColor(blend(grid.getBackground(), grid.getForeground(), 0.7f));
				for (int row = Math.max(0, clip.y / height); row < grid.getRowCount() && row * height < clip.y + clip.height; row++) {
					String label = String.valueOf(row + 1);
					g.drawString(label, getWidth() - 9 - fm.stringWidth(label), row * height + (height + fm.getAscent() - fm.getDescent()) / 2);
				}
			}
		};
		grid.getModel().addTableModelListener(e -> {
			numbers.revalidate();
			numbers.repaint();
		});
		scroll.setRowHeaderView(numbers);
		return scroll;
	}

	private JComponent workbook(List<OfficeReader.Sheet> sheets) {
		JTabbedPane tabs = I18n.userContent(new JTabbedPane(JTabbedPane.BOTTOM, JTabbedPane.SCROLL_TAB_LAYOUT));
		boolean truncated = false;
		for (OfficeReader.Sheet sheet : sheets) {
			truncated |= sheet.truncated;
			int width = 1;
			for (List<String> row : sheet.rows) {
				width = Math.max(width, row.size());
			}
			final int columns = width;
			tabs.addTab(sheet.name == null ? "" : sheet.name.replace('<', '\u2039'), numbered(grid(new AbstractTableModel() {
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
		JScrollPane scroll = numbered(table);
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
