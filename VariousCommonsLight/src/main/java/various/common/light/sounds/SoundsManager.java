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
package various.common.light.sounds;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;

/**
 * Sound effects and background loops.
 * <ul>
 * <li>Effects ({@link #playSound}) are decoded once and played by a small pool of open clips per file: no disk access
 * nor new audio line while a game is running, and the same effect can overlap itself.</li>
 * <li>An instance plays one background loop at a time; {@link #stop()} releases its audio line.</li>
 * </ul>
 * Without an audio device every method stays silent.
 */
public class SoundsManager {

	public static final float DEFAULT_VOLUME = 0.8f;
	public static float volume = DEFAULT_VOLUME;
	/** Mutes the effects (not the loops: those are paused by their owner) */
	public static volatile boolean MUTED = false;

	// Preset static volumes
	public static final float MAX = 1.0f;
	public static final float HIGH = 0.8f;
	public static final float MED_HIGH = 0.6f;
	public static final float MED = 0.5f;
	public static final float MED_LOW = 0.4f;
	public static final float LOW = 0.3f;
	public static final float MIN = 0.2f;
	public static final float MUTE = 0f;

	/** Clips per effect: how many times the same effect can overlap */
	private static final int VOICES = 4;
	private static final Map<String, ClipPool> EFFECTS = new ConcurrentHashMap<String, ClipPool>();

	public float volumeInstance = DEFAULT_VOLUME;
	private int lastFrame;
	public Clip clip;

	// ------------------------------------------------------------------ effects

	/**
	 * Plays an effect.
	 *
	 * @param volum 0..1, null = the last general volume
	 */
	public static void playSound(String pathToResource, Float volum) {
		if (MUTED || pathToResource == null) {
			return;
		}
		if (volum != null) {
			setGeneralVolume(volum);
		}
		EFFECTS.computeIfAbsent(pathToResource, ClipPool::load).play(volume);
	}

	/** The open clips of one effect, reused round robin */
	private static final class ClipPool {
		private final List<Clip> clips = new ArrayList<Clip>();
		private int next = 0;

		static ClipPool load(String path) {
			ClipPool pool = new ClipPool();
			File file = new File(path);
			if (!file.isFile()) {
				return pool; // stays silent, and is not looked for again
			}
			try (AudioInputStream in = AudioSystem.getAudioInputStream(file)) {
				AudioFormat format = in.getFormat();
				byte[] data = readAll(in);
				for (int i = 0; i < VOICES; i++) {
					Clip clip = AudioSystem.getClip();
					clip.open(format, data, 0, data.length);
					pool.clips.add(clip);
				}
			} catch (Exception | LinkageError e) {
				// no audio device or unsupported file: silent
			}
			return pool;
		}

		synchronized void play(float volume) {
			if (clips.isEmpty()) {
				return;
			}
			// a free clip, or the one that started first
			Clip chosen = null;
			for (int i = 0; i < clips.size() && chosen == null; i++) {
				Clip candidate = clips.get((next + i) % clips.size());
				if (!candidate.isRunning()) {
					chosen = candidate;
				}
			}
			if (chosen == null) {
				chosen = clips.get(next);
			}
			next = (clips.indexOf(chosen) + 1) % clips.size();
			chosen.stop();
			chosen.setFramePosition(0);
			applyVolume(chosen, volume);
			chosen.start();
		}
	}

	private static byte[] readAll(AudioInputStream in) throws java.io.IOException {
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		byte[] buffer = new byte[16384];
		int n;
		while ((n = in.read(buffer)) > 0) {
			out.write(buffer, 0, n);
		}
		return out.toByteArray();
	}

	// ------------------------------------------------------------------ one sound per instance

	/** Plays the file once (stops what this instance was playing) */
	public void play(String pathToResource, Float volum) {
		start(pathToResource, volum, false);
	}

	/** Plays the file in a loop until {@link #stop()} (stops what this instance was playing) */
	public void loop(String pathToResource, Float volum) {
		start(pathToResource, volum, true);
	}

	private synchronized void start(String pathToResource, Float volum, boolean loop) {
		setVolume(volum != null ? volum : DEFAULT_VOLUME);
		stop();
		File audioFile = new File(pathToResource);
		if (!audioFile.isFile()) {
			return;
		}
		try (AudioInputStream in = AudioSystem.getAudioInputStream(audioFile)) {
			Clip opened = AudioSystem.getClip();
			opened.open(in);
			applyVolume(opened, volumeInstance);
			clip = opened;
			lastFrame = 0;
			if (loop) {
				clip.loop(Clip.LOOP_CONTINUOUSLY);
			} else {
				clip.start();
			}
		} catch (Exception | LinkageError e) {
			// no audio device or unsupported file: silent
		}
	}

	/** Stops and releases the audio line */
	public synchronized void stop() {
		if (clip != null) {
			clip.stop();
			clip.close();
			clip = null;
		}
	}

	public synchronized void pause() {
		if (clip != null && clip.isRunning()) {
			lastFrame = clip.getFramePosition();
			clip.stop();
		}
	}

	public synchronized void resumeLoop() {
		if (clip != null && !clip.isRunning()) {
			clip.setFramePosition(lastFrame < clip.getFrameLength() ? lastFrame : 0);
			clip.loop(Clip.LOOP_CONTINUOUSLY);
		}
	}

	// ------------------------------------------------------------------ volume

	public static void applyVolume(Clip clip, float volume) {
		if (clip == null || !clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
			return;
		}
		FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
		float range = gain.getMaximum() - gain.getMinimum();
		gain.setValue(gain.getMinimum() + range * volume);
	}

	public synchronized void applyVolume() {
		applyVolume(clip, volumeInstance);
	}

	public static void mute(Clip clip) {
		applyVolume(clip, 0f);
	}

	public static float getGeneralVolume() {
		return volume;
	}

	/** Louder curve for the upper half of the slider, clamped to 0..1 */
	public static float adaptVolume(float volume) {
		volume = volume * (1.0f + volume);
		volume = (volume > 1) ? 1.0f : volume;
		volume = (volume < 0) ? 0.0f : volume;
		return volume;
	}

	public static void setGeneralVolume(float volume) {
		SoundsManager.volume = adaptVolume(volume);
	}

	public void setVolume(float volume) {
		this.volumeInstance = adaptVolume(volume);
	}
}
