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

import java.text.DecimalFormatSymbols;

import org.junit.Test;

public class NumberTextTest {

	@Test
	public void bothSeparatorsAreAccepted() {
		assertEquals(1.5, NumberText.parse("1,5"), 1e-12);
		assertEquals(1.5, NumberText.parse("1.5"), 1e-12);
		assertEquals(1234.56, NumberText.parse("1.234,56"), 1e-12);
		assertEquals(-3.25, NumberText.parse(" -3,25 "), 1e-12);
	}

	@Test(expected = NumberFormatException.class)
	public void textIsRejected() {
		NumberText.parse("abc");
	}

	@Test
	public void outputHasNoScientificNotation() {
		String tiny = NumberText.format(0.0000254);
		assertFalse(tiny, tiny.contains("E"));
		assertEquals(0.0000254, NumberText.parse(tiny), 1e-15);
		String huge = NumberText.format(123456789012.5);
		assertFalse(huge, huge.contains("E"));
	}

	@Test
	public void outputUsesTheLocaleSeparatorAndNoTrailingZeros() {
		char separator = DecimalFormatSymbols.getInstance().getDecimalSeparator();
		assertEquals("100", NumberText.format(100.0));
		assertEquals("2" + separator + "5", NumberText.format(2.5));
		assertEquals("0", NumberText.format(-0.0));
	}

	@Test
	public void thousandsSeparatorOfTheSystemLocale() {
		assertEquals(10000, NumberText.parse("10.000", '.'), 1e-9);
		assertEquals(1234567, NumberText.parse("1.234.567", '.'), 1e-9);
		assertEquals(10000.5, NumberText.parse("10.000,5", '.'), 1e-9);
		assertEquals(10.0, NumberText.parse("10.000", ','), 1e-9);
		assertEquals(1.5, NumberText.parse("1.5", '.'), 1e-9);
		assertEquals(1234.56, NumberText.parse("1234.56", '.'), 1e-9);
	}
}
