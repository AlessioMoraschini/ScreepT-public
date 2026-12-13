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
package plugin.external.root.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import multimedia.conversion.media.BatchConverter;
import multimedia.conversion.media.MediaEngine;
import multimedia.conversion.media.MediaPlayback;
import multimedia.conversion.media.OutputFormat;

/** The tests running ffmpeg are skipped where there is none; -Dscreept.ffmpeg.dir points to one */
public class FfmpegPluginTest {

	@Rule
	public TemporaryFolder folder = new TemporaryFolder();

	@Test
	public void probeReadsSizeRotationAndCover() {
		MediaProbe probe = MediaProbe.parse("stream|codec_type=video|width=3840|height=2160|sample_aspect_ratio=1:1"
				+ "|avg_frame_rate=30000/1001|disposition:attached_pic=0|side_data:rotation=-90\n"
				+ "stream|codec_type=audio\nformat|duration=12.500000\n");
		assertEquals(12500, probe.duration);
		assertEquals(new Dimension(608, 1080), probe.video);
		assertEquals(29.97, probe.fps, 0.01);
		assertTrue(probe.audio);

		MediaProbe song = MediaProbe.parse(
				"stream|codec_type=audio\nstream|codec_type=video|width=600|height=600|disposition:attached_pic=1\nformat|duration=N/A\n");
		assertNull(song.video);
		assertEquals(-1, song.duration);
	}

	@Test
	public void checksumsAreFoundByName() throws IOException {
		assertEquals("abc", FfmpegTools.checksumOf("000 other.zip\nabc  wanted.tar.xz\n", "wanted.tar.xz"));
	}

	@Test
	public void onlyTheTwoProgramsLeaveTheArchive() throws IOException {
		File archive = folder.newFile("build.zip");
		try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive.toPath()))) {
			for (String name : new String[] { "x/bin/ffmpeg.exe", "x/bin/ffprobe.exe", "x/doc/readme.txt", "../evil.exe" }) {
				zip.putNextEntry(new ZipEntry(name));
				zip.write(1);
				zip.closeEntry();
			}
		}
		File home = folder.newFolder("home");
		FfmpegTools.unzip(archive, home);
		assertEquals(2, home.list().length);
	}

	@Test
	public void argumentsKeepPathsWhole() throws IOException {
		File source = new File(folder.getRoot(), "a clip.mov");
		OutputFormat mp3 = new OutputFormat("mp3", "MP3", OutputFormat.Kind.AUDIO);
		assertTrue(FfmpegEngine.arguments(source, new File("out.mp3"), mp3).contains(source.getAbsolutePath()));
	}

	@Test
	public void convertsAndPlaysARealClip() throws Exception {
		assumeTrue("ffmpeg not available", FfmpegTools.available());
		File clip = new File(folder.getRoot(), "clip à.mkv");
		FfmpegProcess.output("ffmpeg", "-v", "error", "-f", "lavfi", "-i", "testsrc=size=160x120:rate=25:duration=1", "-f",
				"lavfi", "-i", "sine=frequency=440:duration=1", "-shortest", "-c:v", "mpeg4", "-c:a", "aac",
				clip.getAbsolutePath());
		FfmpegEngine engine = new FfmpegEngine();
		multimedia.conversion.media.MediaEngines.register(engine);

		assertEquals(new Dimension(160, 120), FfmpegEngine.probe(clip).video);
		for (OutputFormat format : engine.outputsFor(clip)) {
			File written = BatchConverter.convert(clip, folder.newFolder(format.getExtension()), format, quiet());
			assertTrue(format.toString(), written.length() > 0);
		}
		assertEquals(11, engine.outputsFor(clip).size());

		try (MediaPlayback playback = engine.open(clip)) {
			final CountDownLatch frames = new CountDownLatch(10);
			final CountDownLatch end = new CountDownLatch(1);
			playback.setListener(new MediaPlayback.Listener() {
				@Override
				public void frame(BufferedImage image) {
					frames.countDown();
				}

				@Override
				public void ended() {
					end.countDown();
				}

				@Override
				public void error(String message) {
					end.countDown();
				}
			});
			playback.play();
			assertTrue(frames.await(15, TimeUnit.SECONDS));
			assertTrue(end.await(15, TimeUnit.SECONDS));
		}
		multimedia.conversion.media.MediaEngines.unregister(engine.id());
	}

	private static MediaEngine.ProgressSink quiet() {
		return new MediaEngine.ProgressSink() {
			@Override
			public void progress(double fraction) {
			}

			@Override
			public boolean isCancelled() {
				return false;
			}
		};
	}
}
