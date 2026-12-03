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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Compound interest engine checked against closed-form values (no windows involved). */
public class CompoundInterestOperationTest {

	private static final double DELTA = 0.001;

	private static CompoundInterestPlan plan(double principal, double rate, int years) {
		CompoundInterestPlan plan = new CompoundInterestPlan();
		plan.setPrincipal(principal);
		plan.setAnnualRatePercent(rate);
		plan.setYears(years);
		return plan;
	}

	@Test
	public void annualCompoundingMatchesClosedForm() {
		CompoundInterestResult result = CompoundInterestOperation.compute(plan(1000, 5, 10));
		assertEquals(1000 * Math.pow(1.05, 10), result.getFinal().getBalance(), DELTA);
		assertEquals(1000, result.getFinal().getInvested(), DELTA);
	}

	@Test
	public void monthlyCompoundingMatchesClosedForm() {
		CompoundInterestPlan plan = plan(1000, 5, 10);
		plan.setCompoundsPerYear(12);
		assertEquals(1647.0095, CompoundInterestOperation.compute(plan).getFinal().getBalance(), DELTA);
	}

	@Test
	public void continuousCompoundingMatchesExponential() {
		CompoundInterestPlan plan = plan(1000, 5, 10);
		plan.setContinuous(true);
		assertEquals(1000 * Math.exp(0.5), CompoundInterestOperation.compute(plan).getFinal().getBalance(), DELTA);
	}

	@Test
	public void monthlyContributionsAtEndOfPeriodFollowAnnuity() {
		CompoundInterestPlan plan = plan(0, 12, 1);
		plan.setCompoundsPerYear(12);
		plan.setContribution(100);
		plan.setContributionsPerYear(12);
		CompoundInterestResult result = CompoundInterestOperation.compute(plan);
		assertEquals(100 * (Math.pow(1.01, 12) - 1) / 0.01, result.getFinal().getBalance(), DELTA);
		assertEquals(1200, result.getFinal().getInvested(), DELTA);
	}

	@Test
	public void contributionsAtStartOfPeriodEarnOneMoreStep() {
		CompoundInterestPlan plan = plan(0, 12, 1);
		plan.setCompoundsPerYear(12);
		plan.setContribution(100);
		plan.setContributionsPerYear(12);
		plan.setContributeAtStart(true);
		double atStart = CompoundInterestOperation.compute(plan).getFinal().getBalance();
		assertEquals(100 * (Math.pow(1.01, 12) - 1) / 0.01 * 1.01, atStart, DELTA);
	}

	@Test
	public void yearlyContributionsWithoutRateAreSummed() {
		CompoundInterestPlan plan = plan(0, 0, 5);
		plan.setContribution(1200);
		plan.setContributionsPerYear(1);
		CompoundInterestResult result = CompoundInterestOperation.compute(plan);
		assertEquals(6000, result.getFinal().getBalance(), DELTA);
		assertEquals(6000, result.getFinal().getInvested(), DELTA);
	}

	@Test
	public void feesReduceEveryYearAndAreCounted() {
		CompoundInterestPlan plan = plan(1000, 0, 2);
		plan.setFeePercent(1);
		CompoundInterestResult result = CompoundInterestOperation.compute(plan);
		assertEquals(1000 * 0.99 * 0.99, result.getFinal().getBalance(), DELTA);
		assertEquals(1000 - 980.1, result.getFinal().getFeesPaid(), DELTA);
	}

	@Test
	public void inflationDeflatesTheBalance() {
		CompoundInterestPlan plan = plan(1000, 5, 10);
		plan.setInflationPercent(2);
		CompoundInterestResult result = CompoundInterestOperation.compute(plan);
		assertEquals(result.getFinal().getBalance() / Math.pow(1.02, 10), result.getFinal().getRealBalance(), DELTA);
	}

	@Test
	public void taxAppliesOnlyToGains() {
		CompoundInterestPlan plan = plan(1000, 5, 10);
		plan.setTaxPercent(26);
		CompoundInterestResult result = CompoundInterestOperation.compute(plan);
		double gain = result.getFinal().getBalance() - 1000;
		assertEquals(0.26 * gain, result.getTaxAmount(), DELTA);
		assertEquals(result.getFinal().getBalance() - 0.26 * gain, result.getNetAfterTax(), DELTA);
	}

	@Test
	public void lossesPayNoTax() {
		CompoundInterestPlan plan = plan(1000, -2, 3);
		plan.setTaxPercent(26);
		assertEquals(0, CompoundInterestOperation.compute(plan).getTaxAmount(), DELTA);
	}

	@Test
	public void effectiveRateAndDoublingTime() {
		CompoundInterestPlan plan = plan(1000, 12, 1);
		plan.setCompoundsPerYear(12);
		CompoundInterestResult result = CompoundInterestOperation.compute(plan);
		assertEquals(Math.pow(1.01, 12) - 1, result.getEffectiveAnnualRate(), 1e-9);
		assertEquals(Math.log(2) / Math.log(1.05), CompoundInterestOperation.compute(plan(1000, 5, 1))
				.getDoublingYears(), 1e-9);
		assertTrue(Double.isNaN(CompoundInterestOperation.compute(plan(1000, 0, 1)).getDoublingYears()));
	}

	@Test
	public void oneSnapshotPerYearPlusStart() {
		CompoundInterestResult result = CompoundInterestOperation.compute(plan(1000, 5, 7));
		assertEquals(8, result.getPoints().size());
		assertEquals(0, result.getPoints().get(0).getYear());
		assertEquals(1000, result.getPoints().get(0).getBalance(), DELTA);
	}

	@Test
	public void sensitivityCentreEqualsPlainComputation() {
		CompoundInterestPlan plan = plan(1000, 5, 10);
		plan.setTaxPercent(26);
		double[][] grid = CompoundInterestOperation.netBalanceGrid(plan, new double[] { -1, 0, 1 }, new int[] { 10 });
		assertEquals(CompoundInterestOperation.compute(plan).getNetAfterTax(), grid[0][1], DELTA);
	}

	@Test
	public void validationRejectsOutOfRangeInput() {
		assertNull(CompoundInterestOperation.validate(plan(1000, 5, 10)));
		assertNotNull(CompoundInterestOperation.validate(plan(1000, 5, 0)));
		assertNotNull(CompoundInterestOperation.validate(plan(-1, 5, 10)));
		assertNotNull(CompoundInterestOperation.validate(plan(1000, 5, 101)));
	}

	@Test
	public void parsesBothDecimalSeparators() {
		assertEquals(1234.56, CompoundInterestOperation.parseDecimal("1.234,56"), 1e-9);
		assertEquals(1234.56, CompoundInterestOperation.parseDecimal("1234.56"), 1e-9);
		assertEquals(1.5, CompoundInterestOperation.parseDecimal(" 1,5 "), 1e-9);
	}

	@Test(expected = NumberFormatException.class)
	public void rejectsNonNumbers() {
		CompoundInterestOperation.parseDecimal("abc");
	}
}
