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

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

import gui.commons.imagestudio.AnimationFormat;

/** Minimal AVI with Motion JPEG frames and no sound: the intermediate file handed to the video encoder */
final class MjpegAvi {

	/** Part of the progress spent writing the frames */
	static final double SHARE = 0.75;
	/** An AVI of this kind cannot pass 2 GB */
	private static final long LIMIT = 1900L * 1024 * 1024;
	/** Bytes before the first frame */
	private static final int HEADER = 224;

	private MjpegAvi() {
	}

	static void write(AnimationFormat.Source frames, File target, AnimationFormat.Progress progress) throws IOException {
		ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
		ImageWriteParam param = writer.getDefaultWriteParam();
		param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
		param.setCompressionQuality(0.95f);
		int count = frames.count();
		ByteBuffer index = le(8 + count * 16);
		tag(index, "idx1").putInt(count * 16);
		int width = 0;
		int height = 0;
		int biggest = 0;
		try (RandomAccessFile out = new RandomAccessFile(target, "rw")) {
			out.setLength(0);
			out.write(new byte[HEADER]);
			for (int i = 0; i < count; i++) {
				if (progress.isCancelled()) {
					throw new InterruptedIOException("cancelled");
				}
				BufferedImage frame = frames.frame(i);
				width = frame.getWidth();
				height = frame.getHeight();
				BufferedImage rgb = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
				Graphics2D g = rgb.createGraphics();
				g.drawImage(frame, 0, 0, null);
				g.dispose();
				ByteArrayOutputStream bytes = new ByteArrayOutputStream();
				try (ImageOutputStream image = ImageIO.createImageOutputStream(bytes)) {
					writer.setOutput(image);
					writer.write(null, new IIOImage(rgb, null, null), param);
				}
				byte[] jpeg = bytes.toByteArray();
				biggest = Math.max(biggest, jpeg.length);
				// offsets are counted from the "movi" mark
				tag(index, "00dc").putInt(0x10).putInt((int) (out.getFilePointer() - HEADER + 4)).putInt(jpeg.length);
				ByteBuffer chunk = le(8);
				tag(chunk, "00dc").putInt(jpeg.length);
				out.write(chunk.array());
				out.write(jpeg);
				if ((jpeg.length & 1) == 1) {
					out.write(0);
				}
				if (out.getFilePointer() > LIMIT) {
					throw new IOException("The animation is too big: make it shorter or smaller");
				}
				progress.progress(SHARE * (i + 1) / count);
			}
			long moviEnd = out.getFilePointer();
			out.write(index.array());
			ByteBuffer header = header(width, height, frames.fps(), count, biggest, (int) (out.length() - 8),
					(int) (moviEnd - HEADER + 4));
			out.seek(0);
			out.write(header.array());
		} finally {
			writer.dispose();
		}
	}

	private static ByteBuffer header(int width, int height, int fps, int count, int biggest, int riffSize, int moviSize) {
		ByteBuffer b = le(HEADER);
		tag(b, "RIFF").putInt(riffSize);
		tag(b, "AVI ");
		tag(b, "LIST").putInt(192);
		tag(b, "hdrl");
		tag(b, "avih").putInt(56);
		b.putInt(1000000 / fps).putInt(biggest * fps).putInt(0).putInt(0x10).putInt(count).putInt(0).putInt(1).putInt(biggest)
				.putInt(width).putInt(height).putInt(0).putInt(0).putInt(0).putInt(0);
		tag(b, "LIST").putInt(116);
		tag(b, "strl");
		tag(b, "strh").putInt(56);
		tag(b, "vids");
		tag(b, "MJPG").putInt(0).putInt(0).putInt(0).putInt(1).putInt(fps).putInt(0).putInt(count).putInt(biggest).putInt(-1)
				.putInt(0).putShort((short) 0).putShort((short) 0).putShort((short) width).putShort((short) height);
		tag(b, "strf").putInt(40);
		b.putInt(40).putInt(width).putInt(height).putShort((short) 1).putShort((short) 24);
		tag(b, "MJPG").putInt(width * height * 3).putInt(0).putInt(0).putInt(0).putInt(0);
		tag(b, "LIST").putInt(moviSize);
		tag(b, "movi");
		return b;
	}

	private static ByteBuffer le(int size) {
		return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
	}

	private static ByteBuffer tag(ByteBuffer b, String name) {
		return b.put(name.getBytes(StandardCharsets.US_ASCII));
	}
}
