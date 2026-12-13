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
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;

/** Converts one file without ever overwriting anything: it works on a temporary file and renames it at the end */
public final class BatchConverter {

	private BatchConverter() {
	}

	/**
	 * @param outputDir where to write, null for the folder of the source
	 * @return the file written
	 */
	public static File convert(File source, File outputDir, OutputFormat format, MediaEngine.ProgressSink sink)
			throws IOException {
		MediaEngine engine = engineFor(source, format);
		if (engine == null) {
			throw new IOException(source.getName() + " -> " + format.getExtension() + ": no engine");
		}
		File folder = outputDir != null ? outputDir : source.getAbsoluteFile().getParentFile();
		Files.createDirectories(folder.toPath());
		if (sink.isCancelled()) {
			throw new MediaEngine.CancelledException();
		}
		File temporary = File.createTempFile(".scpt-", "." + format.getExtension(), folder);
		try {
			engine.convert(source, temporary, format, sink);
			if (temporary.length() == 0) {
				throw new IOException(source.getName() + ": nothing written");
			}
			return moveToFreeName(temporary, folder, baseName(source), format.getExtension());
		} finally {
			Files.deleteIfExists(temporary.toPath());
		}
	}

	/** The engine able to read the file and to write the format, or null */
	public static MediaEngine engineFor(File source, OutputFormat format) {
		for (MediaEngine engine : MediaEngines.all()) {
			if (engine.canRead(source) && engine.outputsFor(source).contains(format)) {
				return engine;
			}
		}
		return null;
	}

	static String baseName(File file) {
		String name = file.getName();
		int dot = name.lastIndexOf('.');
		return dot > 0 ? name.substring(0, dot) : name;
	}

	private static File moveToFreeName(File temporary, File folder, String base, String extension) throws IOException {
		for (int i = 0;; i++) {
			File target = new File(folder, base + (i == 0 ? "" : " (" + i + ")") + "." + extension);
			if (target.exists()) {
				continue;
			}
			try {
				Files.move(temporary.toPath(), target.toPath());
				return target;
			} catch (FileAlreadyExistsException e) {
				// taken in the meantime: next name
			}
		}
	}
}
