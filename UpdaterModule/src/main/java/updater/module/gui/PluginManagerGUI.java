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
package updater.module.gui;

import various.common.light.i18n.I18n;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Image;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeoutException;

import javax.swing.JButton;
import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

import org.apache.commons.io.FilenameUtils;

import net.miginfocom.swing.MigLayout;
import updater.module.plugins.PluginDTO;
import updater.module.plugins.PluginManager;
import various.common.light.gui.GuiUtils;
import various.common.light.gui.dialogs.msg.JOptionHelper;
import various.common.light.utility.log.SafeLogger;
import various.common.light.utility.string.StringWorker;

public class PluginManagerGUI extends JFrame implements IPluginManagerGui {
	private static final long serialVersionUID = 8830965172863577977L;

	private static SafeLogger logger = new SafeLogger(PluginManagerGUI.class);

	public static JOptionHelper dialogHelper = new JOptionHelper(null);

	private PluginManagerGUI thisPanel;
	private PluginManager pluginManager;

	private JTable table;
	TableRowSorter<DefaultTableModel> sorter;
	private JLabel lblTitleHeaderMessage;
	private JLabel lblSummary;

	public static final String BUTTON_INSTALL = "Install";
	public static final String BUTTON_UNINSTALL = "Uninstall";
	public static final String BUTTON_UPDATE_UNINSTALL = "Uninstall/Update";

	// String name <-> string description <-> boolean already installed <-> checkBox select <-> jbutton uninstall (if installed)
	private static final String[] columnNames = {"Plugin name", "Description", "Status", "Plugin Action", "Last Version", "\u2713"};
	/** Model column of the checkbox (shown first). */
	static final int SELECT_COLUMN = 5;

	/** The value of a cell by model column, whatever the order or the sorting of the view. */
	static Object cell(JTable table, int viewRow, int modelColumn) {
		return table.getModel().getValueAt(table.convertRowIndexToModel(viewRow), modelColumn);
	}

	public static boolean active = false;

	public JFrame parentFrame;

	public volatile boolean isInstalling = false;
	/** Closed by the user, and a list on its way from the server; UI thread */
	private boolean closed = false;
	private boolean refreshing = false;
	/** The last one opened: the refresh opens another */
	private static volatile PluginManagerGUI current;

	public Runnable refreshDependencyAction;
	public Runnable afterExitAction;

	private JTableButtonRenderer renderer;
	private ButtonEditor btnEditor;
	private JPanel panel;
	private JTextField textFieldSearch;
	private JLabel lblFilter;
	private JButton btnRefreshFromRemote;
	private JLabel lblPlan;
	private JButton btnApply;
	private JButton btnSelectUpdates;

	// constructor
	/**
	 * If pluaginManager is null, a new one will be created
	 * If parent is null, a new one will be created
	 * @param parent
	 * @param pluginManager
	 */
	public PluginManagerGUI(JFrame parent, PluginManager pluginManager, Runnable refreshDependencyCheck){
		afterExitAction = ()->{};
		init(parent, pluginManager, refreshDependencyCheck);
	}

	public void reset() {
		renderer = new JTableButtonRenderer(thisPanel);
		btnEditor = new ButtonEditor(thisPanel);

		if(table != null) {
			table.setDefaultRenderer(JButton.class, renderer);
		}
	}

	public void init(JFrame parent, PluginManager pluginManager, Runnable refreshDependencyCheck) {

		thisPanel = this;

		reset();

		synchronized (dialogHelper) {
			if(dialogHelper == null)
				dialogHelper = new JOptionHelper(parent);
			else
				dialogHelper.setParentComponent(parent);
		}

		active = true;
		current = this;
		parentFrame = parent != null ? parent : new JFrame();
		setLocationRelativeTo(parentFrame);

		thisPanel.setTitle(I18n.t("plug.plugin_manager_module"));

		this.refreshDependencyAction = refreshDependencyCheck;

		this.pluginManager = (pluginManager != null) ? pluginManager : new PluginManager();

		this.setAlwaysOnTop(true);
		getContentPane().setLayout(new MigLayout("insets 0, fill", "[grow]", "[][][grow][]"));

		// header: icon, title, subtitle and the counters
		JPanel header = new JPanel(new MigLayout("insets 18 24 8 24, fillx", "[]14[grow][]", "[]0[]"));
		header.add(new JLabel(PluginIcons.of(PluginIcons.Kind.PUZZLE, 36, new Color(0x4FA3FF))), "cell 0 0 1 2");
		JLabel lblTitle = new JLabel(I18n.t("plug.plugin_manager"));
		lblTitle.setFont(lblTitle.getFont().deriveFont(Font.BOLD, 22f));
		header.add(lblTitle, "cell 1 0");
		lblTitleHeaderMessage = new JLabel(I18n.t("plug.choose_and_install_your_preferred_add"));
		lblTitleHeaderMessage.setForeground(UIManager.getColor("Label.disabledForeground"));
		header.add(lblTitleHeaderMessage, "cell 1 1");
		lblSummary = new JLabel(" ");
		lblSummary.setToolTipText(I18n.t("plug.available_plugins_installed_ones_and_updates"));
		lblSummary.setForeground(UIManager.getColor("Label.disabledForeground"));
		header.add(lblSummary, "cell 2 0 1 2,aligny center");
		getContentPane().add(header, "cell 0 0,growx");

		// filter and refresh
		panel = new JPanel(new MigLayout("insets 4 24 12 24, fillx", "[]8[grow]12[]", "[]"));
		lblFilter = new JLabel(PluginIcons.of(PluginIcons.Kind.SEARCH, 18));
		lblFilter.setForeground(UIManager.getColor("Label.disabledForeground"));
		panel.add(lblFilter, "cell 0 0");

		String previousFilter = textFieldSearch != null ? textFieldSearch.getText() : "";
		textFieldSearch = new JTextField();
		textFieldSearch.setText(previousFilter);
		textFieldSearch.putClientProperty("JTextField.placeholderText", I18n.t("updater.filter_plugins_by_name_description_or"));
		textFieldSearch.setToolTipText(I18n.t("plug.type_to_filter_the_list_the"));
		panel.add(textFieldSearch, "cell 1 0,growx,hmin 36");

		btnRefreshFromRemote = new JButton(I18n.t("plug.refresh_from_remote"), PluginIcons.of(PluginIcons.Kind.REFRESH, 16));
		btnRefreshFromRemote.setToolTipText(I18n.t("plug.download_the_list_of_the_available"));
		btnRefreshFromRemote.setCursor(GuiUtils.CURSOR_HAND);
		panel.add(btnRefreshFromRemote, "cell 2 0,hmin 36");
		getContentPane().add(panel, "cell 0 1,growx");

		table = new JTable();
		table.setAutoCreateRowSorter(true);

		JScrollPane tableContainer = new JScrollPane(table);
		tableContainer.setBorder(BorderFactory.createLineBorder(UIManager.getColor("Component.borderColor") != null ? UIManager.getColor("Component.borderColor") : Color.GRAY));
		JPanel body = new JPanel(new java.awt.BorderLayout());
		body.setBorder(BorderFactory.createEmptyBorder(0, 24, 20, 24));
		body.add(tableContainer, java.awt.BorderLayout.CENTER);
		table.setCellSelectionEnabled(false);
		table.setFillsViewportHeight(true);
		table.setShowHorizontalLines(true);
		table.setShowVerticalLines(false);
		table.setRowHeight(50);
		getContentPane().add(body, "cell 0 2,grow");

		// several plugins at once: tick them, then apply (install / update / remove, each on its own)
		JPanel batch = new JPanel(new MigLayout("insets 0 24 16 24, fillx", "[grow][][]", "[]"));
		lblPlan = new JLabel(" ");
		lblPlan.setForeground(UIManager.getColor("Label.disabledForeground"));
		btnSelectUpdates = new JButton(I18n.t("plug.select_updates"));
		btnSelectUpdates.setCursor(GuiUtils.CURSOR_HAND);
		btnApply = new JButton(I18n.fmt("plug.apply_selected", 0));
		btnApply.setCursor(GuiUtils.CURSOR_HAND);
		batch.add(lblPlan, "growx");
		batch.add(btnSelectUpdates, "hmin 34");
		batch.add(btnApply, "hmin 34");
		getContentPane().add(batch, "cell 0 3,growx");
		btnSelectUpdates.addActionListener(e -> selectUpdates());
		btnApply.addActionListener(e -> applySelected());

		addHandlers();

		try {
			refreshTableOnly(false);
		} catch (Throwable e) {
			e.printStackTrace();
		}

		table.setEnabled(true);

		setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE); // the window listener decides
		SwingUtilities.invokeLater(()->{
			GuiUtils.centerComponent(this, 1400, 750);
		});

		setInstalling(false);
	}

	@Override
	public void refreshGuiLibsAfterChange() {
		GuiUtils.launchThreadSafeSwing(refreshDependencyAction);
	}

	private void addHandlers() {

		// Esc closes the window, like the X of the title bar
		getRootPane().getInputMap(javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW).put(javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0), "close-plugin-manager");
		getRootPane().getActionMap().put("close-plugin-manager", new javax.swing.AbstractAction() {
			private static final long serialVersionUID = 1L;
			@Override
			public void actionPerformed(java.awt.event.ActionEvent e) {
				dispatchEvent(new java.awt.event.WindowEvent(thisPanel, java.awt.event.WindowEvent.WINDOW_CLOSING));
			}
		});

		// closing while something is being installed needs a confirmation; otherwise the exit action runs and the window goes
		addWindowListener(new java.awt.event.WindowAdapter() {
			@Override
			public void windowClosing(java.awt.event.WindowEvent windowEvent) {
				if (isInstalling && !askIfSureToClose()) {
					return;
				}
				logger.debug("Closing Frame: " + getClass().getName());
				active = false;
				closed = true;
				afterExitAction.run();
				dispose();
			}
		});

		table.addMouseMotionListener(new MouseAdapter() {
			@Override
			public void mouseMoved(MouseEvent e) {
				if(isInstalling) {
					table.setEnabled(false);
					btnRefreshFromRemote.setEnabled(false);
				} else {
					table.setEnabled(true);
					btnRefreshFromRemote.setEnabled(!refreshing);
				}
			}
		});

		textFieldSearch.getDocument().addDocumentListener(new DocumentListener() {
			private void filter() {
				try {
					applyFilter();
				} catch (Throwable e1) {
					logger.error("Cannot filter and refresh table!", e1);
				}
			}

			@Override
			public void removeUpdate(DocumentEvent e) {
				filter();
			}

			@Override
			public void insertUpdate(DocumentEvent e) {
				filter();
			}

			@Override
			public void changedUpdate(DocumentEvent e) {
				filter();
			}
		});

		btnRefreshFromRemote.addActionListener((e)->{
			refreshing = true;
			btnRefreshFromRemote.setEnabled(false);
			new Thread(() -> { // a slow server must not block the application
				try {
					restart();
				} catch (Throwable e1) {
					logger.error("Cannot refresh table after user click on button refresh", e1);
					SwingUtilities.invokeLater(() -> {
						if (!closed) {
							dialogHelper.error(I18n.t("msg.server_unreachable"), I18n.t("common.an_error_occurred"));
						}
					});
				}
				SwingUtilities.invokeLater(() -> {
					refreshing = false;
					btnRefreshFromRemote.setEnabled(!isInstalling);
				});
			}, "plugin-refresh").start();
		});

		btnRefreshFromRemote.addMouseMotionListener(new MouseAdapter() {
			@Override
			public void mouseMoved(MouseEvent e) {
				btnRefreshFromRemote.setEnabled(!isInstalling && !refreshing);
			}
		});
	}

	@Override
	public void restart() throws TimeoutException, Throwable {
		if (!isInstalling) {
			pluginManager.discoverLatestPlugins(); // first: with the server unreachable this window stays
			SwingUtilities.invokeLater(this::reopen);
		}
	}

	private void reopen() {
		if (closed || isInstalling) {
			return; // the user closed it, or started an installation, while the server was answering
		}
		closed = true;
		final Image icon = this.getIconImage();
		final Runnable afterActionBackup = afterExitAction;
		afterExitAction = () -> {};
		dispose();
		GuiUtils.launchThreadSafeSwing(() -> {
			PluginManagerGUI gui = new PluginManagerGUI(parentFrame, pluginManager, refreshDependencyAction);
			gui.setIconImage(icon);
			gui.setVisible(true);
			gui.toFront();
			gui.setAfterExitAction(afterActionBackup);
		});
	}

	/** The window in use, null before the first one */
	public static PluginManagerGUI current() {
		return current;
	}

	private String getRegexFromFilter() {
		String expr = StringWorker.trimToEmpty(textFieldSearch.getText());
		return "(?i)" + expr;
	}

	private void applyModel() {

	    PluginTableModel model = new PluginTableModel(null, columnNames);
		table.setModel(model);
		sorter = new TableRowSorter<DefaultTableModel>((DefaultTableModel)table.getModel());
		table.setRowSorter(sorter);

	}

	private void applyFilter() {
		RowFilter<DefaultTableModel, Object> rf = null;
		try {
			rf = RowFilter.regexFilter(getRegexFromFilter(), 0, 1, 2);
		} catch (java.util.regex.PatternSyntaxException e) {
			return;
		}
		sorter.setRowFilter(rf);
	}

	public class PluginTableModel extends DefaultTableModel {
		private static final long serialVersionUID = 2183863172814214653L;


		public PluginTableModel(Object[][] data, Object[] columnNames) {
			super(data, columnNames);
		}


		@Override
		public boolean isCellEditable(int row, int column) {
			return column == 3 || column == 1 || column == SELECT_COLUMN;
		}

		@Override
		public Class<?> getColumnClass(int column) {
			return column == SELECT_COLUMN ? Boolean.class : Object.class;
		}
	}

	private void setTableModel() {

		applyModel();

		table.setCellSelectionEnabled(false);
		table.setFillsViewportHeight(true);
		table.setShowHorizontalLines(true);
		table.setShowVerticalLines(false);
		table.setShowHorizontalLines(true);
		table.setIntercellSpacing(new Dimension(0, 1));
		table.setRowHeight(50);

		table.getTableHeader().setDefaultRenderer(new HeaderRenderer(table));
		table.getTableHeader().setVisible(true);
		table.getTableHeader().setResizingAllowed(true);
		table.getTableHeader().setReorderingAllowed(false);
		table.setRowSelectionAllowed(true);
		table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

		table.getColumn(columnNames[0]).setCellRenderer(new PluginNameCellRenderer());
		table.getColumn(columnNames[1]).setCellRenderer(new NormalStringCellRenderer());
		table.getColumn(columnNames[2]).setCellRenderer(new StatusCellRenderer());

		table.getColumn(columnNames[3]).setCellRenderer(renderer);
		table.getColumn(columnNames[3]).setCellEditor(btnEditor);

		table.getColumn(columnNames[4]).setCellRenderer(new WarningsCellRenderer());

		table.getColumnModel().getColumn(0).setPreferredWidth(220);
		table.getColumnModel().getColumn(0).setMinWidth(160);
		table.getColumnModel().getColumn(1).setPreferredWidth(430);
		table.getColumnModel().getColumn(2).setPreferredWidth(230);
		int actionWidth = Math.max(190, new JButton(I18n.t("ui.update_uninstall")).getPreferredSize().width + 8); // whole in every language
		table.getColumnModel().getColumn(3).setPreferredWidth(actionWidth);
		table.getColumnModel().getColumn(3).setMinWidth(actionWidth);
		table.getColumnModel().getColumn(4).setPreferredWidth(90);
		table.getColumnModel().getColumn(4).setMinWidth(70);
		table.getColumnModel().getColumn(SELECT_COLUMN).setPreferredWidth(46);
		table.getColumnModel().getColumn(SELECT_COLUMN).setMaxWidth(60);
		table.getColumnModel().getColumn(SELECT_COLUMN).setMinWidth(40);
		table.getColumnModel().moveColumn(SELECT_COLUMN, 0); // first on screen; the model order stays the same
	}

	/** Plugin name with a colored initial tile */
	public class PluginNameCellRenderer extends DefaultTableCellRenderer {
		private static final long serialVersionUID = 4301223018873501241L;

		@Override
		public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
			JLabel label = (JLabel) super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
			String name = value == null ? "" : value.toString();
			label.setIcon(PluginIcons.avatar(name, 30));
			label.setIconTextGap(12);
			label.setFont(label.getFont().deriveFont(Font.BOLD));
			label.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 4));
			return label;
		}
	}

	/** Installed / update available / not installed, with a colored icon */
	public class StatusCellRenderer extends DefaultTableCellRenderer {
		private static final long serialVersionUID = 7213340989164021017L;

		@Override
		public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
			JLabel label = (JLabel) super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
			PluginDTO plugin = getPluginDTO((String) cell(table, row, 0));
			String muted = "#8b949e";
			if (plugin == null || !plugin.installationCompleted) {
				label.setIcon(PluginIcons.of(PluginIcons.Kind.INFO, 18, PluginActionStyle.MUTED));
				label.setText(I18n.t("plug.not_installed_font_color") + muted + I18n.t("plug.available_to_install"));
				label.setToolTipText(I18n.t("plug.not_installed_yet"));
			} else if (plugin.isUpToDate()) {
				label.setIcon(PluginIcons.of(PluginIcons.Kind.CHECK, 18, PluginActionStyle.GREEN));
				label.setText(I18n.t("plug.installed_font_color") + muted + I18n.t("plug.version") + plugin.getInstalledVersion() + "</font></html>");
				label.setToolTipText(I18n.t("plug.installed_and_up_to_date"));
			} else {
				label.setIcon(PluginIcons.of(PluginIcons.Kind.UPDATE, 18, PluginActionStyle.ORANGE));
				label.setText(I18n.t("plug.update_available_font_color") + muted + ">" + plugin.getInstalledVersion() + " \u2192 " + plugin.getLastVersion() + "</font></html>");
				label.setToolTipText(I18n.t("plug.installed_version") + plugin.getInstalledVersion() + I18n.t("plug.latest_version") + plugin.getLastVersion());
			}
			label.setIconTextGap(10);
			label.setHorizontalAlignment(JLabel.LEFT);
			label.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 4));
			return label;
		}
	}

	public class WarningsCellRenderer extends DefaultTableCellRenderer {
		private static final long serialVersionUID = -6124028505039452207L;

		@Override
		public Component getTableCellRendererComponent(
	                        JTable table, Object value,
	                        boolean isSelected, boolean hasFocus,
	                        int row, int column) {

	    	String pluginName = (String) cell(table, row, 0);
			PluginDTO plugin = getPluginDTO(pluginName);
	        JLabel labelItem = (JLabel)super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
	        String warningHtml = plugin == null || plugin.getWarnings().isEmpty()
	        		? null
	        		: GuiUtils.encapsulateInHtml(I18n.t("plug.warnings_found") + GuiUtils.getAsHtmlList(plugin.getWarnings())); // Could be value.toString()

	        labelItem.setOpaque(false);
	        if(warningHtml != null) {
	        	labelItem.setToolTipText(warningHtml);
	        	labelItem.setFont(labelItem.getFont().deriveFont(Font.BOLD));
				labelItem.setIcon(PluginIcons.of(PluginIcons.Kind.WARNING, 16, PluginActionStyle.ORANGE));
	        } else {
	        	labelItem.setToolTipText(null);
	        	labelItem.setFont(labelItem.getFont().deriveFont(Font.PLAIN));
				labelItem.setIcon(null);
	        }
	        labelItem.setHorizontalAlignment(JLabel.CENTER);
	        return labelItem;
	    }
	}

	public class NormalStringCellRenderer extends DefaultTableCellRenderer {
		private static final long serialVersionUID = 1453358225111362742L;

		@Override
		public Component getTableCellRendererComponent(
				JTable table, Object value,
				boolean isSelected, boolean hasFocus,
				int row, int column) {

			String description = (String) cell(table, row, 1);
			JLabel labelItem = (JLabel)super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
			labelItem.setToolTipText(description);
			return labelItem;
		}
	}

	@Override
	public void refreshTable(boolean useCache) throws Throwable {

		logger.debug("Refreshing table...");

		if(isInstalling) {
			return;
		}

		init(parentFrame, pluginManager, refreshDependencyAction);

		logger.debug("Table refreshed!");
	}

	public void refreshTableOnly(boolean useCache) throws Throwable {

		logger.debug("Refreshing table...");

		if(isInstalling) {
			return;
		}

		// first clear the table
		table.removeAll();
		setTableModel();

		ArrayList<PluginDTO> pluginList = (useCache) ?  pluginManager.retrieveAllFromCache() : pluginManager.discoverLatestPlugins();
		Collections.sort(pluginList);

		DefaultTableModel model = (DefaultTableModel) table.getModel();
		int installedCount = 0;
		int toUpdateCount = 0;
		for(PluginDTO current : pluginList) {
			String noExtensionName = FilenameUtils.removeExtension(current.getName());
			String description = current.getDescription();
			boolean installed = current.isInstallationCompleted();
			if (installed) {
				installedCount++;
				if (!current.isUpToDate()) {
					toUpdateCount++;
				}
			}
			String alreadyInstalledStr = I18n.t("plug.already_installed") + current.getInstalledVersion() + ")";
			String notUpToDateStr = I18n.t("plug.installed_to_update_installed_version") + current.getInstalledVersion() + ")";
			alreadyInstalledStr = current.isUpToDate() ? alreadyInstalledStr : notUpToDateStr;
			String installedText = (installed) ? alreadyInstalledStr : I18n.t("plug.not_yet_installed");

			JButton installOrRemoveBtn = new JButton(ButtonEditor.getButtonString(current, false));

			installOrRemoveBtn.setEnabled(true);
			model.addRow(new Object[]{noExtensionName, description, installedText, installOrRemoveBtn, current.getLastVersion(), Boolean.FALSE});
		}
		model.addTableModelListener(e -> updatePlan());
		updatePlan();

		lblSummary.setText(pluginList.size() + I18n.t("plug.plugins") + installedCount + I18n.t("plug.installed") + toUpdateCount + I18n.t("plug.to_update"));
		table.revalidate();
		table.repaint();
		table.setEnabled(true);
		logger.debug("Table refreshed!");
	}

	/** The ticked plugins, in the order of the model. */
	private List<PluginDTO> selectedPlugins() {
		List<PluginDTO> selected = new ArrayList<PluginDTO>();
		DefaultTableModel model = (DefaultTableModel) table.getModel();
		for (int r = 0; r < model.getRowCount(); r++) {
			if (Boolean.TRUE.equals(model.getValueAt(r, SELECT_COLUMN))) {
				PluginDTO plugin = getPluginDTO((String) model.getValueAt(r, 0));
				if (plugin != null) {
					selected.add(plugin);
				}
			}
		}
		return selected;
	}

	private void updatePlan() {
		if (lblPlan == null) {
			return;
		}
		int[] count = new int[PluginBatch.Op.values().length];
		List<PluginDTO> selected = selectedPlugins();
		for (PluginDTO p : selected) {
			count[PluginBatch.opFor(p).ordinal()]++;
		}
		lblPlan.setText(selected.isEmpty() ? I18n.t("plug.plan_empty")
				: I18n.fmt("plug.plan", count[PluginBatch.Op.INSTALL.ordinal()], count[PluginBatch.Op.UPDATE.ordinal()], count[PluginBatch.Op.REMOVE.ordinal()]));
		btnApply.setText(I18n.fmt("plug.apply_selected", selected.size()));
		btnApply.setEnabled(!selected.isEmpty() && !isInstalling);
	}

	/** Ticks every installed plugin that has a newer version (and nothing else). */
	private void selectUpdates() {
		DefaultTableModel model = (DefaultTableModel) table.getModel();
		for (int r = 0; r < model.getRowCount(); r++) {
			PluginDTO plugin = getPluginDTO((String) model.getValueAt(r, 0));
			model.setValueAt(plugin != null && plugin.installationCompleted && !plugin.isUpToDate(), r, SELECT_COLUMN);
		}
	}

	private void applySelected() {
		final List<PluginDTO> selected = selectedPlugins();
		if (selected.isEmpty() || isInstalling) {
			return;
		}
		StringBuilder question = new StringBuilder("<html><body width='420'>" + I18n.t("plug.batch_confirm") + "<ul>");
		for (PluginDTO p : selected) {
			question.append("<li>").append(PluginBatch.opName(PluginBatch.opFor(p))).append(" ").append(PluginManager.displayName(p)).append("</li>");
		}
		question.append("</ul></body></html>");
		if (!dialogHelper.yesOrNo(question.toString(), I18n.t("plug.batch_title"))) {
			return; // cancelled by user
		}
		setInstalling(true);
		btnApply.setEnabled(false);
		GuiUtils.launchThreadSafeSwing(() -> {
			List<PluginBatch.Result> results;
			try {
				results = PluginBatch.run(pluginManager, selected);
			} finally {
				setInstalling(false);
			}
			String report = PluginBatch.report(results);
			if (PluginBatch.allDone(results)) {
				dialogHelper.info(report, I18n.t("plug.batch_title"));
			} else {
				dialogHelper.warn(report, I18n.t("plug.batch_title"));
			}
			try {
				restart();
			} catch (Throwable e) {
				logger.error("Cannot refresh the plugin manager after the batch", e);
			}
		});
	}

	private boolean askIfSureToClose() {
		String msg = I18n.t("plug.are_you_sure_to_close_plugin");
		return Boolean.TRUE.equals(dialogHelper.showYNOrNullDialogWarn(msg, I18n.t("plug.exit_plugin_manager")));
	}

	@Override
	public PluginDTO getPluginDTO(String nameWithoutExtension) {
		PluginDTO dto = pluginManager.retrieveFromCacheByNameNoExtension(nameWithoutExtension);

		if(dto == null)
			pluginManager.refreshCache(nameWithoutExtension);

		return pluginManager.retrieveFromCacheByNameNoExtension(nameWithoutExtension);
	}

	@Override
	public void setInstalling(boolean installing) {
		isInstalling = installing;
	}

	@Override
	public JFrame getParentFrame() {
		return parentFrame;
	}

	@Override
	public JFrame getFrame() {
		return thisPanel;
	}

	@Override
	public PluginManager getPluginManager() {
		return pluginManager != null ? pluginManager : new PluginManager();
	}

	@Override
	public boolean isInstalling() {
		return isInstalling;
	}

	@Override
	public JTable getTable() {
		return table;
	}

	public void setAfterExitAction(Runnable afterExitAction) {
		this.afterExitAction = afterExitAction;
	}

}
