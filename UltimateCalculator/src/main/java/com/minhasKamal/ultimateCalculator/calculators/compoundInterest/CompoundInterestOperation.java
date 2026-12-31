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
import java.util.ArrayList;
import java.util.List;

import com.minhasKamal.ultimateCalculator.utils.NumberText;

/**
 * Compound interest engine. It walks the period on a grid that is a multiple of every compounding and contribution
 * frequency, so periodic contributions, start/end timing and continuous compounding are exact, with no approximation.
 */
public final class CompoundInterestOperation {

	public static final int MAX_YEARS = 100;

	private CompoundInterestOperation() {
	}

	/** Returns null when the plan is usable, otherwise the reason it is not */
	public static String validate(CompoundInterestPlan plan) {
		if (plan.getPrincipal() < 0 || plan.getContribution() < 0) {
			return tr("amounts cannot be negative");
		}
		if (plan.getYears() < 1 || plan.getYears() > MAX_YEARS) {
			return tr("years: from 1 to") + " " + MAX_YEARS;
		}
		if (plan.getAnnualRatePercent() < -50 || plan.getAnnualRatePercent() > 100) {
			return tr("rate: from -50 to 100");
		}
		if (plan.getFeePercent() < 0 || plan.getFeePercent() > 20) {
			return tr("fees: from 0 to 20");
		}
		if (plan.getInflationPercent() < -10 || plan.getInflationPercent() > 50) {
			return tr("inflation: from -10 to 50");
		}
		if (plan.getTaxPercent() < 0 || plan.getTaxPercent() > 100) {
			return tr("tax: from 0 to 100");
		}
		return null;
	}

	public static CompoundInterestResult compute(CompoundInterestPlan plan) {
		boolean continuous = plan.isContinuous();
		int compounds = continuous ? 1 : plan.getCompoundsPerYear();
		int contributions = plan.getContributionsPerYear();
		double rate = plan.getAnnualRatePercent() / 100.0;
		double fee = plan.getFeePercent() / 100.0;
		double inflation = plan.getInflationPercent() / 100.0;
		double contribution = plan.getContribution();
		boolean atStart = plan.isContributeAtStart();

		int stepsPerYear = 1;
		if (!continuous) {
			stepsPerYear = lcm(stepsPerYear, compounds);
		}
		if (contributions > 0) {
			stepsPerYear = lcm(stepsPerYear, contributions);
		}
		int stepsPerCompounding = continuous ? 1 : stepsPerYear / compounds;
		int stepsPerContribution = contributions > 0 ? stepsPerYear / contributions : 0;
		double continuousStepFactor = Math.exp(rate / stepsPerYear);

		List<CompoundInterestResult.YearPoint> points = new ArrayList<CompoundInterestResult.YearPoint>();
		double balance = plan.getPrincipal();
		double invested = plan.getPrincipal();
		double feesPaid = 0;
		double yearStart = balance;
		double yearContributions = 0;
		points.add(new CompoundInterestResult.YearPoint(0, invested, balance, balance, 0, 0));

		int totalSteps = plan.getYears() * stepsPerYear;
		for (int step = 0; step < totalSteps; step++) {
			boolean contributionStart = stepsPerContribution > 0 && step % stepsPerContribution == 0;
			boolean contributionEnd = stepsPerContribution > 0 && (step + 1) % stepsPerContribution == 0;

			if (contributionStart && atStart) {
				balance += contribution;
				invested += contribution;
				yearContributions += contribution;
			}

			if (continuous) {
				balance *= continuousStepFactor;
			} else if ((step + 1) % stepsPerCompounding == 0) {
				balance *= 1 + rate / compounds;
			}

			if (contributionEnd && !atStart) {
				balance += contribution;
				invested += contribution;
				yearContributions += contribution;
			}

			if ((step + 1) % stepsPerYear == 0) {
				int year = (step + 1) / stepsPerYear;
				double grossInterest = balance - yearStart - yearContributions;
				double yearFee = balance * fee;
				balance -= yearFee;
				feesPaid += yearFee;
				double real = balance / Math.pow(1 + inflation, year);
				points.add(new CompoundInterestResult.YearPoint(year, invested, balance, real, grossInterest, feesPaid));
				yearStart = balance;
				yearContributions = 0;
			}
		}

		double effectiveAnnualRate = continuous ? Math.exp(rate) - 1 : Math.pow(1 + rate / compounds, compounds) - 1;
		return new CompoundInterestResult(points, inflation, plan.getTaxPercent() / 100.0, effectiveAnnualRate);
	}

	/**
	 * Net balance after tax for each years/rate pair: rows follow years, columns follow the rate offsets from the
	 * plan's rate. Used by the sensitivity table.
	 */
	public static double[][] netBalanceGrid(CompoundInterestPlan base, double[] rateOffsets, int[] years) {
		double[][] grid = new double[years.length][rateOffsets.length];
		for (int i = 0; i < years.length; i++) {
			for (int j = 0; j < rateOffsets.length; j++) {
				CompoundInterestPlan plan = base.copy();
				plan.setYears(years[i]);
				plan.setAnnualRatePercent(base.getAnnualRatePercent() + rateOffsets[j]);
				grid[i][j] = compute(plan).getNetAfterTax();
			}
		}
		return grid;
	}

	/**
	 * Reads a number typed by a user, accepting both separators: "1.234,56" and "1234.56" are the same amount.
	 * Throws NumberFormatException when the text is not a finite number.
	 */
	public static double parseDecimal(String text) {
		return NumberText.parse(text);
	}

	private static int lcm(int a, int b) {
		return a / gcd(a, b) * b;
	}

	private static int gcd(int a, int b) {
		return b == 0 ? a : gcd(b, a % b);
	}
}
