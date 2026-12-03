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

import java.math.BigDecimal;
import java.math.MathContext;
import java.text.DecimalFormatSymbols;

/**
 * Numbers typed and shown by the calculators, for any locale: the input accepts both separators ("1.234,56" and
 * "1234.56" are the same amount), the output never uses scientific notation.
 */
public final class NumberText {

	private static final int SIGNIFICANT_DIGITS = 10;

	private NumberText() {
	}

	/** Throws NumberFormatException when the text is not a finite number */
	public static double parse(String text) {
		return parse(text, DecimalFormatSymbols.getInstance().getGroupingSeparator());
	}

	/**
	 * As parse(String), with the grouping separator given. Without a comma, a dot followed by exactly three digits in
	 * every group is thousands when the grouping separator is the dot: "10.000" is ten thousand, "1.5" is one and a half.
	 */
	public static double parse(String text, char grouping) {
		String value = text.trim().replace(" ", "");
		if (value.indexOf(',') >= 0) {
			value = value.replace(".", "").replace(',', '.');
		} else if (grouping == '.' && value.matches("-?[0-9]{1,3}([.][0-9]{3})+")) {
			value = value.replace(".", "");
		}
		double parsed = Double.parseDouble(value);
		if (Double.isNaN(parsed) || Double.isInfinite(parsed)) {
			throw new NumberFormatException(text);
		}
		return parsed;
	}

	/** Ten significant digits, plain notation, with the decimal separator of the system locale */
	public static String format(double value) {
		if (Double.isNaN(value) || Double.isInfinite(value)) {
			return "";
		}
		String plain = new BigDecimal(value).round(new MathContext(SIGNIFICANT_DIGITS)).stripTrailingZeros()
				.toPlainString();
		if (plain.equals("-0")) {
			return "0";
		}
		char separator = DecimalFormatSymbols.getInstance().getDecimalSeparator();
		return separator == '.' ? plain : plain.replace('.', separator);
	}
}
