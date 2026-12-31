/**
 *
 * =========================================================================================
 *  Copyright (C) 2019-2020
 *
 *  AM-Design-Development - (Alessio Moraschini)
 * =========================================================================================
 *
 * Ultimate Calculator - Copyright (c) 2016 Minhas Kamal (original project)
 * Modifications Copyright (C) 2019-2026 AM-Design-Development - (Alessio Moraschini)
 *
 * Licensed under the MIT License: see the file license/LICENSE.txt of this module.
 */
package com.minhasKamal.ultimateCalculator.calculators.compoundInterest;

import static com.minhasKamal.ultimateCalculator.utils.CalculatorText.tr;
import static com.minhasKamal.ultimateCalculator.utils.CalculatorText.trAll;
import static com.minhasKamal.ultimateCalculator.calculators.compoundInterest.CompoundInterestLevel.ADVANCED;
import static com.minhasKamal.ultimateCalculator.calculators.compoundInterest.CompoundInterestLevel.BASIC;
import static com.minhasKamal.ultimateCalculator.calculators.compoundInterest.CompoundInterestLevel.MEDIUM;
import static com.minhasKamal.ultimateCalculator.calculators.compoundInterest.CompoundInterestLevel.NERD;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.ScrollPaneConstants;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import com.minhasKamal.ultimateCalculator.calculators.compoundInterest.CompoundInterestResult.YearPoint;

/**
 * Compound interest with four levels. Each level keeps the settings of the previous one and adds its own; a hidden
 * setting uses its neutral value, so the result always shows exactly what the level displays.
 */
class CompoundInterestPanel extends JPanel {

	/** A setting, and the first level that shows it */
	private enum Setting {
		CAPITAL(BASIC), RATE(BASIC), YEARS(BASIC), CONTRIBUTION(MEDIUM), COMPOUNDING(MEDIUM), CONTINUOUS(NERD),
		TIMING(ADVANCED), FEE(ADVANCED), INFLATION(ADVANCED), TAX(ADVANCED);

		final CompoundInterestLevel from;

		Setting(CompoundInterestLevel from) {
			this.from = from;
		}
	}

	/** A result line, and the first level that shows it */
	private enum Metric {
		FINAL(BASIC, "Final balance"), INVESTED(BASIC, "Total invested"), INTEREST(BASIC, "Interest earned"),
		TAX(ADVANCED, "Tax on gains"), NET(ADVANCED, "Balance after tax"), REAL_NET(ADVANCED, "Real value after tax"),
		FEES(ADVANCED, "Fees paid"), EFFECTIVE_RATE(NERD, "Effective annual rate"), REAL_RATE(NERD, "Real rate"),
		DOUBLING(NERD, "Doubling time"), INTEREST_SHARE(NERD, "Interest share");

		final CompoundInterestLevel from;
		final String label;

		Metric(CompoundInterestLevel from, String label) {
			this.from = from;
			this.label = label;
		}
	}

	/** A column of the schedule table, and the first level that shows it */
	private enum Column {
		YEAR(BASIC, "Year"), INVESTED(BASIC, "Invested"), INTEREST(MEDIUM, "Interest"),
		GROWTH(NERD, "Growth"), BALANCE(BASIC, "Balance"), REAL(ADVANCED, "Real balance"),
		FEES(ADVANCED, "Fees paid");

		final CompoundInterestLevel from;
		final String label;

		Column(CompoundInterestLevel from, String label) {
			this.from = from;
			this.label = label;
		}
	}

	/** Form line: its parts are shown together, at the level they start */
	private static final class Row {
		final CompoundInterestLevel from;
		final JComponent[] parts;

		Row(CompoundInterestLevel from, JComponent... parts) {
			this.from = from;
			this.parts = parts;
		}
	}

	private static final String[] CONTRIBUTION_FREQUENCIES = { "None", "Monthly", "Quarterly",
			"Half-yearly", "Yearly" };
	private static final int[] CONTRIBUTIONS_PER_YEAR = { 0, 12, 4, 2, 1 };
	private static final String[] COMPOUNDING_FREQUENCIES = { "Yearly", "Half-yearly", "Quarterly", "Monthly",
			"Daily" };
	private static final int[] COMPOUNDS_PER_YEAR = { 1, 2, 4, 12, 365 };
	private static final double[] RATE_OFFSETS = { -2, -1, 0, 1, 2 };
	private static final Color ERROR = new Color(0xdc3c3d);

	private CompoundInterestLevel level = BASIC;
	private final List<Row> rows = new ArrayList<Row>();
	private final Map<Metric, JLabel> metricValues = new EnumMap<Metric, JLabel>(Metric.class);
	private final Map<Metric, JPanel> metricCards = new EnumMap<Metric, JPanel>(Metric.class);
	private JPanel resultStrip;
	private JTable scheduleTable;
	private JTable sensitivityTable;

	private JTextField capital, rate, years, contribution, fee, inflation, tax;
	private JComboBox<String> contributionFrequency, compounding, timing;
	private JCheckBox continuous;
	private JLabel assumptions, message;
	private JTabbedPane tabs;
	private JComponent sensitivityTab;

	private final CompoundInterestChart chart = new CompoundInterestChart();
	private final DefaultTableModel scheduleModel = nonEditableModel();
	private final DefaultTableModel sensitivityModel = nonEditableModel();

	/***##Constructor##***/
	CompoundInterestPanel() {
		super(new BorderLayout());
		add(buildLevelBar(), BorderLayout.NORTH);
		add(buildBody(), BorderLayout.CENTER);
		setLevel(BASIC);
	}

	private JPanel buildLevelBar() {

		JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
		bar.add(new JLabel(tr("Level:")));
		ButtonGroup group = new ButtonGroup();
		for (CompoundInterestLevel item : CompoundInterestLevel.values()) {
			JToggleButton button = new JToggleButton(item.getLabel(), item == BASIC);
			group.add(button);
			bar.add(button);
			button.addActionListener(event -> setLevel(item));
		}
		return bar;
	}

	private JSplitPane buildBody() {
		JTable schedule = new JTable(scheduleModel);
		JTable sensitivity = new JTable(sensitivityModel);
		scheduleTable = schedule;
		sensitivityTable = sensitivity;
		for (JTable table : new JTable[] { schedule, sensitivity }) {
			table.setFillsViewportHeight(true);
			table.setDefaultRenderer(Object.class, rightAligned());
		}
		tabs = new JTabbedPane();
		tabs.addTab(tr("Schedule"), scrollWithHeader(schedule));
		sensitivityTab = scrollWithHeader(sensitivity);

		JScrollPane leftScroll = new JScrollPane(buildLeftColumn(), ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
				ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
		leftScroll.setBorder(BorderFactory.createEmptyBorder());
		leftScroll.getVerticalScrollBar().setUnitIncrement(12);

		resultStrip = new JPanel();
		resultStrip.setBorder(BorderFactory.createEmptyBorder(6, 8, 4, 8));
		JPanel top = new JPanel(new BorderLayout());
		top.add(resultStrip, BorderLayout.NORTH);
		top.add(chart, BorderLayout.CENTER);
		JSplitPane chartSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, top, tabs);
		chartSplit.setResizeWeight(0.62);
		chartSplit.setBorder(BorderFactory.createEmptyBorder());
		chartSplit.setDividerSize(6);

		JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftScroll, chartSplit);
		split.setResizeWeight(0);
		split.setDividerLocation(380);
		split.setDividerSize(6);
		split.setBorder(BorderFactory.createEmptyBorder());
		return split;
	}

	/** Scrolls a table with its column header shown (the header is only installed once the table has a peer) */
	private static JScrollPane scrollWithHeader(JTable table) {
		JScrollPane scroll = new JScrollPane(table);
		scroll.setColumnHeaderView(table.getTableHeader());
		scroll.setPreferredSize(new Dimension(420, 170));
		return scroll;
	}

	/** The sensitivity grid is a tab of its own, shown at Nerd only */
	private void updateSensitivityTab() {
		int index = tabs.indexOfComponent(sensitivityTab);
		if (level.includes(NERD) && index < 0) {
			tabs.addTab(tr("Sensitivity"), sensitivityTab);
		} else if (!level.includes(NERD) && index >= 0) {
			tabs.removeTabAt(index);
		}
	}

	private JPanel buildLeftColumn() {

		capital = numberField("10000");
		rate = numberField("5");
		years = numberField("10");
		contribution = numberField("0");
		fee = numberField("0");
		inflation = numberField("0");
		tax = numberField("0");
		contributionFrequency = combo(CONTRIBUTION_FREQUENCIES, 0);
		compounding = combo(COMPOUNDING_FREQUENCIES, 0);
		timing = combo(new String[] { "End of period", "Start of period" }, 0);
		continuous = new JCheckBox(tr("Continuous compounding"));
		continuous.addActionListener(event -> update());

		JPanel inputs = new JPanel(new GridBagLayout());
		int line = 0;
		addInput(inputs, line++, new Row(BASIC, label("Initial capital"), capital));
		addInput(inputs, line++, new Row(BASIC, label("Annual rate (%)"), rate));
		addInput(inputs, line++, new Row(BASIC, label("Years"), years));
		addInput(inputs, line++, new Row(MEDIUM, label("Contribution"), beside(contribution, contributionFrequency)));
		addInput(inputs, line++, new Row(MEDIUM, label("Compounding"), compounding));
		addInput(inputs, line++, new Row(NERD, label(""), continuous));
		addInput(inputs, line++, new Row(ADVANCED, label("Contribution timing"), timing));
		addInput(inputs, line++, new Row(ADVANCED, label("Annual fee (%)"), fee));
		addInput(inputs, line++, new Row(ADVANCED, label("Inflation (%)"), inflation));
		addInput(inputs, line++, new Row(ADVANCED, label("Tax on gains (%)"), tax));

		assumptions = new JLabel();
		assumptions.setForeground(UIManager.getColor("Label.disabledForeground"));
		message = new JLabel(" ");
		rows.add(new Row(BASIC, assumptions, message));

		for (Metric metric : Metric.values()) {
			JLabel value = new JLabel();
			if (metric == Metric.FINAL) {
				value.setFont(value.getFont().deriveFont(Font.BOLD, 20f));
			}
			metricValues.put(metric, value);
			JLabel name = label(metric.label);
			name.setFont(name.getFont().deriveFont(11f));
			JPanel card = new JPanel(new BorderLayout());
			card.add(name, BorderLayout.NORTH);
			card.add(value, BorderLayout.CENTER);
			metricCards.put(metric, card);
		}

		JComponent[] stack = { inputs, assumptions, message };
		JPanel column = new JPanel(new GridBagLayout());
		column.setBorder(BorderFactory.createEmptyBorder(8, 10, 10, 10));
		for (int i = 0; i < stack.length; i++) {
			GridBagConstraints block = new GridBagConstraints();
			block.gridy = i;
			block.weightx = 1;
			block.fill = GridBagConstraints.HORIZONTAL;
			block.anchor = GridBagConstraints.NORTH;
			block.insets = new Insets(0, 0, 8, 0);
			column.add(stack[i], block);
		}
		GridBagConstraints filler = new GridBagConstraints();
		filler.gridy = stack.length;
		filler.weighty = 1;
		column.add(new JPanel(), filler);
		return column;
	}

	/** Shows the settings of {@code newLevel}, keeps every typed value, and recomputes */
	void setLevel(CompoundInterestLevel newLevel) {
		boolean dropping = newLevel.compareTo(level) < 0;
		level = newLevel;
		if (dropping) {
			for (Setting setting : Setting.values()) {
				if (!level.includes(setting.from)) {
					resetSetting(setting);
				}
			}
		}
		for (Row row : rows) {
			for (JComponent part : row.parts) {
				part.setVisible(level.includes(row.from));
			}
		}
		showResultCards();
		updateSensitivityTab();
		rebuildTableColumns();
		update();
		firePropertyChange("level", null, level);
	}

	/** Hidden settings go back to their neutral value when the level drops: the form always shows what is applied */
	private void resetSetting(Setting setting) {
		switch (setting) {
		case CONTRIBUTION:
			contribution.setText("0");
			contributionFrequency.setSelectedIndex(0);
			break;
		case COMPOUNDING:
			compounding.setSelectedIndex(0);
			break;
		case CONTINUOUS:
			continuous.setSelected(false);
			break;
		case TIMING:
			timing.setSelectedIndex(0);
			break;
		case FEE:
			fee.setText("0");
			break;
		case INFLATION:
			inflation.setText("0");
			break;
		case TAX:
			tax.setText("0");
			break;
		default:
			break;
		}
	}

	private void showResultCards() {
		int shown = 0;
		for (Metric metric : Metric.values()) {
			if (level.includes(metric.from)) {
				shown++;
			}
		}
		resultStrip.removeAll();
		resultStrip.setLayout(new GridLayout(0, Math.min(4, Math.max(1, shown)), 8, 6));
		for (Metric metric : Metric.values()) {
			if (level.includes(metric.from)) {
				resultStrip.add(metricCards.get(metric));
			}
		}
		resultStrip.revalidate();
		resultStrip.repaint();
	}

	/** Test hook: the inflation field as typed */
	String inflationText() {
		return inflation.getText();
	}

	/** Test hook: types the seven amounts, in the order capital, rate, years, contribution, fee, inflation, tax */
	void typeAmounts(String... texts) {
		JTextField[] fields = { capital, rate, years, contribution, fee, inflation, tax };
		for (int i = 0; i < fields.length; i++) {
			fields[i].setText(texts[i]);
		}
	}

	/** Test hook: the final balance as shown */
	String finalBalanceText() {
		return metricValues.get(Metric.FINAL).getText();
	}

	/** Test hook: the message line, empty when the input is valid */
	String messageText() {
		return message.getText().trim();
	}

	private boolean is(Setting setting) {
		return level.includes(setting.from);
	}

	private void update() {
		if (assumptions == null) {
			return;
		}
		assumptions.setText("<html><body style='width: 220px'>" + assumptionsText() + "</body></html>");
		CompoundInterestPlan plan;
		try {
			plan = readPlan();
		} catch (IllegalArgumentException e) {
			showMessage(e.getMessage());
			return;
		}
		String problem = CompoundInterestOperation.validate(plan);
		if (problem != null) {
			showMessage(problem);
			return;
		}
		showMessage(" ");
		showResult(plan, CompoundInterestOperation.compute(plan));
	}

	/** Reads the form. A setting hidden at this level keeps its neutral value, whatever the field says */
	private CompoundInterestPlan readPlan() {
		CompoundInterestPlan plan = new CompoundInterestPlan();
		plan.setPrincipal(number(capital, "Initial capital"));
		plan.setAnnualRatePercent(number(rate, "Annual rate"));
		double yearsValue = number(years, "Years");
		if (yearsValue != Math.rint(yearsValue)) {
			throw new IllegalArgumentException(tr("Years: whole number"));
		}
		plan.setYears((int) yearsValue);
		if (is(Setting.CONTRIBUTION)) {
			plan.setContribution(number(contribution, "Contribution"));
			plan.setContributionsPerYear(CONTRIBUTIONS_PER_YEAR[contributionFrequency.getSelectedIndex()]);
		}
		if (is(Setting.COMPOUNDING)) {
			plan.setCompoundsPerYear(COMPOUNDS_PER_YEAR[compounding.getSelectedIndex()]);
		}
		if (is(Setting.CONTINUOUS)) {
			plan.setContinuous(continuous.isSelected());
		}
		if (is(Setting.TIMING)) {
			plan.setContributeAtStart(timing.getSelectedIndex() == 1);
		}
		if (is(Setting.FEE)) {
			plan.setFeePercent(number(fee, "Annual fee"));
		}
		if (is(Setting.INFLATION)) {
			plan.setInflationPercent(number(inflation, "Inflation"));
		}
		if (is(Setting.TAX)) {
			plan.setTaxPercent(number(tax, "Tax on gains"));
		}
		return plan;
	}

	private void showResult(CompoundInterestPlan plan, CompoundInterestResult result) {
		for (Metric metric : Metric.values()) {
			metricValues.get(metric).setText(text(metric, result));
		}
		chart.show(result, plan.getInflationPercent() != 0);
		fillSchedule(result);
		if (level.includes(NERD)) {
			fillSensitivity(plan);
		}
	}

	private void showMessage(String text) {
		message.setForeground(text.trim().isEmpty() ? UIManager.getColor("Label.foreground") : ERROR);
		message.setText(text.trim().isEmpty() ? " " : tr("Check:") + " " + text);
	}

	private String assumptionsText() {
		List<String> hidden = new ArrayList<String>();
		if (!is(Setting.CONTRIBUTION)) {
			hidden.add(tr("no contributions"));
		}
		if (!is(Setting.COMPOUNDING)) {
			hidden.add(tr("yearly compounding"));
		} else if (!is(Setting.CONTINUOUS)) {
			hidden.add(tr("no continuous compounding"));
		}
		if (!is(Setting.TIMING) && is(Setting.CONTRIBUTION)) {
			hidden.add(tr("contributions at the end of each period"));
		}
		if (!is(Setting.FEE)) {
			hidden.add(tr("no fees"));
		}
		if (!is(Setting.INFLATION)) {
			hidden.add(tr("no inflation"));
		}
		if (!is(Setting.TAX)) {
			hidden.add(tr("no tax"));
		}
		return hidden.isEmpty() ? " " : tr("Assuming:") + " " + String.join(", ", hidden) + ".";
	}

	private void rebuildTableColumns() {
		List<String> names = new ArrayList<String>();
		for (Column column : Column.values()) {
			if (level.includes(column.from)) {
				names.add(tr(column.label));
			}
		}
		scheduleModel.setDataVector(new Object[0][0], names.toArray());
		fitColumns(scheduleTable);
	}

	private void fillSchedule(CompoundInterestResult result) {
		scheduleModel.setRowCount(0);
		for (YearPoint point : result.getPoints()) {
			List<String> cells = new ArrayList<String>();
			for (Column column : Column.values()) {
				if (level.includes(column.from)) {
					cells.add(cell(column, point));
				}
			}
			scheduleModel.addRow(cells.toArray());
		}
	}

	/** Columns wide enough for their header, scrolled sideways when the table is wider than its tab */
	private void fitColumns(JTable table) {
		table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
		java.awt.FontMetrics metrics = table.getFontMetrics(table.getTableHeader().getFont());
		for (int i = 0; i < table.getColumnModel().getColumnCount(); i++) {
			javax.swing.table.TableColumn column = table.getColumnModel().getColumn(i);
			String header = String.valueOf(column.getHeaderValue());
			column.setPreferredWidth(Math.max(90, metrics.stringWidth(header) + 24));
		}
	}

	private void fillSensitivity(CompoundInterestPlan plan) {
		int[] yearChoices = sensitivityYears(plan.getYears());
		double[][] grid = CompoundInterestOperation.netBalanceGrid(plan, RATE_OFFSETS, yearChoices);
		List<String> header = new ArrayList<String>();
		header.add(tr("Years"));
		for (double offset : RATE_OFFSETS) {
			header.add(CompoundInterestFormat.percent(plan.getAnnualRatePercent() + offset));
		}
		sensitivityModel.setDataVector(new Object[0][0], header.toArray());
		fitColumns(sensitivityTable);
		for (int i = 0; i < yearChoices.length; i++) {
			List<String> cells = new ArrayList<String>();
			cells.add(String.valueOf(yearChoices[i]));
			for (double value : grid[i]) {
				cells.add(CompoundInterestFormat.money(value));
			}
			sensitivityModel.addRow(cells.toArray());
		}
	}

	/** Half, three quarters, the plan's years and a quarter more: one row each, without duplicates */
	private static int[] sensitivityYears(int years) {
		Set<Integer> choices = new LinkedHashSet<Integer>();
		choices.add(Math.max(1, years / 2));
		choices.add(Math.max(1, years * 3 / 4));
		choices.add(years);
		choices.add(Math.min(CompoundInterestOperation.MAX_YEARS, Math.max(1, years * 5 / 4)));
		int[] result = new int[choices.size()];
		int i = 0;
		for (Integer choice : choices) {
			result[i++] = choice;
		}
		return result;
	}

	private static String text(Metric metric, CompoundInterestResult result) {
		YearPoint last = result.getFinal();
		switch (metric) {
		case FINAL:
			return CompoundInterestFormat.money(last.getBalance());
		case INVESTED:
			return CompoundInterestFormat.money(last.getInvested());
		case INTEREST:
			return CompoundInterestFormat.money(last.getInterest());
		case TAX:
			return CompoundInterestFormat.money(result.getTaxAmount());
		case NET:
			return CompoundInterestFormat.money(result.getNetAfterTax());
		case REAL_NET:
			return CompoundInterestFormat.money(result.getRealNetAfterTax());
		case FEES:
			return CompoundInterestFormat.money(last.getFeesPaid());
		case EFFECTIVE_RATE:
			return CompoundInterestFormat.percent(result.getEffectiveAnnualRate() * 100);
		case REAL_RATE:
			return CompoundInterestFormat.percent(result.getRealRate() * 100);
		case DOUBLING:
			return CompoundInterestFormat.years(result.getDoublingYears());
		default:
			return CompoundInterestFormat.percent(result.getInterestShare() * 100);
		}
	}

	private static String cell(Column column, YearPoint point) {
		switch (column) {
		case YEAR:
			return String.valueOf(point.getYear());
		case INVESTED:
			return CompoundInterestFormat.money(point.getInvested());
		case INTEREST:
			return CompoundInterestFormat.money(point.getInterest());
		case GROWTH:
			return CompoundInterestFormat.money(point.getGrossInterestThisYear());
		case BALANCE:
			return CompoundInterestFormat.money(point.getBalance());
		case REAL:
			return CompoundInterestFormat.money(point.getRealBalance());
		default:
			return CompoundInterestFormat.money(point.getFeesPaid());
		}
	}

	private double number(JTextField field, String name) {
		try {
			return CompoundInterestOperation.parseDecimal(field.getText());
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException(tr(name) + tr(": enter a number"));
		}
	}

	private void addInput(JPanel panel, int line, Row row) {
		GridBagConstraints labelConstraints = new GridBagConstraints();
		labelConstraints.gridx = 0;
		labelConstraints.gridy = line;
		labelConstraints.anchor = GridBagConstraints.WEST;
		labelConstraints.insets = new Insets(3, 0, 3, 10);
		panel.add(row.parts[0], labelConstraints);

		GridBagConstraints fieldConstraints = new GridBagConstraints();
		fieldConstraints.gridx = 1;
		fieldConstraints.gridy = line;
		fieldConstraints.weightx = 1;
		fieldConstraints.fill = GridBagConstraints.HORIZONTAL;
		fieldConstraints.insets = new Insets(3, 0, 3, 0);
		panel.add(row.parts[1], fieldConstraints);
		rows.add(row);
	}

	private JTextField numberField(String text) {
		JTextField field = new JTextField(text, 6);
		field.setHorizontalAlignment(JTextField.RIGHT);
		field.getDocument().addDocumentListener(new DocumentListener() {
			@Override
			public void insertUpdate(DocumentEvent event) {
				update();
			}

			@Override
			public void removeUpdate(DocumentEvent event) {
				update();
			}

			@Override
			public void changedUpdate(DocumentEvent event) {
				update();
			}
		});
		return field;
	}

	private JComboBox<String> combo(String[] items, int selected) {
		JComboBox<String> box = new JComboBox<String>(trAll(items));
		box.setSelectedIndex(selected);
		box.addActionListener(event -> update());
		return box;
	}

	private static JLabel label(String text) {
		return new JLabel(tr(text));
	}

	private static JPanel beside(JComponent left, JComponent right) {
		JPanel panel = new JPanel(new BorderLayout(6, 0));
		panel.add(left, BorderLayout.CENTER);
		panel.add(right, BorderLayout.EAST);
		return panel;
	}

	private static DefaultTableModel nonEditableModel() {
		return new DefaultTableModel() {
			@Override
			public boolean isCellEditable(int row, int column) {
				return false;
			}
		};
	}

	private static DefaultTableCellRenderer rightAligned() {
		DefaultTableCellRenderer renderer = new DefaultTableCellRenderer();
		renderer.setHorizontalAlignment(JLabel.RIGHT);
		return renderer;
	}

}
