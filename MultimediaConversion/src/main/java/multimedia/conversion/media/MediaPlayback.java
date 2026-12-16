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

import java.awt.image.BufferedImage;
import java.io.Closeable;

/** A file opened for playing. Listener calls arrive from the playing threads, not from the Swing one. */
public interface MediaPlayback extends Closeable {

	interface Listener {
		void frame(BufferedImage image);

		void ended();

		void error(String message);
	}

	/** -1 if unknown */
	long durationMillis();

	long positionMillis();

	boolean hasVideo();

	void setListener(Listener listener);

	void play();

	void pause();

	boolean isPlaying();

	void seek(long millis);

	/** From 0 to 1 */
	void setVolume(float volume);

	/** 1 = normal speed. Players that cannot change it ignore the call. */
	default void setSpeed(float speed) {
		// optional
	}

	@Override
	void close();
}
