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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JToggleButton;

import org.junit.Test;

public class ReflectionUtilsTest {

	static class Parent {
		JButton parentSave = new JButton("parentSave");
		JButton parentNostyle = new JButton("parentNostyle");
	}

	static class Panel extends Parent {
		private JButton save = new JButton("save");
		JButton saveNoStyle = new JButton("saveNoStyle");
		JToggleButton toggle = new JToggleButton("toggle");
		JButton notYetCreated = null;
		String text = "not a button";
		static JButton shared = new JButton("shared");
	}

	private static List<String> texts(List<? extends AbstractButton> buttons) {
		List<String> result = new ArrayList<String>();
		for (AbstractButton b : buttons) {
			result.add(b.getText());
		}
		result.sort(null);
		return result;
	}

	private static List<String> list(String... values) {
		List<String> result = new ArrayList<String>(java.util.Arrays.asList(values));
		result.sort(null);
		return result;
	}

	@Test
	public void fieldsOfTheClassOnlyOrOfTheHierarchy() {
		List<Field> own = ReflectionUtils.retrieveAllFields(Panel.class);
		assertEquals(6, own.stream().filter(f -> !f.isSynthetic()).count()); // coverage tools add synthetic fields
		List<Field> all = ReflectionUtils.getAllFieldsList(Panel.class);
		assertTrue(all.size() >= 8);
		assertEquals(Panel.class, all.get(0).getDeclaringClass()); // the class first, then the parents
		assertArrayEquals(all.toArray(), ReflectionUtils.getAllFields(Panel.class));
	}

	@Test(expected = IllegalArgumentException.class)
	public void nullClassIsRefused() {
		ReflectionUtils.getAllFieldsList(null);
	}

	@Test
	public void byTypeSkipsNullsAndOtherTypes() throws Exception {
		Panel panel = new Panel();
		assertEquals(list("save", "saveNoStyle", "shared"), texts(ReflectionUtils.retrieveFieldsByType(panel, JButton.class)));
		assertEquals(list("save", "saveNoStyle", "shared", "toggle"), texts(ReflectionUtils.retrieveFieldsByType(panel, AbstractButton.class)));
		assertEquals(list("toggle", "toggle"), texts(ReflectionUtils.retrieveFieldsByType(JToggleButton.class, panel, null, panel)));
	}

	@Test
	public void byTypeAndName() throws Exception {
		Panel panel = new Panel();
		assertEquals(list("saveNoStyle", "parentNostyle"),
				texts(ReflectionUtils.retrieveFieldsByTypeContaininingFilter(panel, JButton.class, "nostyle", false, true)));
		assertEquals(list("save", "shared", "parentSave"),
				texts(ReflectionUtils.retrieveFieldsByTypeContaininingFilter(panel, JButton.class, "nostyle", true, true)));
		assertEquals(list("save", "saveNoStyle", "shared", "parentSave", "parentNostyle"),
				texts(ReflectionUtils.retrieveFieldsByTypeContaininingFilter(panel, JButton.class, "nostyle", true, false)));
		assertEquals(list(), texts(ReflectionUtils.retrieveFieldsByTypeContaininingFilter(panel, JButton.class, "nostyle", false, false)));
		// no filter: nothing contains it
		assertEquals(list(), texts(ReflectionUtils.retrieveFieldsByTypeContaininingFilter(panel, JButton.class, null, false, false)));
		assertEquals(5, ReflectionUtils.retrieveFieldsByTypeContaininingFilter(panel, JButton.class, null, true, true).size());
	}

	@Test
	public void unreadableFieldsOfJdkClassesAreSkipped() throws Exception {
		// on Java 9+ the private fields of java.lang classes cannot be opened: no exception, just skipped
		ReflectionUtils.retrieveFieldsByType("text", Object.class);
		ReflectionUtils.retrieveFieldsByTypeContaininingFilter(new java.util.ArrayList<String>(), Object.class, "", true, true);
	}
}
