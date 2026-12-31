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
 * Developer: Minhas Kamal (BSSE-0509, IIT, DU)
 * Date: 05-Jan-2014
**/ 

package com.minhasKamal.ultimateCalculator.calculators.dateCalculator;

import static com.minhasKamal.ultimateCalculator.utils.CalculatorText.tr;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.Period;

import com.minhasKamal.ultimateCalculator.notifications.message.Message;


/** Years, months and days between two dates of the calendar, in any order */
public class DateCalculatorOperation {

	private static final int MAX_YEAR = 1000000;

	public String Date(int day1, int month1, int year1, int day2, int month2, int year2) {
		LocalDate first, second;
		try {
			first = date(day1, month1, year1);
			second = date(day2, month2, year2);
		} catch (DateTimeException e) {
			new Message("The input is not valid.\nThe date may be out of range.", 420);
			return "";
		}
		Period between = first.isBefore(second) ? Period.between(first, second) : Period.between(second, first);
		return " " + String.format(tr("%dY, %dM, %dD."), between.getYears(), between.getMonths(), between.getDays());
	}

	private static LocalDate date(int day, int month, int year) {
		if (year < 1 || year > MAX_YEAR) {
			throw new DateTimeException("year " + year);
		}
		return LocalDate.of(year, month, day);
	}
}
