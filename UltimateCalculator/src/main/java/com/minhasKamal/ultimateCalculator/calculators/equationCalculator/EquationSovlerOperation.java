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
/**
 * Developers: Minhas Kamal(BSSE-0509)
 * Date: 13-Dec-2013
**/

package com.minhasKamal.ultimateCalculator.calculators.equationCalculator;

import static com.minhasKamal.ultimateCalculator.utils.CalculatorText.tr;

import com.minhasKamal.ultimateCalculator.notifications.message.Message;
import com.minhasKamal.ultimateCalculator.utils.NumberText;

/** Solves the four forms shown in the window: the last coefficient is always the one after the equal sign */
public class EquationSovlerOperation {

	/** Below this part of the numbers in play a value is only what the rounding left */
	private static final double NOISE = 1e-11;
	/** The same for a determinant: products and differences only, big whole numbers must not be taken for noise */
	private static final double DETERMINANT_NOISE = 1e-14;

	/** ax + by = c, two times */
	public String[] AXBYC(String a1, String b1, String c1, String a2, String b2, String c2) {
		double[] n = numbers(a1, b1, c1, a2, b2, c2);
		if (n == null) {
			return new String[2];
		}
		double divisor = n[0] * n[4] - n[3] * n[1];
		if (Math.abs(divisor) <= DETERMINANT_NOISE * (Math.abs(n[0] * n[4]) + Math.abs(n[3] * n[1]))) {
			return new String[] { tr("No Answer!"), tr("No Answer!") };
		}
		return new String[] { ratio(n[2] * n[4] - n[5] * n[1], divisor), ratio(n[0] * n[5] - n[3] * n[2], divisor) };
	}

	/** ax + by + cz = d, three times */
	public String[] AXBYCZD(String a1, String b1, String c1, String d1, String a2, String b2, String c2, String d2, String a3,
			String b3, String c3, String d3) {
		double[] n = numbers(a1, b1, c1, d1, a2, b2, c2, d2, a3, b3, c3, d3);
		if (n == null) {
			return new String[3];
		}
		double divisor = determinant(n, 0, 1, 2);
		double size = 0;
		for (int i = 0; i < 3; i++) {
			for (int j = 0; j < 3; j++) {
				size += i == j ? 0 : Math.abs(n[i] * n[4 + j] * n[11 - i - j]);
			}
		}
		if (Math.abs(divisor) <= DETERMINANT_NOISE * size) {
			return new String[] { tr("No Answer!"), tr("No Answer!"), tr("No Answer!") };
		}
		return new String[] { ratio(determinant(n, 3, 1, 2), divisor), ratio(determinant(n, 0, 3, 2), divisor),
				ratio(determinant(n, 0, 1, 3), divisor) };
	}

	/** ax2 + bx = c */
	public String[] AX2BXC(String a, String b, String c) {
		double[] n = numbers(a, b, c);
		return n == null ? new String[2] : quadratic(n[0], n[1], -n[2]);
	}

	/** ax3 + bx2 + cx = d */
	public String[] AX3BX2CXD(String a, String b, String c, String d) {
		double[] n = numbers(a, b, c, d);
		if (n == null) {
			return new String[3];
		}
		if (n[0] == 0) {
			String[] two = quadratic(n[1], n[2], -n[3]);
			return new String[] { two[0], two[1], "" };
		}
		double b1 = n[1] / n[0], c1 = n[2] / n[0], d1 = -n[3] / n[0];
		double root = realRoot(b1, c1, d1);
		double rest = c1 + (b1 + root) * root;
		String[] others = quadratic(1, b1 + root, Math.abs(rest) <= NOISE * (Math.abs(c1) + Math.abs((b1 + root) * root)) ? 0 : rest);
		return new String[] { NumberText.format(root), others[0], others[1] };
	}

	/** The solutions of ax2 + bx + c = 0; with a = 0 there is only one */
	private static String[] quadratic(double a, double b, double c) {
		if (a == 0) {
			return new String[] { b == 0 ? tr("No Answer!") : ratio(-c, b), "" };
		}
		double discriminant = b * b - 4 * a * c;
		if (Math.abs(discriminant) <= NOISE * (b * b + Math.abs(4 * a * c))) {
			discriminant = 0; // two equal solutions
		}
		double middle = -b / (2 * a);
		double distance = Math.sqrt(Math.abs(discriminant)) / Math.abs(2 * a);
		if (discriminant < 0) {
			String real = middle == 0 ? "" : NumberText.format(middle);
			String imaginary = NumberText.format(distance) + " i";
			return new String[] { real.isEmpty() ? imaginary : real + " + " + imaginary, real.isEmpty() ? "-" + imaginary : real + " - " + imaginary };
		}
		// far from each other the small one is not a difference, that would be only rounding: the two multiplied are c / a
		double big = middle + (middle < 0 ? -distance : distance);
		double small = big == 0 || c == 0 ? 0 : c / (a * big);
		return new String[] { NumberText.format(middle < 0 ? small : big), NumberText.format(middle < 0 ? big : small) };
	}

	/** A real solution of x3 + bx2 + cx + d = 0 (there is always one), never one of two equal ones: those lose half of the digits */
	private static double realRoot(double b, double c, double d) {
		double p = c - b * b / 3;
		double q = 2 * b * b * b / 27 - b * c / 3 + d;
		double discriminant = q * q / 4 + p * p * p / 27;
		double t;
		if (discriminant > 0) {
			double larger = Math.cbrt(-q / 2 - Math.signum(q) * Math.sqrt(discriminant));
			t = q == 0 ? 0 : larger - p / (3 * larger);
		} else if (p == 0) {
			t = 0;
		} else {
			double radius = Math.sqrt(-p / 3);
			t = (q > 0 ? -2 : 2) * radius * Math.cos(Math.acos(Math.min(1, Math.abs(q) / (2 * radius * radius * radius))) / 3);
		}
		double x = t - b / 3;
		for (int i = 0; i < 4; i++) { // the last digits
			double slope = (3 * x + 2 * b) * x + c;
			double step = slope == 0 ? 0 : (((x + b) * x + c) * x + d) / slope;
			if (Math.abs(step) < 1e-6 * (1 + Math.abs(x))) {
				x -= step;
			}
		}
		double whole = Math.rint(x);
		return Math.abs(x - whole) <= NOISE * (1 + Math.abs(b) + Math.abs(x)) ? whole : x;
	}

	/** The number and, when it is not a short one and comes from whole numbers, the fraction: 0.3333333333 (1/3) */
	private static String ratio(double above, double below) {
		double value = above / below;
		String text = NumberText.format(value);
		boolean isShort = Math.abs(value * 1000 - Math.rint(value * 1000)) < NOISE;
		if (isShort || above != Math.rint(above) || below != Math.rint(below) || Math.max(Math.abs(above), Math.abs(below)) > 1e6) {
			return text;
		}
		long top = Math.abs((long) above), bottom = Math.abs((long) below), a = top, b = bottom;
		while (b != 0) {
			long rest = a % b;
			a = b;
			b = rest;
		}
		return text + " (" + (value < 0 ? "-" : "") + top / a + "/" + bottom / a + ")";
	}

	/** Of the columns i, j, k of the three rows of four numbers */
	private static double determinant(double[] n, int i, int j, int k) {
		return n[i] * (n[4 + j] * n[8 + k] - n[4 + k] * n[8 + j]) - n[j] * (n[4 + i] * n[8 + k] - n[4 + k] * n[8 + i])
				+ n[k] * (n[4 + i] * n[8 + j] - n[4 + j] * n[8 + i]);
	}

	/** null, after telling it, when a text is not a number */
	private static double[] numbers(String... texts) {
		double[] numbers = new double[texts.length];
		try {
			for (int i = 0; i < texts.length; i++) {
				numbers[i] = NumberText.parse(texts[i]);
			}
			return numbers;
		} catch (NumberFormatException e) {
			new Message("The input is not valid.\nUse numbers only.", 420);
			return null;
		}
	}
}
