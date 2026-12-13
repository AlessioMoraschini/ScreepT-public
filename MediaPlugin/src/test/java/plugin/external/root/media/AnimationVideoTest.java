package plugin.external.root.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import gui.commons.imagestudio.AnimationFormat;
import multimedia.conversion.media.MediaEngines;
import multimedia.conversion.media.MediaPlayback;
import multimedia.conversion.media.VideoAnimationFormats;

/** Image Studio animations through ffmpeg; skipped where there is none */
public class AnimationVideoTest {

	@Rule
	public TemporaryFolder folder = new TemporaryFolder();

	private static final AnimationFormat.Source FRAMES = new AnimationFormat.Source() {
		@Override
		public int count() {
			return 20;
		}

		@Override
		public int fps() {
			return 10;
		}

		@Override
		public BufferedImage frame(int index) {
			BufferedImage image = new BufferedImage(121, 81, BufferedImage.TYPE_INT_RGB);
			Graphics2D g = image.createGraphics();
			g.setColor(new Color(200, 40, 40));
			g.fillRect(0, 0, 121, 81);
			g.setColor(Color.WHITE);
			g.fillRect(index * 5, 60, 10, 10);
			g.dispose();
			return image;
		}
	};

	@Test
	public void everyVideoFormatCanBeWrittenAndReadBack() throws IOException {
		assumeTrue(FfmpegTools.available());
		FfmpegEngine engine = new FfmpegEngine();
		MediaEngines.register(engine);
		try {
			List<AnimationFormat> formats = VideoAnimationFormats.list();
			assertTrue("mp4 offered", formats.stream().anyMatch(f -> "mp4".equals(f.extension())));
			for (AnimationFormat format : formats) {
				File target = folder.newFile("anim." + format.extension());
				format.write(FRAMES, target, new AnimationFormat.Progress() {
					@Override
					public void progress(double fraction) {
						assertTrue(fraction >= 0 && fraction <= 1);
					}

					@Override
					public boolean isCancelled() {
						return false;
					}
				});
				MediaProbe probe = FfmpegEngine.probe(target);
				assertEquals(format.extension(), 2000, probe.duration, 150);
				assertEquals(format.extension(), 10, probe.fps, 0.1);
				assertTrue(format.extension() + " " + probe.video, probe.video.equals(new Dimension(120, 80)) || probe.video.equals(new Dimension(121, 81)));
				// the colors survive the trip
				try (MediaPlayback playback = engine.open(target)) {
					assertTrue(playback.durationMillis() > 0);
				}
				Color color = firstPixel(target);
				assertEquals(format.extension(), 200, color.getRed(), 14);
				assertEquals(format.extension(), 40, color.getGreen(), 14);
				assertEquals(format.extension(), 40, color.getBlue(), 14);
			}
		} finally {
			MediaEngines.unregister(engine.id());
		}
	}

	/** Raw full HD frames must arrive faster than they play: through the Windows pipe they did not */
	@Test
	public void fullHdFramesArriveFasterThanTheyPlay() throws Exception {
		assumeTrue(FfmpegTools.available());
		File video = new File(folder.getRoot(), "hd.mp4");
		FfmpegProcess.output("ffmpeg", "-v", "error", "-f", "lavfi", "-i", "testsrc2=size=1920x1080:rate=30", "-t", "3",
				"-pix_fmt", "yuv420p", video.getAbsolutePath());
		try (MediaPlayback playback = new FfmpegEngine().open(video)) {
			java.util.concurrent.atomic.AtomicInteger shown = new java.util.concurrent.atomic.AtomicInteger();
			java.util.concurrent.CountDownLatch ended = new java.util.concurrent.CountDownLatch(1);
			playback.setListener(new MediaPlayback.Listener() {
				@Override
				public void frame(java.awt.image.BufferedImage image) {
					shown.incrementAndGet();
				}

				@Override
				public void ended() {
					ended.countDown();
				}

				@Override
				public void error(String message) {
					ended.countDown();
				}
			});
			playback.play();
			assertTrue(ended.await(20, java.util.concurrent.TimeUnit.SECONDS));
			assertTrue("frames shown " + shown.get() + " of 90", shown.get() > 45);
		}
	}

	private Color firstPixel(File video) throws IOException {
		File png = new File(folder.getRoot(), video.getName() + ".png");
		FfmpegProcess.output("ffmpeg", "-y", "-v", "error", "-i", video.getAbsolutePath(), "-frames:v", "1", png.getAbsolutePath());
		return new Color(javax.imageio.ImageIO.read(png).getRGB(20, 20));
	}
}
