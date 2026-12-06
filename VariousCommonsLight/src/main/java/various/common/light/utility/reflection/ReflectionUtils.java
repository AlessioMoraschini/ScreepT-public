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
package various.common.light.utility.reflection;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

import various.common.light.utility.string.StringWorker;

/** Values of the fields of an object, filtered by type and name (used to style or translate all the buttons, combos... of a panel) */
public final class ReflectionUtils {

	private ReflectionUtils() {
	}

	/** Fields declared by the class itself (not inherited), static ones included */
	public static List<Field> retrieveAllFields(Class<?> srcClass) {
		return Arrays.asList(srcClass.getDeclaredFields());
	}

	/** {@link #retrieveFieldsByType(Object, Class)} of every instance, in order; null instances are skipped */
	@SafeVarargs
	public static <T, E> List<T> retrieveFieldsByType(Class<T> filterType, E... parentObjInstance) throws IllegalArgumentException, IllegalAccessException {
		List<T> result = new ArrayList<>();
		for (E instance : parentObjInstance) {
			if (instance != null) {
				result.addAll(retrieveFieldsByType(instance, filterType));
			}
		}
		return result;
	}

	/**
	 * Values of the fields declared by the class of the instance (not inherited) whose type is filterType or a subtype.
	 * Null values and fields that cannot be read (private fields of JDK classes on Java 9+) are skipped.
	 */
	public static <T, E> List<T> retrieveFieldsByType(E parentObjInstance, Class<T> filterType) throws IllegalArgumentException, IllegalAccessException {
		return valuesOf(retrieveAllFields(parentObjInstance.getClass()), parentObjInstance, filterType, name -> true);
	}

	/**
	 * Like {@link #retrieveFieldsByType(Object, Class)} but on the fields of the whole class hierarchy, filtered by name.
	 *
	 * @param fieldNameFilter text searched in the field name
	 * @param discardMatches  true: fields whose name contains the filter are discarded; false: only them are kept
	 * @param ignoreCase      the name is compared ignoring the case
	 */
	public static <T, E> List<T> retrieveFieldsByTypeContaininingFilter(E parentObjInstance, Class<T> filterType, String fieldNameFilter, boolean discardMatches,
			boolean ignoreCase) throws IllegalArgumentException, IllegalAccessException {
		return filterFields(getAllFieldsList(parentObjInstance.getClass()), parentObjInstance, filterType, fieldNameFilter, discardMatches, ignoreCase);
	}

	/**
	 * All fields of the class and of its parents, the class first.
	 *
	 * @throws IllegalArgumentException if the class is {@code null}
	 */
	public static List<Field> getAllFieldsList(final Class<?> cls) throws IllegalArgumentException {
		if (cls == null) {
			throw new IllegalArgumentException("The class must not be null");
		}
		List<Field> allFields = new ArrayList<>();
		for (Class<?> current = cls; current != null; current = current.getSuperclass()) {
			Collections.addAll(allFields, current.getDeclaredFields());
		}
		return allFields;
	}

	/** @see #getAllFieldsList(Class) */
	public static Field[] getAllFields(final Class<?> cls) {
		List<Field> allFieldsList = getAllFieldsList(cls);
		return allFieldsList.toArray(new Field[allFieldsList.size()]);
	}

	/** Values of the given fields of the instance with type filterType, filtered by name (see {@link #retrieveFieldsByTypeContaininingFilter}) */
	public static <T, E> List<T> filterFields(List<Field> fields, E parentObjInstance, Class<T> filterType, String fieldNameFilter, boolean discardMatches,
			boolean ignoreCase) throws IllegalArgumentException, IllegalAccessException {
		return valuesOf(fields, parentObjInstance, filterType, name -> {
			boolean contains = ignoreCase ? StringWorker.containsIgnoreCase(name, fieldNameFilter) : StringWorker.contains(name, fieldNameFilter);
			return contains != discardMatches;
		});
	}

	private static <T> List<T> valuesOf(List<Field> fields, Object instance, Class<T> filterType, Predicate<String> acceptName) {
		List<T> result = new ArrayList<>();
		for (Field field : fields) {
			if (!filterType.isAssignableFrom(field.getType()) || !acceptName.test(field.getName())) {
				continue;
			}
			Object value;
			try {
				field.setAccessible(true);
				value = field.get(instance);
			} catch (RuntimeException | IllegalAccessException e) {
				continue; // Java 9+: private fields of JDK classes cannot be opened (InaccessibleObjectException)
			}
			if (value != null) {
				result.add(filterType.cast(value));
			}
		}
		return result;
	}
}
