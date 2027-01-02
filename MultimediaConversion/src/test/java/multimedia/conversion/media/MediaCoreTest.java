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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.swing.SwingUtilities;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import multimedia.conversion.media.ui.MediaConverterFrame;
import multimedia.conversion.media.ui.MediaPlayerPanel;

public class MediaCoreTest {

	private static final OutputFormat AIFF = new OutputFormat("aiff", "AIFF", OutputFormat.Kind.AUDIO);

	@Rule
	public TemporaryFolder folder = new TemporaryFolder();

	private static final class Sink implements MediaEngine.ProgressSink {
		boolean cancelled;
		double last = -1;

		@Override
		public void progress(double fraction) {
			last = fraction;
		}

		@Override
		public boolean isCancelled() {
			return cancelled;
		}
	}

	private File wav(String name, int millis) throws IOException {
		AudioFormat format = new AudioFormat(8000f, 16, 1, true, false);
		int frames = 8000 * millis / 1000;
		File file = folder.newFile(name);
		AudioSystem.write(new AudioInputStream(new ByteArrayInputStream(new byte[frames * 2]), format, frames),
				AudioFileFormat.Type.WAVE, file);
		return file;
	}

	private File gif(String name, int frames) throws IOException {
		File file = new File(folder.getRoot(), name);
		ImageWriter writer = ImageIO.getImageWritersBySuffix("gif").next();
		try (ImageOutputStream out = ImageIO.createImageOutputStream(file)) {
			writer.setOutput(out);
			writer.prepareWriteSequence(null);
			for (int i = 0; i < frames; i++) {
				writer.writeToSequence(new IIOImage(new BufferedImage(8, 6, BufferedImage.TYPE_INT_RGB), null, null), null);
			}
			writer.endWriteSequence();
		} finally {
			writer.dispose();
		}
		return file;
	}

	@Test
	public void theJvmEngineConvertsAndNeverOverwrites() throws IOException {
		File source = wav("tone.wav", 500);
		long size = source.length();
		Sink sink = new Sink();

		File first = BatchConverter.convert(source, null, AIFF, sink);
		File second = BatchConverter.convert(source, null, AIFF, sink);

		assertEquals("tone.aiff", first.getName());
		assertEquals("tone (1).aiff", second.getName());
		assertEquals(size, source.length());
		assertEquals(1d, sink.last, 0.001);
		assertNotNull(MediaEngines.forFile(first));
		assertEquals(3, folder.getRoot().list().length);
	}

	/** The phone writes the photo lying down and says in the EXIF how to turn it: a PNG has no EXIF, it must be already turned */
	@Test
	public void aPhotoIsConvertedAsItWasTaken() throws IOException {
		ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB), "jpg", jpeg);
		byte[] data = jpeg.toByteArray();
		byte[] turnRight = { (byte) 0xFF, (byte) 0xE1, 0, 34, 'E', 'x', 'i', 'f', 0, 0, 'M', 'M', 0, 42, 0, 0, 0, 8, 0, 1, 1, 0x12, 0, 3, 0, 0, 0, 1, 0, 6, 0, 0,
				0, 0, 0, 0 };
		File photo = folder.newFile("photo.jpg");
		try (FileOutputStream out = new FileOutputStream(photo)) {
			out.write(data, 0, 2);
			out.write(turnRight);
			out.write(data, 2, data.length - 2);
		}
		for (String format : new String[] { "png", "jpg" }) {
			BufferedImage written = ImageIO.read(BatchConverter.convert(photo, null, new OutputFormat(format, format, OutputFormat.Kind.IMAGE), new Sink()));
			assertEquals(format, 20, written.getWidth());
			assertEquals(format, 40, written.getHeight());
		}
	}

	@Test
	public void aCancelledConversionLeavesNothing() throws IOException {
		File source = wav("tone.wav", 500);
		Sink sink = new Sink();
		sink.cancelled = true;
		try {
			BatchConverter.convert(source, null, AIFF, sink);
			throw new AssertionError("not cancelled");
		} catch (MediaEngine.CancelledException expected) {
			assertEquals(1, folder.getRoot().list().length);
		}
	}

	@Test
	public void filesNobodyReadsAreRefused() throws IOException {
		File text = folder.newFile("notes.txt");
		assertNull(MediaEngines.forFile(text));
		assertNull(BatchConverter.engineFor(text, AIFF));
		assertNull(MediaEngines.forFile(folder.newFile("broken.wav")));
	}

	@Test
	public void theBetterEngineWins() {
		MediaEngine before = MediaEngines.all().get(0);
		assertTrue(MediaEngines.extensions().contains("wav"));
		assertFalse(before.id().isEmpty());
	}

	@Test
	public void aWavPlaysToTheEnd() throws Exception {
		File source = wav("short.wav", 300);
		try (MediaPlayback playback = MediaEngines.forFile(source).open(source)) {
			assertEquals(300, playback.durationMillis());
			playback.seek(100);
			assertEquals(100, playback.positionMillis());
			final CountDownLatch end = new CountDownLatch(1);
			playback.setListener(listener(end, new CountDownLatch(1)));
			playback.setVolume(0f); // tests are silent
			playback.play();
			assertTrue(end.await(10, TimeUnit.SECONDS));
			assertEquals(300, playback.positionMillis());
			assertFalse(playback.isPlaying());
		}
	}

	@Test
	public void anAnimatedGifIsAVideo() throws Exception {
		File source = gif("two.gif", 2);
		try (MediaPlayback playback = MediaEngines.forFile(source).open(source)) {
			assertTrue(playback.hasVideo());
			assertEquals(200, playback.durationMillis());
			final CountDownLatch picture = new CountDownLatch(1);
			final CountDownLatch end = new CountDownLatch(1);
			playback.setListener(listener(end, picture));
			playback.seek(150);
			assertTrue(picture.await(10, TimeUnit.SECONDS));
			playback.setVolume(0f); // tests are silent
			playback.play();
			assertTrue(end.await(10, TimeUnit.SECONDS));
		}
	}

	private static MediaPlayback.Listener listener(final CountDownLatch end, final CountDownLatch picture) {
		return new MediaPlayback.Listener() {
			@Override
			public void frame(BufferedImage image) {
				picture.countDown();
			}

			@Override
			public void ended() {
				end.countDown();
			}

			@Override
			public void error(String message) {
				throw new AssertionError(message);
			}
		};
	}

	@Test
	public void thePlayerAndTheConverterOpenFiles() throws Exception {
		final File source = wav("ui.wav", 200);
		final MediaConverterFrame[] converter = new MediaConverterFrame[1];
		SwingUtilities.invokeAndWait(() -> {
			MediaPlayerPanel panel = new MediaPlayerPanel(source);
			assertEquals("ui.wav", panel.getTitle());
			panel.dispose();
			converter[0] = new MediaConverterFrame();
			converter[0].addFiles(Collections.singletonList(source));
			converter[0].dispose();
		});
	}
}
