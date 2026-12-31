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
package com.minhasKamal.ultimateCalculator.utils;

import java.util.function.UnaryOperator;

/** The texts of the calculator, in English: the application that opens it gives the translation, alone it stays in English */
public final class CalculatorText {

	private static volatile UnaryOperator<String> translator = UnaryOperator.identity();

	private CalculatorText() {
	}

	public static void setTranslator(UnaryOperator<String> newTranslator) {
		translator = newTranslator;
	}

	public static String tr(String english) {
		return translator.apply(english);
	}

	public static String[] trAll(String... english) {
		String[] translated = new String[english.length];
		for (int i = 0; i < english.length; i++) {
			translated[i] = tr(english[i]);
		}
		return translated;
	}
}
