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
/****************************************************************************************************************
* Developer: Minhas Kamal(BSSE-0509, IIT, DU)																	*
* Date: Dec-2013																								*
* Date: 11-Jan-2014																								*
****************************************************************************************************************/

package com.minhasKamal.ultimateCalculator.calculators.simpleCalculator;


import java.math.BigDecimal;
import java.math.MathContext;

import com.minhasKamal.ultimateCalculator.notifications.message.Message;

/**
 * Controls operation of simple calculator.
 *
 * @author Minhas Kamal
 */
public class SimpleCalculatorOperation {
	
	public SimpleCalculatorOperation() {

	}
	
	//Interfacing method
	public String operation(String operand1, String operand2, String operator){
		
		try{
			if(!operand1.equals("")){	//general case
				if(operator.equals("+")) return sum(operand1, operand2);
				else if(operator.equals("-")) return substract(operand1, operand2);
				else if(operator.equals("x") || operator.equals("*")) return multiply(operand1, operand2);
				else if(operator.equals("/")) return divide(operand1, operand2);
				else if(operator.equals("^")) return power(operand1, operand2);
				else return format(Double.parseDouble(operand2));
			}
			else if(!operand2.equals("")) return format(Double.parseDouble(operand2));	//when 0.999999999=1
			else return operand2;
		}catch(Exception e){
			new Message("The input is not valid.", 420);
			
			return "";
		}
	}
	
	//operational methods
	private String sum(String operand1, String operand2) throws Exception{
		double a=Double.parseDouble(operand1);
		double b=Double.parseDouble(operand2);

		return format(a+b);
	}
	private String substract(String operand1, String operand2) throws Exception{
		double a=Double.parseDouble(operand1);
		double b=Double.parseDouble(operand2);
		
		return format(a-b);
	}
	private String multiply(String operand1, String operand2) throws Exception{
		double a=Double.parseDouble(operand1);
		double b=Double.parseDouble(operand2);

		return format(a*b);
	}
	private String divide(String operand1, String operand2) throws Exception{
		String r="0";
		double a=Double.parseDouble(operand1);
		double b=Double.parseDouble(operand2);
		
		if(b!=0){
			r= format(a/b);
		}else{
			new Message("Cannot divide by zero.", 420);
		}
		
		return r;
	}
	public String power(String operand1, String operand2){
		double a=Double.parseDouble(operand1);
		double b=Double.parseDouble(operand2);
		
		return format(Math.pow(a, b));
	}
		
	
	/** 56 and not 56.0, 0.3 and not 0.30000000000000004: 15 digits are the ones a double really has */
	public static String format(double value){
		double size=Math.abs(value);
		if(Double.isNaN(value) || size>=1e15 || (size>0 && size<1e-9)){
			return ""+value;
		}
		return value==0 ? "0" : new BigDecimal(value).round(new MathContext(15)).stripTrailingZeros().toPlainString();
	}
	
	//sqrt method
	public String sqrt(String operand1){
		if(operand1.isEmpty()){
			return "";
		}
		double a;
		try{
			a=Double.parseDouble(operand1);
		}catch(NumberFormatException e){	//only a sign or a point
			new Message("The input is not valid.", 420);
			return "";
		}
		
		if(a>=0){
			return format(Math.sqrt(a));
		}else{
			new Message("A negative number has no real square root.", 420);
			return "";
		}
	}
}
