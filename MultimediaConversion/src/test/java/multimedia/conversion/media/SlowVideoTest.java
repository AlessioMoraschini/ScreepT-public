package multimedia.conversion.media;

import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sound.sampled.AudioInputStream;

import org.junit.Test;

/** A video decoded more slowly than it plays must keep moving, not freeze on its first picture */
public class SlowVideoTest {

	@Test(timeout = 20000)
	public void lateFramesAreStillShownNowAndThen() throws Exception {
		MediaSource slow = new MediaSource() {
			@Override
			public long durationMillis() {
				return 60_000;
			}

			@Override
			public boolean hasVideo() {
				return true;
			}

			@Override
			public AudioInputStream openAudio(long fromMillis) {
				return null;
			}

			@Override
			public FrameStream openVideo(long fromMillis) {
				return new FrameStream() {
					private final BufferedImage picture = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
					private int count;

					@Override
					public Frame next() {
						try {
							Thread.sleep(100); // ten a second of a thirty a second video
						} catch (InterruptedException e) {
							return null;
						}
						return new Frame(picture, count++ * 33L);
					}

					@Override
					public void close() {
						// nothing open
					}
				};
			}
		};
		final AtomicInteger shown = new AtomicInteger();
		try (StreamPlayback playback = new StreamPlayback(slow)) {
			playback.setListener(new MediaPlayback.Listener() {
				@Override
				public void frame(BufferedImage image) {
					shown.incrementAndGet();
				}

				@Override
				public void ended() {
					// not reached
				}

				@Override
				public void error(String message) {
					// not expected
				}
			});
			playback.setVolume(0f); // tests are silent
			playback.play();
			Thread.sleep(2000);
			assertTrue("frames shown " + shown.get(), shown.get() >= 5);
		}
	}
}
