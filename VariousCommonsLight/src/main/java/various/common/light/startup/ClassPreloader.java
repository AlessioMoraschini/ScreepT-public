/**
 *
 * =========================================================================================
 *  Copyright (C) 2019-2026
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
package various.common.light.startup;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Faster start on computers with more than one core: the classes that a start always needs are read from the jar and verified
 * by a few background threads, while the main thread goes on. Only loading: no class is initialized here, so the order of the
 * start does not change. The names come from a list (recorded from a real start with -verbose:class): a name that does not exist
 * any more, or not in this Java, is skipped. Any problem only means a start as slow as without it.
 */
public final class ClassPreloader {

	private static final int MAX_THREADS = 4;

	private ClassPreloader() {
	}

	/** Starts loading, in background, the classes listed in the resource (one name for each line) */
	public static void start(String listResource, Class<?> owner) {
		int threads = Math.min(MAX_THREADS, Runtime.getRuntime().availableProcessors() - 1);
		if (threads < 1) {
			return;
		}
		Thread reader = new Thread(() -> {
			List<String> names = read(listResource, owner);
			AtomicInteger next = new AtomicInteger();
			for (int i = 0; i < threads; i++) {
				Thread worker = new Thread(() -> load(names, next, owner.getClassLoader()), "class-preloader-" + i);
				worker.setDaemon(true);
				worker.start();
			}
		}, "class-preloader");
		reader.setDaemon(true);
		reader.start();
	}

	/**
	 * Loads the classes one after the other, in the calling thread: for what is needed later (the windows not open yet), from a
	 * low priority thread, without competing with what the user is doing.
	 */
	public static void loadNow(String listResource, Class<?> owner) {
		load(read(listResource, owner), new AtomicInteger(), owner.getClassLoader());
	}

	/** The names of the list; empty when it cannot be read */
	static List<String> read(String listResource, Class<?> owner) {
		List<String> names = new ArrayList<>(4000);
		try (InputStream in = owner.getResourceAsStream(listResource)) {
			if (in != null) {
				BufferedReader lines = new BufferedReader(new InputStreamReader(in, "UTF-8"));
				for (String line = lines.readLine(); line != null; line = lines.readLine()) {
					if (!line.isEmpty()) {
						names.add(line);
					}
				}
			}
		} catch (Exception e) {
			// only slower
		}
		return names;
	}

	/** Loads the names not taken by the other threads yet; returns how many it could load */
	static int load(List<String> names, AtomicInteger next, ClassLoader loader) {
		int loaded = 0;
		for (int i = next.getAndIncrement(); i < names.size(); i = next.getAndIncrement()) {
			try {
				// asking for the constructors links (verifies) the class without initializing it
				Class.forName(names.get(i), false, loader).getDeclaredConstructors();
				loaded++;
			} catch (Throwable e) {
				// not in this version or in this Java
			}
		}
		return loaded;
	}
}
