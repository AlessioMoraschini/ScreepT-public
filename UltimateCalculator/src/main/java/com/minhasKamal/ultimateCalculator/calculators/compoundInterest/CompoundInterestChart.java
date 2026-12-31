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
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Font;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.swing.JComponent;
import javax.swing.UIManager;

import com.minhasKamal.ultimateCalculator.calculators.compoundInterest.CompoundInterestResult.YearPoint;
import com.minhasKamal.ultimateCalculator.utils.CalculatorTheme;

/**
 * Balance over the years: invested capital and interest stacked as two washes, the balance as a line, and the real
 * (inflation adjusted) value as a third line. Hover shows a crosshair and a tooltip with every visible series; the
 * legend toggles series on click.
 */
@SuppressWarnings("serial")
final class CompoundInterestChart extends JComponent {

	enum Series {
		INVESTED("Invested"), INTEREST("Interest"), BALANCE("Balance"), REAL("Real value");

		final String label;

		Series(String label) {
			this.label = label;
		}
	}

	/** Chart colors: the reference palette (dataviz skill), light and dark steps of the same slots */
	private static final class Palette {
		final Color surface, ink, secondary, grid, baseline, hairline, invested, interest, real;

		private Palette(Color surface, Color ink, Color secondary, Color grid, Color baseline, Color hairline,
				Color invested, Color interest, Color real) {
			this.surface = surface;
			this.ink = ink;
			this.secondary = secondary;
			this.grid = grid;
			this.baseline = baseline;
			this.hairline = hairline;
			this.invested = invested;
			this.interest = interest;
			this.real = real;
		}

		static Palette current() {
			if (CalculatorTheme.isDarkLaf()) {
				return new Palette(hex(0x191919), hex(0xefefef), hex(0x9c9c9c), hex(0x303030), hex(0x474747),
						new Color(255, 255, 255, 26), hex(0x338ced), hex(0xe76624), hex(0x00a888));
			}
			return new Palette(hex(0xffffff), hex(0x191919), hex(0x666666), hex(0xe7e7e7), hex(0xc2c2c2),
					new Color(11, 11, 11, 26), hex(0x257de0), hex(0xf47230), hex(0x00b894));
		}

		Color of(Series series) {
			switch (series) {
			case INVESTED:
				return invested;
			case INTEREST:
				return interest;
			case REAL:
				return real;
			default:
				return ink;
			}
		}

		private static Color hex(int rgb) {
			return new Color(rgb);
		}
	}

	private static final int LEFT = 74;
	private static final int RIGHT = 18;
	private static final int TOP = 44;
	private static final int BOTTOM = 40;
	private static final float LINE_WIDTH = 2f;
	private static final int WASH_ALPHA = 36;

	private CompoundInterestResult result;
	private boolean realShown;
	private final Set<Series> hidden = EnumSet.noneOf(Series.class);
	private final Map<Series, Rectangle> legendHits = new EnumMap<Series, Rectangle>(Series.class);
	private int hoverYear = -1;
	// value range of the plot, set by paintAxes before the series are drawn
	private double scaleLow;
	private double scaleHigh;

	CompoundInterestChart() {
		setOpaque(true);
		setPreferredSize(new Dimension(560, 340));
		setMinimumSize(new Dimension(320, 220));
		addMouseMotionListener(new MouseMotionAdapter() {
			@Override
			public void mouseMoved(MouseEvent event) {
				onMouseMoved(event.getPoint());
			}
		});
		addMouseListener(new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent event) {
				onClick(event.getPoint());
			}

			@Override
			public void mouseExited(MouseEvent event) {
				hoverYear = -1;
				setCursor(Cursor.getDefaultCursor());
				repaint();
			}
		});
	}

	/** Shows a new simulation; the real value series is listed only when inflation is in use */
	void show(CompoundInterestResult result, boolean realShown) {
		this.result = result;
		this.realShown = realShown;
		hoverYear = -1;
		repaint();
	}

	private List<Series> available() {
		List<Series> list = new ArrayList<Series>();
		for (Series series : Series.values()) {
			if (series != Series.REAL || realShown) {
				list.add(series);
			}
		}
		return list;
	}

	private double valueOf(Series series, YearPoint point) {
		switch (series) {
		case INVESTED:
			return point.getInvested();
		case INTEREST:
		case BALANCE:
			return point.getBalance();
		default:
			return point.getRealBalance();
		}
	}

	private double tooltipValueOf(Series series, YearPoint point) {
		return series == Series.INTEREST ? point.getInterest() : valueOf(series, point);
	}

	@Override
	protected void paintComponent(Graphics graphics) {
		Graphics2D g = (Graphics2D) graphics.create();
		try {
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			Palette palette = Palette.current();
			g.setColor(palette.surface);
			g.fillRect(0, 0, getWidth(), getHeight());
			g.setFont(baseFont());
			paintLegend(g, palette);
			if (result == null) {
				return;
			}
			Rectangle plot = plotArea();
			paintAxes(g, palette, plot);
			if (visibleSeries().isEmpty()) {
				centered(g, palette.secondary, tr("Select a series in the legend"), plot);
				return;
			}
			paintAreas(g, palette, plot);
			paintLines(g, palette, plot);
			if (hoverYear >= 0) {
				paintHover(g, palette, plot);
			}
		} finally {
			g.dispose();
		}
	}

	private Rectangle plotArea() {
		return new Rectangle(LEFT, TOP, Math.max(1, getWidth() - LEFT - RIGHT), Math.max(1, getHeight() - TOP - BOTTOM));
	}

	/** The component font, or the look and feel label font when the component has none yet */
	private Font baseFont() {
		Font font = getFont();
		if (font == null) {
			font = UIManager.getFont("Label.font");
		}
		return font != null ? font : new Font(Font.SANS_SERIF, Font.PLAIN, 12);
	}

	private int years() {
		return result.getPoints().size() - 1;
	}

	/** Axis range covers every series, hidden ones included, so the scale stays still when the legend toggles */
	private double[] valueRange() {
		double min = 0;
		double max = 0;
		for (YearPoint point : result.getPoints()) {
			for (Series series : available()) {
				double value = valueOf(series, point);
				min = Math.min(min, value);
				max = Math.max(max, value);
			}
		}
		if (max - min <= 0) {
			max = min + 1;
		}
		return new double[] { min, max };
	}

	/** Step 1, 2, 5 or 10 times a power of ten, the smallest that gives about {@code ticks} intervals */
	static double niceStep(double range, int ticks) {
		double raw = Math.max(range, 1e-9) / ticks;
		double magnitude = Math.pow(10, Math.floor(Math.log10(raw)));
		double normalized = raw / magnitude;
		double nice = normalized <= 1 ? 1 : normalized <= 2 ? 2 : normalized <= 5 ? 5 : 10;
		return nice * magnitude;
	}

	private double yOf(double value, double min, double max, Rectangle plot) {
		return plot.y + plot.height * (1 - (value - min) / (max - min));
	}

	private double xOf(int year, Rectangle plot) {
		return plot.x + plot.width * (double) year / Math.max(1, years());
	}

	private void paintAxes(Graphics2D g, Palette palette, Rectangle plot) {
		FontMetrics metrics = g.getFontMetrics();
		double[] range = valueRange();
		double step = niceStep(range[1] - range[0], 5);
		double low = Math.floor(range[0] / step) * step;
		double high = Math.ceil(range[1] / step) * step;
		if (high <= low) {
			high = low + step;
		}

		g.setColor(palette.secondary);
		for (double tick = low; tick <= high + step / 2; tick += step) {
			int y = (int) Math.round(yOf(tick, low, high, plot));
			g.setColor(palette.grid);
			g.drawLine(plot.x, y, plot.x + plot.width, y);
			String label = CompoundInterestFormat.compact(tick);
			g.setColor(palette.secondary);
			g.drawString(label, plot.x - 8 - metrics.stringWidth(label), y + metrics.getAscent() / 2 - 2);
		}

		int yearStep = (int) Math.max(1, Math.round(niceStep(years(), 6)));
		for (int year = 0; year <= years(); year += yearStep) {
			int x = (int) Math.round(xOf(year, plot));
			String label = String.valueOf(year);
			g.setColor(palette.secondary);
			g.drawString(label, x - metrics.stringWidth(label) / 2, plot.y + plot.height + metrics.getAscent() + 6);
		}
		String axisTitle = tr("Years");
		g.drawString(axisTitle, plot.x + plot.width - metrics.stringWidth(axisTitle),
				plot.y + plot.height + metrics.getAscent() + 22);

		g.setColor(palette.baseline);
		g.drawLine(plot.x, plot.y + plot.height, plot.x + plot.width, plot.y + plot.height);
		scaleLow = low;
		scaleHigh = high;
	}

	private Path2D.Double curve(Series series, Rectangle plot) {
		Path2D.Double path = new Path2D.Double();
		List<YearPoint> points = result.getPoints();
		for (int i = 0; i < points.size(); i++) {
			double x = xOf(points.get(i).getYear(), plot);
			double y = yOf(valueOf(series, points.get(i)), scaleLow, scaleHigh, plot);
			if (i == 0) {
				path.moveTo(x, y);
			} else {
				path.lineTo(x, y);
			}
		}
		return path;
	}

	private void paintAreas(Graphics2D g, Palette palette, Rectangle plot) {
		List<YearPoint> points = result.getPoints();
		double zero = yOf(0, scaleLow, scaleHigh, plot);
		if (!hidden.contains(Series.INVESTED)) {
			Path2D.Double wash = curve(Series.INVESTED, plot);
			wash.lineTo(xOf(points.get(points.size() - 1).getYear(), plot), zero);
			wash.lineTo(xOf(0, plot), zero);
			wash.closePath();
			g.setColor(withAlpha(palette.invested, WASH_ALPHA));
			g.fill(wash);
		}
		if (!hidden.contains(Series.INTEREST)) {
			Path2D.Double band = curve(Series.BALANCE, plot);
			for (int i = points.size() - 1; i >= 0; i--) {
				band.lineTo(xOf(points.get(i).getYear(), plot), yOf(points.get(i).getInvested(), scaleLow, scaleHigh, plot));
			}
			band.closePath();
			g.setColor(withAlpha(palette.interest, WASH_ALPHA));
			g.fill(band);
		}
	}

	private void paintLines(Graphics2D g, Palette palette, Rectangle plot) {
		g.setStroke(new BasicStroke(LINE_WIDTH, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		for (Series series : new Series[] { Series.INVESTED, Series.REAL, Series.BALANCE }) {
			if (!hidden.contains(series) && available().contains(series)) {
				g.setColor(palette.of(series));
				g.draw(curve(series, plot));
			}
		}
	}

	private void paintHover(Graphics2D g, Palette palette, Rectangle plot) {
		YearPoint point = result.getPoints().get(hoverYear);
		double x = xOf(point.getYear(), plot);
		g.setStroke(new BasicStroke(1f));
		g.setColor(palette.baseline);
		g.drawLine((int) Math.round(x), plot.y, (int) Math.round(x), plot.y + plot.height);

		List<Series> visible = visibleSeries();
		for (Series series : visible) {
			double y = yOf(valueOf(series, point), scaleLow, scaleHigh, plot);
			g.setColor(palette.surface);
			g.fill(new Ellipse2D.Double(x - 5, y - 5, 10, 10));
			g.setColor(palette.of(series));
			g.fill(new Ellipse2D.Double(x - 4, y - 4, 8, 8));
		}
		paintTooltip(g, palette, plot, visible, point, x);
	}

	private List<Series> visibleSeries() {
		List<Series> visible = new ArrayList<Series>();
		for (Series series : available()) {
			if (!hidden.contains(series)) {
				visible.add(series);
			}
		}
		return visible;
	}

	private void paintTooltip(Graphics2D g, Palette palette, Rectangle plot, List<Series> visible, YearPoint point,
			double x) {
		FontMetrics metrics = g.getFontMetrics();
		int pad = 8;
		int lineHeight = metrics.getHeight() + 4;
		Font bold = baseFont().deriveFont(Font.BOLD);
		int valueWidth = 0;
		int nameWidth = 0;
		for (Series series : visible) {
			valueWidth = Math.max(valueWidth, g.getFontMetrics(bold).stringWidth(CompoundInterestFormat.money(tooltipValueOf(series, point))));
			nameWidth = Math.max(nameWidth, metrics.stringWidth(tr(series.label)));
		}
		int width = Math.max(metrics.stringWidth(tr("Year") + " " + point.getYear()), 16 + valueWidth + 8 + nameWidth);
		int height = lineHeight * (visible.size() + 1) + pad;
		width += pad * 2;

		int tx = (int) Math.round(x) + 14;
		if (tx + width > getWidth() - 4) {
			tx = (int) Math.round(x) - 14 - width;
		}
		int ty = plot.y + 4;
		RoundRectangle2D.Double box = new RoundRectangle2D.Double(tx, ty, width, height, 8, 8);
		g.setColor(palette.surface);
		g.fill(box);
		g.setColor(palette.hairline);
		g.draw(box);

		int baseline = ty + pad + metrics.getAscent();
		g.setColor(palette.secondary);
		g.drawString(tr("Year") + " " + point.getYear(), tx + pad, baseline - 2);
		for (Series series : visible) {
			baseline += lineHeight;
			g.setColor(palette.of(series));
			g.setStroke(new BasicStroke(LINE_WIDTH, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.drawLine(tx + pad, baseline - metrics.getAscent() / 2 - 1, tx + pad + 12, baseline - metrics.getAscent() / 2 - 1);
			String value = CompoundInterestFormat.money(tooltipValueOf(series, point));
			g.setFont(bold);
			g.setColor(palette.ink);
			int valueX = tx + pad + 16;
			g.drawString(value, valueX, baseline);
			g.setFont(baseFont());
			g.setColor(palette.secondary);
			g.drawString(tr(series.label), valueX + valueWidth + 8, baseline);
		}
	}

	private void paintLegend(Graphics2D g, Palette palette) {
		FontMetrics metrics = g.getFontMetrics();
		legendHits.clear();
		int x = LEFT;
		int y = 14;
		for (Series series : available()) {
			boolean on = !hidden.contains(series);
			Color color = on ? palette.of(series) : palette.grid;
			int textWidth = metrics.stringWidth(tr(series.label));
			g.setColor(color);
			if (series == Series.INVESTED || series == Series.INTEREST) {
				g.fill(new RoundRectangle2D.Double(x, y - 2, 10, 10, 2, 2));
			} else {
				g.setStroke(new BasicStroke(LINE_WIDTH, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				g.drawLine(x, y + 3, x + 12, y + 3);
			}
			g.setColor(palette.secondary);
			g.drawString(tr(series.label), x + 16, y + 8);
			legendHits.put(series, new Rectangle(x, y - 4, 16 + textWidth + 14, 20));
			x += 16 + textWidth + 26;
		}
	}

	private void centered(Graphics2D g, Color color, String text, Rectangle plot) {
		FontMetrics metrics = g.getFontMetrics();
		g.setColor(color);
		g.drawString(text, plot.x + (plot.width - metrics.stringWidth(text)) / 2, plot.y + plot.height / 2);
	}

	private void onMouseMoved(Point point) {
		boolean overLegend = false;
		for (Rectangle hit : legendHits.values()) {
			overLegend |= hit.contains(point);
		}
		setCursor(Cursor.getPredefinedCursor(overLegend ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));

		int year = -1;
		Rectangle plot = plotArea();
		if (result != null && plot.contains(point)) {
			year = (int) Math.round((point.x - plot.x) * (double) years() / plot.width);
			year = Math.max(0, Math.min(years(), year));
		}
		if (year != hoverYear) {
			hoverYear = year;
			repaint();
		}
	}

	private void onClick(Point point) {
		for (Map.Entry<Series, Rectangle> hit : legendHits.entrySet()) {
			if (hit.getValue().contains(point)) {
				if (!hidden.remove(hit.getKey())) {
					hidden.add(hit.getKey());
				}
				repaint();
				return;
			}
		}
	}

	private static Color withAlpha(Color color, int alpha) {
		return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
	}
}
