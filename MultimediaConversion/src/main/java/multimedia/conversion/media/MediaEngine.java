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
import java.util.List;

/** Something that can play and convert some media files: the JVM itself, or an external engine added by a plugin */
public interface MediaEngine {

	/** Progress and cancellation of a conversion */
	interface ProgressSink {
		/** @param fraction from 0 to 1, negative if unknown */
		void progress(double fraction);

		boolean isCancelled();
	}

	/** Thrown by {@link MediaEngine#convert} when the sink asked to stop */
	class CancelledException extends IOException {
		private static final long serialVersionUID = 1L;

		public CancelledException() {
			super("cancelled");
		}
	}

	String id();

	String displayName();

	/** Among the engines able to read a file, the highest wins */
	int priority();

	/** Extensions (lowercase, no dot) worth offering this engine */
	List<String> extensions();

	boolean canRead(File file);

	/** Formats the file can be converted to; empty if it can only be played */
	List<OutputFormat> outputsFor(File file);

	MediaPlayback open(File file) throws IOException;

	/** Writes the converted file to target, which the caller owns (it may already exist, empty) */
	void convert(File source, File target, OutputFormat format, ProgressSink sink) throws IOException;

	/** True if {@link #convertSection} works with this engine */
	default boolean supportsSections() {
		return false;
	}

	/**
	 * Like {@link #convert}, for the part of the file between two times.
	 *
	 * @param startMillis where the export begins
	 * @param endMillis where it ends; negative = the end of the file
	 * @param removeAudio true for a video without its sound
	 */
	default void convertSection(File source, File target, OutputFormat format, long startMillis, long endMillis, boolean removeAudio,
			ProgressSink sink) throws IOException {
		throw new IOException("This engine cannot export a section");
	}
}
