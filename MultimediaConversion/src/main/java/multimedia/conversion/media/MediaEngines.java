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
package multimedia.conversion.media;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import multimedia.conversion.media.jvm.JvmAudioEngine;
import multimedia.conversion.media.jvm.JvmImageEngine;
import multimedia.conversion.media.jvm.JvmMidiEngine;

/** The engines available: the ones of the JVM are built in, plugins register theirs */
public final class MediaEngines {

	private static final List<MediaEngine> ENGINES = new ArrayList<MediaEngine>(
			Arrays.<MediaEngine> asList(new JvmAudioEngine(), new JvmMidiEngine(), new JvmImageEngine()));
	private static Runnable provider;

	private MediaEngines() {
	}

	/** Called before the media windows open, so that the application can register the engines of the plugins */
	public static synchronized void setProvider(Runnable newProvider) {
		provider = newProvider;
	}

	public static void refresh() {
		Runnable current;
		synchronized (MediaEngines.class) {
			current = provider;
		}
		if (current != null) {
			current.run();
		}
	}

	public static synchronized void register(MediaEngine engine) {
		unregister(engine.id());
		ENGINES.add(engine);
		Collections.sort(ENGINES, new Comparator<MediaEngine>() {
			@Override
			public int compare(MediaEngine a, MediaEngine b) {
				return Integer.compare(b.priority(), a.priority());
			}
		});
	}

	public static synchronized void unregister(String id) {
		for (int i = ENGINES.size() - 1; i >= 0; i--) {
			if (ENGINES.get(i).id().equals(id)) {
				ENGINES.remove(i);
			}
		}
	}

	public static synchronized List<MediaEngine> all() {
		return new ArrayList<MediaEngine>(ENGINES);
	}

	/** The best engine for the file, or null */
	public static MediaEngine forFile(File file) {
		if (file == null || !file.isFile()) {
			return null;
		}
		for (MediaEngine engine : all()) {
			if (engine.canRead(file)) {
				return engine;
			}
		}
		return null;
	}

	/**
	 * If only an engine still to be installed can read the file, asks to install it. False if the user refused.
	 */
	public static boolean ensureReady(java.awt.Component parent, File file) {
		MediaEngine engine = forFile(file);
		if (engine instanceof InstallableEngine && !((InstallableEngine) engine).isReady()) {
			return ((InstallableEngine) engine).install(parent);
		}
		return true;
	}

	public static Set<String> extensions() {
		Set<String> result = new LinkedHashSet<String>();
		for (MediaEngine engine : all()) {
			result.addAll(engine.extensions());
		}
		return result;
	}

	public static String extensionOf(File file) {
		String name = file.getName();
		int dot = name.lastIndexOf('.');
		return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
	}
}
