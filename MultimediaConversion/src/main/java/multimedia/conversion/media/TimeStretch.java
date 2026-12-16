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
import java.io.InputStream;
import javax.sound.sampled.AudioFormat;

/**
 * Plays 16 bit PCM faster or slower without changing its pitch (SOLA: short pieces of the input are joined where they
 * resemble each other most).
 */
final class TimeStretch {

	private final InputStream in;
	private final float speed;
	private final int channels;
	private final boolean bigEndian;
	private final int sequence;
	private final int overlap;
	private final int search;

	/** Interleaved samples read and not consumed yet */
	private short[] buffer = new short[0];
	private int buffered;
	private short[] tail;
	private double skipRest;
	private boolean ended;

	TimeStretch(InputStream in, AudioFormat format, float speed) {
		this.in = in;
		this.speed = speed;
		channels = format.getChannels();
		bigEndian = format.isBigEndian();
		float rate = format.getSampleRate();
		sequence = Math.max(64, (int) (rate * 0.060f));
		overlap = Math.max(16, (int) (rate * 0.012f));
		search = Math.max(16, (int) (rate * 0.015f));
	}

	static boolean supports(AudioFormat format) {
		return AudioFormat.Encoding.PCM_SIGNED.equals(format.getEncoding()) && format.getSampleSizeInBits() == 16
				&& format.getChannels() > 0;
	}

	/** @return the next piece of stretched audio, null at the end */
	byte[] next() throws IOException {
		int hop = sequence - overlap;
		int consume = (int) Math.ceil(hop * speed) + 1;
		fill(Math.max(search + sequence, consume));
		int frames = buffered / channels;
		if (frames < search + sequence) {
			if (frames == 0) {
				return null;
			}
			// the last bit, too short to be joined
			int left = Math.min(frames, Math.round(frames / speed));
			byte[] out = bytes(buffer, left * channels);
			buffered = 0;
			return out.length == 0 ? null : out;
		}
		int offset = tail == null ? 0 : bestOffset();
		short[] piece = new short[hop * channels];
		System.arraycopy(buffer, offset * channels, piece, 0, piece.length);
		if (tail != null) {
			for (int f = 0; f < overlap; f++) {
				float mix = (float) f / overlap;
				for (int c = 0; c < channels; c++) {
					int i = f * channels + c;
					piece[i] = (short) (tail[i] * (1 - mix) + piece[i] * mix);
				}
			}
		} else {
			tail = new short[overlap * channels];
		}
		System.arraycopy(buffer, (offset + hop) * channels, tail, 0, tail.length);
		skipRest += hop * (double) speed;
		int skip = Math.min((int) skipRest, frames);
		skipRest -= skip;
		buffered -= skip * channels;
		System.arraycopy(buffer, skip * channels, buffer, 0, buffered);
		return bytes(piece, piece.length);
	}

	private int bestOffset() {
		int best = 0;
		double bestScore = -Double.MAX_VALUE;
		for (int k = 0; k < search; k++) {
			double dot = 0, energy = 1;
			for (int f = 0; f < overlap; f += 2) {
				int a = buffer[(k + f) * channels];
				dot += (double) a * tail[f * channels];
				energy += (double) a * a;
			}
			double score = dot / Math.sqrt(energy);
			if (score > bestScore) {
				bestScore = score;
				best = k;
			}
		}
		return best;
	}

	private void fill(int frames) throws IOException {
		int wanted = frames * channels;
		if (buffer.length < wanted) {
			short[] bigger = new short[wanted];
			System.arraycopy(buffer, 0, bigger, 0, buffered);
			buffer = bigger;
		}
		byte[] raw = new byte[Math.max(0, wanted - buffered) * 2];
		int got = 0;
		while (!ended && got < raw.length) {
			int n = in.read(raw, got, raw.length - got);
			if (n < 0) {
				ended = true;
			} else {
				got += n;
			}
		}
		for (int i = 0; i + 1 < got; i += 2) {
			int hi = raw[bigEndian ? i : i + 1], lo = raw[bigEndian ? i + 1 : i];
			buffer[buffered++] = (short) ((hi << 8) | (lo & 0xff));
		}
	}

	private byte[] bytes(short[] samples, int count) {
		byte[] out = new byte[count * 2];
		for (int i = 0; i < count; i++) {
			short s = samples[i];
			out[i * 2] = (byte) (bigEndian ? s >> 8 : s);
			out[i * 2 + 1] = (byte) (bigEndian ? s : s >> 8);
		}
		return out;
	}
}
