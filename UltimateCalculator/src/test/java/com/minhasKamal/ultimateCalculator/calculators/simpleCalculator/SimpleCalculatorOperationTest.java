package com.minhasKamal.ultimateCalculator.calculators.simpleCalculator;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SimpleCalculatorOperationTest {

	private final SimpleCalculatorOperation operation = new SimpleCalculatorOperation();

	@Test
	public void resultsAreWrittenAsPeopleWriteThem() {
		assertEquals("56", operation.operation("7", "8", "x"));
		assertEquals("0.3", operation.operation("0.1", "0.2", "+"));
		assertEquals("0", operation.operation("5", "5", "-"));
		assertEquals("0.333333333333333", operation.operation("1", "3", "/"));
		assertEquals("1024", operation.operation("2", "10", "^"));
		assertEquals("-2.5", operation.operation("-5", "2", "/"));
		assertEquals("1.0E300", operation.operation("10", "300", "^"));
	}

	@Test
	public void squareRootOfNothingIsNothing() {
		assertEquals("", operation.sqrt(""));
		assertEquals("3", operation.sqrt("9"));
	}
}
