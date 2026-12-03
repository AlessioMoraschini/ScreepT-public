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
 * Developers: Minhas Kamal(BSSE-0509) 
 * Date: Dec-2013
 * Date: 13-Jan-2014
**/
package com.minhasKamal.ultimateCalculator.calculators.baseCalculator;

import java.math.BigInteger;

/**
 * Arithmetic and base conversions of the Base Calculator. Values are arbitrary precision integers: a number keeps every
 * digit whatever its size, so nothing overflows and no conversion is refused.
 * Base codes: 1 binary, 2 octal, 3 decimal, 4 hexadecimal.
 */
public class BaseCalculatorOperation {

	/** Result of an operation, or the second operand when there is no operation to apply */
	public String operation(int base, String operand1, String operand2, String operator){
		if(operand1.equals("") || operator.equals("")){
			return operand2;
		}
		BigInteger a, b;
		try{
			a = parse(operand1, base);
			b = parse(operand2, base);
		}catch(NumberFormatException e){
			return operand1;
		}
		BigInteger result;
		if(operator.equals("+")){
			result = a.add(b);
		}else if(operator.equals("-")){
			result = a.subtract(b);
		}else if(operator.equals("x") || operator.equals("*")){
			result = a.multiply(b);
		}else if(operator.equals("/")){
			if(b.signum() == 0){
				return "";
			}
			result = a.divide(b);
		}else{
			return "";
		}
		return format(result, base);
	}

	/** The same number written in another base; an empty operand gives an empty result */
	public String conversion(int from, int to, String operand){
		if(from == to){
			return operand;
		}
		if(operand.equals("")){
			return "";
		}
		try{
			return format(parse(operand, from), to);
		}catch(NumberFormatException e){
			return operand;
		}
	}

	private static int radix(int base){
		switch(base){
			case 1: return 2;
			case 2: return 8;
			case 4: return 16;
			default: return 10;
		}
	}

	private static BigInteger parse(String digits, int base){
		return new BigInteger(digits.trim(), radix(base));
	}

	private static String format(BigInteger value, int base){
		return value.toString(radix(base)).toUpperCase();
	}
}
