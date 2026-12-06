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

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.InputMismatchException;
import java.util.Map;
import java.util.TreeMap;

/**
 * Byte shuffling driven by a key, used by the crypter (AES and steganography ciphers).
 * <p>
 * WARNING: the output must stay identical byte by byte, or files encrypted by older versions can no longer be opened
 * (see EntrophyzerUtilsTest, that compares with the original algorithm).
 */
public final class EntrophyzerUtils {

	private EntrophyzerUtils() {
	}

	public static <E extends Comparable<E>, T> TreeMap<E, T> sortMapByKeyGeneric(Map<E, T> map) {
		return new TreeMap<E, T>(map);
	}

	/**
	 * Shuffles the bytes block by block (blocks as long as the keys; the last, shorter one uses the first keys): inside a
	 * block the byte i goes to the rank of keys[i] (equal keys keep their order).
	 */
	public static byte[] orderArrayByKey(byte[] source, int[] keys) {
		return shuffle(source, keys, true);
	}

	/** Inverse of {@link #orderArrayByKey(byte[], int[])} with the same keys */
	public static byte[] reorderBackArrayByKey(byte[] ordered, int[] keys) {
		return shuffle(ordered, keys, false);
	}

	private static byte[] shuffle(byte[] source, int[] keys, boolean forward) {
		int n = keys.length;
		if (n == 0) {
			return source.clone(); // used to loop forever
		}
		byte[] result = new byte[source.length];
		int[] full = ranks(keys, n);
		int progr = 0;
		for (; progr + n <= source.length; progr += n) {
			move(source, result, progr, full, forward);
		}
		int rest = source.length - progr;
		if (rest > 0) {
			move(source, result, progr, ranks(keys, rest), forward);
		}
		return result;
	}

	private static void move(byte[] from, byte[] to, int offset, int[] sorted, boolean forward) {
		for (int i = 0; i < sorted.length; i++) {
			if (forward) {
				to[offset + sorted[i]] = from[offset + i];
			} else {
				to[offset + i] = from[offset + sorted[i]];
			}
		}
	}

	/** Indexes 0..length-1 sorted by keys[index]; stable, so equal keys keep the order of their indexes */
	static int[] ranks(int[] keys, int length) {
		Integer[] indexes = new Integer[length];
		for (int i = 0; i < length; i++) {
			indexes[i] = i;
		}
		Arrays.sort(indexes, (a, b) -> Integer.compare(keys[a], keys[b]));
		int[] result = new int[length];
		for (int i = 0; i < length; i++) {
			result[i] = indexes[i];
		}
		return result;
	}

	/** Signed values: byte -1 becomes int -1 */
	public static int[] byteArrayToInt(byte[] source) {
		if (source == null) {
			throw new InputMismatchException("Source byte array is null!");
		}
		int[] output = new int[source.length];
		for (int i = 0; i < source.length; i++) {
			output[i] = source[i];
		}
		return output;
	}

	/**
	 * UTF-8 bytes of the chars, cut or padded with zeros to lengthLimit (taken from the encoder buffer, as it always was);
	 * the encoder buffer is wiped.
	 */
	public static byte[] convertCharsToBytes(char[] sourceChar, int lengthLimit) {
		ByteBuffer byBuff = StandardCharsets.UTF_8.encode(CharBuffer.wrap(sourceChar));
		byte[] bytes = Arrays.copyOfRange(byBuff.array(), 0, lengthLimit);
		Arrays.fill(byBuff.array(), (byte) 0);
		return bytes;
	}
}
