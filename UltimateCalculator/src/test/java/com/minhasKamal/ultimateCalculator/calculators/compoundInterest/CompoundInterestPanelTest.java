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

import org.junit.Test;

/** The panel of the compound interest mode, built without a window (a JPanel needs no display). */
public class CompoundInterestPanelTest {

	@Test
	public void hiddenSettingsNeverChangeTheBasicResult() {
		CompoundInterestPanel panel = new CompoundInterestPanel();
		// the values of the advanced settings are typed while Advanced is on, then the level drops to Basic
		panel.setLevel(CompoundInterestLevel.ADVANCED);
		panel.typeAmounts("10000", "5", "10", "250", "5", "50", "50");
		panel.setLevel(CompoundInterestLevel.BASIC);

		CompoundInterestPlan plan = new CompoundInterestPlan();
		plan.setPrincipal(10000);
		plan.setAnnualRatePercent(5);
		plan.setYears(10);
		double expected = CompoundInterestOperation.compute(plan).getFinal().getBalance();

		assertEquals(CompoundInterestFormat.money(expected), panel.finalBalanceText());
		assertEquals("", panel.messageText());
	}

	@Test
	public void hiddenFieldsDoNotBlockTheResult() {
		CompoundInterestPanel panel = new CompoundInterestPanel();
		panel.typeAmounts("1000", "5", "10", "abc", "x", "y", "z");
		assertEquals("", panel.messageText());
	}

	@Test
	public void badInputIsReportedWithoutThrowing() {
		CompoundInterestPanel panel = new CompoundInterestPanel();
		panel.typeAmounts("abc", "5", "10", "0", "0", "0", "0");
		assertEquals("Check: Initial capital: enter a number", panel.messageText());
		panel.typeAmounts("", "5", "10", "0", "0", "0", "0");
		assertEquals("Check: Initial capital: enter a number", panel.messageText());
	}

	@Test
	public void commaDecimalsAreAccepted() {
		CompoundInterestPanel panel = new CompoundInterestPanel();
		panel.typeAmounts("1.234,56", "5", "10", "0", "0", "0", "0");
		CompoundInterestPlan plan = new CompoundInterestPlan();
		plan.setPrincipal(1234.56);
		plan.setAnnualRatePercent(5);
		plan.setYears(10);
		assertEquals(CompoundInterestFormat.money(CompoundInterestOperation.compute(plan).getFinal().getBalance()),
				panel.finalBalanceText());
		assertEquals("", panel.messageText());
	}

	@Test
	public void everyLevelBuildsAndComputes() {
		CompoundInterestPanel panel = new CompoundInterestPanel();
		for (CompoundInterestLevel level : CompoundInterestLevel.values()) {
			panel.setLevel(level);
			assertEquals("", panel.messageText());
		}
	}

	@Test
	public void everyLevelStartsFromTheSameResult() {
		CompoundInterestPanel panel = new CompoundInterestPanel();
		String basic = panel.finalBalanceText();
		for (CompoundInterestLevel level : CompoundInterestLevel.values()) {
			panel.setLevel(level);
			assertEquals(level.getLabel(), basic, panel.finalBalanceText());
		}
	}

	@Test
	public void goingDownResetsWhatTheLevelHides() {
		CompoundInterestPanel panel = new CompoundInterestPanel();
		panel.setLevel(CompoundInterestLevel.ADVANCED);
		panel.typeAmounts("10000", "5", "10", "250", "5", "4", "26");
		panel.setLevel(CompoundInterestLevel.BASIC);
		assertEquals("0", panel.inflationText());
		panel.setLevel(CompoundInterestLevel.ADVANCED);
		assertEquals("0", panel.inflationText());
	}
}
