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

import java.util.Collections;
import java.util.List;

/** Year by year outcome of a simulation, plus the figures derived from its last year. */
public class CompoundInterestResult {

	/** Snapshot at the end of a year (year 0 is the start). Values are gross of tax, net of the fees paid so far. */
	public static final class YearPoint {
		private final int year;
		private final double invested;
		private final double balance;
		private final double realBalance;
		private final double grossInterestThisYear;
		private final double feesPaid;

		YearPoint(int year, double invested, double balance, double realBalance, double grossInterestThisYear,
				double feesPaid) {
			this.year = year;
			this.invested = invested;
			this.balance = balance;
			this.realBalance = realBalance;
			this.grossInterestThisYear = grossInterestThisYear;
			this.feesPaid = feesPaid;
		}

		public int getYear() {
			return year;
		}

		/** Principal plus every contribution made so far */
		public double getInvested() {
			return invested;
		}

		public double getBalance() {
			return balance;
		}

		/** Balance in the money of the start year (deflated by inflation) */
		public double getRealBalance() {
			return realBalance;
		}

		/** Growth earned during this year, before fees and without the contributions of the year */
		public double getGrossInterestThisYear() {
			return grossInterestThisYear;
		}

		/** Interest earned so far: balance minus invested */
		public double getInterest() {
			return balance - invested;
		}

		public double getFeesPaid() {
			return feesPaid;
		}
	}

	private final List<YearPoint> points;
	private final double inflation;
	private final double taxRate;
	private final double effectiveAnnualRate;
	private final double realRate;
	private final double doublingYears;

	CompoundInterestResult(List<YearPoint> points, double inflation, double taxRate, double effectiveAnnualRate) {
		this.points = points;
		this.inflation = inflation;
		this.taxRate = taxRate;
		this.effectiveAnnualRate = effectiveAnnualRate;
		this.realRate = (1 + effectiveAnnualRate) / (1 + inflation) - 1;
		this.doublingYears = effectiveAnnualRate > 0 ? Math.log(2) / Math.log(1 + effectiveAnnualRate) : Double.NaN;
	}

	public List<YearPoint> getPoints() {
		return Collections.unmodifiableList(points);
	}

	public YearPoint getFinal() {
		return points.get(points.size() - 1);
	}

	/** Tax on the gains of the whole period, paid at the end */
	public double getTaxAmount() {
		return taxRate * Math.max(0, getFinal().getBalance() - getFinal().getInvested());
	}

	public double getNetAfterTax() {
		return getFinal().getBalance() - getTaxAmount();
	}

	public double getRealNetAfterTax() {
		return getFinal().getRealBalance() - getTaxAmount() / Math.pow(1 + inflation, getFinal().getYear());
	}

	/** Share of the final balance that is interest (0 when the balance is not positive) */
	public double getInterestShare() {
		double balance = getFinal().getBalance();
		return balance > 0 ? getFinal().getInterest() / balance : 0;
	}

	/** Annual rate that gives the same yearly growth as the chosen compounding */
	public double getEffectiveAnnualRate() {
		return effectiveAnnualRate;
	}

	/** Effective annual rate after inflation (Fisher), fees and taxes are not included */
	public double getRealRate() {
		return realRate;
	}

	/** Years to double the balance at the effective rate; NaN when the rate is not positive */
	public double getDoublingYears() {
		return doublingYears;
	}
}
