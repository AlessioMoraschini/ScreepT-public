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
package test.util.gui;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** No test reaches the real servers of ScreepT, also when it forgets to choose another one: the address goes nowhere and is written down */
public final class NoRealServer extends ProxySelector {

	private static final String OURS = "am-design-development.com";
	private static final List<String> TRIED = new CopyOnWriteArrayList<String>();

	private final ProxySelector before;

	private NoRealServer(ProxySelector before) {
		this.before = before;
	}

	public static synchronized void install() {
		if (!(ProxySelector.getDefault() instanceof NoRealServer)) {
			ProxySelector.setDefault(new NoRealServer(ProxySelector.getDefault()));
		}
	}

	/** The addresses of the real servers that were asked for: must be empty at the end of a test */
	public static List<String> tried() {
		return TRIED;
	}

	@Override
	public List<Proxy> select(URI uri) {
		List<Proxy> usual = before == null ? Arrays.asList(Proxy.NO_PROXY) : before.select(uri);
		String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(java.util.Locale.ROOT);
		if (!host.equals(OURS) && !host.endsWith("." + OURS)) {
			return usual;
		}
		TRIED.add(uri.toString());
		System.err.println("A TEST ASKED FOR THE REAL SERVER, refused: " + uri);
		return Arrays.asList(new Proxy(Proxy.Type.HTTP, new InetSocketAddress("127.0.0.1", 9))); // nobody listens there
	}

	@Override
	public void connectFailed(URI uri, SocketAddress address, IOException e) {
		if (before != null) {
			before.connectFailed(uri, address, e);
		}
	}
}
