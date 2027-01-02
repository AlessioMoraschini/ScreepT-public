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
package gui.commons.panel.options;

import gui.commons.guistyle.scale.UiScaleManager;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.UIManager;
import javax.swing.plaf.UIResource;

import net.miginfocom.swing.MigLayout;

/**
 * Collapsible titled group of options: labeled rows (label + controls), a responsive grid of check boxes
 * (columns follow the available width) and nested subsections. Click on the title to collapse/expand.
 */
public class OptionSection extends JPanel {

	private static final long serialVersionUID = -3410938611958367027L;

	/** Options text is a bit bigger than the default LAF one, for readability */
	static final float OPTION_FONT_DELTA = 2f;
	private static final float TITLE_FONT_DELTA = 8f;
	private static final float SUBTITLE_FONT_DELTA = 4f;
	private static final String EXPANDED_ICON = "▾";
	private static final String COLLAPSED_ICON = "▸";

	private static final int CHECK_MIN_COLUMN_WIDTH = 280;
	private static final int CHECK_MAX_COLUMNS = 4;
	private static final int CHECK_COLUMN_GAP = 20;
	/** A combo box or a text field never grows beyond this (they filled the whole width of a wide window) */
	private static final int COMBO_MAX_WIDTH = 480;
	private static final int TEXT_MAX_WIDTH = 640;

	private final String title;
	private final String searchableTitle;
	private final int level;
	private final JLabel arrowLabel = new JLabel(EXPANDED_ICON);
	private final JPanel contentPanel = new JPanel(new MigLayout("wrap 1, fillx, insets 0, gapy 12, hidemode 3", "[grow,fill]"));
	private final JPanel rowsPanel = new JPanel(new MigLayout("wrap 2, fillx, insets 0, gap 20 10, hidemode 3", "[right][grow,fill]"));
	// one column to start with: the preferred width of the section is that of the longest check box (with long texts, e.g. in Italian,
	// three columns made the whole window wider than the screen); more columns come when the window gives the space
	private final JPanel checksPanel = new JPanel(new MigLayout(checksLayout(1), checksColumns(1)));
	private final List<Item> items = new ArrayList<>();
	private final List<OptionSection> subsections = new ArrayList<>();
	private int checkColumns = 1;
	private boolean collapsed;
	private final JPanel header;
	/** Something of this section answers to the search */
	private boolean matching = true;

	OptionSection(String title, String description, int level) {

		super(new MigLayout("wrap 1, fillx, insets 0, gapy 8, hidemode 3", "[grow,fill]"));
		setOpaque(false);
		this.level = level;
		this.title = title;
		searchableTitle = OptionsPanel.normalize(title + " " + (description == null ? "" : description));

		header = createHeader(title, description);
		add(header, "growx");

		rowsPanel.setOpaque(false);
		checksPanel.setOpaque(false);
		contentPanel.setOpaque(false);
		contentPanel.add(rowsPanel, "growx");
		contentPanel.add(checksPanel, "growx");
		add(contentPanel, "growx, gapleft " + (level == 0 ? 12 : 26));

		// responsive check boxes grid
		checksPanel.addComponentListener(new ComponentAdapter() {
			@Override
			public void componentResized(ComponentEvent e) {
				updateCheckColumns();
			}
		});
	}

	private JPanel createHeader(String title, String description) {

		JPanel header = new JPanel(new MigLayout("wrap 1, fillx, insets 0, gapy 2", "[grow,fill]"));
		header.setOpaque(false);
		header.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		header.setToolTipText("Click to collapse or expand");

		Font base = UiScaleManager.derived(UIManager.getFont("Label.font"));
		JLabel titleLabel = new JLabel(title);
		titleLabel.setFont(base.deriveFont(Font.BOLD, base.getSize2D() + (level == 0 ? TITLE_FONT_DELTA : SUBTITLE_FONT_DELTA)));
		arrowLabel.setFont(titleLabel.getFont());

		header.add(arrowLabel, "split 3, gapright 6");
		header.add(titleLabel, "gapright 12");
		header.add(new JSeparator(), "growx, aligny center");

		if (description != null && !description.isEmpty()) {
			JLabel descriptionLabel = new JLabel(description);
			descriptionLabel.setFont(base.deriveFont(base.getSize2D() + OPTION_FONT_DELTA - 1f));
			descriptionLabel.setForeground(gui.commons.frameutils.frame.arch.ToolStyle.muted());
			header.add(descriptionLabel, "gapleft 24");
		}

		header.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent e) {
				setCollapsed(!collapsed);
			}
		});
		return header;
	}

	/** Nested section, shown indented inside this one (e.g. "Editing" inside "Text editor") */
	public OptionSection addSubsection(String title, String description) {
		OptionSection subsection = new OptionSection(title, description, level + 1);
		subsection.helpTexts = helpTexts;
		subsections.add(subsection);
		contentPanel.add(subsection, "growx, gaptop 6");
		return subsection;
	}

	/** Labeled row: label on the left, controls (combo, spinner, slider, buttons...) on the right */
	/** Descriptions shown on hover, by row label or checkbox text (set by the owning {@link OptionsPanel}) */
	private java.util.Map<String, String> helpTexts = java.util.Collections.emptyMap();

	void setHelpTexts(java.util.Map<String, String> helpTexts) {
		this.helpTexts = helpTexts;
	}

	public OptionSection addRow(String label, JComponent... controls) {

		JLabel rowLabel = new JLabel(label);
		enlargeFont(rowLabel);
		JPanel controlsPanel = new JPanel(new MigLayout("insets 0, gap 8, hidemode 3"));
		controlsPanel.setOpaque(false);
		for (JComponent control : controls) {
			enlargeFont(control);
			controlsPanel.add(control, constraintsFor(control));
		}
		rowLabel.setLabelFor(controls.length > 0 ? controls[0] : null);

		rowsPanel.add(rowLabel);
		rowsPanel.add(controlsPanel, "growx");
		OptionHelp.attach(label, helpTexts.get(label), rowLabel, controlsPanel);
		items.add(new Item(searchText(label, controls), rowLabel, controlsPanel));
		return this;
	}

	public OptionSection addCheckBoxes(AbstractButton... checkBoxes) {
		for (AbstractButton checkBox : checkBoxes) {
			enlargeFont(checkBox);
			checksPanel.add(checkBox, "growx");
			OptionHelp.attach(checkBox.getText(), helpTexts.get(checkBox.getText()), checkBox);
			items.add(new Item(searchText(checkBox.getText(), checkBox), checkBox));
		}
		return this;
	}

	public void setCollapsed(boolean collapsed) {
		this.collapsed = collapsed;
		arrowLabel.setText(collapsed ? COLLAPSED_ICON : EXPANDED_ICON);
		contentPanel.setVisible(!collapsed);
		revalidate();
		repaint();
	}

	/**
	 * @return true if something is still visible in this section. While searching, sections with matches are shown
	 * expanded; with an empty query the collapsed state chosen by the user is restored.
	 */
	boolean filter(String query) {
		boolean searching = !query.isEmpty();
		boolean showAll = !searching || searchableTitle.contains(query);

		boolean anyVisible = false;
		boolean anyMatch = false;
		for (Item item : items) {
			boolean match = item.searchText.contains(query);
			item.setVisible(showAll || match);
			anyVisible |= showAll || match;
			anyMatch |= match;
		}
		for (OptionSection subsection : subsections) {
			anyMatch |= subsection.filter(query);
		}
		if (searching && showAll && !anyMatch) {
			// only the title was found: everything it is about
			for (OptionSection subsection : subsections) {
				subsection.filter("");
			}
		}
		anyVisible |= anyMatch;

		contentPanel.setVisible(searching ? anyVisible : !collapsed);
		arrowLabel.setText(contentPanel.isVisible() ? EXPANDED_ICON : COLLAPSED_ICON);
		matching = anyVisible || showAll;
		setVisible(matching);
		return matching;
	}

	String title() {
		return title;
	}

	boolean isMatching() {
		return matching;
	}

	List<OptionSection> subsections() {
		return subsections;
	}

	/** After {@link #filter}: leaves in view only the page of the selected section, or this one as its container */
	void showPage(OptionSection selected, boolean insideSelected) {
		boolean inside = insideSelected || this == selected;
		boolean container = !inside && leadsTo(selected);
		setVisible(matching && (inside || container));
		header.setVisible(!container);
		rowsPanel.setVisible(!container);
		checksPanel.setVisible(!container);
		if (container || this == selected && collapsed) {
			collapsed &= container;
			contentPanel.setVisible(true);
			arrowLabel.setText(EXPANDED_ICON);
		}
		if (inside || container) {
			for (OptionSection subsection : subsections) {
				subsection.showPage(selected, inside);
			}
		} // else hidden with all it has: its preferred size is still that of the whole page
	}

	private boolean leadsTo(OptionSection section) {
		for (OptionSection subsection : subsections) {
			if (subsection == section || subsection.leadsTo(section)) {
				return true;
			}
		}
		return false;
	}

	private void updateCheckColumns() {
		int widest = CHECK_MIN_COLUMN_WIDTH;
		for (Component c : checksPanel.getComponents()) {
			widest = Math.max(widest, c.getPreferredSize().width + CHECK_COLUMN_GAP);
		}
		int columns = Math.max(1, Math.min(CHECK_MAX_COLUMNS, checksPanel.getWidth() / widest));
		if (columns != checkColumns) {
			checkColumns = columns;
			MigLayout layout = (MigLayout) checksPanel.getLayout();
			layout.setLayoutConstraints(checksLayout(columns));
			layout.setColumnConstraints(checksColumns(columns));
			checksPanel.revalidate();
		}
	}

	static void enlargeFont(JComponent component) {
		Font font = component.getFont() != null ? component.getFont() : UIManager.getFont("Label.font");
		Font bigger = (font instanceof UIResource ? UiScaleManager.derived(font) : font).deriveFont(font.getSize2D() + OPTION_FONT_DELTA);
		component.setFont(bigger);
		if (component instanceof JSpinner && ((JSpinner) component).getEditor() instanceof JSpinner.DefaultEditor) {
			((JSpinner.DefaultEditor) ((JSpinner) component).getEditor()).getTextField().setFont(bigger);
		}
	}

	private static String checksLayout(int columns) {
		return "wrap " + columns + ", fillx, insets 0, gap 20 8, hidemode 3";
	}

	private static String checksColumns(int columns) {
		StringBuilder constraints = new StringBuilder();
		for (int i = 0; i < columns; i++) {
			constraints.append("[sizegroup checks, grow, fill]");
		}
		return constraints.toString();
	}

	private static String constraintsFor(JComponent control) {
		if (control instanceof JSpinner) {
			return "wmin 100";
		}
		if (control instanceof JComboBox) {
			return "growx, wmin 180, wmax " + COMBO_MAX_WIDTH;
		}
		if (control instanceof JTextField) {
			return "growx, pushx, wmin 180, wmax " + TEXT_MAX_WIDTH;
		}
		if (control instanceof JSlider) {
			return "growx, pushx, wmin 180";
		}
		return "";
	}

	private static String searchText(String label, JComponent... components) {
		StringBuilder text = new StringBuilder(label == null ? "" : label);
		for (JComponent component : components) {
			if (component instanceof AbstractButton) {
				text.append(' ').append(((AbstractButton) component).getText());
			}
			if (component.getToolTipText() != null) {
				text.append(' ').append(component.getToolTipText());
			}
		}
		return OptionsPanel.normalize(text.toString());
	}

	/** One searchable option: the components shown or hidden together */
	private static final class Item {
		private final String searchText;
		private final List<Component> components;

		Item(String searchText, Component... components) {
			this.searchText = searchText;
			this.components = Arrays.asList(components);
		}

		void setVisible(boolean visible) {
			for (Component component : components) {
				component.setVisible(visible);
			}
		}
	}
}
