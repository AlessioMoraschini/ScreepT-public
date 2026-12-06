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

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * IPv4 addresses and MAC addresses as text and bytes
 * @author Alessio Moraschini 2018
 */
public class IPaddressConverter {

	private static final String OCTET = "(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)";
	private static final Pattern IP_IN_TEXT = Pattern.compile("(?:" + OCTET + "\\.){3}" + OCTET);
	private static final Pattern IP_EXACT = Pattern.compile("(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})");

	/** First IPv4 address found in the text, "" if none */
	public static String extractIpFromString(String raw) {
		if (raw == null) {
			return "";
		}
		Matcher matcher = IP_IN_TEXT.matcher(raw);
		return matcher.find() ? matcher.group() : "";
	}

	/**
	 * "192.168.1.10" (spaces around are ignored) as 4 bytes, most significant first
	 * @return null if it is not a dotted IPv4 address with 4 numbers from 0 to 255
	 */
	public static byte[] asBytes(String addr) {
		if (addr == null) {
			return null;
		}
		Matcher m = IP_EXACT.matcher(addr.trim());
		if (!m.matches()) {
			return null;
		}
		byte[] bytes = new byte[4];
		for (int i = 0; i < 4; i++) {
			int value = Integer.parseInt(m.group(i + 1));
			if (value > 255) {
				return null;
			}
			bytes[i] = (byte) value;
		}
		return bytes;
	}

	/** Bytes as unsigned numbers separated by dots ("192.168.1.10"), "" for null */
	public static String getIpAddress(byte[] rawBytes) {
		if (rawBytes == null) {
			return "";
		}
		StringBuilder ip = new StringBuilder();
		for (byte raw : rawBytes) {
			ip.append(ip.length() > 0 ? "." : "").append(raw & 0xFF);
		}
		return ip.toString();
	}

	/** "0A:1B:2C:3D:4E:5F", "" for null */
	public static String getMacFromBytes(byte[] mac) {
		if (mac == null) {
			return "";
		}
		StringBuilder sb = new StringBuilder(18);
		for (byte b : mac) {
			sb.append(sb.length() > 0 ? ":" : "").append(String.format("%02x", b));
		}
		return sb.toString().toUpperCase(Locale.ROOT);
	}
}
