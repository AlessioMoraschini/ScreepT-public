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
package multimedia.conversion.media.jvm;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;
import javax.sound.sampled.AudioInputStream;

import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import gui.commons.imagestudio.ImageEdit;
import multimedia.conversion.media.MediaEngine;
import multimedia.conversion.media.MediaEngines;
import multimedia.conversion.media.MediaPlayback;
import multimedia.conversion.media.MediaSource;
import multimedia.conversion.media.OutputFormat;
import multimedia.conversion.media.StreamPlayback;

/** The pictures of the JVM; an animated GIF is the only "video" it can play by itself */
public class JvmImageEngine implements MediaEngine {

	private static final List<String> EXTENSIONS = Arrays.asList("gif", "png", "jpg", "jpeg", "bmp", "wbmp");
	private static final int DEFAULT_DELAY = 100;

	@Override
	public String id() {
		return "jvm-image";
	}

	@Override
	public String displayName() {
		return "Java images";
	}

	@Override
	public int priority() {
		return 10;
	}

	@Override
	public List<String> extensions() {
		return EXTENSIONS;
	}

	@Override
	public boolean canRead(File file) {
		if (!EXTENSIONS.contains(MediaEngines.extensionOf(file))) {
			return false;
		}
		try (ImageInputStream input = ImageIO.createImageInputStream(file)) {
			return input != null && ImageIO.getImageReaders(input).hasNext();
		} catch (IOException e) {
			return false;
		}
	}

	@Override
	public List<OutputFormat> outputsFor(File file) {
		if (!canRead(file)) {
			return Collections.emptyList();
		}
		List<OutputFormat> formats = new ArrayList<OutputFormat>();
		for (String extension : new String[] { "png", "jpg", "bmp", "gif" }) {
			formats.add(new OutputFormat(extension, extension.toUpperCase(), OutputFormat.Kind.IMAGE));
		}
		return formats;
	}

	@Override
	public MediaPlayback open(final File file) throws IOException {
		final List<Integer> delays = delays(file);
		long total = 0;
		for (int delay : delays) {
			total += delay;
		}
		final long duration = delays.size() > 1 ? total : -1;
		return new StreamPlayback(new MediaSource() {
			@Override
			public long durationMillis() {
				return duration;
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
			public FrameStream openVideo(long fromMillis) throws IOException {
				return new Frames(file, delays, fromMillis);
			}
		});
	}

	@Override
	public void convert(File source, File target, OutputFormat format, ProgressSink sink) throws IOException {
		// turned as it was taken: the written file has no EXIF that says it
		BufferedImage image = ImageEdit.read(source);
		if (image == null) {
			throw new IOException(source.getName() + ": not an image");
		}
		String extension = format.getExtension();
		if (("jpg".equals(extension) || "bmp".equals(extension)) && image.getColorModel().hasAlpha()) {
			BufferedImage flat = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
			Graphics2D g = flat.createGraphics();
			g.drawImage(image, 0, 0, Color.WHITE, null);
			g.dispose();
			image = flat;
		}
		if (!ImageIO.write(image, extension, target)) {
			throw new IOException("Cannot write ." + extension);
		}
		sink.progress(1);
	}

	/** Delay of every frame in milliseconds (one entry for a still picture) */
	private static List<Integer> delays(File file) throws IOException {
		try (ImageInputStream input = ImageIO.createImageInputStream(file)) {
			ImageReader reader = reader(input, file);
			try {
				List<Integer> delays = new ArrayList<Integer>();
				int count = reader.getNumImages(true);
				for (int i = 0; i < count; i++) {
					Node control = child(reader.getImageMetadata(i), "GraphicControlExtension");
					int delay = attribute(control, "delayTime", 0) * 10;
					delays.add(delay < 20 ? DEFAULT_DELAY : delay);
				}
				return delays;
			} finally {
				reader.dispose();
			}
		}
	}

	private static ImageReader reader(ImageInputStream input, File file) throws IOException {
		Iterator<ImageReader> readers = input == null ? null : ImageIO.getImageReaders(input);
		if (readers == null || !readers.hasNext()) {
			throw new IOException(file.getName() + ": not an image");
		}
		ImageReader reader = readers.next();
		reader.setInput(input);
		return reader;
	}

	private static Node child(IIOMetadata metadata, String name) {
		if (metadata == null || metadata.getNativeMetadataFormatName() == null) {
			return null;
		}
		NodeList nodes = metadata.getAsTree(metadata.getNativeMetadataFormatName()).getChildNodes();
		for (int i = 0; i < nodes.getLength(); i++) {
			if (nodes.item(i).getNodeName().equals(name)) {
				return nodes.item(i);
			}
		}
		return null;
	}

	private static int attribute(Node node, String name, int fallback) {
		Node value = node == null ? null : node.getAttributes().getNamedItem(name);
		return value == null ? fallback : Integer.parseInt(value.getNodeValue());
	}

	/** GIF frames are patches over the previous ones: they are composed in order, honouring the disposal method */
	private static final class Frames implements MediaSource.FrameStream {

		private final List<Integer> delays;
		private final ImageInputStream input;
		private final ImageReader reader;
		private final long from;
		private BufferedImage canvas;
		private BufferedImage restore;
		private String disposal = "none";
		private int left, top, width, height;
		private int index;
		private long time;

		Frames(File file, List<Integer> delays, long from) throws IOException {
			this.delays = delays;
			this.from = from;
			this.input = ImageIO.createImageInputStream(file);
			this.reader = reader(input, file);
		}

		@Override
		public synchronized MediaSource.Frame next() throws IOException {
			while (index < delays.size()) {
				BufferedImage picture = compose(index);
				long start = time;
				time += delays.get(index++);
				if (time > from) {
					return new MediaSource.Frame(copy(picture), Math.max(start, from));
				}
			}
			return null;
		}

		private BufferedImage compose(int i) throws IOException {
			BufferedImage part = reader.read(i);
			IIOMetadata metadata = reader.getImageMetadata(i);
			Node descriptor = child(metadata, "ImageDescriptor");
			if (canvas == null) {
				Node screen = child(reader.getStreamMetadata(), "LogicalScreenDescriptor");
				canvas = new BufferedImage(Math.max(part.getWidth(), attribute(screen, "logicalScreenWidth", 0)),
						Math.max(part.getHeight(), attribute(screen, "logicalScreenHeight", 0)), BufferedImage.TYPE_INT_ARGB);
			}
			Graphics2D g = canvas.createGraphics();
			if ("restoreToBackgroundColor".equals(disposal)) {
				g.setComposite(AlphaComposite.Clear);
				g.fillRect(left, top, width, height);
				g.setComposite(AlphaComposite.SrcOver);
			} else if ("restoreToPrevious".equals(disposal) && restore != null) {
				g.setComposite(AlphaComposite.Src);
				g.drawImage(restore, 0, 0, null);
				g.setComposite(AlphaComposite.SrcOver);
			}
			disposal = "none";
			Node control = child(metadata, "GraphicControlExtension");
			if (control != null) {
				Node method = control.getAttributes().getNamedItem("disposalMethod");
				disposal = method == null ? "none" : method.getNodeValue();
			}
			left = attribute(descriptor, "imageLeftPosition", 0);
			top = attribute(descriptor, "imageTopPosition", 0);
			width = part.getWidth();
			height = part.getHeight();
			if ("restoreToPrevious".equals(disposal)) {
				restore = copy(canvas);
			}
			g.drawImage(part, left, top, null);
			g.dispose();
			return canvas;
		}

		private static BufferedImage copy(BufferedImage image) {
			BufferedImage result = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = result.createGraphics();
			g.drawImage(image, 0, 0, null);
			g.dispose();
			return result;
		}

		@Override
		public synchronized void close() throws IOException {
			reader.dispose();
			try {
				input.close();
			} catch (IOException alreadyClosed) {
				// closed twice by stop and end
			}
		}
	}
}
