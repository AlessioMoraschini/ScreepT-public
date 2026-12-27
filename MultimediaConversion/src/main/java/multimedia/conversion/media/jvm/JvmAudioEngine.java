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
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;

import multimedia.conversion.media.MediaEngine;
import multimedia.conversion.media.MediaEngines;
import multimedia.conversion.media.MediaPlayback;
import multimedia.conversion.media.MediaSource;
import multimedia.conversion.media.OutputFormat;
import multimedia.conversion.media.StreamPlayback;

/** The uncompressed audio every JVM knows: WAV, AIFF, AU */
public class JvmAudioEngine implements MediaEngine {

	private static final List<String> EXTENSIONS = Arrays.asList("wav", "aif", "aiff", "aifc", "au", "snd");

	@Override
	public String id() {
		return "jvm-audio";
	}

	@Override
	public String displayName() {
		return "Java audio";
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
		try (AudioInputStream stream = openPcm(file)) {
			return true;
		} catch (IOException e) {
			return false;
		}
	}

	@Override
	public List<OutputFormat> outputsFor(File file) {
		if (!canRead(file)) {
			return Collections.emptyList();
		}
		List<OutputFormat> formats = new ArrayList<OutputFormat>();
		formats.add(new OutputFormat("wav", "WAV", OutputFormat.Kind.AUDIO));
		formats.add(new OutputFormat("aiff", "AIFF", OutputFormat.Kind.AUDIO));
		formats.add(new OutputFormat("au", "AU", OutputFormat.Kind.AUDIO));
		return formats;
	}

	@Override
	public MediaPlayback open(final File file) throws IOException {
		final long duration;
		try (AudioInputStream stream = openPcm(file)) {
			long frames = stream.getFrameLength();
			float rate = stream.getFormat().getFrameRate();
			duration = frames > 0 && rate > 0 ? (long) (frames * 1000d / rate) : -1;
		}
		return new StreamPlayback(new MediaSource() {
			@Override
			public long durationMillis() {
				return duration;
			}

			@Override
			public boolean hasVideo() {
				return false;
			}

			@Override
			public AudioInputStream openAudio(long fromMillis) throws IOException {
				AudioInputStream stream = openPcm(file);
				AudioFormat format = stream.getFormat();
				long left = (long) (fromMillis * format.getFrameRate() / 1000) * format.getFrameSize();
				byte[] buffer = new byte[format.getFrameSize() * 4096];
				while (left > 0) {
					int read = stream.read(buffer, 0, (int) Math.min(buffer.length, left));
					if (read < 0) {
						break;
					}
					left -= read;
				}
				return stream;
			}

			@Override
			public FrameStream openVideo(long fromMillis) {
				return null;
			}
		});
	}

	@Override
	public void convert(File source, File target, OutputFormat format, final ProgressSink sink) throws IOException {
		AudioFileFormat.Type type = "wav".equals(format.getExtension()) ? AudioFileFormat.Type.WAVE
				: "aiff".equals(format.getExtension()) ? AudioFileFormat.Type.AIFF : AudioFileFormat.Type.AU;
		try (AudioInputStream pcm = openPcm(source)) {
			final long total = pcm.getFrameLength() * pcm.getFormat().getFrameSize();
			InputStream counting = new FilterInputStream(pcm) {
				private long done;

				@Override
				public int read(byte[] buffer, int offset, int length) throws IOException {
					if (sink.isCancelled()) {
						throw new CancelledException();
					}
					int read = super.read(buffer, offset, length);
					done += Math.max(0, read);
					sink.progress(total > 0 ? Math.min(1d, (double) done / total) : -1);
					return read;
				}
			};
			AudioSystem.write(new AudioInputStream(counting, pcm.getFormat(), pcm.getFrameLength()), type, target);
		}
	}

	/** The file as 16 bit signed PCM, little endian, same rate and channels */
	public static AudioInputStream openPcm(File file) throws IOException {
		try {
			AudioInputStream stream = AudioSystem.getAudioInputStream(file);
			AudioFormat in = stream.getFormat();
			if (AudioFormat.Encoding.PCM_SIGNED.equals(in.getEncoding()) && in.getSampleSizeInBits() == 16 && !in.isBigEndian()) {
				return stream;
			}
			AudioFormat pcm = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, in.getSampleRate(), 16, in.getChannels(),
					in.getChannels() * 2, in.getSampleRate(), false);
			if (!AudioSystem.isConversionSupported(pcm, in)) {
				stream.close();
				throw new IOException(file.getName() + ": " + in);
			}
			AudioInputStream converted = AudioSystem.getAudioInputStream(pcm, stream);
			return converted;
		} catch (UnsupportedAudioFileException | IllegalArgumentException e) {
			throw new IOException(file.getName() + ": " + e.getMessage(), e);
		}
	}
}
