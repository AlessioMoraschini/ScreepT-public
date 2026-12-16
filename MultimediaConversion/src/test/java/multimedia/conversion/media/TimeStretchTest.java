package multimedia.conversion.media;

import static org.junit.Assert.assertEquals;

import java.io.ByteArrayInputStream;
import javax.sound.sampled.AudioFormat;

import org.junit.Test;

/** Silent: the audio is only measured, never played */
public class TimeStretchTest {

	private static void check(float speed) throws Exception {
		int rate = 22050;
		byte[] tone = new byte[rate * 10 * 2];
		for (int f = 0; f < rate * 10; f++) {
			short s = (short) (Math.sin(2 * Math.PI * 220 * f / rate) * 12000);
			tone[f * 2] = (byte) s;
			tone[f * 2 + 1] = (byte) (s >> 8);
		}
		TimeStretch t = new TimeStretch(new ByteArrayInputStream(tone), new AudioFormat(rate, 16, 1, true, false), speed);
		int frames = 0, crossings = 0;
		short previous = 0;
		byte[] piece;
		while ((piece = t.next()) != null) {
			for (int i = 0; i < piece.length; i += 2) {
				short s = (short) ((piece[i + 1] << 8) | (piece[i] & 0xff));
				if (previous < 0 && s >= 0) {
					crossings++;
				}
				previous = s;
				frames++;
			}
		}
		double seconds = frames / (double) rate;
		assertEquals("duration at " + speed, 10 / speed, seconds, 10 / speed * 0.06);
		assertEquals("pitch at " + speed, 220, crossings / seconds, 15);
	}

	@Test
	public void fasterKeepsThePitch() throws Exception {
		check(1.5f);
		check(2f);
	}

	@Test
	public void slowerKeepsThePitch() throws Exception {
		check(0.5f);
		check(0.75f);
	}
}
