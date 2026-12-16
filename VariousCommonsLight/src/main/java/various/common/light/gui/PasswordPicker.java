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

import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JPasswordField;

import various.common.light.i18n.I18n;

/**
 * A small key button inside a password field, that fills the field with a password taken from somewhere else. Where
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
		JButton button = new JButton(new KeyIcon());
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
		field.setLayout(new TrailingLayout(button));
		field.add(button);
		Insets margin = field.getMargin();
		field.setMargin(margin == null ? new Insets(0, 0, 0, SIZE) : new Insets(margin.top, margin.left, margin.bottom, margin.right + SIZE));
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
			button.setBounds(parent.getWidth() - SIZE - 3, (parent.getHeight() - h) / 2, SIZE, h);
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

	/** An amber key, drawn: no image file needed by the modules that show it */
	static final class KeyIcon implements Icon {
		@Override
		public int getIconWidth() {
			return 16;
		}

		@Override
		public int getIconHeight() {
			return 16;
		}

		@Override
		public void paintIcon(Component c, Graphics g0, int x, int y) {
			Graphics2D g = (Graphics2D) g0.create();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
			g.translate(x, y);
			g.setColor(c.isEnabled() ? new Color(232, 160, 36) : new Color(150, 150, 150));
			g.setStroke(new BasicStroke(2.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.drawOval(1, 4, 7, 7);
			g.drawLine(8, 8, 15, 8);
			g.drawLine(12, 8, 12, 11);
			g.drawLine(15, 8, 15, 12);
			g.dispose();
		}
	}
}
