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
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Rectangle;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import com.minhasKamal.ultimateCalculator.CalculatorMainApp;
import com.minhasKamal.ultimateCalculator.mainFrame.UltimateCalculatorFrame;
import com.minhasKamal.ultimateCalculator.utils.fileIO.FileIO;

/** Compound interest mode of Ultimate Calculator: the window that hosts {@link CompoundInterestPanel} */
public class CompoundInterestCalculator extends UltimateCalculatorFrame {

	/***##Constructor##***/
	public CompoundInterestCalculator() {
		initialComponent();
		super.jCBItemMode[7].setSelected(true);
	}

	private void initialComponent() {
		try {
			super.instruction = FileIO.readWholeFile(getClass().getResourceAsStream("/res/txts/" +
					"CompoundInterestInstruction.txt"));
		} catch (Exception e) {
			super.instruction = "EMPTY";
		}

		JFrame frame = super.gui;
		CompoundInterestPanel panel = new CompoundInterestPanel();
		frame.getContentPane().setLayout(new BorderLayout());
		frame.getContentPane().add(panel, BorderLayout.CENTER);
		frame.setTitle(tr("Compound Interest"));
		frame.setResizable(true);
		panel.addPropertyChangeListener("level", event -> fitWindow(frame, panel, false));
		fitWindow(frame, panel, true);
	}

	/**
	 * Sizes the window to the panel's preferred size for the current level. Changing level only grows the window, so a
	 * size chosen by the user is kept; the window never leaves the screen. The base frame fits its window to the content
	 * when the panel is added, and pins the minimum size to that fit: the minimum is set afterwards, so it wins.
	 */
	private static void fitWindow(JFrame frame, CompoundInterestPanel panel, boolean opening) {
		Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
		Dimension content = panel.getPreferredSize();
		Insets insets = frame.getInsets();
		int menuHeight = frame.getJMenuBar() == null ? 0 : frame.getJMenuBar().getPreferredSize().height;
		int wantedWidth = content.width + insets.left + insets.right;
		int wantedHeight = content.height + insets.top + insets.bottom + menuHeight;
		final int width = Math.min(Math.max(opening ? 0 : frame.getWidth(), wantedWidth), screen.width - 20);
		final int height = Math.min(Math.max(opening ? 0 : frame.getHeight(), wantedHeight), screen.height - 20);
		frame.setSize(width, height);
		SwingUtilities.invokeLater(() -> {
			frame.setSize(width, height);
			frame.setMinimumSize(new Dimension(Math.min(880, width), Math.min(540, height)));
			if (opening) {
				frame.setLocationRelativeTo(CalculatorMainApp.parentCallerFrame);
			}
		});
	}

	/********* Main Method *********/
	public static void main(String args[]) {
		/*// Set the NIMBUS look and feel //*/
		try {
			UIManager.setLookAndFeel("javax.swing.plaf.nimbus.NimbusLookAndFeel");
		} catch (Exception ex) {
			// do nothing if operation is unsuccessful
		}

		/* Create */
		new CompoundInterestCalculator();
	}
}
