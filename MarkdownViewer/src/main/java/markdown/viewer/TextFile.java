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
package markdown.viewer;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;

import various.common.light.files.EncodingDetector;
import various.common.light.files.FileWorker;

/**
 * Reads and writes the document of the editor: in memory the lines always end with \n, on disk the file keeps the encoding,
 * the byte order mark and the line ending it had. A new file is UTF-8.
 */
final class TextFile {

	private static final String BOM = "\uFEFF";

	private String encoding = EncodingDetector.DEFAULT;
	private boolean bom;
	private String eol = "\n";
	private File file;
	private long modified;
	private long length;

	/** Text of any file, with \n at the end of the lines */
	static String textOf(File file) throws IOException {
		return new TextFile().read(file);
	}

	String read(File toRead) throws IOException {
		String found = EncodingDetector.detect(toRead, EncodingDetector.DEFAULT);
		String text = new String(Files.readAllBytes(toRead.toPath()), Charset.forName(found));
		encoding = found;
		bom = text.startsWith(BOM);
		eol = text.contains("\r\n") ? "\r\n" : "\n";
		seen(toRead);
		return unix(bom ? text.substring(1) : text);
	}

	void write(String text, File toWrite) throws IOException {
		if (!Charset.forName(encoding).newEncoder().canEncode(text)) {
			encoding = EncodingDetector.DEFAULT; // for example a Japanese word added to an ANSI file
		}
		FileWorker.writeStringToFileEncoded((bom ? BOM : "") + unix(text).replace("\n", eol), toWrite, true, encoding);
		seen(toWrite);
	}

	/** True when another program wrote the file after the last time it was read or written here */
	boolean changedOutside(File toWrite) {
		return toWrite.equals(file) && toWrite.isFile() && (toWrite.lastModified() != modified || toWrite.length() != length);
	}

	private void seen(File now) {
		file = now;
		modified = now.lastModified();
		length = now.length();
	}

	private static String unix(String text) {
		return text.replace("\r\n", "\n");
	}
}
