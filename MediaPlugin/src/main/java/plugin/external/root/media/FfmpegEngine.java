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

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

import multimedia.conversion.media.InstallableEngine;
import multimedia.conversion.media.MediaEngines;
import multimedia.conversion.media.MediaPlayback;
import multimedia.conversion.media.MediaSource;
import multimedia.conversion.media.OutputFormat;
import multimedia.conversion.media.StreamPlayback;
import various.common.light.i18n.I18n;

/** Video and the compressed audio, through ffmpeg */
class FfmpegEngine implements InstallableEngine {

	static final List<String> VIDEO = Arrays.asList("mp4", "m4v", "mkv", "webm", "avi", "mov", "wmv", "flv", "mpg", "mpeg",
			"m2ts", "mts", "3gp", "ogv", "vob", "asf", "mxf", "f4v", "divx");
	static final List<String> AUDIO = Arrays.asList("mp3", "flac", "ogg", "oga", "opus", "m4a", "aac", "wma", "ac3", "amr",
			"ape", "mka", "wav", "aif", "aiff", "au");
	private static final List<String> JVM_AUDIO = Arrays.asList("wav", "aif", "aiff", "au");

	private static final class Preset {
		final OutputFormat format;
		/** Encoders needed, space separated */
		final String encoders;
		final String arguments;

		Preset(String extension, String label, OutputFormat.Kind kind, String encoders, String arguments) {
			this.format = new OutputFormat(extension, label, kind);
			this.encoders = encoders;
			this.arguments = arguments;
		}
	}

	private static final String EVEN = "-vf scale=trunc(iw/2)*2:trunc(ih/2)*2";
	private static final String H264 = "-c:v libx264 -preset medium -crf 23 -pix_fmt yuv420p " + EVEN + " -c:a aac -b:a 160k";
	private static final Map<String, Preset> PRESETS = new LinkedHashMap<String, Preset>();

	private static void preset(String extension, String label, OutputFormat.Kind kind, String encoders, String arguments) {
		PRESETS.put(extension, new Preset(extension, label, kind, encoders, arguments));
	}

	static {
		preset("mp4", "MP4 H.264", OutputFormat.Kind.VIDEO, "libx264 aac", H264 + " -movflags +faststart");
		preset("mkv", "MKV H.264", OutputFormat.Kind.VIDEO, "libx264 aac", H264);
		preset("mov", "MOV H.264", OutputFormat.Kind.VIDEO, "libx264 aac", H264 + " -movflags +faststart");
		preset("webm", "WebM VP9", OutputFormat.Kind.VIDEO, "libvpx-vp9 libopus",
				"-c:v libvpx-vp9 -crf 32 -b:v 0 -row-mt 1 -pix_fmt yuv420p -c:a libopus");
		preset("avi", "AVI MPEG-4", OutputFormat.Kind.VIDEO, "mpeg4 libmp3lame",
				"-c:v mpeg4 -q:v 4 -c:a libmp3lame -q:a 3");
		preset("gif", "GIF", OutputFormat.Kind.IMAGE, "gif", "-an -vf fps=12,scale='min(640,iw)':-1:flags=lanczos");
		preset("mp3", "MP3", OutputFormat.Kind.AUDIO, "libmp3lame", "-vn -c:a libmp3lame -q:a 2");
		preset("m4a", "AAC", OutputFormat.Kind.AUDIO, "aac", "-vn -c:a aac -b:a 192k");
		preset("flac", "FLAC", OutputFormat.Kind.AUDIO, "flac", "-vn -c:a flac");
		preset("ogg", "Ogg Vorbis", OutputFormat.Kind.AUDIO, "libvorbis", "-vn -c:a libvorbis -q:a 5");
		preset("wav", "WAV", OutputFormat.Kind.AUDIO, "pcm_s16le", "-vn -c:a pcm_s16le");
	}

	private String encoders;

	@Override
	public String id() {
		return "ffmpeg";
	}

	@Override
	public String displayName() {
		return "FFmpeg";
	}

	@Override
	public int priority() {
		return 20;
	}

	@Override
	public List<String> extensions() {
		List<String> all = new ArrayList<String>(VIDEO);
		all.addAll(AUDIO);
		return all;
	}

	@Override
	public boolean isReady() {
		return FfmpegTools.available();
	}

	@Override
	public boolean canRead(File file) {
		String extension = MediaEngines.extensionOf(file);
		// without ffmpeg the JVM keeps its own files; the rest is offered so that ffmpeg can be installed
		return extensions().contains(extension) && (!JVM_AUDIO.contains(extension) || isReady());
	}

	@Override
	public List<OutputFormat> outputsFor(File file) {
		if (!canRead(file)) {
			return Collections.emptyList();
		}
		boolean video = VIDEO.contains(MediaEngines.extensionOf(file));
		List<OutputFormat> formats = new ArrayList<OutputFormat>();
		for (Preset preset : PRESETS.values()) {
			if ((video || preset.format.getKind() == OutputFormat.Kind.AUDIO) && hasEncoders(preset.encoders)) {
				formats.add(preset.format);
			}
		}
		return formats;
	}

	/** Without ffmpeg every preset is offered: it is checked again after the installation */
	private synchronized boolean hasEncoders(String needed) {
		if (encoders == null) {
			if (!isReady()) {
				return true;
			}
			try {
				encoders = FfmpegProcess.output("ffmpeg", "-hide_banner", "-encoders");
			} catch (IOException e) {
				return true;
			}
		}
		for (String encoder : needed.split(" ")) {
			if (!encoders.contains(" " + encoder + " ")) {
				return false;
			}
		}
		return true;
	}

	static MediaProbe probe(File file) throws IOException {
		return MediaProbe.parse(FfmpegProcess.output("ffprobe", "-v", "error", "-show_format", "-show_streams", "-of",
				"compact", file.getAbsolutePath()));
	}

	@Override
	public MediaPlayback open(final File file) throws IOException {
		final MediaProbe probe = probe(file);
		if (probe.video == null && !probe.audio) {
			throw new IOException(file.getName() + ": no audio or video");
		}
		return new StreamPlayback(new MediaSource() {
			@Override
			public long durationMillis() {
				return probe.duration;
			}

			@Override
			public boolean hasVideo() {
				return probe.video != null;
			}

			@Override
			public AudioInputStream openAudio(long fromMillis) throws IOException {
				return probe.audio ? audio(file, fromMillis) : null;
			}

			@Override
			public FrameStream openVideo(long fromMillis) throws IOException {
				return probe.video != null ? new Frames(file, probe.video, probe.fps, fromMillis) : null;
			}
		});
	}

	private static String seconds(long millis) {
		return String.format(Locale.ROOT, "%.3f", millis / 1000d);
	}

	private static AudioInputStream audio(File file, long fromMillis) throws IOException {
		final FfmpegProcess process = FfmpegProcess.start("ffmpeg", "-v", "error", "-ss", seconds(fromMillis), "-i",
				file.getAbsolutePath(), "-map", "0:a:0", "-ac", "2", "-ar", "44100", "-f", "s16le", "pipe:1");
		return new AudioInputStream(process.stream(), new AudioFormat(44100f, 16, 2, true, false), AudioSystem.NOT_SPECIFIED) {
			@Override
			public void close() {
				process.close();
			}
		};
	}

	/** Raw frames from a pipe, decoded in turn into three buffers */
	private static final class Frames implements MediaSource.FrameStream {

		private final FfmpegProcess process;
		private final DataInputStream in;
		private final BufferedImage[] buffers = new BufferedImage[3];
		private final long from;
		private final double fps;
		private long count;

		Frames(File file, Dimension size, double fps, long fromMillis) throws IOException {
			this.from = fromMillis;
			this.fps = fps;
			for (int i = 0; i < buffers.length; i++) {
				buffers[i] = new BufferedImage(size.width, size.height, BufferedImage.TYPE_3BYTE_BGR);
			}
			process = FfmpegProcess.streaming("ffmpeg", "-v", "error", "-ss", seconds(fromMillis), "-i", file.getAbsolutePath(),
					"-map", "0:V:0", "-vf", "scale=" + size.width + ":" + size.height, "-r",
					String.format(Locale.ROOT, "%.3f", fps), "-pix_fmt", "bgr24", "-f", "rawvideo");
			in = new DataInputStream(process.stream());
		}

		@Override
		public MediaSource.Frame next() throws IOException {
			BufferedImage image = buffers[(int) (count % buffers.length)];
			try {
				in.readFully(((DataBufferByte) image.getRaster().getDataBuffer()).getData());
			} catch (EOFException end) {
				return null;
			}
			return new MediaSource.Frame(image, from + (long) (count++ * 1000 / fps));
		}

		@Override
		public void close() {
			process.close();
		}
	}

	static List<String> arguments(File source, File target, OutputFormat format) throws IOException {
		return arguments(source, target, format, 0, -1, false);
	}

	static List<String> arguments(File source, File target, OutputFormat format, long startMillis, long endMillis, boolean removeAudio)
			throws IOException {
		Preset preset = PRESETS.get(format.getExtension());
		if (preset == null) {
			throw new IOException("Unknown format ." + format.getExtension());
		}
		List<String> arguments = new ArrayList<String>(Arrays.asList("-y", "-v", "error"));
		if (startMillis > 0) {
			arguments.addAll(Arrays.asList("-ss", seconds(startMillis)));
		}
		arguments.addAll(Arrays.asList("-i", source.getAbsolutePath()));
		if (endMillis >= 0) {
			arguments.addAll(Arrays.asList("-t", seconds(endMillis - Math.max(0, startMillis))));
		}
		arguments.addAll(Arrays.asList(preset.arguments.split(" ")));
		if (removeAudio) {
			arguments.add("-an");
		}
		arguments.addAll(Arrays.asList("-progress", "pipe:1", "-nostats", target.getAbsolutePath()));
		return arguments;
	}

	@Override
	public void convert(File source, File target, OutputFormat format, ProgressSink sink) throws IOException {
		run(arguments(source, target, format), probe(source).duration, sink);
	}

	@Override
	public boolean supportsSections() {
		return true;
	}

	@Override
	public void convertSection(File source, File target, OutputFormat format, long startMillis, long endMillis, boolean removeAudio,
			ProgressSink sink) throws IOException {
		long until = endMillis >= 0 ? endMillis : probe(source).duration;
		run(arguments(source, target, format, startMillis, endMillis, removeAudio), until - startMillis, sink);
	}

	private void run(List<String> arguments, long duration, ProgressSink sink) throws IOException {
		try (FfmpegProcess process = FfmpegProcess.start("ffmpeg", arguments.toArray(new String[0]));
				BufferedReader progress = process.reader()) {
			String line;
			while ((line = progress.readLine()) != null) {
				if (sink.isCancelled()) {
					throw new CancelledException();
				}
				if (line.startsWith("out_time_us=") && duration > 0) {
					try {
						long done = Long.parseLong(line.substring("out_time_us=".length()).trim()) / 1000;
						sink.progress(Math.max(0, Math.min(1d, (double) done / duration)));
					} catch (NumberFormatException notYet) {
						// ffmpeg writes N/A before the first packet
					}
				}
			}
			process.check();
		}
	}

	@Override
	public boolean install(Component parent) {
		if (isReady()) {
			return true;
		}
		String title = I18n.t("media.ffmpeg.title");
		if (!FfmpegTools.canDownload()) {
			JOptionPane.showMessageDialog(parent, I18n.t("media.ffmpeg.manual"), title, JOptionPane.INFORMATION_MESSAGE);
			return false;
		}
		if (JOptionPane.showConfirmDialog(parent, I18n.t("media.ffmpeg.ask"), title,
				JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
			return false;
		}
		download(parent, title);
		return isReady();
	}

	/** A modal progress window: it returns when the download has ended or has been cancelled */
	private void download(Component parent, String title) {
		Window owner = parent == null ? null
				: parent instanceof Window ? (Window) parent : SwingUtilities.getWindowAncestor(parent);
		final JDialog dialog = new JDialog(owner, title, JDialog.ModalityType.APPLICATION_MODAL);
		dialog.setName("FfmpegDownloadDialog");
		dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
		final JProgressBar bar = new JProgressBar(0, 1000);
		bar.setStringPainted(true);
		bar.setPreferredSize(new Dimension(360, 22));
		final AtomicBoolean cancelled = new AtomicBoolean();
		JButton cancel = new JButton(I18n.t("media.cancel"));
		cancel.addActionListener(e -> cancelled.set(true));
		JPanel content = new JPanel(new BorderLayout(0, 8));
		content.setBorder(BorderFactory.createEmptyBorder(12, 12, 8, 12));
		content.add(bar, BorderLayout.CENTER);
		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		buttons.add(cancel);
		content.add(buttons, BorderLayout.SOUTH);
		dialog.setContentPane(content);
		dialog.pack();
		dialog.setLocationRelativeTo(owner);

		SwingWorker<Void, Integer> worker = new SwingWorker<Void, Integer>() {
			@Override
			protected Void doInBackground() throws Exception {
				FfmpegTools.download(new ProgressSink() {
					@Override
					public void progress(double fraction) {
						publish((int) (Math.max(0, fraction) * 1000));
					}

					@Override
					public boolean isCancelled() {
						return cancelled.get();
					}
				});
				return null;
			}

			@Override
			protected void process(List<Integer> values) {
				bar.setValue(values.get(values.size() - 1));
			}

			@Override
			protected void done() {
				dialog.dispose();
				try {
					get();
				} catch (Exception e) {
					if (!cancelled.get()) {
						JOptionPane.showMessageDialog(parent, e.getMessage(), title, JOptionPane.ERROR_MESSAGE);
					}
				}
			}
		};
		worker.execute();
		dialog.setVisible(true);
	}
}
