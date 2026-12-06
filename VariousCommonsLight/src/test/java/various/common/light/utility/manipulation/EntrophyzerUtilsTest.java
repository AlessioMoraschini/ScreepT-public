/**
 *
 * =========================================================================================
 *  Copyright (C) 2019-2020
 *
 *  AM-Design-Development - (Alessio Moraschini)
 * =========================================================================================
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file
 * except in compliance with the License. You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the
 * License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language governing permissions
 * and limitations under the License.
 */
package various.common.light.utility.manipulation;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.InputMismatchException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Random;

import org.junit.Test;

/** The crypter depends on these shuffles: the output must be the one of the original algorithm, byte by byte */
public class EntrophyzerUtilsTest {

	// ------------------------------------------------ original algorithm (before the 2026-12 refactor), as reference

	private static Integer[] legacyIndexes(int[] keys) {
		Map<Integer, Integer> map = new LinkedHashMap<Integer, Integer>();
		for (int i = 0; i < keys.length; i++) {
			map.put(i, keys[i]);
		}
		List<Entry<Integer, Integer>> list = new ArrayList<>(map.entrySet());
		list.sort(Entry.comparingByValue());
		Integer[] result = new Integer[keys.length];
		for (int i = 0; i < list.size(); i++) {
			result[i] = list.get(i).getKey();
		}
		return result;
	}

	private static byte[] legacy(byte[] source, int[] keys, boolean forward) {
		int n = keys.length;
		byte[] result = new byte[source.length];
		int progr = 0;
		while (true) {
			int len = Math.min(n, source.length - progr);
			Integer[] idx = legacyIndexes(Arrays.copyOfRange(keys, 0, len));
			for (int i = 0; i < len; i++) {
				if (forward) {
					result[progr + idx[i]] = source[progr + i];
				} else {
					result[progr + i] = source[progr + idx[i]];
				}
			}
			if (len < n) {
				return result;
			}
			progr += n;
			if (progr == source.length) {
				return result; // the original made one more, empty, round here
			}
		}
	}

	// ------------------------------------------------

	@Test
	public void sameOutputAsTheOriginalAlgorithm() {
		Random random = new Random(42);
		for (int round = 0; round < 3000; round++) {
			int[] keys = new int[1 + random.nextInt(40)];
			for (int i = 0; i < keys.length; i++) {
				keys[i] = round % 3 == 0 ? random.nextInt(5) - 2 : random.nextInt(); // many equal keys, or any int
			}
			byte[] source = new byte[random.nextInt(keys.length * 4 + 1)];
			random.nextBytes(source);
			byte[] ordered = EntrophyzerUtils.orderArrayByKey(source, keys);
			assertArrayEquals("round " + round, legacy(source, keys, true), ordered);
			assertArrayEquals("round " + round, legacy(ordered, keys, false), EntrophyzerUtils.reorderBackArrayByKey(ordered, keys));
			assertArrayEquals("round " + round, source, EntrophyzerUtils.reorderBackArrayByKey(ordered, keys));
		}
	}

	@Test
	public void knownShuffle() {
		byte[] source = {10, 20, 30, 40, 50};
		int[] keys = {3, 1, 2};
		// keys sorted -> indexes 1, 2, 0: byte i goes to position sorted[i]; the last block of 2 uses keys {3, 1} -> 1, 0
		byte[] ordered = EntrophyzerUtils.orderArrayByKey(source, keys);
		assertArrayEquals(new byte[] {30, 10, 20, 50, 40}, ordered);
		assertArrayEquals(source, EntrophyzerUtils.reorderBackArrayByKey(ordered, keys));
		assertArrayEquals(new int[] {1, 2, 0}, EntrophyzerUtils.ranks(keys, 3));
		assertArrayEquals(new int[] {0, 1, 2}, EntrophyzerUtils.ranks(new int[] {7, 7, 7}, 3));
	}

	@Test(timeout = 5000)
	public void emptyInputsAndEmptyKeys() {
		assertArrayEquals(new byte[0], EntrophyzerUtils.orderArrayByKey(new byte[0], new int[] {1, 2}));
		byte[] source = {1, 2, 3};
		byte[] copy = EntrophyzerUtils.orderArrayByKey(source, new int[0]); // used to loop forever
		assertArrayEquals(source, copy);
		assertNotSame(source, copy);
		assertArrayEquals(source, EntrophyzerUtils.reorderBackArrayByKey(source, new int[0]));
	}

	@Test
	public void bytesToSignedInts() {
		assertArrayEquals(new int[] {0, 127, -128, -1}, EntrophyzerUtils.byteArrayToInt(new byte[] {0, 127, -128, -1}));
	}

	@Test(expected = InputMismatchException.class)
	public void nullBytesAreRefused() {
		EntrophyzerUtils.byteArrayToInt(null);
	}

	@Test
	public void charsToUtf8BytesCutOrPadded() {
		char[] chars = "aé€".toCharArray();
		byte[] utf8 = "aé€".getBytes(StandardCharsets.UTF_8);
		assertArrayEquals(utf8, EntrophyzerUtils.convertCharsToBytes(chars, utf8.length));
		assertArrayEquals(Arrays.copyOf(utf8, 2), EntrophyzerUtils.convertCharsToBytes(chars, 2));
		byte[] padded = EntrophyzerUtils.convertCharsToBytes(chars, 64);
		assertEquals(64, padded.length);
		assertArrayEquals(utf8, Arrays.copyOf(padded, utf8.length));
		assertEquals(0, padded[63]);
	}

	@Test
	public void mapSortedByKey() {
		Map<String, Integer> map = new HashMap<String, Integer>();
		map.put("b", 2);
		map.put("a", 1);
		assertEquals(Arrays.asList("a", "b"), new ArrayList<String>(EntrophyzerUtils.sortMapByKeyGeneric(map).keySet()));
	}
}
