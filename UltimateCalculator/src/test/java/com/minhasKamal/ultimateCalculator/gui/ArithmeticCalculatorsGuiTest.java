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
package com.minhasKamal.ultimateCalculator.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.event.KeyEvent;
import java.awt.event.WindowEvent;

import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

import org.junit.Test;

import com.minhasKamal.ultimateCalculator.calculators.advancedCalculator.AdvancedCalculator;
import com.minhasKamal.ultimateCalculator.calculators.baseCalculator.BaseCalculator;
import com.minhasKamal.ultimateCalculator.calculators.simpleCalculator.SimpleCalculator;

/** Simple, Base and Advanced calculators driven through their buttons and their keyboard handler. */
public class ArithmeticCalculatorsGuiTest extends CalculatorWindowTestBase {

	private static String entry(Object calc) throws Exception {
		return text(((JLabel[]) field(calc, "jLabelDisplay"))[0]);
	}

	private static String result(Object calc) throws Exception {
		return text(((JLabel[]) field(calc, "jLabelDisplay"))[1]);
	}

	@Test
	public void simpleCalculatorAddsSubtractsMultipliesDivides() throws Exception {
		SimpleCalculator c = build(SimpleCalculator.class);
		type(c, "2");
		click(c, "+");
		assertEquals("the operator clears the entry", "", entry(c));
		type(c, "3");
		assertEquals("3", entry(c));
		click(c, "=");
		assertEquals("5", result(c));

		click(c, "AC");
		type(c, "9");
		click(c, "-");
		type(c, "12");
		click(c, "=");
		assertEquals("-3", result(c));

		click(c, "AC");
		type(c, "6");
		click(c, "x");
		type(c, "7");
		click(c, "=");
		assertEquals("42", result(c));

		click(c, "AC");
		type(c, "1");
		click(c, "/");
		type(c, "4");
		click(c, "=");
		assertEquals("0.25", result(c));
	}

	@Test
	public void simpleCalculatorChainsOperationsAndKeepsTheAnswer() throws Exception {
		SimpleCalculator c = build(SimpleCalculator.class);
		type(c, "2");
		click(c, "+");
		type(c, "3");
		click(c, "+");
		assertEquals("5", result(c));
		type(c, "4");
		click(c, "=");
		assertEquals("9", result(c));
		// an operator right after "=" works on the previous answer
		click(c, "x");
		type(c, "2");
		click(c, "=");
		assertEquals("18", result(c));
	}

	@Test
	public void simpleCalculatorPowerAndSquareRoot() throws Exception {
		SimpleCalculator c = build(SimpleCalculator.class);
		type(c, "2");
		click(c, "^");
		type(c, "10");
		click(c, "=");
		assertEquals("1024", result(c));
		click(c, "sqrt");
		assertEquals("32", result(c));
		// a number just typed, not only the last result
		type(c, "9");
		click(c, "sqrt");
		assertEquals("3", result(c));
	}

	@Test
	public void simpleCalculatorEntryEditing() throws Exception {
		SimpleCalculator c = build(SimpleCalculator.class);
		type(c, "12");
		click(c, ".");
		assertEquals("12.", entry(c));
		click(c, ".");
		assertEquals("a second decimal point is ignored", "12.", entry(c));
		type(c, "5");
		assertEquals("12.5", entry(c));
		click(c, "<B");
		assertEquals("12.", entry(c));
		click(c, "C");
		assertEquals("", entry(c));
		type(c, "7");
		click(c, "+");
		type(c, "1");
		click(c, "=");
		assertEquals("8", result(c));
		click(c, "AC");
		assertEquals("", entry(c));
		assertEquals("", result(c));
	}

	@Test
	public void simpleCalculatorMemoryStoresTheResult() throws Exception {
		SimpleCalculator c = build(SimpleCalculator.class);
		type(c, "3");
		click(c, "+");
		type(c, "4");
		click(c, "=");
		click(c, "MS");
		click(c, "AC");
		click(c, "M");
		assertEquals("7", entry(c));
		click(c, "+");
		type(c, "1");
		click(c, "=");
		assertEquals("8", result(c));
	}

	@Test
	public void simpleCalculatorDivisionByZeroGivesZero() throws Exception {
		SimpleCalculator c = build(SimpleCalculator.class);
		type(c, "5");
		click(c, "/");
		type(c, "0");
		click(c, "=");
		assertEquals("0", result(c));
	}

	@Test
	public void simpleCalculatorLimitsTheEntryLength() throws Exception {
		SimpleCalculator c = build(SimpleCalculator.class);
		type(c, "123456789012345678901234");
		assertEquals(20, entry(c).length());
	}

	@Test
	public void keyboardIsRoutedToTheButtons() throws Exception {
		SimpleCalculator c = build(SimpleCalculator.class);
		activate(c.gui);
		assertTrue(pressKey(c.gui, KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, '8'));
		assertTrue(pressKey(c.gui, KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, '*'));
		assertTrue(pressKey(c.gui, KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, '5'));
		assertTrue(pressKey(c.gui, KeyEvent.KEY_PRESSED, KeyEvent.VK_ENTER, '\n'));
		assertEquals("40", result(c));
		assertTrue(pressKey(c.gui, KeyEvent.KEY_PRESSED, KeyEvent.VK_DELETE, (char) 127));
		assertTrue(pressKey(c.gui, KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, '9'));
		assertTrue(pressKey(c.gui, KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, '7'));
		assertEquals("97", entry(c));
		assertTrue(pressKey(c.gui, KeyEvent.KEY_PRESSED, KeyEvent.VK_BACK_SPACE, '\b'));
		assertEquals("9", entry(c));
		assertTrue(pressKey(c.gui, KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, 'a'));
		assertEquals("", result(c));
		assertFalse("a character without button is not consumed", pressKey(c.gui, KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, 'z'));
	}

	@Test
	public void keyboardIsIgnoredWhenTheWindowIsNotActive() throws Exception {
		SimpleCalculator c = build(SimpleCalculator.class);
		activate(null);
		assertFalse(pressKey(c.gui, KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, '8'));
		assertEquals("", entry(c));
	}

	@Test
	public void baseCalculatorWorksInEveryBase() throws Exception {
		BaseCalculator c = build(BaseCalculator.class);
		// decimal is the default
		type(c, "25");
		click(c, "+");
		type(c, "4");
		click(c, "=");
		assertEquals("29", result(c));

		click(c, "Hex");
		assertEquals("29 is shown in hexadecimal", "1D", result(c));
		click(c, "Bin");
		assertEquals("11101", result(c));
		click(c, "Oct");
		assertEquals("35", result(c));
		click(c, "Dec");
		assertEquals("29", result(c));

		click(c, "AC");
		click(c, "Hex");
		click(c, "F");
		click(c, "F");
		click(c, "+");
		type(c, "1");
		click(c, "=");
		assertEquals("100", result(c));

		click(c, "AC");
		click(c, "Bin");
		type(c, "101");
		click(c, "x");
		type(c, "11");
		click(c, "=");
		assertEquals("1111", result(c));
	}

	@Test
	public void baseCalculatorDisablesTheDigitsOutsideTheBase() throws Exception {
		BaseCalculator c = build(BaseCalculator.class);
		JButton[] digits = field(c, "jButtonNumerical");
		JButton[] letters = field(c, "jButtonAlphaNumerical");
		click(c, "Bin");
		assertTrue(digits[1].isEnabled());
		assertFalse(digits[2].isEnabled());
		assertFalse(letters[0].isEnabled());
		click(c, "Oct");
		assertTrue(digits[7].isEnabled());
		assertFalse(digits[8].isEnabled());
		click(c, "Dec");
		assertTrue(digits[9].isEnabled());
		assertFalse(letters[5].isEnabled());
		click(c, "Hex");
		assertTrue(letters[5].isEnabled());
		assertTrue(digits[9].isEnabled());
	}

	@Test
	public void baseCalculatorMemoryAndClearButtons() throws Exception {
		BaseCalculator c = build(BaseCalculator.class);
		type(c, "12");
		click(c, "+");
		type(c, "30");
		click(c, "=");
		assertEquals("42", result(c));
		click(c, "MS");
		click(c, "AC");
		click(c, "M");
		assertEquals("42", entry(c));
		click(c, "<B");
		assertEquals("4", entry(c));
		// "C" is also a hexadecimal digit: the clear button is taken from the field
		clickButton(((JButton[]) field(c, "jButtonClear"))[0]);
		assertEquals("", entry(c));
		// the entry stops growing at the width of the display
		type(c, "1234567890123456");
		assertEquals(15, entry(c).length());
	}

	@Test
	public void baseCalculatorKeyboardUsesHexLetters() throws Exception {
		BaseCalculator c = build(BaseCalculator.class);
		activate(c.gui);
		click(c, "Hex");
		assertTrue(pressKey(c.gui, KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, 'f'));
		assertTrue(pressKey(c.gui, KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, 'A'));
		assertEquals("FA", entry(c));
		assertTrue(pressKey(c.gui, KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, '+'));
		assertTrue(pressKey(c.gui, KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, '1'));
		assertTrue(pressKey(c.gui, KeyEvent.KEY_PRESSED, KeyEvent.VK_ENTER, '\n'));
		assertEquals("FB", result(c));
	}

	@Test
	public void advancedCalculatorEvaluatesExpressionsTypedWithTheButtons() throws Exception {
		AdvancedCalculator c = build(AdvancedCalculator.class);
		type(c, "2");
		click(c, "+");
		type(c, "3");
		click(c, "x");
		type(c, "4");
		click(c, "=");
		assertEquals("14", text(field(c, "jLabelDisplay")));

		click(c, "AC");
		click(c, "(");
		type(c, "2");
		click(c, "+");
		type(c, "3");
		click(c, ")");
		click(c, "x");
		type(c, "4");
		click(c, "=");
		assertEquals("20", text(field(c, "jLabelDisplay")));

		click(c, "AC");
		type(c, "7");
		click(c, "mod");
		type(c, "0");
		click(c, "=");
		assertEquals("no NaN shown", "", text(field(c, "jLabelDisplay")).trim());
	}

	@Test
	public void advancedCalculatorFunctionsConstantsAndAnswer() throws Exception {
		AdvancedCalculator c = build(AdvancedCalculator.class);
		click(c, "sqre");
		type(c, "9");
		click(c, "=");
		assertEquals("81", text(field(c, "jLabelDisplay")));
		click(c, "C");
		click(c, "Ans");
		click(c, "+");
		type(c, "1");
		click(c, "=");
		assertEquals("82", text(field(c, "jLabelDisplay")));
		click(c, "C");
		click(c, "cube");
		type(c, "3");
		click(c, "=");
		assertEquals("27", text(field(c, "jLabelDisplay")));
		click(c, "C");
		type(c, "5");
		click(c, "n!");
		click(c, "=");
		assertEquals("120", text(field(c, "jLabelDisplay")));
	}

	@Test
	public void advancedCalculatorShiftSwitchesTheInverseFunctions() throws Exception {
		AdvancedCalculator c = build(AdvancedCalculator.class);
		JButton[] ops = field(c, "jButtonComplexOperator");
		int tanX = ops[0].getX();
		click(c, "Shift");
		assertEquals("atan takes the place of tan", tanX, ops[2].getX());
		click(c, "<~Shift~>");
		assertEquals(tanX, ops[0].getX());
		assertTrue(ops[2].getX() != tanX);
	}

	@Test
	public void advancedCalculatorMemoryClearAndConstants() throws Exception {
		AdvancedCalculator c = build(AdvancedCalculator.class);
		type(c, "6");
		click(c, "x");
		type(c, "7");
		click(c, "=");
		assertEquals("42", text(field(c, "jLabelDisplay")));
		click(c, "MS");
		click(c, "AC");
		assertEquals("", text(field(c, "jTextDisplay")));
		click(c, "M");
		assertEquals("42", text(field(c, "jTextDisplay")));
		click(c, "<B");
		assertEquals("4", text(field(c, "jTextDisplay")));
		click(c, "C");
		click(c, "PI");
		click(c, "E");
		assertEquals("3.141592654 2.718281828 ", text(field(c, "jTextDisplay")));
		click(c, "nPr");
		click(c, "nCr");
		click(c, "x 10^");
		assertTrue(text(field(c, "jTextDisplay")).endsWith("P C x 10 ^ "));
	}

	/** "AC" and "sqrt" became "..." with a big interface: the keys have a fixed size */
	@Test
	public void theTextsOfTheKeysFitAlsoWithBigFonts() throws Exception {
		SimpleCalculator c = build(SimpleCalculator.class);
		for (String text : new String[] { "AC", "sqrt", ".", "7" }) {
			AbstractButton key = find(c.gui, text);
			SwingUtilities.invokeAndWait(() -> key.setFont(key.getFont().deriveFont(key.getFont().getSize2D() * 2)));
		}
		SwingUtilities.invokeAndWait(() -> c.gui.dispatchEvent(new WindowEvent(c.gui, WindowEvent.WINDOW_OPENED)));
		SwingUtilities.invokeAndWait(() -> { });
		for (String text : new String[] { "AC", "sqrt", ".", "7" }) {
			AbstractButton key = find(c.gui, text);
			assertTrue(text, key.getPreferredSize().width <= key.getWidth());
		}
		assertEquals("a text that fits is left as it is", 38, find(c.gui, "7").getFont().getSize());
	}

	/** -5 + 3 was 8, and 5 + x 3 was 3 (27 when the answer before was 9), without a word */
	@Test
	public void aMinusAtTheStartIsASignAndTheOperatorCanBeChanged() throws Exception {
		for (Class<?> type : new Class<?>[] { SimpleCalculator.class, BaseCalculator.class }) {
			com.minhasKamal.ultimateCalculator.mainFrame.UltimateCalculatorFrame c = type == SimpleCalculator.class ? build(SimpleCalculator.class) : build(BaseCalculator.class);
			click(c, "-");
			assertEquals("-", entry(c));
			type(c, "5");
			click(c, "+");
			type(c, "3");
			click(c, "=");
			assertEquals("-2", result(c));
			click(c, "-"); // after an answer it is the operation
			type(c, "4");
			click(c, "=");
			assertEquals("-6", result(c));
			type(c, "5");
			click(c, "+");
			click(c, "x");
			type(c, "3");
			click(c, "=");
			assertEquals("15", result(c));
			click(c, "AC");
			click(c, "-");
			click(c, "+"); // a sign alone is not a number
			type(c, "3");
			click(c, "=");
			assertEquals("3", result(c));
			click(c, "AC");
			click(c, "=");
			String nothing = result(c);
			click(c, "AC");
			click(c, "-");
			click(c, "=");
			assertEquals("as without the sign", nothing, result(c));
			click(c, "AC");
			click(c, "-");
			click(c, "<B");
			assertEquals("", entry(c));
			click(c, "-");
			click(c, "MS");
			click(c, "M");
			click(c, "AC");
			type(c, "2");
			click(c, "+");
			type(c, "3");
			click(c, "=");
			assertEquals("5", result(c));
		}
	}
}
