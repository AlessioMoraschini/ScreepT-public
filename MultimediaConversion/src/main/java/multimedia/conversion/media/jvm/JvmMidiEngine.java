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
package multimedia.conversion.media.jvm;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import javax.sound.midi.MetaEventListener;
import javax.sound.midi.MetaMessage;
import javax.sound.midi.MidiChannel;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Sequence;
import javax.sound.midi.Sequencer;
import javax.sound.midi.Synthesizer;

import multimedia.conversion.media.MediaEngine;
import multimedia.conversion.media.MediaEngines;
import multimedia.conversion.media.MediaPlayback;
import multimedia.conversion.media.OutputFormat;

/** MIDI files, with the synthesizer of the JVM (play only) */
public class JvmMidiEngine implements MediaEngine {

	private static final List<String> EXTENSIONS = Arrays.asList("mid", "midi", "kar", "rmi");
	private static final int END_OF_TRACK = 0x2F;
	private static final int CHANNEL_VOLUME = 7;

	@Override
	public String id() {
		return "jvm-midi";
	}

	@Override
	public String displayName() {
		return "Java MIDI";
	}

	@Override
	public int priority() {
		return 10;
	}

	@Override
	public List<String> extensions() {
		return EXTENSIONS;
	}

	@Override
	public boolean canRead(File file) {
		if (!EXTENSIONS.contains(MediaEngines.extensionOf(file))) {
			return false;
		}
		try {
			MidiSystem.getSequence(file);
			return true;
		} catch (Exception e) {
			return false;
		}
	}

	@Override
	public List<OutputFormat> outputsFor(File file) {
		return Collections.emptyList();
	}

	@Override
	public MediaPlayback open(File file) throws IOException {
		try {
			return new MidiPlayback(MidiSystem.getSequence(file));
		} catch (Exception e) {
			throw new IOException(file.getName() + ": " + e.getMessage(), e);
		}
	}

	@Override
	public void convert(File source, File target, OutputFormat format, ProgressSink sink) throws IOException {
		throw new IOException("MIDI cannot be converted");
	}

	private static final class MidiPlayback implements MediaPlayback {

		private final Sequence sequence;
		private Sequencer sequencer;
		private float speed = 1f;

		@Override
		public synchronized void setSpeed(float newSpeed) {
			speed = newSpeed;
			if (sequencer != null) {
				sequencer.setTempoFactor(speed);
			}
		}
		private Synthesizer synthesizer;
		private volatile Listener listener;
		private long position;
		private float volume = 1f;

		MidiPlayback(Sequence sequence) {
			this.sequence = sequence;
		}

		/** The devices are opened at the first play: opening a file must work without a sound card */
		private boolean ready() {
			if (sequencer != null) {
				return true;
			}
			try {
				synthesizer = MidiSystem.getSynthesizer();
				synthesizer.open();
				sequencer = MidiSystem.getSequencer(false);
				sequencer.open();
				sequencer.getTransmitter().setReceiver(synthesizer.getReceiver());
				sequencer.setSequence(sequence);
				sequencer.addMetaEventListener(new MetaEventListener() {
					@Override
					public void meta(MetaMessage message) {
						Listener current = listener;
						if (message.getType() == END_OF_TRACK && current != null) {
							current.ended();
						}
					}
				});
				return true;
			} catch (Exception e) {
				close();
				Listener current = listener;
				if (current != null) {
					current.error(e.getMessage());
				}
				return false;
			}
		}

		@Override
		public long durationMillis() {
			return sequence.getMicrosecondLength() / 1000;
		}

		@Override
		public synchronized long positionMillis() {
			return sequencer != null ? sequencer.getMicrosecondPosition() / 1000 : position;
		}

		@Override
		public boolean hasVideo() {
			return false;
		}

		@Override
		public void setListener(Listener newListener) {
			listener = newListener;
		}

		@Override
		public synchronized void play() {
			if (ready()) {
				if (positionMillis() >= durationMillis()) {
					position = 0;
				}
				sequencer.setMicrosecondPosition(position * 1000);
				sequencer.start();
				sequencer.setTempoFactor(speed);
				applyVolume();
			}
		}

		@Override
		public synchronized void pause() {
			if (sequencer != null) {
				position = sequencer.getMicrosecondPosition() / 1000;
				sequencer.stop();
			}
		}

		@Override
		public synchronized boolean isPlaying() {
			return sequencer != null && sequencer.isRunning();
		}

		@Override
		public synchronized void seek(long millis) {
			position = Math.max(0, Math.min(millis, durationMillis()));
			if (sequencer != null) {
				sequencer.setMicrosecondPosition(position * 1000);
			}
		}

		@Override
		public synchronized void setVolume(float newVolume) {
			volume = newVolume;
			applyVolume();
		}

		private void applyVolume() {
			if (synthesizer != null) {
				for (MidiChannel channel : synthesizer.getChannels()) {
					if (channel != null) {
						channel.controlChange(CHANNEL_VOLUME, Math.round(volume * 127));
					}
				}
			}
		}

		@Override
		public synchronized void close() {
			if (sequencer != null) {
				position = sequencer.getMicrosecondPosition() / 1000;
				sequencer.close();
				sequencer = null;
			}
			if (synthesizer != null) {
				synthesizer.close();
				synthesizer = null;
			}
		}
	}
}
