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
package gui.commons.panel.options;

import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;

/**
 * Geometry of the {@link OptionHelp} card, without Swing state: its size on a monitor, where it goes next to the option, the
 * resize zones of its edges and the bounds while an edge is dragged.
 */
final class OptionHelpGeometry {

	static final int SHADOW = 7;
	static final int EDGE = 7;
	static final Dimension MIN_SIZE = new Dimension(240, 150);

	static final int NONE = 0;
	static final int W = 1;
	static final int E = 2;
	static final int N = 4;
	static final int S = 8;

	private OptionHelpGeometry() {
	}

	/** The monitor area without the task bar (insets may be null) */
	static Rectangle usable(Rectangle screen, Insets insets) {
		if (insets == null) {
			return new Rectangle(screen);
		}
		return new Rectangle(screen.x + insets.left, screen.y + insets.top, screen.width - insets.left - insets.right,
				screen.height - insets.top - insets.bottom);
	}

	/** About a quarter of the monitor (a third of its height for live texts), never less than the minimum nor more than the monitor */
	static Dimension cardSize(Rectangle screen, boolean live) {
		int width = Math.max(MIN_SIZE.width, screen.width / 4) + 2 * SHADOW;
		int height = Math.max(MIN_SIZE.height, live ? screen.height / 3 : screen.height / 4) + 2 * SHADOW;
		return new Dimension(Math.min(width, screen.width), Math.min(height, screen.height));
	}

	/** Below the option (above it when there is no room), a third of the card left of the pointer, always inside the monitor */
	static Point place(Rectangle screen, Rectangle anchor, Point pointer, Dimension size) {
		Point from = pointer != null ? pointer : anchor.getLocation();
		int x = from.x - size.width / 3;
		int y = anchor.y + anchor.height - SHADOW + 4;
		if (y + size.height > screen.y + screen.height) {
			y = anchor.y - size.height + SHADOW - 4;
		}
		x = Math.max(screen.x, Math.min(x, screen.x + screen.width - size.width));
		y = Math.max(screen.y, Math.min(y, screen.y + screen.height - size.height));
		return new Point(x, y);
	}

	/** Which edges of a card of the given size are under the point (a W/E/N/S mask) */
	static int zoneAt(Point p, int width, int height) {
		int zone = NONE;
		int left = SHADOW;
		int top = SHADOW;
		int right = width - SHADOW;
		int bottom = height - SHADOW;
		if (p.x >= left - 2 && p.x <= left + EDGE) {
			zone |= W;
		}
		if (p.x >= right - EDGE && p.x <= right + 2) {
			zone |= E;
		}
		if (p.y >= top - 2 && p.y <= top + EDGE) {
			zone |= N;
		}
		if (p.y >= bottom - EDGE && p.y <= bottom + 2) {
			zone |= S;
		}
		return zone;
	}

	static int cursorFor(int zone) {
		switch (zone) {
		case W:
			return Cursor.W_RESIZE_CURSOR;
		case E:
			return Cursor.E_RESIZE_CURSOR;
		case N:
			return Cursor.N_RESIZE_CURSOR;
		case S:
			return Cursor.S_RESIZE_CURSOR;
		case W | N:
			return Cursor.NW_RESIZE_CURSOR;
		case E | N:
			return Cursor.NE_RESIZE_CURSOR;
		case W | S:
			return Cursor.SW_RESIZE_CURSOR;
		case E | S:
			return Cursor.SE_RESIZE_CURSOR;
		default:
			return Cursor.DEFAULT_CURSOR;
		}
	}

	/** Bounds of the card while the edges of the zone are dragged by dx/dy: the opposite edges stay, the minimum size holds */
	static Rectangle resize(Rectangle start, int zone, int dx, int dy) {
		Rectangle r = new Rectangle(start);
		if ((zone & E) != 0) {
			r.width = Math.max(MIN_SIZE.width, start.width + dx);
		}
		if ((zone & S) != 0) {
			r.height = Math.max(MIN_SIZE.height, start.height + dy);
		}
		if ((zone & W) != 0) {
			int width = Math.max(MIN_SIZE.width, start.width - dx);
			r.x = start.x + start.width - width;
			r.width = width;
		}
		if ((zone & N) != 0) {
			int height = Math.max(MIN_SIZE.height, start.height - dy);
			r.y = start.y + start.height - height;
			r.height = height;
		}
		return r;
	}
}
