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

/** A format an engine can write. Two formats with the same extension are the same choice for the user. */
public final class OutputFormat {

	public enum Kind {
		VIDEO, AUDIO, IMAGE
	}

	private final String extension;
	private final String label;
	private final Kind kind;

	public OutputFormat(String extension, String label, Kind kind) {
		this.extension = extension;
		this.label = label;
		this.kind = kind;
	}

	public String getExtension() {
		return extension;
	}

	public Kind getKind() {
		return kind;
	}

	@Override
	public String toString() {
		return label + " (." + extension + ")";
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof OutputFormat && extension.equals(((OutputFormat) other).extension);
	}

	@Override
	public int hashCode() {
		return extension.hashCode();
	}
}
