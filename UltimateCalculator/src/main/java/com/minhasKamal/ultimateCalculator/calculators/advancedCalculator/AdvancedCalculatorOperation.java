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
 * Date: Jan-2014
 * Date: 01-Jan-2015
**/

package com.minhasKamal.ultimateCalculator.calculators.advancedCalculator;

import com.minhasKamal.ultimateCalculator.notifications.message.Message;


public class AdvancedCalculatorOperation {
	private static final String BAD_NUMBERS="The input is not valid.\nThe numbers must be whole, positive or zero,\nand the first cannot be smaller than the second.";
	
	//constructor
	public AdvancedCalculatorOperation() {
		super();
	}
	
	/**
	 * Interfacing method															#****IM****#
	**/
	public String operation(String operand1, String operand2, String operator){
		
		try{
			if(operator.equals("+")) return sum(operand1, operand2);
			else if(operator.equals("-")) return substract(operand1, operand2);
			else if(operator.equals("x")) return multiply(operand1, operand2);
			else if(operator.equals("/")) return divide(operand1, operand2);
			else if(operator.equals("^")) return power(operand1, operand2);
			else if(operator.equals("C")) return nCr(operand1, operand2);
			else if(operator.equals("P")) return nPr(operand1, operand2);
			else if(operator.equals("mod")) return modulus(operand1, operand2);
			
			else return "";
		}catch(ArithmeticException e){	//already told
			throw e;
		}catch(Exception e){
			new Message("This expression cannot be calculated.\nCheck what you typed.", 420);
			
			return "";
		}
	}
	public String operation(String operand, String operator){
		
		try{
			if(operator.equals("sqrt")) return sqrt(operand);
			else if(operator.equals("cbrt")) return cbrt(operand);
			else if(operator.equals("fact")) return factorial(operand);
			else if(operator.equals("sqre")) return sqre(operand);
			else if(operator.equals("cube")) return cube(operand);
			else if(operator.equals("sin")) return sine(operand);
			else if(operator.equals("asin")) return asine(operand);
			else if(operator.equals("sinh")) return sineH(operand);
			else if(operator.equals("cos")) return cosine(operand);
			else if(operator.equals("acos")) return acosine(operand);
			else if(operator.equals("cosh")) return cosineH(operand);
			else if(operator.equals("tan")) return tangent(operand);
			else if(operator.equals("atan")) return atangent(operand);
			else if(operator.equals("tanh")) return tangentH(operand);
			else if(operator.equals("log")) return logarithm10(operand);
			else if(operator.equals("ln")) return logarithmE(operand);
			
			else return "";
		}catch(ArithmeticException e){	//already told
			throw e;
		}catch(Exception e){
			new Message("This expression cannot be calculated.\nCheck what you typed.", 420);
			
			return "";
		}
	}
	//End of Interfacing method														#_____IM_____#
	
	
	/**
	 * Simple operational methods													#******S*****#
	**/
	private String sum(String operand1, String operand2) throws Exception{
		double a=Double.parseDouble(operand1);
		double b=Double.parseDouble(operand2);
		
		return ""+(a+b);
	}
	private String substract(String operand1, String operand2){
		double a=Double.parseDouble(operand1);
		double b=Double.parseDouble(operand2);
		
		return ""+(a-b);
	}
	private String multiply(String operand1, String operand2){
		double a=Double.parseDouble(operand1);
		double b=Double.parseDouble(operand2);
		
		return ""+(a*b);
	}
	private String divide(String operand1, String operand2){
		String r="0";
		double a=Double.parseDouble(operand1);
		double b=Double.parseDouble(operand2);
		
		if(b!=0){
			r= ""+(a/b);
		}else{
			throw refused("Cannot divide by zero.");
		}
		
		return r;
	}
	private String power(String operand1, String operand2){
		double a=Double.parseDouble(operand1);
		double b=Double.parseDouble(operand2);
		
		return ""+finite(Math.pow(a, b));
	}
		
	
	private String sqrt(String operand){
		String r="";
		double a=Double.parseDouble(operand);
		
		if(a>=0){
			r = ""+Math.sqrt(a);
		}else{
			throw refused("A negative number has no real square root.");
		}
		
		return r;
	}
	//End of Simple operational methods 									#______S______#
	
	/**
	 * complex operational methods											#******C******#
	**/
	
	private String nPr(String operand1, String operand2){
		double a=whole(operand1);
		double b=whole(operand2);
		if(a<b) throw refused(BAD_NUMBERS);
		
		double r=1;
		for(double i=0; i<b && r!=0 && !Double.isInfinite(r); i++){
			r*=a-i;
		}
		return ""+finite(r);
	}
	
	private String nCr(String operand1, String operand2){
		double a=whole(operand1);
		double b=whole(operand2);
		if(a<b) throw refused(BAD_NUMBERS);
		
		b=Math.min(b, a-b);
		double r=1;
		for(double i=1; i<=b && !Double.isInfinite(r); i++){
			r=Math.rint(r*(a-b+i)/i);	//every step is a whole number
		}
		return ""+finite(r);
	}
	
	/** A whole number, zero or more */
	private static double whole(String operand){
		double a=Double.parseDouble(operand);
		if(a<0 || a!=Math.rint(a)) throw refused(BAD_NUMBERS);
		return a;
	}
	
	/** The sine of 180 degrees is zero, not 1.2E-16 */
	private static double clean(double r){
		return Math.abs(r)<1e-14 ? 0 : r;
	}
	
	private static double finite(double r){
		if(Double.isNaN(r) || Double.isInfinite(r)) throw refused("This expression cannot be calculated.");
		return r;
	}
	
	/** Tells it: who receives the exception has nothing to add */
	private static ArithmeticException refused(String message){
		new Message(message, 420);
		return new ArithmeticException(message);
	}
	
	private String modulus(String operand1, String operand2){
		double a=Double.parseDouble(operand1);
		double b=Double.parseDouble(operand2);
		
		if(b==0) throw refused("Cannot divide by zero.");
		return ""+(a%b);
	}
	
	private String sqre(String operand){
		double a=Double.parseDouble(operand);
		
		return ""+ a*a;
	}
	
	private String cube(String operand){
		double a=Double.parseDouble(operand);
		
		return ""+ a*a*a;
	}
	
	private String cbrt(String operand){
		double a=Double.parseDouble(operand);
		
		return ""+Math.cbrt(a);
	}
	
	private String factorial(String operand){
		double a=whole(operand);
		
		if(a>20){	//more than a long can hold
			double r=1;
			for(double j=2; j<=a && !Double.isInfinite(r); j++){
				r*=j;
			}
			return ""+finite(r);
		}
		long i=1;
		for(long j=2; j<=a; j++){
			i*=j;
		}
		return ""+i;
	}
	
	//																		*************
	private String sine(String operand){
		double a=Double.parseDouble(operand);
		String r="" + clean(Math.sin((a * Math.PI)/180));
		
		return r;
	}
	private String asine(String operand){
		double a=Double.parseDouble(operand);
		String r="" + (finite(Math.asin(a))*180)/Math.PI;
		
		return r;
	}
	private String cosine(String operand){
		double a=Double.parseDouble(operand);
		String r="" + clean(Math.cos((a * Math.PI)/180));
		
		return r;
	}
	private String acosine(String operand){
		double a=Double.parseDouble(operand);
		String r="" + (finite(Math.acos(a))*180)/Math.PI;
		
		return r;
	}
	private String tangent(String operand){
		double a=Double.parseDouble(operand);
		if(clean(Math.cos((a * Math.PI)/180))==0) throw refused("This expression cannot be calculated.");	//90 degrees
		String r="" + clean(Math.tan((a * Math.PI)/180));
		
		return r;
	}
	private String atangent(String operand){
		 double a=Double.parseDouble(operand);
		 String r="" + (Math.atan(a)*180)/Math.PI;
		
		return r;
	}
	
	private String sineH(String operand){
		double a=Double.parseDouble(operand);
		String r="" + Math.sinh(a);
		
		return r;
	}
	private String cosineH(String operand){
		double a=Double.parseDouble(operand);
		String r="" + Math.cosh(a);
		
		return r;
	}
	private String tangentH(String operand){
		double a=Double.parseDouble(operand);
		String r="" + Math.tanh(a);
		
		return r;
	}
	
	//																			***
	private String logarithm10(String operand){
		double a=Double.parseDouble(operand);
		String r="" + finite(Math.log10(a));
		
		return r;
	}
	
	private String logarithmE(String operand){
		double a=Double.parseDouble(operand);
		String r="" + finite(Math.log(a));
		
		return r;
	}
	//End of complex operational methods										#_______C_______#
	
	/*///test main method
	public static void main(String[] args) {
		System.out.println(new AdvancedCalculatorOperation().asine("30"));
	}
	/**/
}



