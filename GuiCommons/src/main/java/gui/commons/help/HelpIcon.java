/**
 *  Copyright (C) 2019-2026 AM-Design-Development - (Alessio Moraschini)
 *  Licensed under the Apache License, Version 2.0
 */
package gui.commons.help;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.GlyphVector;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;

import javax.swing.Icon;

/** The mark of the help: a light blue disc with a white question mark, drawn so it stays sharp at any size */
public class HelpIcon implements Icon {

	private static final Color BLUE = new Color(0x2F9BFF);

	private final int size;

	public HelpIcon(int size) {
		this.size = size;
	}

	@Override
	public void paintIcon(Component c, Graphics g, int x, int y) {
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		g2.setColor(c == null || c.isEnabled() ? BLUE : Color.GRAY);
		g2.fill(new Ellipse2D.Float(x, y, size, size));
		// centered on the shape of the glyph, not on the metrics of the font
		GlyphVector mark = new Font(Font.SANS_SERIF, Font.BOLD, Math.round(size * 0.74f)).createGlyphVector(g2.getFontRenderContext(), "?");
		Rectangle2D box = mark.getVisualBounds();
		g2.setColor(Color.WHITE);
		g2.fill(mark.getOutline((float) (x + (size - box.getWidth()) / 2 - box.getX()), (float) (y + (size - box.getHeight()) / 2 - box.getY())));
		g2.dispose();
	}

	@Override
	public int getIconWidth() {
		return size;
	}

	@Override
	public int getIconHeight() {
		return size;
	}
}
