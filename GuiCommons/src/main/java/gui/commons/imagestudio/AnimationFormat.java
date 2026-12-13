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

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;

/** A file type the animations can be saved in */
public interface AnimationFormat {

	/** The frames, made one at a time when asked */
	interface Source {
		int count();

		int fps();

		BufferedImage frame(int index);
	}

	interface Progress {
		/** @param fraction 0..1 */
		void progress(double fraction);

		boolean isCancelled();
	}

	/** Lowercase, no dot */
	String extension();

	String label();

	/**
	 * Writes the whole animation to target (overwritten).
	 *
	 * @throws InterruptedIOException if the progress asked to stop
	 */
	void write(Source frames, File target, Progress progress) throws IOException;
}
