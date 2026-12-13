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
package gui.commons.panel;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * A bar that goes to a new row when the container is too narrow, so nothing is ever cut.
 * <p>
 * Components stay together in groups: a group starts at a component marked with {@link #GROUP} or {@link #SEPARATOR}
 * and is split only when it is wider than a whole row. A component marked with {@link #GROW} takes the free width of
 * its row. A separator is not shown at the start or at the end of a row.
 */
public class WrapRowLayout implements LayoutManager {

	/** Client property (Boolean): a new group starts here */
	public static final String GROUP = "wrap.group";
	/** Client property (Boolean): a thin separator between two groups */
	public static final String SEPARATOR = "wrap.separator";
	/** Client property (Integer): takes the free width of the row; the value is its width before growing */
	public static final String GROW = "wrap.grow";

	private final int hgap;
	private final int vgap;
	private int askedWidth = -1;
	private int askedHeight = -1;

	/** Rows stick to the right side */
	private final boolean alignRight;

	public WrapRowLayout(int hgap, int vgap) {
		this(hgap, vgap, false);
	}

	public WrapRowLayout(int hgap, int vgap, boolean alignRight) {
		this.hgap = hgap;
		this.vgap = vgap;
		this.alignRight = alignRight;
	}

	@Override
	public void addLayoutComponent(String name, Component comp) {
		// no constraints
	}

	@Override
	public void removeLayoutComponent(Component comp) {
		// no constraints
	}

	@Override
	public Dimension preferredLayoutSize(Container target) {
		synchronized (target.getTreeLock()) {
			Insets insets = target.getInsets();
			int width = target.getWidth() > 0 ? target.getWidth() - insets.left - insets.right : Integer.MAX_VALUE;
			int widest = 0;
			for (Component c : target.getComponents()) {
				if (c.isVisible()) {
					widest = Math.max(widest, baseWidth(c));
				}
			}
			return new Dimension(widest + insets.left + insets.right, height(rows(target, width)) + insets.top + insets.bottom);
		}
	}

	@Override
	public Dimension minimumLayoutSize(Container target) {
		return new Dimension(0, preferredLayoutSize(target).height);
	}

	@Override
	public void layoutContainer(Container target) {
		synchronized (target.getTreeLock()) {
			Insets insets = target.getInsets();
			int width = Math.max(0, target.getWidth() - insets.left - insets.right);
			List<List<Component>> rows = rows(target, width);

			for (Component c : target.getComponents()) {
				c.setBounds(0, 0, 0, 0);
			}
			int y = insets.top;
			for (List<Component> row : rows) {
				int rowHeight = rowHeight(row);
				int free = width;
				int growing = 0;
				for (Component c : row) {
					free -= baseWidth(c) + hgap;
					growing += property(c, GROW) != null ? 1 : 0;
				}
				free = Math.max(0, free + hgap);
				int x = insets.left + (alignRight && growing == 0 ? free : 0);
				for (Component c : row) {
					int w = baseWidth(c);
					if (property(c, GROW) != null) {
						int share = free / growing;
						free -= share;
						growing--;
						w += share;
					}
					w = Math.min(w, width);
					int h = c.getPreferredSize().height;
					c.setBounds(x, y + (rowHeight - h) / 2, w, h);
					x += w + hgap;
				}
				y += rowHeight + vgap;
			}

			// the height depends on the width: when the number of rows changed the parent has to lay out again
			int needed = height(rows) + insets.top + insets.bottom;
			if (needed != target.getHeight() && (needed != askedHeight || target.getWidth() != askedWidth)) {
				askedHeight = needed;
				askedWidth = target.getWidth();
				if (target instanceof JComponent) {
					SwingUtilities.invokeLater(((JComponent) target)::revalidate);
				}
			}
		}
	}

	private List<List<Component>> rows(Container target, int width) {
		List<List<Component>> groups = new ArrayList<>();
		for (Component c : target.getComponents()) {
			if (!c.isVisible()) {
				continue;
			}
			if (groups.isEmpty() || property(c, GROUP) != null || property(c, SEPARATOR) != null) {
				groups.add(new ArrayList<Component>());
			}
			groups.get(groups.size() - 1).add(c);
		}

		List<List<Component>> rows = new ArrayList<>();
		List<Component> row = new ArrayList<>();
		long used = 0;
		for (List<Component> group : groups) {
			long groupWidth = -hgap;
			for (Component c : group) {
				groupWidth += baseWidth(c) + hgap;
			}
			if (!row.isEmpty() && used + hgap + groupWidth > width) {
				used = close(rows, row);
				row = new ArrayList<>();
			}
			for (Component c : group) {
				if (row.isEmpty() && property(c, SEPARATOR) != null) {
					continue;
				}
				if (!row.isEmpty() && used + hgap + baseWidth(c) > width) {
					used = close(rows, row);
					row = new ArrayList<>();
					if (property(c, SEPARATOR) != null) {
						continue;
					}
				}
				used += (row.isEmpty() ? 0 : hgap) + baseWidth(c);
				row.add(c);
			}
		}
		close(rows, row);
		return rows;
	}

	/** Adds the row (without a trailing separator) and returns the width used by the next, empty one */
	private static long close(List<List<Component>> rows, List<Component> row) {
		while (!row.isEmpty() && property(row.get(row.size() - 1), SEPARATOR) != null) {
			row.remove(row.size() - 1);
		}
		if (!row.isEmpty()) {
			rows.add(row);
		}
		return 0;
	}

	private int height(List<List<Component>> rows) {
		int height = 0;
		for (List<Component> row : rows) {
			height += rowHeight(row) + vgap;
		}
		return rows.isEmpty() ? 0 : height - vgap;
	}

	private static int rowHeight(List<Component> row) {
		int height = 0;
		for (Component c : row) {
			height = Math.max(height, c.getPreferredSize().height);
		}
		return height;
	}

	private static int baseWidth(Component c) {
		Object grow = property(c, GROW);
		return grow instanceof Integer ? (Integer) grow : c.getPreferredSize().width;
	}

	private static Object property(Component c, String key) {
		return c instanceof JComponent ? ((JComponent) c).getClientProperty(key) : null;
	}
}
