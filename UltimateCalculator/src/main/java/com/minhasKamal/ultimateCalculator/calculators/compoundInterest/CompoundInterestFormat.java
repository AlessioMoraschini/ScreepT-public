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
import java.text.NumberFormat;

/** Number formats of the compound interest view, following the locale of the system. */
final class CompoundInterestFormat {

	private CompoundInterestFormat() {
	}

	/** Amount with two decimals, grouped by the locale: 16.288,95 in Italian */
	static String money(double value) {
		NumberFormat format = NumberFormat.getNumberInstance();
		format.setMinimumFractionDigits(2);
		format.setMaximumFractionDigits(2);
		return format.format(value);
	}

	/** Axis label: whole numbers below 10.000, then compact (10K, 2,5M) */
	static String compact(double value) {
		double abs = Math.abs(value);
		if (abs < 10000) {
			NumberFormat format = NumberFormat.getNumberInstance();
			format.setMaximumFractionDigits(0);
			return format.format(value);
		}
		NumberFormat format = NumberFormat.getNumberInstance();
		format.setMaximumFractionDigits(1);
		if (abs < 1000000) {
			return format.format(value / 1000) + "K";
		}
		return format.format(value / 1000000) + "M";
	}

	static String percent(double value) {
		NumberFormat format = NumberFormat.getNumberInstance();
		format.setMinimumFractionDigits(2);
		format.setMaximumFractionDigits(2);
		return format.format(value) + "%";
	}

	static String years(double value) {
		if (Double.isNaN(value) || Double.isInfinite(value)) {
			return tr("never");
		}
		NumberFormat format = NumberFormat.getNumberInstance();
		format.setMaximumFractionDigits(1);
		return String.format(tr("%s years"), format.format(value));
	}
}
