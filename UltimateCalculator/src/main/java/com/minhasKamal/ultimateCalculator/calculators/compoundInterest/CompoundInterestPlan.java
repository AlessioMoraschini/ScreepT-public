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

/**
 * Every setting of a compound interest simulation. The defaults are the neutral values: a setting that the current
 * level hides is left at its neutral value, so it never changes the result.
 */
public class CompoundInterestPlan {

	private double principal = 0;
	private double annualRatePercent = 0;
	private int years = 10;
	private int compoundsPerYear = 1;
	private boolean continuous = false;
	private double contribution = 0;
	private int contributionsPerYear = 0;
	private boolean contributeAtStart = false;
	private double feePercent = 0;
	private double inflationPercent = 0;
	private double taxPercent = 0;

	public CompoundInterestPlan copy() {
		CompoundInterestPlan copy = new CompoundInterestPlan();
		copy.principal = principal;
		copy.annualRatePercent = annualRatePercent;
		copy.years = years;
		copy.compoundsPerYear = compoundsPerYear;
		copy.continuous = continuous;
		copy.contribution = contribution;
		copy.contributionsPerYear = contributionsPerYear;
		copy.contributeAtStart = contributeAtStart;
		copy.feePercent = feePercent;
		copy.inflationPercent = inflationPercent;
		copy.taxPercent = taxPercent;
		return copy;
	}

	public double getPrincipal() {
		return principal;
	}

	public void setPrincipal(double principal) {
		this.principal = principal;
	}

	public double getAnnualRatePercent() {
		return annualRatePercent;
	}

	public void setAnnualRatePercent(double annualRatePercent) {
		this.annualRatePercent = annualRatePercent;
	}

	public int getYears() {
		return years;
	}

	public void setYears(int years) {
		this.years = years;
	}

	public int getCompoundsPerYear() {
		return compoundsPerYear;
	}

	public void setCompoundsPerYear(int compoundsPerYear) {
		this.compoundsPerYear = compoundsPerYear;
	}

	public boolean isContinuous() {
		return continuous;
	}

	public void setContinuous(boolean continuous) {
		this.continuous = continuous;
	}

	public double getContribution() {
		return contribution;
	}

	public void setContribution(double contribution) {
		this.contribution = contribution;
	}

	public int getContributionsPerYear() {
		return contributionsPerYear;
	}

	public void setContributionsPerYear(int contributionsPerYear) {
		this.contributionsPerYear = contributionsPerYear;
	}

	public boolean isContributeAtStart() {
		return contributeAtStart;
	}

	public void setContributeAtStart(boolean contributeAtStart) {
		this.contributeAtStart = contributeAtStart;
	}

	public double getFeePercent() {
		return feePercent;
	}

	public void setFeePercent(double feePercent) {
		this.feePercent = feePercent;
	}

	public double getInflationPercent() {
		return inflationPercent;
	}

	public void setInflationPercent(double inflationPercent) {
		this.inflationPercent = inflationPercent;
	}

	public double getTaxPercent() {
		return taxPercent;
	}

	public void setTaxPercent(double taxPercent) {
		this.taxPercent = taxPercent;
	}
}
