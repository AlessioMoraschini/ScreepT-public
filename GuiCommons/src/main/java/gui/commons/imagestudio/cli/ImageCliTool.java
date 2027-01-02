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
 *	 http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the
 * License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language governing permissions
 * and limitations under the License.
 */
package gui.commons.imagestudio.cli;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import gui.commons.imagestudio.ImageEdit;
import gui.commons.imagestudio.ImageSettings;
import gui.commons.imagestudio.MetadataStripper;
import various.common.light.cli.CliTool;

/**
 * {@code scpt image}: the engine of Image Studio from the command line (no window): edits and conversion with the same filters and
 * pipeline, removal of metadata without re-encoding, and a look at what a picture contains. The source is never touched: results go
 * to a new file (a free name, nothing is overwritten).
 */
public class ImageCliTool implements CliTool {

	static final String USAGE = String.join(System.lineSeparator(),
			"scpt image - edit, convert and clean pictures with the engine of Image Studio",
			"",
			"USAGE",
			"  scpt image edit [options] FILE...      edit and/or convert (pipeline of Image Studio)",
			"  scpt image strip [options] FILE...     remove EXIF, GPS, XMP, IPTC... without touching the pixels (no quality loss)",
			"  scpt image info FILE...                size, dimensions and the metadata that strip would remove",
			"  scpt image filters                     the names of the filters",
			"",
			"EDIT",
			"      --resize SIZE          50% | 800x (width) | x600 (height) | 800x600 (fit in the box) | 800x600! (exact, stretched)",
			"      --crop RATIO           1:1, 4:3, 3:2, 16:9, 5:4, 4:5, 9:16, 2:1 (the biggest centered area)",
			"      --rotate DEG           90, 180 or 270 clockwise;  --flip h | v | hv",
			"      --straighten DEG       small angle, -45 to 45",
			"      --filter NAME          a filter (repeatable, in order; see scpt image filters);  --filter-strength 0-100",
			"      --brightness N  --contrast N  --saturation N  --exposure N  --temperature N      -100 to 100",
			"      --sharpen N  --blur N  --vignette N  --grain N                                   0 to 100",
			"      --border PX            frame of PX pixels (white);  --corners PERCENT  rounded corners",
			"      --watermark TEXT       text at the bottom right",
			"      --format EXT           png, jpg, bmp, gif, tiff (default: the format of the file; psd and others become png)",
			"      --quality N            jpg quality 1-100 (default 90);  --progressive",
			"",
			"STRIP",
			"      --gps-only             remove only the location",
			"      --no-icc               also remove the color profile (default: kept)",
			"      --no-orientation       also remove the orientation tag (default: kept, so photos do not turn)",
			"      --reencode             formats that cannot be cleaned directly (tiff...) are re-saved without metadata",
			"",
			"COMMON",
			"  -o, --output DIR           where to write (default: the folder of each file)",
			"      --suffix TEXT          added to the name (default -edit, -clean); nothing is overwritten: name (1), name (2)...",
			"  -h, --help                 this help",
			"",
			"EXAMPLES",
			"  scpt image edit --resize 1920x --format jpg --quality 85 photos/*.png -o web",
			"  scpt image edit --filter sepia --filter vignette --border 20 holiday.jpg",
			"  scpt image strip -o to-share *.jpg                  clean copies, the originals stay as they are",
			"  scpt image info photo.jpg",
			"",
			"EXIT CODE",
			"  0 done, 2 error (also when only some of the files failed: the others are done)",
			"");

	@Override
	public String name() {
		return "image";
	}

	@Override
	public String summary() {
		return "edit, convert and clean pictures (the engine of Image Studio)";
	}

	@Override
	public int run(String[] args, OutputStream rawOut, PrintStream err) {
		System.setProperty("java.awt.headless", "true");
		PrintStream out;
		try {
			out = new PrintStream(rawOut, false, "UTF-8");
		} catch (UnsupportedEncodingException e) {
			out = new PrintStream(rawOut, false);
		}
		try {
			return execute(args, out, err);
		} finally {
			out.flush();
		}
	}

	private static final class Options {
		String command, output, suffix, format;
		final ImageSettings settings = new ImageSettings();
		final MetadataStripper.Options strip = new MetadataStripper.Options();
		final List<String> files = new ArrayList<String>();
	}

	private static int execute(String[] args, PrintStream out, PrintStream err) {
		Options o = new Options();
		try {
			for (int i = 0; i < args.length; i++) {
				String a = args[i];
				ImageSettings s = o.settings;
				if ("-h".equals(a) || "--help".equals(a)) {
					out.print(USAGE);
					return 0;
				} else if ("-o".equals(a) || "--output".equals(a)) {
					o.output = value(args, ++i, a);
				} else if ("--suffix".equals(a)) {
					o.suffix = value(args, ++i, a);
				} else if ("--resize".equals(a)) {
					resize(s, value(args, ++i, a));
				} else if ("--crop".equals(a)) {
					s.cropRatio = ratio(value(args, ++i, a));
				} else if ("--rotate".equals(a)) {
					int deg = integer(args, ++i, a, 0, 360);
					if (deg % 90 != 0)
						throw new IllegalArgumentException("--rotate: 90, 180 or 270");
					s.rotation = deg % 360;
				} else if ("--flip".equals(a)) {
					String f = value(args, ++i, a).toLowerCase(Locale.ROOT);
					if (!f.matches("h|v|hv|vh"))
						throw new IllegalArgumentException("--flip: h, v or hv");
					s.flipH = f.indexOf('h') >= 0;
					s.flipV = f.indexOf('v') >= 0;
				} else if ("--straighten".equals(a)) {
					s.straighten = integer(args, ++i, a, -45, 45);
				} else if ("--filter".equals(a)) {
					s.filters.add(filter(value(args, ++i, a)));
				} else if ("--filter-strength".equals(a)) {
					s.filterStrength = integer(args, ++i, a, 0, 100);
				} else if ("--brightness".equals(a)) {
					s.brightness = integer(args, ++i, a, -100, 100);
				} else if ("--contrast".equals(a)) {
					s.contrast = integer(args, ++i, a, -100, 100);
				} else if ("--saturation".equals(a)) {
					s.saturation = integer(args, ++i, a, -100, 100);
				} else if ("--exposure".equals(a)) {
					s.exposure = integer(args, ++i, a, -100, 100);
				} else if ("--temperature".equals(a)) {
					s.temperature = integer(args, ++i, a, -100, 100);
				} else if ("--sharpen".equals(a)) {
					s.sharpness = integer(args, ++i, a, 0, 100);
				} else if ("--blur".equals(a)) {
					s.blur = integer(args, ++i, a, 0, 100);
				} else if ("--vignette".equals(a)) {
					s.vignette = integer(args, ++i, a, 0, 100);
				} else if ("--grain".equals(a)) {
					s.grain = integer(args, ++i, a, 0, 100);
				} else if ("--border".equals(a)) {
					s.borderWidth = integer(args, ++i, a, 0, 2000);
				} else if ("--corners".equals(a)) {
					s.corners = integer(args, ++i, a, 0, 100);
				} else if ("--watermark".equals(a)) {
					s.watermark = value(args, ++i, a);
				} else if ("--format".equals(a)) {
					o.format = value(args, ++i, a).toLowerCase(Locale.ROOT);
					if ("jpeg".equals(o.format))
						o.format = "jpg";
					else if ("tif".equals(o.format))
						o.format = "tiff";
					if (!ImageEdit.writableFormats().contains(o.format))
						throw new IllegalArgumentException("--format: " + ImageEdit.writableFormats());
				} else if ("--quality".equals(a)) {
					s.quality = integer(args, ++i, a, 1, 100);
				} else if ("--progressive".equals(a)) {
					s.progressive = true;
				} else if ("--gps-only".equals(a)) {
					o.strip.mode = MetadataStripper.Mode.LOCATION;
				} else if ("--no-icc".equals(a)) {
					o.strip.keepIcc = false;
				} else if ("--no-orientation".equals(a)) {
					o.strip.keepOrientation = false;
				} else if ("--reencode".equals(a)) {
					o.strip.reencodeOthers = true;
				} else if (a.length() > 1 && a.startsWith("-")) {
					return fail(err, "unknown option " + a);
				} else if (o.command == null) {
					o.command = a.toLowerCase(Locale.ROOT);
				} else {
					o.files.add(a);
				}
			}
		} catch (IllegalArgumentException e) {
			return fail(err, e.getMessage());
		}
		if (o.command == null)
			return fail(err, "what to do? edit, strip, info or filters");
		if ("filters".equals(o.command)) {
			for (ImageEdit.Filter f : ImageEdit.Filter.values())
				out.println(nameOf(f));
			return 0;
		}
		if (!o.command.matches("edit|strip|info"))
			return fail(err, "unknown command \"" + o.command + "\" (edit, strip, info, filters)");
		if (o.files.isEmpty())
			return fail(err, "which files?");
		if ("edit".equals(o.command) && o.settings.isIdentity() && o.format == null)
			return fail(err, "nothing to do: give at least one edit or --format");

		int code = 0;
		for (String name : o.files) {
			File file = new File(name);
			try {
				if (!file.isFile())
					throw new IOException("not a file");
				switch (o.command) {
				case "edit":
					out.println(edit(o, file));
					break;
				case "strip":
					String done = strip(o, file, err);
					if (done != null)
						out.println(done);
					break;
				default:
					info(file, out);
				}
			} catch (IOException | RuntimeException e) {
				err.println("scpt image: " + name + ": " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
				code = 2;
			}
		}
		return code;
	}

	// ---------------------------------------------------------------- commands

	private static String edit(Options o, File file) throws IOException {
		BufferedImage image = ImageEdit.read(file);
		if (image == null)
			throw new IOException("not a picture this Java can read");
		ImageSettings s = o.settings;
		String ext = o.format != null ? o.format : extensionOf(file);
		s.format = ImageEdit.writableFormats().contains(ext) ? ext : "png";
		BufferedImage result = ImageEdit.apply(image, s);
		File target = freeName(targetDir(o, file), baseName(file) + (o.suffix == null ? "-edit" : o.suffix), s.format);
		ImageEdit.write(result, target, s);
		return target.getPath();
	}

	private static String strip(Options o, File file, PrintStream err) throws IOException {
		MetadataStripper.Result r = MetadataStripper.processFile(file, o.strip);
		if (!r.supported) {
			throw new IOException("format not supported (jpg, png, webp, gif; --reencode for the others)");
		}
		if (r.locationLeft) {
			err.println("scpt image: " + file.getName() + ": a location is still in the data after the image");
		}
		if (!r.changed()) {
			err.println("scpt image: " + file.getName() + ": no metadata to remove");
			return null;
		}
		File target = freeName(targetDir(o, file), baseName(file) + (o.suffix == null ? "-clean" : o.suffix), extensionOf(file));
		MetadataStripper.writeSafely(r.output, target);
		err.println("scpt image: " + file.getName() + ": removed " + r.summary());
		return target.getPath();
	}

	private static void info(File file, PrintStream out) throws IOException {
		StringBuilder sb = new StringBuilder(file.getPath()).append(": ");
		int[] size = dimensions(file);
		sb.append(size == null ? "size unknown" : size[0] + "x" + size[1]).append(", ").append(file.length() / 1024).append(" KB");
		MetadataStripper.Result r = MetadataStripper.analyze(file);
		sb.append(", metadata: ").append(r.supported ? r.summary() + (r.gps ? " (with GPS location)" : "") : "not checked for this format");
		out.println(sb);
	}

	// ---------------------------------------------------------------- parsing

	static void resize(ImageSettings s, String text) {
		String t = text.trim().toLowerCase(Locale.ROOT);
		try {
			if (t.matches("\\d+%")) {
				s.resizeMode = ImageSettings.ResizeMode.PERCENT;
				s.percent = Integer.parseInt(t.substring(0, t.length() - 1));
				if (s.percent < 1 || s.percent > 1000)
					throw new IllegalArgumentException("--resize: percentage from 1 to 1000");
			} else if (t.matches("\\d+x")) {
				s.resizeMode = ImageSettings.ResizeMode.WIDTH;
				s.width = Integer.parseInt(t.substring(0, t.length() - 1));
			} else if (t.matches("x\\d+")) {
				s.resizeMode = ImageSettings.ResizeMode.HEIGHT;
				s.height = Integer.parseInt(t.substring(1));
			} else if (t.matches("\\d+x\\d+!?")) {
				boolean exact = t.endsWith("!");
				String[] wh = t.replace("!", "").split("x");
				s.resizeMode = exact ? ImageSettings.ResizeMode.EXACT : ImageSettings.ResizeMode.FIT_BOX;
				s.width = Integer.parseInt(wh[0]);
				s.height = Integer.parseInt(wh[1]);
			} else {
				throw new IllegalArgumentException("--resize: 50%, 800x, x600, 800x600 or 800x600!");
			}
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("--resize: number too big");
		}
		if (s.resizeMode != ImageSettings.ResizeMode.PERCENT && (s.width < 1 || s.height < 1 || s.width > 30000 || s.height > 30000))
			throw new IllegalArgumentException("--resize: sizes from 1 to 30000");
	}

	static ImageSettings.CropRatio ratio(String text) {
		for (ImageSettings.CropRatio r : ImageSettings.CropRatio.values())
			if (r.w > 0 && (r.w + ":" + r.h).equals(text.trim()))
				return r;
		throw new IllegalArgumentException("--crop: 1:1, 4:3, 3:2, 16:9, 5:4, 4:5, 9:16 or 2:1");
	}

	static ImageEdit.Filter filter(String text) {
		String t = text.trim().toLowerCase(Locale.ROOT).replace('-', '_');
		for (ImageEdit.Filter f : ImageEdit.Filter.values())
			if (f.name().toLowerCase(Locale.ROOT).equals(t))
				return f;
		throw new IllegalArgumentException("unknown filter \"" + text + "\" (scpt image filters)");
	}

	private static String nameOf(ImageEdit.Filter f) {
		return f.name().toLowerCase(Locale.ROOT).replace('_', '-');
	}

	// ---------------------------------------------------------------- files

	private static File targetDir(Options o, File file) {
		if (o.output != null)
			return new File(o.output);
		File parent = file.getAbsoluteFile().getParentFile();
		return parent == null ? new File(".") : parent;
	}

	private static File freeName(File dir, String base, String ext) {
		File f = new File(dir, base + "." + ext);
		for (int n = 1; f.exists(); n++)
			f = new File(dir, base + " (" + n + ")." + ext);
		return f;
	}

	private static String baseName(File f) {
		String n = f.getName();
		int dot = n.lastIndexOf('.');
		return dot > 0 ? n.substring(0, dot) : n;
	}

	private static String extensionOf(File f) {
		String n = f.getName().toLowerCase(Locale.ROOT);
		int dot = n.lastIndexOf('.');
		String ext = dot < 0 ? "png" : n.substring(dot + 1);
		return ext.equals("jpeg") || ext.equals("jfif") || ext.equals("jpe") ? "jpg" : ext.equals("tif") ? "tiff" : ext;
	}

	/** Width and height from the header of the file, without decoding the picture; null when the format has no reader */
	private static int[] dimensions(File file) {
		try (ImageInputStream in = ImageIO.createImageInputStream(file)) {
			Iterator<ImageReader> readers = in == null ? null : ImageIO.getImageReaders(in);
			if (readers != null && readers.hasNext()) {
				ImageReader reader = readers.next();
				try {
					reader.setInput(in);
					return new int[] { reader.getWidth(0), reader.getHeight(0) };
				} finally {
					reader.dispose();
				}
			}
		} catch (IOException | RuntimeException e) {
			// no size: said in the output
		}
		return null;
	}

	private static int integer(String[] args, int index, String option, int min, int max) {
		String v = value(args, index, option);
		try {
			int n = Integer.parseInt(v);
			if (n < min || n > max)
				throw new IllegalArgumentException(option + ": from " + min + " to " + max);
			return n;
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException(option + ": not a number: " + v);
		}
	}

	private static String value(String[] args, int index, String option) {
		if (index >= args.length)
			throw new IllegalArgumentException(option + " needs a value");
		return args[index];
	}

	private static int fail(PrintStream err, String message) {
		err.println("scpt image: " + message);
		err.println("Try scpt image --help");
		return 2;
	}
}
