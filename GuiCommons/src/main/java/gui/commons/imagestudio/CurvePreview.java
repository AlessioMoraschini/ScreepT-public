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

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.util.function.DoubleSupplier;

import javax.swing.JComponent;
import javax.swing.Timer;
import javax.swing.UIManager;

import gui.commons.frameutils.frame.arch.ToolStyle;

/** Small graph of how strong the effect is (y) along one cycle (x), with a dot where the preview is now */
final class CurvePreview extends JComponent {

	private static final long serialVersionUID = 1L;

	private AnimationCurve curve = AnimationCurve.COSINE;
	private double speed = 1;
	private DoubleSupplier position;
	private final Timer ticker = new Timer(80, e -> {
		if (isShowing() && position != null) {
			repaint();
		}
	});

	CurvePreview() {
		setOpaque(false);
		setPreferredSize(new Dimension(160, 54));
		setMinimumSize(new Dimension(40, 40));
	}

	/** @param speed how many times the shape repeats along the graph (cycles in the loop) */
	void setCurve(AnimationCurve curve, double speed) {
		this.curve = curve;
		this.speed = speed;
		repaint();
	}

	/** @param loopPosition position in the whole loop (0..1) now, or null for no dot */
	void setPosition(DoubleSupplier loopPosition) {
		this.position = loopPosition;
	}

	@Override
	public void addNotify() {
		super.addNotify();
		ticker.start();
	}

	@Override
	public void removeNotify() {
		ticker.stop();
		super.removeNotify();
	}

	@Override
	protected void paintComponent(Graphics graphics) {
		Graphics2D g = (Graphics2D) graphics.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		Color fore = UIManager.getColor("Label.foreground") == null ? Color.GRAY : UIManager.getColor("Label.foreground");
		int pad = 6;
		int w = getWidth() - 2 * pad;
		int h = getHeight() - 2 * pad;
		if (w < 10 || h < 10) {
			g.dispose();
			return;
		}
		g.setColor(ToolStyle.withAlpha(fore, 14));
		g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
		g.setColor(ToolStyle.withAlpha(fore, 50));
		g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
		g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[] { 2f, 3f }, 0f));
		g.drawLine(pad, pad + h / 2, pad + w, pad + h / 2);
		g.drawLine(pad + w / 2, pad, pad + w / 2, pad + h);
		// as many times as the speed repeats inside one loop (slow ones show a part of it)
		int repeats = Math.max(1, (int) Math.round(speed));
		Path2D line = new Path2D.Double();
		int steps = Math.max(60, w);
		for (int i = 0; i <= steps; i++) {
			double x = i / (double) steps;
			double p = x * repeats;
			double k = curve.at(p - Math.floor(p >= repeats ? p - 1e-9 : p));
			double px = pad + x * w;
			double py = pad + h - k * h;
			if (i == 0) {
				line.moveTo(px, py);
			} else {
				line.lineTo(px, py);
			}
		}
		g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.setColor(ToolStyle.BLUE);
		g.draw(line);
		if (position != null) {
			double p = position.getAsDouble();
			double x = p * repeats;
			double local = x - Math.floor(x);
			double px = pad + p * w;
			double py = pad + h - curve.at(local) * h;
			g.setColor(ToolStyle.ORANGE);
			g.fillOval((int) Math.round(px) - 4, (int) Math.round(py) - 4, 8, 8);
		}
		g.dispose();
	}
}
