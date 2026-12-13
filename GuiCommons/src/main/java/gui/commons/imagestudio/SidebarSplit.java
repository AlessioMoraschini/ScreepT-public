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
package gui.commons.imagestudio;

import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.UIManager;

import gui.commons.frameutils.frame.arch.ToolStyle;
import net.miginfocom.swing.MigLayout;
import various.common.light.i18n.I18n;

/**
 * Picture on the left, side panel on the right: the handle between them drags, and a button folds the panel into a thin
 * strip. The panel keeps its width when the window changes. (JSplitPane places its divider from the first layout it
 * sees, and left the panel too narrow.)
 */
class SidebarSplit extends JPanel {
	private static final long serialVersionUID = 1L;

	/** The panel cannot be dragged narrower than this: below, it is folded */
	static final int MIN_SIDE = 240;
	private static final int HANDLE = 8;

	private final JComponent main;
	private final JPanel open = new JPanel(new MigLayout("insets 0, wrap 1, gapy 2", "[grow,fill]", "[][grow,fill]"));
	private final JPanel folded = new JPanel(new MigLayout("insets 0", "[]", "[]"));
	private final JPanel right = new JPanel(new BorderLayout());
	private final JComponent handle = new JComponent() {
		private static final long serialVersionUID = 1L;

		@Override
		protected void paintComponent(Graphics g) {
			if (!isFolded()) {
				java.awt.Color color = UIManager.getColor("Component.borderColor");
				g.setColor(color != null ? color : java.awt.Color.GRAY);
				g.fillRect(getWidth() / 2 - 1, getHeight() / 2 - 16, 2, 32);
			}
		}
	};
	/** Width wanted for the open panel: the one chosen dragging */
	private int sideWidth;

	SidebarSplit(JComponent main, JComponent side, int width) {
		super(null);
		this.main = main;
		this.sideWidth = Math.max(MIN_SIDE, width);

		JButton fold = button("\u00bb", "gui.side_panel_hide", "foldSidebar");
		fold.addActionListener(e -> setFolded(true));
		open.setOpaque(false);
		open.add(fold, "al left, growx 0");
		open.add(side, "grow");

		JButton unfold = button("\u00ab", "gui.side_panel_show", "unfoldSidebar");
		unfold.addActionListener(e -> setFolded(false));
		folded.setOpaque(false);
		folded.add(unfold);

		handle.setName("sidebarHandle");
		MouseAdapter drag = new MouseAdapter() {
			private int grabbed;

			@Override
			public void mousePressed(MouseEvent e) {
				grabbed = e.getX();
			}

			@Override
			public void mouseDragged(MouseEvent e) {
				if (!isFolded()) {
					int left = handle.getX() + e.getX() - grabbed;
					sideWidth = clamp(getWidth() - left - HANDLE);
					revalidate();
					doLayout();
					repaint();
				}
			}
		};
		handle.addMouseListener(drag);
		handle.addMouseMotionListener(drag);
		handle.setCursor(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR));

		right.setOpaque(false);
		right.add(open);
		setOpaque(false);
		add(main);
		add(handle);
		add(right);
	}

	private static JButton button(String text, String tooltip, String name) {
		JButton button = ToolStyle.button(text, null, I18n.t(tooltip));
		button.putClientProperty("JButton.buttonType", "toolBarButton");
		button.setMargin(new java.awt.Insets(1, 6, 1, 6));
		button.setName(name);
		return button;
	}

	boolean isFolded() {
		return folded.getParent() == right;
	}

	void setFolded(boolean fold) {
		if (fold == isFolded()) {
			return;
		}
		right.removeAll();
		right.add(fold ? folded : open);
		handle.setCursor(Cursor.getPredefinedCursor(fold ? Cursor.DEFAULT_CURSOR : Cursor.E_RESIZE_CURSOR));
		right.revalidate();
		revalidate();
		doLayout();
		repaint();
	}

	/** The picture keeps its minimum, the panel never goes below its own */
	private int clamp(int width) {
		int max = getWidth() - HANDLE - main.getMinimumSize().width;
		return Math.max(MIN_SIDE, Math.min(width, max));
	}

	private int shownWidth() {
		return isFolded() ? folded.getPreferredSize().width : clamp(sideWidth);
	}

	@Override
	public void doLayout() {
		int side = Math.min(shownWidth(), Math.max(0, getWidth() - HANDLE));
		int picture = Math.max(0, getWidth() - side - HANDLE);
		main.setBounds(0, 0, picture, getHeight());
		handle.setBounds(picture, 0, HANDLE, getHeight());
		right.setBounds(picture + HANDLE, 0, side, getHeight());
		right.validate();
		main.validate();
	}

	@Override
	public Dimension getPreferredSize() {
		Dimension picture = main.getPreferredSize();
		int side = isFolded() ? folded.getPreferredSize().width : sideWidth;
		return new Dimension(picture.width + HANDLE + side, Math.max(picture.height, right.getPreferredSize().height));
	}

	@Override
	public Dimension getMinimumSize() {
		int side = isFolded() ? folded.getPreferredSize().width : MIN_SIDE;
		return new Dimension(main.getMinimumSize().width + HANDLE + side, 0);
	}
}
