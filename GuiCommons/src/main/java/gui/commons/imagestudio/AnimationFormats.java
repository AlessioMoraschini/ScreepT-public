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
package gui.commons.imagestudio;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.apache.log4j.Logger;

/** GIF is always there; video formats come from the host, when it has something able to write them */
public final class AnimationFormats {

	private static final Logger logger = Logger.getLogger(AnimationFormats.class);

	private static volatile Supplier<List<AnimationFormat>> video;

	private AnimationFormats() {
	}

	/** The supplier answers with an empty list while video cannot be written */
	public static void setVideoProvider(Supplier<List<AnimationFormat>> provider) {
		video = provider;
	}

	public static List<AnimationFormat> all() {
		List<AnimationFormat> formats = new ArrayList<AnimationFormat>();
		formats.add(new GifAnimationFormat());
		Supplier<List<AnimationFormat>> provider = video;
		if (provider != null) {
			try {
				formats.addAll(provider.get());
			} catch (RuntimeException | LinkageError e) {
				logger.error("Video formats not available", e);
			}
		}
		return formats;
	}
}
