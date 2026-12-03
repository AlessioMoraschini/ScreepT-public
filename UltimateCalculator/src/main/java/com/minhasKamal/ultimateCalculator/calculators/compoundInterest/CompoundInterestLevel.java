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

/** Each level shows everything the previous one shows, plus more settings and more results. */
public enum CompoundInterestLevel {
	BASIC("Basic"), MEDIUM("Medium"), ADVANCED("Advanced"), NERD("Nerd");

	private final String label;

	CompoundInterestLevel(String label) {
		this.label = label;
	}

	public String getLabel() {
		return label;
	}

	/** True when a setting or result that starts at {@code minimum} is visible at this level */
	public boolean includes(CompoundInterestLevel minimum) {
		return compareTo(minimum) >= 0;
	}
}
