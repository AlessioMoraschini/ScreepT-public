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
package com.minhasKamal.ultimateCalculator.calculators;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.minhasKamal.ultimateCalculator.calculators.advancedCalculator.AdvancedCalculatorOperation;
import com.minhasKamal.ultimateCalculator.calculators.advancedCalculator.AdvancedCalculatorOperationsExecutor;
import com.minhasKamal.ultimateCalculator.calculators.baseCalculator.BaseCalculatorOperation;
import com.minhasKamal.ultimateCalculator.calculators.dateCalculator.DateCalculatorOperation;
import com.minhasKamal.ultimateCalculator.calculators.equationCalculator.EquationSovlerOperation;
import com.minhasKamal.ultimateCalculator.calculators.primeNumberHunter.PrimeNumberHunterOperation;

/** Arithmetic engines of the calculators (no windows involved). */
public class CalculatorsLogicTest {

	@Test
	public void baseCalculatorArithmeticInEveryBase() {
		BaseCalculatorOperation b = new BaseCalculatorOperation();
		// 1 binary, 2 octal, 3 decimal, 4 hexadecimal
		assertEquals("1000", b.operation(1, "101", "11", "+"));
		assertEquals("10", b.operation(1, "101", "11", "-"));
		assertEquals("1111", b.operation(1, "101", "11", "x"));
		assertEquals("24", b.operation(2, "17", "5", "+"));
		assertEquals("12", b.operation(2, "17", "5", "-"));
		assertEquals("113", b.operation(2, "17", "5", "*"));
		assertEquals("3", b.operation(2, "17", "5", "/"));
		assertEquals("29", b.operation(3, "25", "4", "+"));
		assertEquals("21", b.operation(3, "25", "4", "-"));
		assertEquals("100", b.operation(3, "25", "4", "x"));
		assertEquals("6", b.operation(3, "25", "4", "/"));
		assertEquals("29", b.operation(4, "1F", "A", "+"));
		assertEquals("15", b.operation(4, "1F", "A", "-"));
		assertEquals("136", b.operation(4, "1F", "A", "x"));
		assertEquals("3", b.operation(4, "1F", "A", "/"));
	}

	@Test
	public void baseConversionsAgreeWithIntegerParsing() {
		BaseCalculatorOperation b = new BaseCalculatorOperation();
		int[] radix = { 0, 2, 8, 10, 16 };
		for (int value : new int[] { 1, 7, 25, 31, 255, 1000, 4095 }) {
			for (int from = 1; from <= 4; from++) {
				for (int to = 1; to <= 4; to++) {
					String src = Integer.toString(value, radix[from]).toUpperCase();
					String expected = Integer.toString(value, radix[to]).toUpperCase();
					assertEquals(src + " " + from + "->" + to, expected, b.conversion(from, to, src).toUpperCase());
				}
			}
		}
	}

	@Test
	public void baseConversionsKeepEveryDigit() {
		BaseCalculatorOperation b = new BaseCalculatorOperation();
		java.math.BigInteger big = new java.math.BigInteger("123456789012345678901234567890");
		assertEquals(big.toString(2), b.conversion(3, 1, big.toString()));
		assertEquals(big.toString(8), b.conversion(3, 2, big.toString()));
		assertEquals(big.toString(16).toUpperCase(), b.conversion(3, 4, big.toString()));
		assertEquals(big.toString(), b.conversion(4, 3, big.toString(16).toUpperCase()));
		assertEquals(big.toString(), b.conversion(1, 3, big.toString(2)));
		assertEquals("FF", b.conversion(3, 4, "255"));
	}

	@Test
	public void baseArithmeticDoesNotOverflowAndRefusesDivisionByZero() {
		BaseCalculatorOperation b = new BaseCalculatorOperation();
		java.math.BigInteger nine = new java.math.BigInteger("9999999999999999999");
		assertEquals(nine.multiply(nine).toString(), b.operation(3, nine.toString(), nine.toString(), "x"));
		assertEquals(nine.add(nine).toString(), b.operation(3, nine.toString(), nine.toString(), "+"));
		assertEquals("", b.operation(3, "5", "0", "/"));
	}

	@Test
	public void unparsableBaseValuesStayUnchanged() {
		BaseCalculatorOperation b = new BaseCalculatorOperation();
		assertEquals("12.5", b.conversion(3, 1, "12.5"));
		assertEquals("12.5", b.operation(3, "12.5", "1", "+"));
	}

	@Test
	public void advancedBinaryAndUnaryOperators() {
		AdvancedCalculatorOperation o = new AdvancedCalculatorOperation();
		assertEquals(10.0, Double.parseDouble(o.operation("7", "3", "+")), 0);
		assertEquals(4.0, Double.parseDouble(o.operation("7", "3", "-")), 0);
		assertEquals(21.0, Double.parseDouble(o.operation("7", "3", "x")), 0);
		assertEquals(7.0 / 3, Double.parseDouble(o.operation("7", "3", "/")), 1e-12);
		assertEquals(343.0, Double.parseDouble(o.operation("7", "3", "^")), 1e-9);
		assertEquals(35.0, Double.parseDouble(o.operation("7", "3", "C")), 1e-9);
		assertEquals(210.0, Double.parseDouble(o.operation("7", "3", "P")), 1e-9);
		assertEquals(1.0, Double.parseDouble(o.operation("7", "3", "mod")), 1e-9);
		assertEquals("", o.operation("7", "3", "unknown"));
		assertEquals(3.0, Double.parseDouble(o.operation("9", "sqrt")), 1e-12);
		assertEquals(Math.cbrt(9), Double.parseDouble(o.operation("9", "cbrt")), 1e-9);
		assertEquals("362880", o.operation("9", "fact"));
		assertEquals(81.0, Double.parseDouble(o.operation("9", "sqre")), 0);
		assertEquals(729.0, Double.parseDouble(o.operation("9", "cube")), 0);
		assertEquals(Math.sin(Math.toRadians(9)), Double.parseDouble(o.operation("9", "sin")), 1e-9);
		assertEquals(Math.cos(Math.toRadians(9)), Double.parseDouble(o.operation("9", "cos")), 1e-9);
		assertEquals(Math.tan(Math.toRadians(9)), Double.parseDouble(o.operation("9", "tan")), 1e-9);
		assertEquals(Math.log10(9), Double.parseDouble(o.operation("9", "log")), 1e-9);
		assertEquals(Math.log(9), Double.parseDouble(o.operation("9", "ln")), 1e-9);
	}

	@Test
	public void infixEvaluationRespectsPrecedence() {
		AdvancedCalculatorOperationsExecutor e = new AdvancedCalculatorOperationsExecutor();
		assertEquals(200.099, Double.parseDouble(e.infixEvaluation("1.099 + 223 - 12 x 2 ")), 1e-9);
		assertEquals(14.0, Double.parseDouble(e.infixEvaluation("2 + 3 x 4 ")), 1e-9);
	}

	/** 8 - 3 - 2 gave 7 and 8 / 4 / 2 gave 4: equal operations were done starting from the last one */
	@Test
	public void equalOperationsGoFromLeftToRight() {
		AdvancedCalculatorOperationsExecutor e = new AdvancedCalculatorOperationsExecutor();
		String[][] cases = { { "8 - 3 - 2 ", "3" }, { "8 / 4 / 2 ", "1" }, { "10 - 4 + 3 - 2 ", "7" }, { "12 / 2 x 3 ", "18" }, { "2 x 9 mod 4 ", "2" },
				{ "2 ^ 3 ^ 2 ", "512" }, { "- 5 + 3 ", "-2" }, { "2 x ( - 3 + 1 ) ", "-4" }, { "- 2 ^ 2 ", "-4" }, { "sin sqrt 900 ", "0.5" }, { "0.1 + 0.2 ", "0.3" },
				{ "20 - 2 x 3 - 4 ", "10" }, { "30 sin ", "0.5" }, { "sin 180 ", "0" }, { "30 C 2 ", "435" }, { "25 P 2 ", "600" }, { "52 C 5 ", "2598960" } };
		for (String[] c : cases) {
			assertEquals(c[0], c[1], e.infixEvaluation(c[0]));
		}
		assertEquals(1.5511210043330986E25, Double.parseDouble(e.infixEvaluation("fact 25 ")), 1e12);
		assertEquals("not an angle", Math.sinh(1), Double.parseDouble(e.infixEvaluation("sinh 1 ")), 1e-12);
		java.util.Random random = new java.util.Random(5);
		for (int i = 0; i < 2000; i++) { // against the same expression done with exact numbers
			StringBuilder text = new StringBuilder();
			java.math.BigDecimal sum = java.math.BigDecimal.ZERO;
			for (int j = 0; j < 6; j++) {
				int a = 1 + random.nextInt(99), b = 1 + random.nextInt(9);
				boolean minus = j > 0 && random.nextBoolean(), product = random.nextBoolean();
				text.append(j == 0 ? "" : minus ? "- " : "+ ").append(a).append(' ').append(product ? "x " + b + " " : "");
				java.math.BigDecimal part = java.math.BigDecimal.valueOf(product ? a * b : a);
				sum = minus ? sum.subtract(part) : sum.add(part);
			}
			assertEquals(text.toString(), sum.toPlainString(), e.infixEvaluation(text.toString()));
		}
	}

	@Test
	public void equationSolvers() {
		EquationSovlerOperation e = new EquationSovlerOperation();
		// x + y = 3, x - y = 1
		assertArrayEquals(new String[] { "2", "1" }, e.AXBYC("1", "1", "3", "1", "-1", "1"));
		// the window shows ax2 + bx = c: x^2 - 3x = -2
		assertArrayEquals(new String[] { "2", "1" }, e.AX2BXC("1", "-3", "-2"));
		assertArrayEquals(new String[] { "1", "-3" }, e.AX2BXC("1", "2", "3"));
		// x^2 = -1: complex roots
		String[] complex = e.AX2BXC("1", "0", "-1");
		assertEquals(2, complex.length);
		assertTrue(complex[0].contains("i") && complex[1].contains("i"));
		// the cubic form is ax^3 + bx^2 + cx = d: x^3 - 6x^2 + 11x = 6 has the roots 1, 2, 3
		String[] roots = e.AX3BX2CXD("1", "-6", "11", "6");
		java.util.List<Double> found = new java.util.ArrayList<Double>();
		for (String r : roots)
			found.add(Double.parseDouble(r));
		java.util.Collections.sort(found);
		assertEquals(java.util.Arrays.asList(1.0, 2.0, 3.0), found);
		// without real solutions the answer says so
		assertTrue(e.AX3BX2CXD("1", "0", "1", "-5")[0] != null);
	}

	/** Third degree: the solution was looked for in steps of 0.001, x^3 = 2 had "no real solution" */
	@Test
	public void everyThirdDegreeEquationHasItsSolutions() {
		EquationSovlerOperation e = new EquationSovlerOperation();
		String[] cube = e.AX3BX2CXD("1", "0", "0", "2");
		assertEquals(Math.cbrt(2), com.minhasKamal.ultimateCalculator.utils.NumberText.parse(cube[0], '#'), 1e-9);
		assertTrue(cube[1], cube[1].endsWith(" i"));
		assertArrayEquals("one simple and two equal", new String[] { "-1", "2", "2" }, e.AX3BX2CXD("1", "-3", "0", "-4"));
		assertArrayEquals(new String[] { "0", "0", "0" }, e.AX3BX2CXD("5", "0", "0", "0"));
		assertArrayEquals("not of third degree", new String[] { "1", "-3", "" }, e.AX3BX2CXD("0", "1", "2", "3"));
		java.util.Random random = new java.util.Random(3);
		for (int i = 0; i < 2000; i++) {
			int[] roots = { random.nextInt(41) - 20, random.nextInt(41) - 20, random.nextInt(41) - 20 };
			int a = 1 + random.nextInt(5);
			long b = -a * (roots[0] + roots[1] + roots[2]), c = a * (roots[0] * roots[1] + roots[1] * roots[2] + roots[0] * roots[2]);
			long d = a * roots[0] * roots[1] * roots[2];
			java.util.List<String> want = new java.util.ArrayList<String>(), got = new java.util.ArrayList<String>(java.util.Arrays.asList(e.AX3BX2CXD("" + a, "" + b, "" + c, "" + d)));
			for (int root : roots) {
				want.add("" + root);
			}
			java.util.Collections.sort(want);
			java.util.Collections.sort(got);
			assertEquals(a + "x3 + " + b + "x2 + " + c + "x = " + d, want, got);
		}
	}

	/** A comma in the numbers and the exact fraction of a long result */
	@Test
	public void systemsShowNumbersAsTheyAreWritten() {
		EquationSovlerOperation e = new EquationSovlerOperation();
		assertArrayEquals(new String[] { "2", "1" }, e.AXBYC("0,5", "1", "2", "1", "-1", "1"));
		String x = e.AXBYC("3", "0", "1", "0", "1", "2")[0];
		assertTrue(x, x.endsWith("(1/3)"));
	}

	@Test
	public void primeHunter() {
		PrimeNumberHunterOperation p = new PrimeNumberHunterOperation();
		assertEquals("2, 3, 5, 7, 11, 13, 17, 19, 23, 29, End.", p.primeNumberFinder(1, 30));
		assertEquals("the range is normalised when reversed", p.primeNumberFinder(1, 30), p.primeNumberFinder(30, 1).replace("the range is normalised when reversed", ""));
		assertEquals("503, 509, 521, 523, End.", p.primeNumberFinder(500, 540));
		assertEquals("No Number Found!", p.primeNumberFinder(0, 1));
		assertEquals(3, p.charNumber("a b c d", ' '));
	}

	@Test
	public void dateDifference() {
		DateCalculatorOperation d = new DateCalculatorOperation();
		String same = d.Date(1, 1, 2000, 1, 1, 2000);
		assertTrue(same, same.contains("0Y"));
		String r = d.Date(15, 6, 1990, 20, 7, 2020);
		assertTrue(r, r.contains("30Y") && r.contains("1M"));
	}

	/** Months were taken as 30 days and a day was added: 7 answers out of 10 were wrong, the same date gave 1 month and 29 days */
	@Test
	public void dateDifferenceFollowsTheCalendar() {
		DateCalculatorOperation d = new DateCalculatorOperation();
		assertEquals("0Y, 0M, 0D.", d.Date(31, 12, 2026, 31, 12, 2026).trim());
		assertEquals("0Y, 11M, 30D.", d.Date(1, 1, 2026, 31, 12, 2026).trim());
		assertEquals("0Y, 0M, 2D.", d.Date(28, 2, 2024, 1, 3, 2024).trim());
		assertEquals("in any order", "0Y, 0M, 1D.", d.Date(1, 1, 2027, 31, 12, 2026).trim());
		java.util.Random random = new java.util.Random(7);
		for (int i = 0; i < 2000; i++) {
			java.time.LocalDate a = java.time.LocalDate.ofEpochDay(random.nextInt(40000));
			java.time.LocalDate b = a.plusDays(random.nextInt(9000));
			java.time.Period p = java.time.Period.between(a, b);
			assertEquals(a + " " + b, p.getYears() + "Y, " + p.getMonths() + "M, " + p.getDays() + "D.",
					d.Date(a.getDayOfMonth(), a.getMonthValue(), a.getYear(), b.getDayOfMonth(), b.getMonthValue(), b.getYear()).trim());
		}
	}

	@Test
	public void parallelPlanesAndRootsFarApartAreNotMadeOfRounding() {
		EquationSovlerOperation e = new EquationSovlerOperation();
		String none = com.minhasKamal.ultimateCalculator.utils.CalculatorText.tr("No Answer!");
		assertArrayEquals(new String[] { none, none, none }, e.AXBYCZD("0.1", "0.2", "0.3", "1", "0.2", "0.4", "0.6", "3", "0.7", "0.1", "0.9", "2"));
		assertArrayEquals(new String[] { none, none, none }, e.AXBYCZD("0.1", "0.2", "0.3", "1", "0.3", "0.6", "0.9", "5", "0.7", "0.1", "0.9", "2"));
		assertArrayEquals(new String[] { none, none }, e.AXBYC("0.1", "0.3", "1", "0.3", "0.9", "1"));
		assertArrayEquals("big whole numbers have their solution", new String[] { "-1", "1" }, e.AXBYC("1000001", "1000000", "-1", "1000000", "999999", "-1"));
		for (String b : new String[] { "-100000000", "100000000" }) {
			String[] x = e.AX2BXC("1", b, "-1");
			double first = com.minhasKamal.ultimateCalculator.utils.NumberText.parse(x[0], '#'), second = com.minhasKamal.ultimateCalculator.utils.NumberText.parse(x[1], '#');
			assertTrue("the larger one first", first > second);
			assertEquals(1e-8, Math.min(Math.abs(first), Math.abs(second)), 1e-14);
		}
		assertArrayEquals(new String[] { "0", "-5" }, e.AX2BXC("1", "5", "0"));
		assertArrayEquals(new String[] { "2", "-2" }, e.AX2BXC("1", "0", "4"));
	}
}
