/**
 *
 * =======================================================================================
 *  Copyright (C) 2019-2020
 *
 *  AM-Design-Development - (Alessio Moraschini)
 * =======================================================================================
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
package various.common.light.gui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.util.Arrays;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JPasswordField;

import various.common.light.i18n.I18n;

/**
 * A small "Vault" button inside a password field, that fills the field with a password taken from somewhere else. Where
 * from is decided by the application, which {@link #register registers} a {@link Source} once: a field only calls
 * {@link #install}. With no source registered the button stays hidden.
 */
public final class PasswordPicker {

	public interface Source {
		/** Lets the user choose a password. Called on the Swing thread; null if nothing was chosen. */
		char[] pick(Component owner);
	}

	private static volatile Source source;
	private static final int SIZE = 22;

	private PasswordPicker() {
	}

	public static void register(Source newSource) {
		source = newSource;
	}

	public static JButton install(JPasswordField field) {
		return install(field, chosen -> field.setText(new String(chosen)));
	}

	/** @param insert receives the chosen password; the array is blanked right after */
	public static JButton install(JPasswordField field, Consumer<char[]> insert) {
		JButton button = button(field, insert);
		field.setLayout(new TrailingLayout(button));
		field.add(button);
		Insets margin = field.getMargin();
		int room = button.getPreferredSize().width + 4;
		field.setMargin(margin == null ? new Insets(0, 0, 0, room) : new Insets(margin.top, margin.left, margin.bottom, margin.right + room));
		return button;
	}

	/**
	 * The same button on its own, for the caller to lay out next to {@code field} (beside a generator button, for instance).
	 * @param insert receives the chosen password; the array is blanked right after
	 */
	public static JButton button(JPasswordField field, Consumer<char[]> insert) {
		JButton button = new Chip(I18n.t("picker.label"));
		button.setName("passwordPicker");
		button.setToolTipText(I18n.t("picker.tooltip"));
		button.setFocusable(false);
		button.setBorder(null);
		button.setBorderPainted(false);
		button.setContentAreaFilled(false);
		button.setMargin(new Insets(0, 0, 0, 0));
		button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		button.addActionListener(e -> {
			Source current = source;
			if (current == null || !field.isEnabled() || !field.isEditable()) {
				return;
			}
			char[] chosen = current.pick(field);
			if (chosen != null) {
				try {
					insert.accept(chosen);
				} finally {
					Arrays.fill(chosen, '\0');
				}
				field.requestFocusInWindow();
			}
		});
		button.setEnabled(field.isEnabled());
		field.addPropertyChangeListener("enabled", e -> button.setEnabled(field.isEnabled()));
		return button;
	}

	/** Keeps the button against the right edge of the field, whatever its size */
	private static final class TrailingLayout implements LayoutManager {
		private final JButton button;

		TrailingLayout(JButton button) {
			this.button = button;
		}

		@Override
		public void layoutContainer(Container parent) {
			button.setVisible(source != null);
			int h = Math.min(SIZE, parent.getHeight());
			int w = button.getPreferredSize().width;
			button.setBounds(parent.getWidth() - w - 3, (parent.getHeight() - h) / 2, w, h);
		}

		@Override
		public Dimension preferredLayoutSize(Container parent) {
			return null;
		}

		@Override
		public Dimension minimumLayoutSize(Container parent) {
			return null;
		}

		@Override
		public void addLayoutComponent(String name, Component comp) {
			// one fixed child
		}

		@Override
		public void removeLayoutComponent(Component comp) {
			// one fixed child
		}
	}

	/** A safe and a word on an amber pill, drawn: it has to read as a button, and the modules that show it need no image */
	static final class Chip extends JButton {
		private static final long serialVersionUID = 1L;
		private static final Color AMBER = new Color(232, 160, 36);
		private final String label;

		Chip(String label) {
			this.label = label;
			setRolloverEnabled(true);
		}

		@Override
		public Dimension getPreferredSize() {
			return new Dimension(30 + getFontMetrics(labelFont()).stringWidth(label), SIZE);
		}

		private java.awt.Font labelFont() {
			java.awt.Font base = getFont() == null ? new java.awt.Font("Dialog", java.awt.Font.PLAIN, 12) : getFont();
			return base.deriveFont(java.awt.Font.BOLD, 11f);
		}

		@Override
		protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
			Color color = isEnabled() ? AMBER : new Color(150, 150, 150);
			int w = getWidth(), h = getHeight();
			boolean hot = isEnabled() && getModel().isRollover();
			g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), hot ? 85 : 42));
			g.fillRoundRect(0, 0, w - 1, h - 1, 10, 10);
			g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), hot ? 255 : 170));
			g.setStroke(new BasicStroke(1f));
			g.drawRoundRect(0, 0, w - 1, h - 1, 10, 10);
			// the safe
			int top = (h - 13) / 2;
			g.setColor(color);
			g.setStroke(new BasicStroke(1.4f));
			g.drawRoundRect(7, top, 13, 11, 3, 3);
			g.drawOval(10, top + 3, 5, 5);
			g.drawLine(17, top + 4, 17, top + 7);
			g.drawLine(9, top + 12, 9, top + 13);
			g.drawLine(18, top + 12, 18, top + 13);
			g.setFont(labelFont());
			java.awt.FontMetrics fm = g.getFontMetrics();
			g.drawString(label, 24, (h + fm.getAscent() - fm.getDescent()) / 2);
			g.dispose();
		}
	}
}
