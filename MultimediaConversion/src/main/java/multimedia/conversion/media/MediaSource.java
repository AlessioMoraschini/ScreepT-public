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
import java.io.IOException;

import javax.sound.sampled.AudioInputStream;

/** Decoded audio and frames of a file, from any position: what {@link StreamPlayback} needs from an engine */
public interface MediaSource {

	/** Frames in order; next() returns null at the end. The image may be reused after two more calls. */
	interface FrameStream extends Closeable {
		Frame next() throws IOException;
	}

	final class Frame {
		public final BufferedImage image;
		public final long millis;

		public Frame(BufferedImage image, long millis) {
			this.image = image;
			this.millis = millis;
		}
	}

	/** -1 if unknown */
	long durationMillis();

	boolean hasVideo();

	/** PCM signed audio from the position, or null if there is none */
	AudioInputStream openAudio(long fromMillis) throws IOException;

	/** Frames from the position, or null if there are none */
	FrameStream openVideo(long fromMillis) throws IOException;
}
