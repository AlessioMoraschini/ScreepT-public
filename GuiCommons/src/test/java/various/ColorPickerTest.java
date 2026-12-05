package various;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import java.awt.Color;
import java.util.Arrays;


import org.junit.Test;

import various.common.light.utility.manipulation.ConversionUtils;

public class ColorPickerTest {
	
	public static Color testColor = new Color(34, 122, 219);

	@Test
	public void hsbStringGivesBackTheSameColor() {
		// the HSB field of the color picker shows this string: reading it back must not shift the colour
		for (int r = 0; r < 256; r += 5) {
			for (int g = 0; g < 256; g += 5) {
				for (int b = 0; b < 256; b += 5) {
					Color c = new Color(r, g, b);
					assertEquals(c, ConversionUtils.getColorFromHsbString(ConversionUtils.getHsbString(c, ":"), ":", null));
				}
			}
		}
	}

	@Test
	public void testConversion() {
		float[] hsb = Color.RGBtoHSB(testColor.getRed(), testColor.getGreen(), testColor.getBlue(), null);
		
		Color reconverted = Color.getHSBColor(hsb[0], hsb[1], hsb[2]);
		Color reconvertedFake = Color.getHSBColor(hsb[0], 0.15f, hsb[2]);
		
		assertEquals(testColor, reconverted);
		assertNotEquals(testColor, reconvertedFake);
	}
	
	@Test
	public void testCOnversionString() {
		String hsbStr = ConversionUtils.getHsbString(testColor, ":");
		float[] hsb = Color.RGBtoHSB(testColor.getRed(), testColor.getGreen(), testColor.getBlue(), null);
		
		System.out.println("HSB Str: " + hsbStr);
		System.out.println("Color method HSB: " + Arrays.toString(hsb));
		
		Color reconvertedHsb = ConversionUtils.getColorFromHsbString(hsbStr, ":", Color.BLACK);
		
		System.out.println("Original RGB: " + testColor);
		System.out.println("RGB from HSB string: " + reconvertedHsb);
		
		
		assertEquals(testColor, reconvertedHsb);
	}
}
