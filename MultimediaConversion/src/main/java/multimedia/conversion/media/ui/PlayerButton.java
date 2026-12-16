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
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

import javax.swing.JButton;

import various.common.light.i18n.I18n;

/** A flat round button of the player, with its symbol drawn at any scale */
final class PlayerButton extends JButton {

	private static final long serialVersionUID = 1L;

	enum Glyph {
		OPEN, PREVIOUS, PLAY, PAUSE, STOP, NEXT, REPEAT, REPEAT_ONE, VOLUME, MUTED, FULLSCREEN, CONVERT, EXPORT, PLAYLIST, CLOSE, ADD, REMOVE, CLEAR
	}

	private static final Color ACCENT = new Color(255, 138, 40);
	private static final Color INK = new Color(225, 228, 232);

	private Glyph glyph;
	private boolean highlighted;
	private final boolean primary;

	PlayerButton(Glyph glyph, String tipId, int size, Runnable action) {
		this.glyph = glyph;
		primary = glyph == Glyph.PLAY;
		setToolTipText(I18n.t(tipId));
		getAccessibleContext().setAccessibleName(I18n.t(tipId));
		setName(tipId);
		setPreferredSize(new Dimension(size, size));
		setFocusable(false);
		setContentAreaFilled(false);
		setBorderPainted(false);
		setRolloverEnabled(true);
		addActionListener(e -> action.run());
	}

	void show(Glyph newGlyph, String tipId) {
		if (newGlyph != glyph) {
			glyph = newGlyph;
			setName(tipId);
			setToolTipText(I18n.t(tipId));
			repaint();
		}
	}

	void setHighlighted(boolean value) {
		if (value != highlighted) {
			highlighted = value;
			repaint();
		}
	}

	@Override
	protected void paintComponent(Graphics g) {
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		int size = Math.min(getWidth(), getHeight());
		g2.translate((getWidth() - size) / 2.0, (getHeight() - size) / 2.0);
		g2.scale(size / 40.0, size / 40.0);
		boolean hover = isEnabled() && getModel().isRollover();
		if (primary) {
			g2.setColor(!isEnabled() ? new Color(90, 90, 96) : getModel().isPressed() ? ACCENT.darker() : hover ? ACCENT.brighter() : ACCENT);
			g2.fill(new Ellipse2D.Double(1, 1, 38, 38));
			g2.setColor(new Color(28, 28, 32));
		} else {
			if (hover || highlighted) {
				g2.setColor(new Color(255, 255, 255, getModel().isPressed() ? 48 : hover ? 30 : 16));
				g2.fill(new Ellipse2D.Double(1, 1, 38, 38));
			}
			g2.setColor(!isEnabled() ? new Color(130, 130, 136) : highlighted ? ACCENT : INK);
		}
		g2.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		draw(g2);
		g2.dispose();
	}

	private static Path2D poly(double... xy) {
		Path2D.Double p = new Path2D.Double();
		p.moveTo(xy[0], xy[1]);
		for (int i = 2; i < xy.length; i += 2) {
			p.lineTo(xy[i], xy[i + 1]);
		}
		return p;
	}

	private static void solid(Graphics2D g, double... xy) {
		Path2D p = poly(xy);
		p.closePath();
		g.fill(p);
	}

	private void draw(Graphics2D g) {
		switch (glyph) {
		case PLAY:
			solid(g, 15.5, 11, 30, 20, 15.5, 29);
			break;
		case PAUSE:
			g.fill(new RoundRectangle2D.Double(12.5, 11, 5.5, 18, 2, 2));
			g.fill(new RoundRectangle2D.Double(22, 11, 5.5, 18, 2, 2));
			break;
		case STOP:
			g.fill(new RoundRectangle2D.Double(12.5, 12.5, 15, 15, 4, 4));
			break;
		case PREVIOUS:
			solid(g, 28, 11, 16, 20, 28, 29);
			g.fill(new RoundRectangle2D.Double(10.5, 11, 3.5, 18, 2, 2));
			break;
		case NEXT:
			solid(g, 12, 11, 24, 20, 12, 29);
			g.fill(new RoundRectangle2D.Double(26, 11, 3.5, 18, 2, 2));
			break;
		case REPEAT:
		case REPEAT_ONE:
			g.draw(new Arc2D.Double(10, 10, 20, 20, 60, 280, Arc2D.OPEN));
			solid(g, 24, 6, 32, 12, 23, 16);
			if (glyph == Glyph.REPEAT_ONE) {
				g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
				g.drawString("1", 16.5f, 25);
			}
			break;
		case VOLUME:
		case MUTED:
			solid(g, 9, 16, 14, 16, 21, 10, 21, 30, 14, 24, 9, 24);
			if (glyph == Glyph.MUTED) {
				g.draw(poly(25, 16, 33, 24));
				g.draw(poly(33, 16, 25, 24));
			} else {
				g.draw(new Arc2D.Double(16, 13, 14, 14, -55, 110, Arc2D.OPEN));
				g.draw(new Arc2D.Double(10, 7, 26, 26, -55, 110, Arc2D.OPEN));
			}
			break;
		case FULLSCREEN:
			g.draw(poly(10, 16, 10, 10, 16, 10));
			g.draw(poly(24, 10, 30, 10, 30, 16));
			g.draw(poly(30, 24, 30, 30, 24, 30));
			g.draw(poly(16, 30, 10, 30, 10, 24));
			break;
		case OPEN:
			g.draw(poly(9, 29, 9, 11, 17, 11, 20, 15, 31, 15, 31, 29, 9, 29));
			break;
		case CONVERT:
			g.draw(poly(9, 15, 29, 15, 24, 10));
			g.draw(poly(31, 25, 11, 25, 16, 30));
			break;
		case EXPORT:
			g.draw(new Ellipse2D.Double(9, 9, 7, 7));
			g.draw(new Ellipse2D.Double(9, 24, 7, 7));
			g.draw(poly(15.5, 14.5, 31, 28));
			g.draw(poly(15.5, 25.5, 31, 12));
			break;
		case PLAYLIST:
			g.draw(poly(10, 12, 30, 12));
			g.draw(poly(10, 20, 30, 20));
			g.draw(poly(10, 28, 21, 28));
			solid(g, 25, 24.5, 32, 28.5, 25, 32.5);
			break;
		case CLOSE:
			g.draw(poly(13, 13, 27, 27));
			g.draw(poly(27, 13, 13, 27));
			break;
		case ADD:
			g.draw(poly(20, 10, 20, 30));
			g.draw(poly(10, 20, 30, 20));
			break;
		case REMOVE:
			g.draw(poly(10, 20, 30, 20));
			break;
		case CLEAR:
		default:
			g.draw(poly(10, 12, 30, 12));
			g.draw(poly(16, 12, 16, 9, 24, 9, 24, 12));
			g.draw(poly(13, 12, 14.5, 31, 25.5, 31, 27, 12));
			break;
		}
	}
}
