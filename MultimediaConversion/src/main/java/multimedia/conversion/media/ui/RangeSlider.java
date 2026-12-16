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

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;

import javax.swing.JComponent;

/** A time line with two handles: drag either of them, or the selected stretch between them as a whole */
final class RangeSlider extends JComponent {

	private static final long serialVersionUID = 1L;
	static final long MIN_LENGTH = 100;
	private static final int PAD = 16;
	private static final int TRACK_Y = 40;
	private static final int TRACK_H = 30;
	private static final Color ACCENT = new Color(255, 138, 40);

	enum Grab {
		NONE, START, END, RANGE
	}

	private final long duration;
	private long start;
	private long end;
	private Grab grab = Grab.NONE;
	private long grabOffset;
	private transient Runnable listener = () -> {
	};

	RangeSlider(long duration) {
		this.duration = Math.max(MIN_LENGTH, duration);
		end = this.duration;
		setPreferredSize(new Dimension(560, TRACK_Y + TRACK_H + 30));
		MouseAdapter mouse = new MouseAdapter() {
			@Override
			public void mousePressed(MouseEvent e) {
				press(e.getX());
			}

			@Override
			public void mouseDragged(MouseEvent e) {
				drag(e.getX());
			}

			@Override
			public void mouseReleased(MouseEvent e) {
				grab = Grab.NONE;
				repaint();
			}

			@Override
			public void mouseMoved(MouseEvent e) {
				Grab over = grabAt(e.getX());
				setCursor(Cursor.getPredefinedCursor(over == Grab.RANGE ? Cursor.MOVE_CURSOR
						: over == Grab.NONE ? Cursor.DEFAULT_CURSOR : Cursor.E_RESIZE_CURSOR));
			}
		};
		addMouseListener(mouse);
		addMouseMotionListener(mouse);
	}

	void onChange(Runnable changed) {
		listener = changed;
	}

	long start() {
		return start;
	}

	long end() {
		return end;
	}

	/** Both ends are kept inside the file and at least {@link #MIN_LENGTH} apart; the start wins */
	void setRange(long newStart, long newEnd) {
		start = Math.max(0, Math.min(newStart, duration - MIN_LENGTH));
		end = Math.min(duration, Math.max(newEnd, start + MIN_LENGTH));
		listener.run();
		repaint();
	}

	private int usable() {
		return Math.max(1, getWidth() - 2 * PAD);
	}

	private int xOf(long millis) {
		return PAD + (int) Math.round((double) millis / duration * usable());
	}

	private long timeAt(int x) {
		return Math.round((double) (x - PAD) / usable() * duration);
	}

	Grab grabAt(int x) {
		int a = xOf(start), b = xOf(end);
		if (Math.abs(x - a) <= 10 && Math.abs(x - a) <= Math.abs(x - b)) {
			return Grab.START;
		}
		if (Math.abs(x - b) <= 10) {
			return Grab.END;
		}
		return x > a && x < b ? Grab.RANGE : Grab.NONE;
	}

	void press(int x) {
		grab = grabAt(x);
		if (grab == Grab.NONE) {
			// a click outside brings the nearest handle there
			grab = x < xOf(start) ? Grab.START : Grab.END;
			drag(x);
		}
		grabOffset = timeAt(x) - start;
	}

	void drag(int x) {
		long t = timeAt(x);
		switch (grab) {
		case START:
			setRange(Math.min(t, end - MIN_LENGTH), end);
			break;
		case END:
			setRange(start, Math.max(t, start + MIN_LENGTH));
			break;
		case RANGE:
			long length = end - start;
			long from = Math.max(0, Math.min(t - grabOffset, duration - length));
			setRange(from, from + length);
			break;
		default:
			break;
		}
	}

	@Override
	protected void paintComponent(Graphics g) {
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		int a = xOf(start), b = xOf(end);
		g2.setColor(new Color(38, 40, 46));
		g2.fill(new RoundRectangle2D.Double(PAD, TRACK_Y, usable(), TRACK_H, 10, 10));
		g2.setColor(new Color(255, 138, 40, 70));
		g2.fillRect(a, TRACK_Y, b - a, TRACK_H);
		g2.setColor(ACCENT);
		g2.setStroke(new BasicStroke(2f));
		g2.drawLine(a, TRACK_Y, b, TRACK_Y);
		g2.drawLine(a, TRACK_Y + TRACK_H, b, TRACK_Y + TRACK_H);
		g2.setColor(new Color(255, 255, 255, 38));
		g2.setStroke(new BasicStroke(1f));
		for (int i = 1; i < 10; i++) {
			int x = PAD + usable() * i / 10;
			g2.drawLine(x, TRACK_Y + TRACK_H - (i == 5 ? 12 : 7), x, TRACK_Y + TRACK_H - 3);
		}
		handle(g2, a, grab == Grab.START);
		handle(g2, b, grab == Grab.END);
		FontMetrics fm = g2.getFontMetrics();
		bubble(g2, fm, a, TimeCode.format(start));
		bubble(g2, fm, b, TimeCode.format(end));
		String length = TimeCode.format(end - start);
		g2.setColor(new Color(160, 164, 172));
		g2.drawString(length, Math.max(PAD, (a + b - fm.stringWidth(length)) / 2), TRACK_Y + TRACK_H + 20);
		g2.dispose();
	}

	private void handle(Graphics2D g2, int x, boolean active) {
		g2.setColor(active ? ACCENT.brighter() : ACCENT);
		g2.fill(new RoundRectangle2D.Double(x - 7, TRACK_Y - 5, 14, TRACK_H + 10, 8, 8));
		g2.setColor(new Color(40, 25, 10, 160));
		g2.drawLine(x - 2, TRACK_Y + 9, x - 2, TRACK_Y + TRACK_H - 9);
		g2.drawLine(x + 2, TRACK_Y + 9, x + 2, TRACK_Y + TRACK_H - 9);
	}

	private void bubble(Graphics2D g2, FontMetrics fm, int x, String text) {
		int w = fm.stringWidth(text) + 14;
		int left = Math.max(2, Math.min(x - w / 2, getWidth() - w - 2));
		g2.setColor(new Color(20, 21, 25));
		g2.fill(new RoundRectangle2D.Double(left, 6, w, 22, 10, 10));
		g2.setColor(new Color(230, 232, 236));
		g2.drawString(text, left + 7, 6 + (22 + fm.getAscent() - fm.getDescent()) / 2);
	}
}
