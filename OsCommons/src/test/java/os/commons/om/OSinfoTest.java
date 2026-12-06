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
package os.commons.om;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class OSinfoTest {

	@Test
	public void theOsIsRecognisedFromItsName() {
		assertEquals(OSenum.Windows, new OSinfo("Windows 11", "amd64", "10.0").getOsEnum());
		assertEquals(OSenum.Windows, new OSinfo("WINDOWS SERVER 2019", "x86", "10.0").getOsEnum());
		assertEquals(OSenum.MacOS, new OSinfo("Mac OS X", "aarch64", "14.1").getOsEnum());
		assertEquals("darwin contains win but is a Mac", OSenum.MacOS, new OSinfo("Darwin", "x86_64", "23").getOsEnum());
		assertEquals(OSenum.Linux, new OSinfo("Linux", "amd64", "6.1").getOsEnum());
		assertEquals(OSenum.OTHER, new OSinfo("SunOS", "sparc", "5.11").getOsEnum());
		assertEquals(OSenum.OTHER, new OSinfo("", "x", "1").getOsEnum());
	}

	@Test
	public void exactlyOneKindIsTrue() {
		for (String name : new String[] {"Windows 10", "Mac OS X", "Linux", "FreeBSD"}) {
			OSinfo os = new OSinfo(name, null, null);
			int kinds = (os.isWindows() ? 1 : 0) + (os.isMac() ? 1 : 0) + (os.isLinux() ? 1 : 0) + (os.isOther() ? 1 : 0);
			assertEquals(name, 1, kinds);
		}
		assertTrue(new OSinfo("Windows 10", null, null).isWindows());
		assertTrue(new OSinfo("Mac OS X", null, null).isMac());
		assertTrue(new OSinfo("Linux", null, null).isLinux());
		assertTrue(new OSinfo("FreeBSD", null, null).isOther());
	}

	@Test
	public void aMissingNameIsAGenericOs() {
		OSinfo os = new OSinfo(null, null, null);
		assertTrue(os.isOther());
		assertEquals("generic", os.getOsNameShort());
		assertEquals(null, os.getOsName());
		assertEquals(null, os.getOsArch());
		assertEquals(null, os.getOsVersion());
	}

	@Test
	public void gettersKeepTheGivenValues() {
		OSinfo os = new OSinfo("Linux", "aarch64", "6.8");
		assertEquals("Linux", os.getOsName());
		assertEquals("linux", os.getOsNameShort());
		assertEquals("aarch64", os.getOsArch());
		assertEquals("6.8", os.getOsVersion());
	}

	@Test
	public void theDefaultIsTheRunningOs() {
		OSinfo os = new OSinfo();
		assertEquals(System.getProperty("os.name"), os.getOsName());
		assertEquals(System.getProperty("os.arch"), os.getOsArch());
		assertEquals(System.getProperty("os.version"), os.getOsVersion());
		assertEquals(System.getProperty("os.name").toLowerCase().startsWith("windows"), os.isWindows());
		assertFalse(os.isWindows() && os.isLinux());
	}

	@Test
	public void lowerCaseUsesNoLocaleRules() {
		// Turkish rules would turn "WIN" into "wın" and break the check
		assertEquals(OSenum.Windows, OSinfo.osEnumOf("windows"));
		assertEquals(OSenum.Windows, new OSinfo("WINDOWS", null, null).getOsEnum());
	}
}
