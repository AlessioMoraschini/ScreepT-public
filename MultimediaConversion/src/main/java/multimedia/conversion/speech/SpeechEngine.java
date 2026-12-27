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
package multimedia.conversion.speech;

import java.io.IOException;
import java.util.List;

import multimedia.conversion.media.MediaEngine.ProgressSink;

/** Reads texts aloud and writes down what is said, all on this computer. Every call that works on audio is slow: never on the event thread. */
public interface SpeechEngine {

	enum Task {
		READ, DICTATE
	}

	/** Codes of the languages it can work with (en, it...) */
	List<String> languages();

	/** Why the task cannot work on this computer, in the language of the user; null when it can */
	String problem(Task task, String language);

	/** The voices that read a language, the recommended one first */
	List<Choice> voices(String language);

	/** The models that understand the speech (every language), the recommended one first */
	List<Choice> models();

	/** @param choice id of the voice or of the model; what has to be downloaded before it can work, empty when it is ready */
	List<Download> missing(Task task, String choice);

	void download(List<Download> parts, ProgressSink sink) throws IOException;

	/**
	 * @param speed      1 = normal, 2 = twice as fast
	 * @param expression 1 = as the voice was made, less = flatter and more regular, more = livelier
	 */
	Clip speak(String sentence, String voice, float speed, float expression) throws IOException;

	/** @param samples mono, {@link #RECORDING_RATE} samples a second, from -1 to 1 */
	String transcribe(float[] samples, String language, String model) throws IOException;

	/** Frees the memory (and stops the work in progress): the next call starts it again */
	void close();

	/** The memory is freed by itself after this time without requests */
	void setIdleMinutes(int minutes);

	/** Bytes taken on the disk by what was downloaded */
	long diskSpace();

	/** Deletes what was downloaded: it can be downloaded again */
	void deleteDownloads() throws IOException;

	int RECORDING_RATE = 16000;

	/** A voice or a model to choose from */
	final class Choice {
		public final String id;
		public final String name;
		/** Id of the text that describes it */
		public final String description;

		public Choice(String id, String name, String description) {
			this.id = id;
			this.name = name;
			this.description = description;
		}
	}

	/** Something to download, with what the user has the right to know before saying yes */
	class Download {
		public final String name;
		public final String license;
		public final String source;
		public final long bytes;

		public Download(String name, String license, String source, long bytes) {
			this.name = name;
			this.license = license;
			this.source = source;
			this.bytes = bytes;
		}
	}

	/** Mono sound, 16 bit */
	final class Clip {
		public final short[] samples;
		public final int rate;

		public Clip(short[] samples, int rate) {
			this.samples = samples;
			this.rate = rate;
		}
	}
}
