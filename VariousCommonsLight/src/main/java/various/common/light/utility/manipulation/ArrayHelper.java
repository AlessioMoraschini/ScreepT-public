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

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import various.common.light.utility.string.StringWorker;

/** Small helpers on arrays, lists and sets; null inputs give empty results (or null for single elements) */
public class ArrayHelper {

	private static final Random RANDOM = new Random();

	/** Last element, null for a null or empty array */
	public static <T> T getLast(T[] source) {
		return source == null || source.length == 0 ? null : source[source.length - 1];
	}

	/** Removes the null elements from the list itself (that must be modifiable) and returns it */
	public static <T> List<T> removeNulls(List<T> sourceList) {
		if (sourceList != null) {
			sourceList.removeIf(element -> element == null);
		}
		return sourceList;
	}

	/** A new list with the elements that are not null */
	@SafeVarargs
	public static <T> List<T> removeNulls(T... sourceList) {
		List<T> out = new ArrayList<>();
		if (sourceList != null) {
			for (T element : sourceList) {
				if (element != null) {
					out.add(element);
				}
			}
		}
		return out;
	}

	/** Removes the null and blank strings from the list itself and returns it */
	public static List<String> removeEmpties(ArrayList<String> sourceList) {
		if (sourceList != null) {
			sourceList.removeIf(StringWorker::isEmpty);
		}
		return sourceList;
	}

	/** A new array without the null and blank strings */
	public static String[] removeEmpties(String[] sourceList) {
		List<String> list = new ArrayList<>();
		if (sourceList != null) {
			for (String element : sourceList) {
				if (!StringWorker.isEmpty(element)) {
					list.add(element);
				}
			}
		}
		return list.toArray(new String[0]);
	}

	/** A new collection of the given class (it needs a public no-argument constructor) with the values */
	@SafeVarargs
	public static <T, E extends Collection<T>> E populateList(Class<E> collection, T... values) throws InstantiationException, IllegalAccessException {
		E instance = collection.newInstance();
		Collections.addAll(instance, values);
		return instance;
	}

	public static <T extends Comparable<?>> Set<T> sortSet(Set<T> set) {
		return listToSet(setToList(set), true);
	}

	public static <T> List<T> setToList(Set<T> set) {
		return set == null ? new ArrayList<T>() : new ArrayList<T>(set);
	}

	/** @param sorted true = natural order (TreeSet: no null elements), false = no order */
	public static <T> Set<T> listToSet(List<T> list, boolean sorted) {
		Set<T> set = sorted ? new TreeSet<>() : new HashSet<>();
		if (list != null) {
			set.addAll(list);
		}
		return set;
	}

	public static <T extends Comparable<? super T>> List<T> asList(Collection<T> c, boolean sorted) {
		List<T> list = new ArrayList<T>(c);
		if (sorted) {
			Collections.sort(list);
		}
		return list;
	}

	/**
	 * A random element (all equally likely), returned with the given probability (0-100, null = 100): otherwise null
	 */
	public static <T> T getRandomElement(T[] array, Float probabilityPerc) {
		return array == null ? null : getRandomElement(java.util.Arrays.asList(array), probabilityPerc, RANDOM);
	}

	/** @see #getRandomElement(Object[], Float) */
	public static <T> T getRandomElement(List<T> list, Float probabilityPerc) {
		return getRandomElement(list, probabilityPerc, RANDOM);
	}

	static <T> T getRandomElement(List<T> list, Float probabilityPerc, Random random) {
		if (list == null || list.isEmpty()) {
			return null;
		}
		float probability = probabilityPerc == null ? 100f : Math.max(0f, Math.min(100f, probabilityPerc));
		if (random.nextFloat() * 100f >= probability) {
			return null;
		}
		return list.get(random.nextInt(list.size()));
	}
}
