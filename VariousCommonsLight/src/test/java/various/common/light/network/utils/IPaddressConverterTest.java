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
package various.common.light.network.utils;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class IPaddressConverterTest {

	@Test
	public void theFirstAddressInATextIsExtracted() {
		assertEquals("192.168.1.10", IPaddressConverter.extractIpFromString("Your IP: 192.168.1.10, other 10.0.0.1"));
		assertEquals("255.255.255.255", IPaddressConverter.extractIpFromString("x255.255.255.255y"));
		assertEquals("too big octets are not an address", "", IPaddressConverter.extractIpFromString("300.300.300.300"));
		assertEquals("", IPaddressConverter.extractIpFromString("no address"));
		assertEquals("", IPaddressConverter.extractIpFromString(""));
		assertEquals("", IPaddressConverter.extractIpFromString(null));
	}

	@Test
	public void validAddressesBecomeFourBytes() {
		assertArrayEquals(new byte[] {(byte) 192, (byte) 168, 1, 10}, IPaddressConverter.asBytes(" 192.168.1.10 \n"));
		assertArrayEquals(new byte[] {0, 0, 0, 0}, IPaddressConverter.asBytes("0.0.0.0"));
		assertArrayEquals(new byte[] {(byte) 255, (byte) 255, (byte) 255, (byte) 255}, IPaddressConverter.asBytes("255.255.255.255"));
		assertArrayEquals(new byte[] {1, 2, 3, 4}, IPaddressConverter.asBytes("001.02.3.4"));
	}

	@Test
	public void anythingElseIsNull() {
		for (String bad : new String[] {null, "", "1.2.3", "1.2.3.4.5", "1..2.3.4", "1.2.3.256", "+1.2.3.4", "-1.2.3.4", "a.b.c.d", "1.2.3.4x",
				"1234.1.1.1", "1.2.3.", ".1.2.3", "::1", "<html>8.8.8.8</html>"}) {
			assertNull(String.valueOf(bad), IPaddressConverter.asBytes(bad));
		}
	}

	@Test
	public void bytesAreWrittenAsUnsignedNumbers() {
		assertEquals("192.168.1.10", IPaddressConverter.getIpAddress(new byte[] {(byte) 192, (byte) 168, 1, 10}));
		assertEquals("0.255", IPaddressConverter.getIpAddress(new byte[] {0, -1}));
		assertEquals("", IPaddressConverter.getIpAddress(new byte[0]));
		assertEquals("", IPaddressConverter.getIpAddress(null));
		assertEquals("10.0.0.1", IPaddressConverter.getIpAddress(IPaddressConverter.asBytes("10.0.0.1")));
	}

	@Test
	public void macAddressesAreUpperCaseHexPairs() {
		assertEquals("0A:1B:2C:3D:4E:FF", IPaddressConverter.getMacFromBytes(new byte[] {0x0a, 0x1b, 0x2c, 0x3d, 0x4e, (byte) 0xff}));
		assertEquals("00", IPaddressConverter.getMacFromBytes(new byte[] {0}));
		assertEquals("", IPaddressConverter.getMacFromBytes(new byte[0]));
		assertEquals("", IPaddressConverter.getMacFromBytes(null));
	}
}
