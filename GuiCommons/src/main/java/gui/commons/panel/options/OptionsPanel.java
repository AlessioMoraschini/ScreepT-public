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

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.SwingUtilities;
import javax.swing.RootPaneContainer;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.UIManager;

import net.miginfocom.swing.MigLayout;
import various.common.light.gui.GuiUtils;

/**
 * Option sections with text filtering: one under the other in a JScrollPane, or a page at a time chosen in the tree on the
 * left (see {@link #withTree}).
 * Only presentation: options components keep their own models and listeners, filtering just hides them.
 */
public class OptionsPanel extends JPanel implements Scrollable {

	private static final long serialVersionUID = 6178563262913485711L;

	private static final int SCROLL_UNIT = 16;
	private static final Insets PAGE_MARGINS = new Insets(12, 18, 18, 18);
	/** Room for the vertical scroll bar, in case the window gets smaller than its content */
	private static final int FIT_EXTRA_WIDTH = 24;
	/** The longest page scrolls instead of making a tall window, empty with all the others */
	private static final int PAGE_MAX_HEIGHT = 620;
	private static final int TREE_WIDTH = 230;
	private static final Insets DEFAULT_FRAME_INSETS = new Insets(39, 8, 8, 8);

	private final List<OptionSection> sections = new ArrayList<>();
	private final JLabel noResults = new JLabel("No options match the search", SwingConstants.CENTER);

	/** Null when the sections are shown all together */
	private OptionsTree tree;
	private String query = "";
	/** Chosen by the user: it comes back when a search that hides it is over */
	private OptionSection chosen;
	private OptionSection shown;

	public OptionsPanel() {
		super(new MigLayout("wrap 1, fillx, insets 12 18 18 18, gapy 22, hidemode 3", "[grow,fill]"));
		noResults.setForeground(UIManager.getColor("Label.disabledForeground"));
		OptionSection.enlargeFont(noResults);
		noResults.setVisible(false);
		add(noResults, "growx, gaptop 30");
	}

	private java.util.Map<String, String> helpTexts = java.util.Collections.emptyMap();

	/** Descriptions popped up when the mouse rests on an option, by row label or checkbox text; set before adding the sections */
	public void setHelpTexts(java.util.Map<String, String> helpTexts) {
		this.helpTexts = helpTexts;
	}

	public OptionSection addSection(String title, String description) {
		OptionSection section = new OptionSection(title, description, 0);
		section.setHelpTexts(helpTexts);
		sections.add(section);
		add(section, "growx");
		return section;
	}

	/**
	 * Shows only the options matching the given text (case insensitive, on labels, texts, tooltips and section titles)
	 */
	public void filter(String text) {
		query = normalize(text);
		refresh();
	}

	/** The tree of the sections on the left, the page of the selected one on the right: call it when all the sections are there */
	public JComponent withTree() {
		tree = new OptionsTree(this::select);
		refresh();

		JScrollPane page = scroller(this);
		page.getVerticalScrollBar().setUnitIncrement(SCROLL_UNIT);
		JScrollPane index = scroller(tree);
		fitIndex(index);
		JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, true, index, page);
		split.setBorder(BorderFactory.createEmptyBorder());
		split.setResizeWeight(0);
		// interface size applied after the window is built: the names of the sections grow
		tree.addPropertyChangeListener("font", e -> SwingUtilities.invokeLater(() -> {
			fitIndex(index);
			split.resetToPreferredSizes();
		}));
		return split;
	}

	private void fitIndex(JScrollPane index) {
		Dimension size = new Dimension(Math.max(TREE_WIDTH, tree.getPreferredSize().width + FIT_EXTRA_WIDTH), 0);
		index.setPreferredSize(size);
		index.setMinimumSize(size); // with little room the page shrinks (it scrolls), the names are not cut
	}

	private static JScrollPane scroller(Component view) {
		JScrollPane scroller = new JScrollPane(view);
		scroller.setBorder(BorderFactory.createEmptyBorder());
		return scroller;
	}

	/** Shows the page of a section or of a subsection */
	public void select(OptionSection section) {
		chosen = section;
		refresh();
	}

	private void refresh() {
		boolean anyVisible = false;
		for (OptionSection section : sections) {
			anyVisible |= section.filter(query);
		}
		noResults.setVisible(!anyVisible);
		if (tree != null) {
			showPage();
		}
		revalidate();
		repaint();
	}

	private void showPage() {
		OptionSection page = chosen != null && chosen.isMatching() ? chosen
				: sections.stream().filter(OptionSection::isMatching).findFirst().orElse(null);
		for (OptionSection section : sections) {
			section.showPage(page, false);
		}
		tree.show(sections, page);
		if (page != shown) {
			shown = page;
			scrollRectToVisible(new Rectangle(0, 0, 1, 1));
		}
	}

	/**
	 * Size of an options window that fits all its content without scrolling, between the minimum size and
	 * the given percentage of the reference frame monitor (maximize stays available)
	 */
	public static <W extends Window & RootPaneContainer> Dimension fitWindowSize(W window, Dimension minimum, int maxScreenPercent, JFrame screenReference) {

		Dimension content = window.getContentPane().getPreferredSize();
		Insets frameInsets = window.isDisplayable() ? window.getInsets() : DEFAULT_FRAME_INSETS;
		int width = content.width + frameInsets.left + frameInsets.right + FIT_EXTRA_WIDTH;
		int height = content.height + frameInsets.top + frameInsets.bottom;

		Dimension maxSize = GuiUtils.getScreenSizePerc(maxScreenPercent, screenReference);
		return new Dimension(Math.max(minimum.width, Math.min(width, maxSize.width)),
				Math.max(minimum.height, Math.min(height, maxSize.height)));
	}

	static String normalize(String text) {
		return text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
	}

	// Scrollable: follow the viewport width, so sections reflow when the window is resized

	@Override
	public Dimension getPreferredScrollableViewportSize() {
		Dimension size = getPreferredSize();
		if (tree != null) {
			// room for the biggest page: the window keeps its size from one to the other
			for (OptionSection section : sections) {
				Dimension page = section.getPreferredSize();
				size.width = Math.max(size.width, page.width + PAGE_MARGINS.left + PAGE_MARGINS.right);
				size.height = Math.max(size.height, page.height + PAGE_MARGINS.top + PAGE_MARGINS.bottom);
			}
			size.height = Math.min(size.height, PAGE_MAX_HEIGHT);
		}
		return size;
	}

	@Override
	public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
		return SCROLL_UNIT;
	}

	@Override
	public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
		return Math.max(SCROLL_UNIT, visibleRect.height - SCROLL_UNIT);
	}

	@Override
	public boolean getScrollableTracksViewportWidth() {
		return getParent() == null || getParent().getWidth() >= getMinimumSize().width; // narrower than that it is cut: better the scroll bar
	}

	@Override
	public boolean getScrollableTracksViewportHeight() {
		return false;
	}
}
