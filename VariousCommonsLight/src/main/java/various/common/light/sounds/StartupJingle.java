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
package various.common.light.sounds;

import java.util.Random;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

/**
 * The ScreepT startup theme: 4 seconds composed and synthesized at every start (no audio file, never the same twice).
 * <p>
 * Each start picks a key, a mode (ionian, dorian, aeolian, lydian, mixolydian), a short progression that comes home to
 * the tonic, a lead voice (plucked string, FM bell or marimba) and an arpeggio pattern; a sine bass, sometimes a soft
 * pad, and a small room reverb complete it. The last chord rings out, often coloured (add9, maj7, a Picardy third).
 * The same seed always gives the same theme ({@link #render(float, long)}), so it can be tested.
 */
public final class StartupJingle {

	public static final float SAMPLE_RATE = 44100f;
	public static final double SECONDS = 4.0;

	private static final double FADE_OUT = 0.6;

	/** Scales as semitones from the tonic */
	private static final int[][] MODES = {
			{ 0, 2, 4, 5, 7, 9, 11 }, // ionian
			{ 0, 2, 3, 5, 7, 9, 10 }, // dorian
			{ 0, 2, 3, 5, 7, 8, 10 }, // aeolian
			{ 0, 2, 4, 6, 7, 9, 11 }, // lydian
			{ 0, 2, 4, 5, 7, 9, 10 }, // mixolydian
	};

	/** Scale degrees (0 = tonic) of the chords before the final tonic */
	private static final int[][] PROGRESSIONS = {
			{ 0, 5, 3 }, { 0, 3, 4 }, { 0, 6, 3 }, { 5, 3, 4 }, { 0, 2, 3 }, { 3, 4, 5 }, { 0, 4, 5 }, { 5, 6, 4 }, { 3, 0, 4 },
	};

	/** Bass notes of the tonic (D2, E2, F2, G2, A2, C2, B-flat 1) */
	private static final int[] ROOTS = { 38, 40, 41, 43, 45, 36, 34 };

	private enum Voice {
		PLUCK, BELL, MARIMBA
	}

	private StartupJingle() {
	}

	/**
	 * Returns at once: composing, synthesis and playback all run on a low priority daemon thread, so the start of the
	 * application is never slowed down; without an audio device the theme simply stays silent.
	 */
	public static void play(final float volume) {
		if (volume <= 0f) {
			return;
		}
		final long seed = System.nanoTime();
		Thread player = new Thread(() -> {
			byte[] pcm = render(volume, seed);
			AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
			try (SourceDataLine line = AudioSystem.getSourceDataLine(format)) {
				line.open(format, (int) SAMPLE_RATE / 2); // half a second of buffer: no clicks if the start is busy
				line.start();
				line.write(pcm, 0, pcm.length);
				line.drain();
			} catch (Exception | LinkageError e) {
				// no audio device, or line busy: start silently
			}
		}, "ScreepT-startup-theme");
		player.setDaemon(true);
		player.setPriority(Thread.MIN_PRIORITY);
		player.start();
	}

	/** A new theme, different at every call */
	public static byte[] render(float volume) {
		return render(volume, System.nanoTime());
	}

	/**
	 * @param volume 0..1
	 * @param seed   the same seed gives the same theme
	 * @return the theme as 16 bit signed little endian mono PCM, {@link #SECONDS} long
	 */
	public static byte[] render(float volume, long seed) {
		double[] mix = new double[(int) (SAMPLE_RATE * SECONDS)];
		new Composer(new Random(seed), mix).compose();
		reverb(mix);
		return toPcm(mix, volume);
	}

	// ------------------------------------------------------------------ composition

	/** Writes one theme in the mix: harmony, bass, pad, arpeggios and the final chord */
	private static final class Composer {
		private final Random rnd;
		private final double[] mix;
		private final int tonic;
		private final int[] mode;
		private final Voice lead;
		private final boolean minor;

		Composer(Random rnd, double[] mix) {
			this.rnd = rnd;
			this.mix = mix;
			this.tonic = ROOTS[rnd.nextInt(ROOTS.length)];
			this.mode = MODES[rnd.nextInt(MODES.length)];
			this.lead = Voice.values()[rnd.nextInt(Voice.values().length)];
			this.minor = mode[2] == 3;
		}

		void compose() {
			int[] progression = PROGRESSIONS[rnd.nextInt(PROGRESSIONS.length)];
			double chordLength = 0.6 + rnd.nextDouble() * 0.18; // the final chord comes between 1.8 and 2.35 s
			int notesPerChord = 3 + rnd.nextInt(3);
			int pattern = rnd.nextInt(4);
			boolean pad = rnd.nextDouble() < 0.7;
			int previousTop = 0;

			for (int i = 0; i < progression.length; i++) {
				double start = i * chordLength;
				int[] chord = chord(progression[i], rnd.nextDouble() < 0.5);
				tone(mix, start, start + chordLength, chord[0] - 12 + tonic, 0.2, true);
				if (pad) {
					for (int note : chord) {
						tone(mix, start, start + chordLength, note + tonic + 12, 0.035, false);
					}
				}
				previousTop = arpeggio(start, chordLength, chord, notesPerChord, pattern, previousTop);
			}
			finalChord(progression.length * chordLength);
		}

		/** Semitones from the tonic of the chord on a scale degree, stacked in thirds */
		private int[] chord(int degree, boolean seventh) {
			int[] notes = new int[seventh ? 4 : 3];
			for (int k = 0; k < notes.length; k++) {
				notes[k] = scaleNote(degree + 2 * k);
			}
			return notes;
		}

		private int scaleNote(int degree) {
			return mode[degree % mode.length] + 12 * (degree / mode.length);
		}

		/** Notes of the chord over two octaves, in the order of the pattern; a passing note of the scale now and then */
		private int arpeggio(double start, double length, int[] chord, int count, int pattern, int previousTop) {
			double step = length / count;
			int base = tonic + 24;
			int top = previousTop;
			for (int n = 0; n < count; n++) {
				int index;
				switch (pattern) {
				case 0: // up
					index = n;
					break;
				case 1: // down
					index = count - 1 - n;
					break;
				case 2: // up and back
					index = n < (count + 1) / 2 ? 2 * n : 2 * (count - 1 - n) + 1;
					break;
				default: // wandering
					index = rnd.nextInt(chord.length + 2);
				}
				int note = base + chord[index % chord.length] + 12 * (index / chord.length);
				if (rnd.nextDouble() < 0.15) {
					note += rnd.nextBoolean() ? 2 : -1; // a step to the side, colour without leaving the key for long
				}
				double jitter = (rnd.nextDouble() - 0.5) * 0.02;
				double accent = n == 0 ? 1.0 : 0.75 + rnd.nextDouble() * 0.2;
				play(Math.max(0, start + n * step + jitter), note, 0.42 * accent);
				top = note;
			}
			return top;
		}

		/** Home on the tonic, often coloured; it rings to the end */
		private void finalChord(double start) {
			int third = minor && rnd.nextDouble() < 0.3 ? 4 : mode[2]; // a Picardy third, sometimes
			int colour = rnd.nextDouble() < 0.5 ? 14 : mode[6] + 12; // add9 or the seventh of the mode
			int[] notes = { 0, 7, 12, 12 + third, 19, colour + 12 };
			tone(mix, start, SECONDS, tonic, 0.24, true);
			for (int k = 0; k < notes.length; k++) {
				play(start + k * (lead == Voice.PLUCK ? 0.035 : 0.06), tonic + 12 + notes[k], 0.34);
			}
			if (rnd.nextDouble() < 0.6) {
				// a last high note answering the chord
				play(start + 0.45 + rnd.nextDouble() * 0.2, tonic + 36 + (rnd.nextBoolean() ? 7 : third), 0.28);
			}
		}

		private void play(double start, int midi, double amp) {
			switch (lead) {
			case PLUCK:
				pluck(mix, start, midi, amp, 0.996, rnd.nextLong());
				break;
			case BELL:
				bell(mix, start, midi, amp * 0.7);
				break;
			default:
				marimba(mix, start, midi, amp * 0.8);
			}
		}
	}

	// ------------------------------------------------------------------ voices

	/** Karplus-Strong plucked string: a burst of noise in a delay line that loses energy at every pass */
	private static void pluck(double[] out, double start, int midi, double amp, double decay, long noiseSeed) {
		int period = Math.max(2, (int) Math.round(SAMPLE_RATE / frequency(midi)));
		double[] string = new double[period];
		Random noise = new Random(noiseSeed);
		for (int i = 0; i < period; i++) {
			string[i] = noise.nextDouble() * 2 - 1;
		}
		for (int i = 0; i < period - 1; i++) {
			string[i] = (string[i] + string[i + 1]) / 2; // a softer pick
		}
		int idx = 0;
		for (int s = (int) (start * SAMPLE_RATE); s < out.length; s++) {
			int next = idx + 1 == period ? 0 : idx + 1;
			double value = string[idx];
			out[s] += amp * value;
			string[idx] = decay * (value + string[next]) / 2;
			idx = next;
		}
	}

	/** FM bell: a sine modulated at 3.5 times its pitch, the brightness fading faster than the sound */
	private static void bell(double[] out, double start, int midi, double amp) {
		double f = frequency(midi);
		int first = (int) (start * SAMPLE_RATE);
		for (int s = first; s < out.length; s++) {
			double t = (s - first) / SAMPLE_RATE;
			double index = 2.2 * Math.exp(-t * 5);
			double env = Math.min(1, t / 0.002) * Math.exp(-t * 1.6);
			out[s] += amp * env * Math.sin(2 * Math.PI * f * t + index * Math.sin(2 * Math.PI * f * 3.5 * t));
		}
	}

	/** Marimba: a short wooden tone with its fourth partial for the knock of the mallet */
	private static void marimba(double[] out, double start, int midi, double amp) {
		double f = frequency(midi);
		int first = (int) (start * SAMPLE_RATE);
		for (int s = first; s < out.length; s++) {
			double t = (s - first) / SAMPLE_RATE;
			double env = Math.min(1, t / 0.002) * Math.exp(-t * 4.5);
			out[s] += amp * env * (Math.sin(2 * Math.PI * f * t) + 0.35 * Math.exp(-t * 25) * Math.sin(2 * Math.PI * f * 4 * t));
		}
	}

	/** Slow attack and release; the pad is slightly detuned for warmth, the bass gets a touch of octave */
	private static void tone(double[] out, double from, double to, int midi, double amp, boolean bass) {
		double f = frequency(midi);
		double attack = bass ? 0.03 : 0.35;
		double release = 0.35;
		int first = (int) (from * SAMPLE_RATE);
		int last = Math.min(out.length, (int) ((to + release) * SAMPLE_RATE));
		for (int s = first; s < last; s++) {
			double t = s / SAMPLE_RATE;
			double local = t - from;
			double env = Math.min(1, local / attack);
			if (t > to) {
				env *= 1 - (t - to) / release;
			}
			double v = bass ? Math.sin(2 * Math.PI * f * t) + 0.25 * Math.sin(4 * Math.PI * f * t)
					: Math.sin(2 * Math.PI * f * t) + 0.6 * Math.sin(2 * Math.PI * f * 1.004 * t);
			out[s] += amp * env * v;
		}
	}

	private static double frequency(int midi) {
		return 440.0 * Math.pow(2, (midi - 69) / 12.0);
	}

	// ------------------------------------------------------------------ output

	/** A small room: three feedback echoes at prime distances, mixed in softly */
	private static void reverb(double[] mix) {
		int[] delays = { 1307, 1733, 2179 };
		double[] wet = new double[mix.length];
		for (int delay : delays) {
			double[] comb = new double[mix.length];
			for (int s = 0; s < mix.length; s++) {
				comb[s] = mix[s] + (s >= delay ? 0.55 * comb[s - delay] : 0);
				wet[s] += comb[s];
			}
		}
		for (int s = 0; s < mix.length; s++) {
			mix[s] += 0.12 * wet[s] / delays.length;
		}
	}

	private static byte[] toPcm(double[] mix, float volume) {
		double peak = 0;
		for (double v : mix) {
			peak = Math.max(peak, Math.abs(v));
		}
		double gain = peak == 0 ? 0 : 0.9 * Math.max(0, Math.min(1, volume)) / peak;
		int fadeStart = (int) ((SECONDS - FADE_OUT) * SAMPLE_RATE);
		int fadeIn = (int) (0.005 * SAMPLE_RATE);
		byte[] pcm = new byte[mix.length * 2];
		for (int s = 0; s < mix.length; s++) {
			double env = s < fadeIn ? (double) s / fadeIn : 1;
			if (s >= fadeStart) {
				double x = (double) (s - fadeStart) / (mix.length - 1 - fadeStart);
				env *= Math.cos(x * Math.PI / 2); // reaches exactly zero on the last sample
			}
			int value = (int) Math.round(mix[s] * gain * env * Short.MAX_VALUE);
			pcm[2 * s] = (byte) value;
			pcm[2 * s + 1] = (byte) (value >> 8);
		}
		return pcm;
	}
}
