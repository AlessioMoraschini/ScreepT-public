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
package various.common.light.network.http;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.net.Authenticator;
import java.net.Authenticator.RequestorType;
import java.net.InetAddress;
import java.net.PasswordAuthentication;
import java.net.URL;

import org.junit.After;
import org.junit.Test;

public class ProxyPasswordTest {

	@After
	public void clean() {
		HttpHelper.removePreviousProxyAuthentication();
	}

	private static PasswordAuthentication ask(RequestorType who) throws Exception {
		return Authenticator.requestPasswordAuthentication("h", InetAddress.getLoopbackAddress(), 80, "http", "realm", "basic", new URL("http://h/"), who);
	}

	@Test
	public void onlyTheProxyReceivesItsPassword() throws Exception {
		HttpHelper.setDefaultProxyAutentication("me", "secret".toCharArray());
		assertNull(ask(RequestorType.SERVER));
		assertEquals("me", ask(RequestorType.PROXY).getUserName());
		assertEquals("secret", new String(ask(RequestorType.PROXY).getPassword()));
	}
}
