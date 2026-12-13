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
package gui.commons.imagestudio;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.awt.image.IndexColorModel;
import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageOutputStream;

/** Looping GIF made with the JDK: every frame has its own 256 colors (median cut) with dithering */
final class GifAnimationFormat implements AnimationFormat {

	@Override
	public String extension() {
		return "gif";
	}

	@Override
	public String label() {
		return "GIF (.gif)";
	}

	@Override
	public void write(Source frames, File target, Progress progress) throws IOException {
		ImageWriter writer = ImageIO.getImageWritersByFormatName("gif").next();
		if (target.exists() && !target.delete()) {
			throw new IOException("Cannot overwrite " + target);
		}
		try (ImageOutputStream out = ImageIO.createImageOutputStream(target)) {
			writer.setOutput(out);
			writer.prepareWriteSequence(null);
			int fps = frames.fps();
			for (int i = 0; i < frames.count(); i++) {
				if (progress.isCancelled()) {
					throw new InterruptedIOException("cancelled");
				}
				BufferedImage indexed = quantize(frames.frame(i));
				// hundredths of second, spreading the rounding so the total length is right
				int delay = (int) (Math.round((i + 1) * 100.0 / fps) - Math.round(i * 100.0 / fps));
				IIOMetadata metadata = writer.getDefaultImageMetadata(new ImageTypeSpecifier(indexed), writer.getDefaultWriteParam());
				describe(metadata, delay, i == 0);
				writer.writeToSequence(new IIOImage(indexed, null, metadata), writer.getDefaultWriteParam());
				progress.progress((i + 1.0) / frames.count());
			}
			writer.endWriteSequence();
		} finally {
			writer.dispose();
		}
	}

	private static void describe(IIOMetadata metadata, int delay, boolean first) throws IOException {
		String format = metadata.getNativeMetadataFormatName();
		IIOMetadataNode root = (IIOMetadataNode) metadata.getAsTree(format);
		IIOMetadataNode control = child(root, "GraphicControlExtension");
		control.setAttribute("disposalMethod", "none");
		control.setAttribute("userInputFlag", "FALSE");
		control.setAttribute("transparentColorFlag", "FALSE");
		control.setAttribute("delayTime", Integer.toString(delay));
		control.setAttribute("transparentColorIndex", "0");
		if (first) {
			IIOMetadataNode loop = new IIOMetadataNode("ApplicationExtension");
			loop.setAttribute("applicationID", "NETSCAPE");
			loop.setAttribute("authenticationCode", "2.0");
			loop.setUserObject(new byte[] { 1, 0, 0 }); // for ever
			child(root, "ApplicationExtensions").appendChild(loop);
		}
		metadata.setFromTree(format, root);
	}

	private static IIOMetadataNode child(IIOMetadataNode root, String name) {
		for (int i = 0; i < root.getLength(); i++) {
			if (root.item(i).getNodeName().equals(name)) {
				return (IIOMetadataNode) root.item(i);
			}
		}
		IIOMetadataNode node = new IIOMetadataNode(name);
		root.appendChild(node);
		return node;
	}

	// ------------------------------------------------------------------ colors

	/** A color of the picture, reduced to 5 bits per channel, with the sum of what fell in it */
	private static final class Bin {
		long count;
		long r;
		long g;
		long b;

		int channel(int c) {
			return (int) ((c == 0 ? r : c == 1 ? g : b) / count);
		}
	}

	private static int key(int r, int g, int b) {
		return (r >> 3) << 10 | (g >> 3) << 5 | (b >> 3);
	}

	static BufferedImage quantize(BufferedImage src) {
		int w = src.getWidth();
		int h = src.getHeight();
		int[] rgb = src.getRGB(0, 0, w, h, null, 0, w);
		Bin[] bins = new Bin[1 << 15];
		for (int p : rgb) {
			int r = p >> 16 & 255;
			int g = p >> 8 & 255;
			int b = p & 255;
			int key = key(r, g, b);
			Bin bin = bins[key];
			if (bin == null) {
				bin = bins[key] = new Bin();
			}
			bin.count++;
			bin.r += r;
			bin.g += g;
			bin.b += b;
		}
		List<Bin> used = new ArrayList<Bin>();
		for (Bin bin : bins) {
			if (bin != null) {
				used.add(bin);
			}
		}

		List<List<Bin>> boxes = new ArrayList<List<Bin>>();
		boxes.add(used);
		while (boxes.size() < 256) {
			// cut the box where colors are most spread and most used
			int best = -1;
			int bestChannel = 0;
			double bestScore = 0;
			for (int i = 0; i < boxes.size(); i++) {
				List<Bin> box = boxes.get(i);
				if (box.size() < 2) {
					continue;
				}
				long pixels = 0;
				for (Bin bin : box) {
					pixels += bin.count;
				}
				for (int c = 0; c < 3; c++) {
					int min = 255;
					int max = 0;
					for (Bin bin : box) {
						int v = bin.channel(c);
						min = Math.min(min, v);
						max = Math.max(max, v);
					}
					double score = (max - min + 1) * Math.sqrt(pixels);
					if (score > bestScore) {
						bestScore = score;
						best = i;
						bestChannel = c;
					}
				}
			}
			if (best < 0) {
				break;
			}
			List<Bin> box = boxes.get(best);
			final int channel = bestChannel;
			box.sort(Comparator.comparingInt((Bin bin) -> bin.channel(channel)));
			long half = 0;
			for (Bin bin : box) {
				half += bin.count;
			}
			half /= 2;
			int cut = 0;
			for (long seen = 0; cut < box.size() - 1 && seen < half; cut++) {
				seen += box.get(cut).count;
			}
			cut = Math.max(1, cut);
			boxes.add(new ArrayList<Bin>(box.subList(cut, box.size())));
			boxes.set(best, new ArrayList<Bin>(box.subList(0, cut)));
		}

		byte[] red = new byte[256];
		byte[] green = new byte[256];
		byte[] blue = new byte[256];
		int colors = boxes.size();
		for (int i = 0; i < colors; i++) {
			long count = 0;
			long r = 0;
			long g = 0;
			long b = 0;
			for (Bin bin : boxes.get(i)) {
				count += bin.count;
				r += bin.r;
				g += bin.g;
				b += bin.b;
			}
			red[i] = (byte) (r / count);
			green[i] = (byte) (g / count);
			blue[i] = (byte) (b / count);
		}
		IndexColorModel palette = new IndexColorModel(8, 256, red, green, blue);
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_INDEXED, palette);
		dither(rgb, w, h, red, green, blue, colors, ((DataBufferByte) out.getRaster().getDataBuffer()).getData());
		return out;
	}

	/** Floyd-Steinberg; the nearest color is searched once for each 5 bit cell */
	private static void dither(int[] rgb, int w, int h, byte[] red, byte[] green, byte[] blue, int colors, byte[] out) {
		short[] nearest = new short[1 << 15];
		Arrays.fill(nearest, (short) -1);
		int[] current = new int[(w + 2) * 3];
		int[] below = new int[(w + 2) * 3];
		int[] value = new int[3];
		int[] used = new int[3];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int p = rgb[y * w + x];
				int at = (x + 1) * 3;
				value[0] = clamp((p >> 16 & 255) + current[at] / 16);
				value[1] = clamp((p >> 8 & 255) + current[at + 1] / 16);
				value[2] = clamp((p & 255) + current[at + 2] / 16);
				int key = key(value[0], value[1], value[2]);
				int index = nearest[key];
				if (index < 0) {
					int distance = Integer.MAX_VALUE;
					for (int i = 0; i < colors; i++) {
						int dr = value[0] - (red[i] & 255);
						int dg = value[1] - (green[i] & 255);
						int db = value[2] - (blue[i] & 255);
						int d = 2 * dr * dr + 4 * dg * dg + 3 * db * db;
						if (d < distance) {
							distance = d;
							index = i;
						}
					}
					nearest[key] = (short) index;
				}
				out[y * w + x] = (byte) index;
				used[0] = red[index] & 255;
				used[1] = green[index] & 255;
				used[2] = blue[index] & 255;
				for (int c = 0; c < 3; c++) {
					int error = value[c] - used[c];
					current[at + 3 + c] += error * 7;
					below[at - 3 + c] += error * 3;
					below[at + c] += error * 5;
					below[at + 3 + c] += error;
				}
			}
			int[] swap = current;
			current = below;
			below = swap;
			Arrays.fill(below, 0);
		}
	}

	private static int clamp(int v) {
		return v < 0 ? 0 : v > 255 ? 255 : v;
	}
}
