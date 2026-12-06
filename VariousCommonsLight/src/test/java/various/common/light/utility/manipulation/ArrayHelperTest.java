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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.Test;

public class ArrayHelperTest {

	@Test
	public void lastElement() {
		assertEquals("c", ArrayHelper.getLast(new String[] {"a", "b", "c"}));
		assertEquals("a", ArrayHelper.getLast(new String[] {"a"}));
		assertNull(ArrayHelper.getLast(new String[0]));
		assertNull(ArrayHelper.getLast((String[]) null));
	}

	@Test
	public void nullsAreRemovedFromTheListItselfEvenWhenAdjacent() {
		List<String> list = new ArrayList<String>(Arrays.asList(null, null, "a", null, "b", null));
		assertSame(list, ArrayHelper.removeNulls(list));
		assertEquals(Arrays.asList("a", "b"), list);
		assertNull(ArrayHelper.removeNulls((List<String>) null));
		assertEquals(Arrays.asList("x"), ArrayHelper.removeNulls(new LinkedList<String>(Arrays.asList("x", null))));
	}

	@Test
	public void nullsAreDroppedFromVarargsIntoANewList() {
		assertEquals(Arrays.asList("a", "b"), ArrayHelper.removeNulls("a", null, "b"));
		assertEquals(Collections.emptyList(), ArrayHelper.removeNulls((Object[]) null));
		assertEquals(Collections.emptyList(), ArrayHelper.removeNulls(new String[] {null, null}));
	}

	@Test
	public void emptiesAreRemovedFromListsAndArrays() {
		ArrayList<String> list = new ArrayList<String>(Arrays.asList("", " ", null, "a", "\t", "b "));
		assertSame(list, ArrayHelper.removeEmpties(list));
		assertEquals(Arrays.asList("a", "b "), list);
		assertNull(ArrayHelper.removeEmpties((ArrayList<String>) null));
		assertArrayEquals(new String[] {"a", " b"}, ArrayHelper.removeEmpties(new String[] {null, "a", "  ", " b", ""}));
		assertArrayEquals(new String[0], ArrayHelper.removeEmpties((String[]) null));
	}

	@Test
	public void collectionsAreFilledAndConverted() throws Exception {
		LinkedList<Integer> filled = ArrayHelper.populateList(LinkedList.class, 3, 1, 2);
		assertEquals(Arrays.asList(3, 1, 2), filled);
		assertTrue(ArrayHelper.populateList(ArrayList.class).isEmpty());

		Set<String> unordered = new LinkedHashSet<String>(Arrays.asList("b", "c", "a"));
		assertEquals(Arrays.asList("b", "c", "a"), ArrayHelper.setToList(unordered));
		assertEquals(Collections.emptyList(), ArrayHelper.setToList(null));
		assertEquals(Collections.emptyList(), ArrayHelper.setToList(new HashSet<String>()));
		assertEquals(Arrays.asList("a", "b", "c"), new ArrayList<String>(ArrayHelper.sortSet(unordered)));

		Set<String> sorted = ArrayHelper.listToSet(Arrays.asList("b", "a", "b"), true);
		assertTrue(sorted instanceof TreeSet);
		assertEquals(Arrays.asList("a", "b"), new ArrayList<String>(sorted));
		Set<String> plain = ArrayHelper.listToSet(Arrays.asList("b", "a"), false);
		assertTrue(plain instanceof HashSet);
		assertEquals(2, plain.size());
		assertTrue(ArrayHelper.listToSet(null, true).isEmpty());

		assertEquals(Arrays.asList(1, 2, 3), ArrayHelper.asList(Arrays.asList(3, 1, 2), true));
		assertEquals(Arrays.asList(3, 1, 2), ArrayHelper.asList(Arrays.asList(3, 1, 2), false));
	}

	@Test
	public void randomElementsAreAllReachableWithManyElements() {
		List<Integer> many = new ArrayList<Integer>();
		for (int i = 0; i < 200; i++) {
			many.add(i);
		}
		Random random = new Random(42);
		Set<Integer> seen = new HashSet<Integer>();
		for (int i = 0; i < 20000; i++) {
			Integer picked = ArrayHelper.getRandomElement(many, 100f, random);
			assertTrue("100% always gives an element", picked != null);
			seen.add(picked);
		}
		assertEquals(200, seen.size());
	}

	@Test
	public void probabilityDecidesHowOftenAnElementComesOut() {
		List<String> list = Arrays.asList("a", "b", "c");
		Random random = new Random(7);
		int hits = 0;
		for (int i = 0; i < 10000; i++) {
			if (ArrayHelper.getRandomElement(list, 30f, random) != null) {
				hits++;
			}
		}
		assertTrue("about 30%: " + hits, hits > 2700 && hits < 3300);
		for (int i = 0; i < 100; i++) {
			assertNull(ArrayHelper.getRandomElement(list, 0f, random));
			assertNull("below 0 is 0", ArrayHelper.getRandomElement(list, -5f, random));
			assertTrue("above 100 is 100", ArrayHelper.getRandomElement(list, 500f, random) != null);
			assertTrue("null is 100", ArrayHelper.getRandomElement(list, null, random) != null);
		}
	}

	@Test
	public void randomElementOfNothingIsNull() {
		assertNull(ArrayHelper.getRandomElement((String[]) null, 100f));
		assertNull(ArrayHelper.getRandomElement(new String[0], 100f));
		assertNull(ArrayHelper.getRandomElement((List<String>) null, 100f));
		assertNull(ArrayHelper.getRandomElement(new ArrayList<String>(), 100f));
		assertEquals("x", ArrayHelper.getRandomElement(new String[] {"x"}, 100f));
		assertEquals("y", ArrayHelper.getRandomElement(Arrays.asList("y"), null));
	}
}
