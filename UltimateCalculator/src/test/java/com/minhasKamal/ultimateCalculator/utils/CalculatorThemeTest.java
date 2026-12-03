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
package com.minhasKamal.ultimateCalculator.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Color;

import javax.swing.UIManager;

import org.junit.After;
import org.junit.Test;

/** The theme helpers, under a light and under a dark look and feel (only UIManager values are involved). */
public class CalculatorThemeTest {

	private static final Color DARK_PANEL = new Color(0x2b2d30);

	@After
	public void restore() {
		UIManager.put("Panel.background", null);
		UIManager.put("Label.foreground", null);
	}

	@Test
	public void lightLookKeepsTheOriginalInk() {
		UIManager.put("Panel.background", Color.WHITE);
		assertFalse(CalculatorTheme.isDarkLaf());
		Color original = new Color(24, 23, 25);
		assertEquals(original, CalculatorTheme.ink(original));
	}

	@Test
	public void darkLookReplacesTheInkWithTheThemeText() {
		UIManager.put("Panel.background", DARK_PANEL);
		assertTrue(CalculatorTheme.isDarkLaf());
		Color original = new Color(24, 23, 25);
		assertEquals(UIManager.getColor("Label.foreground"), CalculatorTheme.ink(original));
		assertFalse(original.equals(CalculatorTheme.ink(original)));
		UIManager.put("Label.foreground", Color.WHITE);
		assertEquals(Color.WHITE, CalculatorTheme.ink(original));
	}
}
