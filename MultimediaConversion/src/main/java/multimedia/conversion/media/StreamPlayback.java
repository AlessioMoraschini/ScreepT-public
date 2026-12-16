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

import java.io.IOException;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.SourceDataLine;

/**
 * Plays a {@link MediaSource}. Pause and seek stop the run and start a new one from the position, so a source only has
 * to decode forward. The audio line is the master clock; without audio (or without a sound card) the system time is.
 */
public class StreamPlayback implements MediaPlayback {

	private static final long LATE_MILLIS = 150;
	/** A source slower than the clock still moves the picture at least this often */
	private static final long MAX_STILL_NANOS = 200_000_000L;

	private final MediaSource source;
	private volatile Listener listener;
	private volatile float volume = 1f;
	private volatile float speed = 1f;
	private volatile long position;
	private Run run;

	public StreamPlayback(MediaSource source) {
		this.source = source;
	}

	@Override
	public long durationMillis() {
		return source.durationMillis();
	}

	@Override
	public boolean hasVideo() {
		return source.hasVideo();
	}

	@Override
	public void setListener(Listener newListener) {
		listener = newListener;
	}

	@Override
	public synchronized long positionMillis() {
		return run != null ? run.clock() : position;
	}

	@Override
	public synchronized boolean isPlaying() {
		return run != null;
	}

	@Override
	public synchronized void play() {
		if (run != null) {
			return;
		}
		if (durationMillis() > 0 && position >= durationMillis()) {
			position = 0;
		}
		run = new Run(position);
		run.start();
	}

	@Override
	public synchronized void pause() {
		if (run != null) {
			position = run.clock();
			run.stop();
			run = null;
		}
	}

	@Override
	public synchronized void seek(long millis) {
		boolean playing = run != null;
		pause();
		long max = durationMillis() > 0 ? durationMillis() : Long.MAX_VALUE;
		position = Math.max(0, Math.min(millis, max));
		if (playing) {
			play();
		} else {
			showFrameAt(position);
		}
	}

	@Override
	public void setVolume(float newVolume) {
		volume = Math.max(0f, Math.min(1f, newVolume));
		Run current;
		synchronized (this) {
			current = run;
		}
		if (current != null) {
			current.applyVolume();
		}
	}

	@Override
	public synchronized void setSpeed(float newSpeed) {
		float value = Math.max(0.25f, Math.min(4f, newSpeed));
		if (value == speed) {
			return;
		}
		// the clock of a run has one speed: a new run goes on from here
		boolean playing = run != null;
		pause();
		speed = value;
		if (playing) {
			play();
		}
	}

	@Override
	public void close() {
		pause();
		listener = null;
	}

	/** While paused, the picture follows the seek */
	private void showFrameAt(final long millis) {
		if (!source.hasVideo()) {
			return;
		}
		daemon("media-preview", new Runnable() {
			@Override
			public void run() {
				try (MediaSource.FrameStream frames = source.openVideo(millis)) {
					MediaSource.Frame frame = frames == null ? null : frames.next();
					Listener current = listener;
					if (frame != null && current != null) {
						current.frame(frame.image);
					}
				} catch (IOException e) {
					fail(e);
				}
			}
		});
	}

	private void fail(Exception e) {
		Listener current = listener;
		if (current != null) {
			current.error(e.getMessage());
		}
	}

	private static Thread daemon(String name, Runnable body) {
		Thread thread = new Thread(body, name);
		thread.setDaemon(true);
		thread.start();
		return thread;
	}

	/** One stretch of uninterrupted playing */
	private final class Run {

		private final long from;
		private final float rate = speed;
		private volatile boolean stopped;
		private volatile SourceDataLine line;
		private volatile AudioInputStream audio;
		private volatile MediaSource.FrameStream frames;
		private volatile long wallStart = System.nanoTime();
		/** Position reached when the audio ended before the video */
		private volatile long audioEnd = -1;
		private int pending;

		Run(long from) {
			this.from = from;
		}

		long clock() {
			SourceDataLine current = line;
			long millis;
			if (current != null && audioEnd < 0) {
				millis = from + (long) (current.getMicrosecondPosition() / 1000 * rate);
			} else {
				millis = (audioEnd < 0 ? from : audioEnd) + (long) ((System.nanoTime() - wallStart) / 1_000_000 * rate);
			}
			long duration = source.durationMillis();
			return duration > 0 ? Math.min(millis, duration) : millis;
		}

		void start() {
			daemon("media-open", new Runnable() {
				@Override
				public void run() {
					open();
				}
			});
		}

		/** Opens the streams off the Swing thread, then starts one thread for each */
		private void open() {
			try {
				audio = source.openAudio(from);
				frames = source.openVideo(from);
				// audio that cannot be stretched stays silent at other speeds, the picture follows the system clock
				if (audio != null && (rate == 1f || TimeStretch.supports(audio.getFormat()))) {
					line = openLine(audio.getFormat());
				}
			} catch (IOException e) {
				release();
				finished(e);
				return;
			}
			synchronized (this) {
				if (stopped) {
					release();
					return;
				}
				wallStart = System.nanoTime();
				pending = (audio != null ? 1 : 0) + (frames != null ? 1 : 0);
			}
			if (audio != null) {
				daemon("media-audio", new Runnable() {
					@Override
					public void run() {
						playAudio();
					}
				});
			}
			if (frames != null) {
				daemon("media-video", new Runnable() {
					@Override
					public void run() {
						playVideo();
					}
				});
			}
			if (pending == 0) {
				finished(null);
			}
		}

		private SourceDataLine openLine(AudioFormat format) {
			try {
				SourceDataLine result = AudioSystem.getSourceDataLine(format);
				result.open(format);
				line = result;
				applyVolume();
				result.start();
				return result;
			} catch (Exception e) {
				// no sound card or format refused: the video still plays on the system clock
				return null;
			}
		}

		void applyVolume() {
			SourceDataLine current = line;
			if (current != null && current.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
				FloatControl gain = (FloatControl) current.getControl(FloatControl.Type.MASTER_GAIN);
				float decibel = volume <= 0 ? gain.getMinimum() : (float) (20 * Math.log10(volume));
				gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), decibel)));
			}
		}

		private void playAudio() {
			byte[] buffer = new byte[Math.max(1, audio.getFormat().getFrameSize()) * 2048];
			try {
				if (rate != 1f && TimeStretch.supports(audio.getFormat())) {
					TimeStretch stretch = new TimeStretch(audio, audio.getFormat(), rate);
					byte[] piece;
					while (!stopped && (piece = stretch.next()) != null) {
						SourceDataLine current = line;
						if (current != null) {
							current.write(piece, 0, piece.length);
						}
					}
				} else {
					int read;
					while (!stopped && (read = audio.read(buffer)) >= 0) {
						SourceDataLine current = line;
						if (current != null) {
							current.write(buffer, 0, read);
						}
					}
				}
				SourceDataLine current = line;
				if (!stopped && current != null) {
					current.drain();
				}
				audioEnd = clock();
				wallStart = System.nanoTime();
				done(null);
			} catch (IOException e) {
				done(e);
			}
		}

		private void playVideo() {
			try {
				MediaSource.Frame frame;
				long shownAt = System.nanoTime();
				while (!stopped && (frame = frames.next()) != null) {
					long wait;
					while (!stopped && (wait = frame.millis - clock()) > 0) {
						pauseThread(Math.min(wait, 10));
						// a source without audio must not wait past the declared duration
						if (source.durationMillis() > 0 && clock() >= source.durationMillis()) {
							break;
						}
					}
					Listener current = listener;
					// late frames are skipped to catch up, but not all of them: the picture would freeze
					if (!stopped && current != null
							&& (clock() - frame.millis < LATE_MILLIS || System.nanoTime() - shownAt > MAX_STILL_NANOS)) {
						current.frame(frame.image);
						shownAt = System.nanoTime();
					}
				}
				done(null);
			} catch (IOException e) {
				done(e);
			}
		}

		private void pauseThread(long millis) {
			try {
				Thread.sleep(millis);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				stopped = true;
			}
		}

		private void done(Exception error) {
			boolean last;
			synchronized (this) {
				last = --pending == 0;
			}
			if (error != null && !stopped) {
				finished(error);
			} else if (last && !stopped) {
				finished(null);
			}
		}

		/** The end of the file (or a failure), not a stop asked by the user */
		private void finished(Exception error) {
			synchronized (StreamPlayback.this) {
				if (run != this) {
					return;
				}
				long reached = clock();
				position = error == null && durationMillis() > 0 ? durationMillis() : reached;
				run = null;
			}
			stop();
			if (error != null) {
				fail(error);
				return;
			}
			Listener current = listener;
			if (current != null) {
				current.ended();
			}
		}

		synchronized void stop() {
			stopped = true;
			release();
		}

		private void release() {
			SourceDataLine current = line;
			if (current != null) {
				current.stop();
				current.flush();
				current.close();
			}
			// closing the streams also unblocks the threads reading them
			closeQuietly(audio);
			closeQuietly(frames);
		}

		private void closeQuietly(java.io.Closeable stream) {
			if (stream != null) {
				try {
					stream.close();
				} catch (IOException ignored) {
					// already released
				}
			}
		}
	}
}
