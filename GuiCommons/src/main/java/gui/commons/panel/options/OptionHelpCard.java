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

import static gui.commons.panel.options.OptionHelpGeometry.NONE;
import static gui.commons.panel.options.OptionHelpGeometry.SHADOW;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextPane;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.text.BadLocationException;
import javax.swing.text.JTextComponent;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;

/** The {@link OptionHelp} card: rounded, with a soft shadow, an accent stripe, the title and the scrollable text; resizable by its edges */
final class OptionHelpCard extends JPanel {
	private static final long serialVersionUID = 1L;

	/** What an option shows: a fixed text, or a live one read again every second while the card is shown */
	static final class Entry {
		final String title;
		final String text;
		final Supplier<String> live;
		/** The text has **bold** parts and lines indented with two spaces per level */
		final boolean rich;

		Entry(String title, String text, Supplier<String> live, boolean rich) {
			this.title = title;
			this.text = text;
			this.live = live;
			this.rich = rich;
		}

		String currentText() {
			if (live == null) {
				return text;
			}
			try {
				String value = live.get();
				return value == null ? "" : value;
			} catch (RuntimeException e) {
				return text;
			}
		}
	}

	/** A line of a rich text: its indent level and its parts, the odd ones bold */
	static final class RichLine {
		final int level;
		final List<String> parts;

		RichLine(int level, List<String> parts) {
			this.level = level;
			this.parts = parts;
		}

		boolean isBold(int part) {
			return part % 2 == 1;
		}
	}

	/** Splits a rich text in lines (LF or CRLF); a ** without its pair is kept as text */
	static List<RichLine> parseRich(String text) {
		List<RichLine> lines = new ArrayList<>();
		for (String line : text.split("\r?\n", -1)) {
			int level = 0;
			while (line.startsWith("  ")) {
				line = line.substring(2);
				level++;
			}
			List<String> parts = new ArrayList<>();
			for (String part : line.split("\\*\\*", -1)) {
				parts.add(part);
			}
			if (parts.size() % 2 == 0) {
				// odd number of markers: the last one has no pair
				String last = parts.remove(parts.size() - 1);
				parts.set(parts.size() - 1, parts.get(parts.size() - 1) + "**" + last);
			}
			lines.add(new RichLine(level, parts));
		}
		return lines;
	}

	private final JTextComponent body;
	private final JScrollPane scroll;
	private final boolean rich;
	private String shownText = "";
	private Timer refresher;
	private int dragZone;
	private Point dragStart;
	private Rectangle dragBounds;

	OptionHelpCard(Entry entry, JWindow popup) {
		super(new BorderLayout(0, 6));
		setOpaque(false);
		setBorder(BorderFactory.createEmptyBorder(SHADOW + 12, SHADOW + 18, SHADOW + 12, SHADOW + 14));

		this.rich = entry.rich;
		body = entry.rich ? new JTextPane() : new JTextArea();
		Color foreground = color("Label.foreground", Color.BLACK);
		JLabel title = new JLabel(entry.title);
		Font base = title.getFont();
		title.setFont(base.deriveFont(Font.BOLD, base.getSize2D() + 3f));
		title.setForeground(foreground);

		if (body instanceof JTextArea) {
			((JTextArea) body).setLineWrap(true);
			((JTextArea) body).setWrapStyleWord(true);
		}
		body.setEditable(false);
		body.setOpaque(false);
		body.setForeground(blend(foreground, background(), 0.12));
		body.setFont(base.deriveFont(Font.PLAIN, base.getSize2D() + 1f));
		showText(entry.currentText());
		body.setCaretPosition(0);
		body.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 6));
		body.setHighlighter(null);

		scroll = new JScrollPane(body);
		scroll.setBorder(BorderFactory.createEmptyBorder());
		scroll.setOpaque(false);
		scroll.getViewport().setOpaque(false);
		scroll.getVerticalScrollBar().setUnitIncrement(14);

		add(title, BorderLayout.NORTH);
		add(scroll, BorderLayout.CENTER);

		MouseAdapter mouse = new MouseAdapter() {
			@Override
			public void mouseEntered(MouseEvent e) {
				// the text takes the focus: wheel and keys scroll it
				popup.toFront();
				body.requestFocusInWindow();
			}

			@Override
			public void mouseMoved(MouseEvent e) {
				setCursor(Cursor.getPredefinedCursor(OptionHelpGeometry.cursorFor(zoneAt(e.getPoint()))));
			}

			@Override
			public void mousePressed(MouseEvent e) {
				dragZone = zoneAt(e.getPoint());
				dragStart = e.getLocationOnScreen();
				dragBounds = popup.getBounds();
				body.requestFocusInWindow();
			}

			@Override
			public void mouseDragged(MouseEvent e) {
				if (dragZone == NONE || dragStart == null) {
					return;
				}
				popup.setBounds(OptionHelpGeometry.resize(dragBounds, dragZone, e.getXOnScreen() - dragStart.x, e.getYOnScreen() - dragStart.y));
				popup.validate();
			}

			@Override
			public void mouseReleased(MouseEvent e) {
				dragZone = NONE;
			}
		};
		addMouseListener(mouse);
		addMouseMotionListener(mouse);
		// the edges are over the text too: the same handler serves the whole card
		scroll.addMouseListener(mouse);
		scroll.addMouseMotionListener(mouse);
		body.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseEntered(MouseEvent e) {
				mouse.mouseEntered(e);
			}
		});

		if (entry.live != null) {
			refresher = new Timer(1000, e -> refresh(entry));
			refresher.start();
		}
	}

	/** Shows the new text of a live entry, if it changed, without moving the scroll position */
	void refresh(Entry entry) {
		String text = entry.currentText();
		if (!text.equals(shownText)) {
			Point position = scroll.getViewport().getViewPosition();
			showText(text);
			SwingUtilities.invokeLater(() -> scroll.getViewport().setViewPosition(position));
		}
	}

	JTextComponent body() {
		return body;
	}

	/** Puts the text in the body: as it is, or (rich) with the bold labels and the indented lines */
	private void showText(String text) {
		shownText = text;
		if (!rich) {
			body.setText(text);
			return;
		}
		StyledDocument doc = ((JTextPane) body).getStyledDocument();
		Font font = body.getFont();
		SimpleAttributeSet plain = new SimpleAttributeSet();
		StyleConstants.setFontFamily(plain, font.getFamily());
		StyleConstants.setFontSize(plain, font.getSize());
		StyleConstants.setForeground(plain, body.getForeground());
		SimpleAttributeSet bold = new SimpleAttributeSet(plain);
		StyleConstants.setBold(bold, true);
		StyleConstants.setForeground(bold, color("Label.foreground", body.getForeground()));
		try {
			doc.remove(0, doc.getLength());
			List<RichLine> lines = parseRich(text);
			for (int i = 0; i < lines.size(); i++) {
				RichLine line = lines.get(i);
				int paragraphStart = doc.getLength();
				for (int k = 0; k < line.parts.size(); k++) {
					if (!line.parts.get(k).isEmpty()) {
						doc.insertString(doc.getLength(), line.parts.get(k), line.isBold(k) ? bold : plain);
					}
				}
				if (i < lines.size() - 1) {
					doc.insertString(doc.getLength(), "\n", plain);
				}
				SimpleAttributeSet paragraph = new SimpleAttributeSet();
				StyleConstants.setLeftIndent(paragraph, line.level * 16f);
				StyleConstants.setSpaceBelow(paragraph, 2f);
				doc.setParagraphAttributes(paragraphStart, Math.max(1, doc.getLength() - paragraphStart), paragraph, false);
			}
		} catch (BadLocationException e) {
			body.setText(text.replace("**", ""));
		}
	}

	@Override
	public void removeNotify() {
		if (refresher != null) {
			refresher.stop();
		}
		super.removeNotify();
	}

	private int zoneAt(Point p) {
		return OptionHelpGeometry.zoneAt(p, getWidth(), getHeight());
	}

	private static Color color(String key, Color fallback) {
		Color c = UIManager.getColor(key);
		return c != null ? c : fallback;
	}

	private static Color background() {
		return color("Panel.background", new Color(245, 245, 245));
	}

	static Color blend(Color a, Color b, double amount) {
		return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * amount), (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * amount),
				(int) (a.getBlue() + (b.getBlue() - a.getBlue()) * amount));
	}

	@Override
	protected void paintComponent(Graphics graphics) {
		Graphics2D g = (Graphics2D) graphics.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		int x = SHADOW;
		int y = SHADOW;
		int w = getWidth() - 2 * SHADOW;
		int h = getHeight() - 2 * SHADOW;

		for (int i = SHADOW; i >= 1; i--) {
			g.setColor(new Color(0, 0, 0, 7));
			g.fillRoundRect(x - i, y - i + 2, w + 2 * i, h + 2 * i, 18 + i, 18 + i);
		}
		Color background = background();
		Color foreground = color("Label.foreground", Color.BLACK);
		Color accent = color("Component.accentColor", new Color(0, 150, 136));
		boolean dark = (background.getRed() + background.getGreen() + background.getBlue()) < 384;
		Color card = dark ? blend(background, Color.WHITE, 0.07) : blend(background, Color.WHITE, 0.6);
		g.setColor(card);
		g.fillRoundRect(x, y, w, h, 16, 16);
		g.setColor(new Color(foreground.getRed(), foreground.getGreen(), foreground.getBlue(), 50));
		g.setStroke(new BasicStroke(1f));
		g.drawRoundRect(x, y, w - 1, h - 1, 16, 16);

		// accent stripe on the left edge
		g.setClip(new RoundRectangle2D.Float(x, y, w, h, 16, 16));
		g.setColor(accent);
		g.fillRect(x, y, 5, h);
		g.dispose();
	}
}
