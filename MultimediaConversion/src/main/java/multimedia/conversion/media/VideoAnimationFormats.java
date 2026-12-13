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
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import gui.commons.imagestudio.AnimationFormat;

/**
 * Video formats for the Image Studio animations, available when the media plugin is installed and ffmpeg is there. The
 * frames go to a temporary Motion JPEG file that the engine converts like any other video.
 */
public final class VideoAnimationFormats {

	private static final String ENGINE = "ffmpeg";

	private VideoAnimationFormats() {
	}

	/** Empty while video cannot be written; nothing is installed or downloaded here */
	public static List<AnimationFormat> list() {
		MediaEngines.refresh();
		List<AnimationFormat> result = new ArrayList<AnimationFormat>();
		for (MediaEngine engine : MediaEngines.all()) {
			if (ENGINE.equals(engine.id()) && engine instanceof InstallableEngine && ((InstallableEngine) engine).isReady()) {
				// asked for a video source: the answer holds what this ffmpeg can encode
				for (OutputFormat output : engine.outputsFor(new File("animation.mp4"))) {
					if (output.getKind() == OutputFormat.Kind.VIDEO) {
						result.add(new Video(engine, output));
					}
				}
			}
		}
		return result;
	}

	private static final class Video implements AnimationFormat {
		private final MediaEngine engine;
		private final OutputFormat output;

		Video(MediaEngine engine, OutputFormat output) {
			this.engine = engine;
			this.output = output;
		}

		@Override
		public String extension() {
			return output.getExtension();
		}

		@Override
		public String label() {
			return output.toString();
		}

		@Override
		public void write(Source frames, File target, final Progress progress) throws IOException {
			File movie = File.createTempFile("screept_frames", ".avi");
			try {
				MjpegAvi.write(frames, movie, progress);
				engine.convert(movie, target, output, new MediaEngine.ProgressSink() {
					@Override
					public void progress(double fraction) {
						if (fraction >= 0) {
							progress.progress(MjpegAvi.SHARE + (1 - MjpegAvi.SHARE) * fraction);
						}
					}

					@Override
					public boolean isCancelled() {
						return progress.isCancelled();
					}
				});
			} catch (MediaEngine.CancelledException e) {
				throw new InterruptedIOException("cancelled");
			} finally {
				Files.deleteIfExists(movie.toPath());
			}
		}
	}
}
