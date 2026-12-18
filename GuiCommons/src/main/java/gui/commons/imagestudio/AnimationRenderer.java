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

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Frames of an animation: a pure function of the time, so the loop closes on itself (t = 0 and t = 1 give the same
 * picture). Every frame has the size of the biggest one.
 */
public final class AnimationRenderer {

	/** One full movement lasts about this long */
	public static final int CYCLE_MS = 4000;

	private final BufferedImage source;
	private final ImageSettings base;
	private final Set<Animation> animations;
	private final Color background;
	private final Map<Animation, AnimationStyle> styles = new EnumMap<Animation, AnimationStyle>(Animation.class);
	private final int period;
	private final int width;
	private final int height;

	/**
	 * @param maxSide    longest side of the frames, 0: size of the static result
	 * @param background fills what the frame does not cover; null keeps it transparent
	 */
	public AnimationRenderer(BufferedImage image, ImageSettings settings, Set<Animation> active, int maxSide, Color background) {
		this(image, settings, active, maxSide, background, null);
	}

	/** @param shapes shape and speed of each section; the missing ones move as cosine at the base speed */
	public AnimationRenderer(BufferedImage image, ImageSettings settings, Set<Animation> active, int maxSide, Color background,
			Map<Animation, AnimationStyle> shapes) {
		this.animations = active.isEmpty() ? EnumSet.noneOf(Animation.class) : EnumSet.copyOf(active);
		this.background = background;
		if (shapes != null) {
			styles.putAll(shapes);
		}
		period = AnimationStyle.period(animations, styles);
		base = settings.copy();
		int[] full = outputSize(image.getWidth(), image.getHeight(), base);
		double ratio = maxSide > 0 ? Math.min(1.0, maxSide / (double) Math.max(full[0], full[1])) : 1.0;
		if (ratio < 1) {
			// sizes in pixels follow the smaller picture
			base.blur = (int) Math.round(base.blur * ratio);
			base.borderWidth = (int) Math.round(base.borderWidth * ratio);
			base.width = Math.max(1, (int) Math.round(base.width * ratio));
			base.height = Math.max(1, (int) Math.round(base.height * ratio));
			source = ImageEdit.resize(image, Math.max(1, (int) Math.round(image.getWidth() * ratio)),
					Math.max(1, (int) Math.round(image.getHeight() * ratio)), ImageSettings.Resampling.AREA);
		} else {
			source = image;
		}
		BufferedImage peak = render(0.5, true);
		width = peak.getWidth();
		height = peak.getHeight();
	}

	public int getWidth() {
		return width;
	}

	public int getHeight() {
		return height;
	}

	/** Cycles of the base length in one loop: 1, or more when a section is slowed down */
	public int period() {
		return period;
	}

	/** Length of the whole loop */
	public long loopMillis() {
		return (long) CYCLE_MS * period;
	}

	private AnimationStyle style(Animation animation) {
		AnimationStyle style = styles.get(animation);
		return style == null ? AnimationStyle.defaultFor(animation) : style;
	}

	/** Strength (0..1) of a section at the position t of the loop; peak: the strongest, to measure the biggest frame */
	private double k(Animation animation, double t, boolean peak) {
		return peak ? 1 : style(animation).strength(t, period);
	}

	/** @param t position in the cycle, 0..1 */
	public BufferedImage frame(double t) {
		BufferedImage image = render(t - Math.floor(t), false);
		if (background == null && image.getWidth() == width && image.getHeight() == height) {
			return image;
		}
		BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		if (background != null) {
			g.setColor(background);
			g.fillRect(0, 0, width, height);
		}
		double fit = Math.min(1.0, Math.min(width / (double) image.getWidth(), height / (double) image.getHeight()));
		int w = (int) Math.round(image.getWidth() * fit);
		int h = (int) Math.round(image.getHeight() * fit);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(image, (width - w) / 2, (height - h) / 2, w, h, null);
		g.dispose();
		return out;
	}

	private BufferedImage render(double t, boolean peak) {
		ImageSettings s = base.copy();
		BufferedImage in = source;
		if (animations.contains(Animation.CROP)) {
			in = zoom(in, s, k(Animation.CROP, t, peak));
			s.resetCrop();
		}
		if (animations.contains(Animation.TRANSFORM)) {
			double k = k(Animation.TRANSFORM, t, peak);
			// the geometry is done here in smooth steps, in the same order as the pipeline
			if (s.hasCrop()) {
				in = ImageEdit.crop(in, s);
				s.resetCrop();
			}
			if (s.straighten != 0 && k > 0) {
				in = ImageEdit.straighten(in, s.straighten * k);
			}
			in = turn(in, s, k);
			s.straighten = 0;
			s.rotation = 0;
			s.flipH = false;
			s.flipV = false;
		}
		if (animations.contains(Animation.ADJUSTMENTS)) {
			double k = k(Animation.ADJUSTMENTS, t, peak);
			s.brightness = part(s.brightness, k);
			s.contrast = part(s.contrast, k);
			s.saturation = part(s.saturation, k);
			s.gamma = 1 + (s.gamma - 1) * k;
			s.temperature = part(s.temperature, k);
			s.hue = part(s.hue, k);
			s.exposure = part(s.exposure, k);
			s.shadows = part(s.shadows, k);
			s.highlights = part(s.highlights, k);
			s.vibrance = part(s.vibrance, k);
			s.tint = part(s.tint, k);
		}
		if (animations.contains(Animation.EFFECTS)) {
			double k = k(Animation.EFFECTS, t, peak);
			s.sharpness = part(s.sharpness, k);
			s.blur = part(s.blur, k);
			s.vignette = part(s.vignette, k);
			s.grain = part(s.grain, k);
		}
		if (animations.contains(Animation.FILTERS)) {
			double k = k(Animation.FILTERS, t, peak);
			s.filterStrength = part(s.filterStrength, k);
		}
		if (animations.contains(Animation.PSYCHEDELIA)) {
			// the phase turns all the way round, it does not go back
			s.psyPhase = (s.psyPhase + (peak ? 0 : (int) Math.round(360 * style(Animation.PSYCHEDELIA).turn(t, period)))) % 360;
		}
		if (animations.contains(Animation.DECORATE)) {
			double k = k(Animation.DECORATE, t, peak);
			s.borderWidth = part(s.borderWidth, k);
			s.corners = part(s.corners, k);
			s.watermarkOpacity = part(s.watermarkOpacity, k);
			if (s.watermarkOpacity < 1) {
				s.watermark = "";
			}
		}
		return ImageEdit.apply(in, s);
	}

	private static int part(int value, double k) {
		return (int) Math.round(value * k);
	}

	/** From the biggest area with the shape of the crop to the crop set */
	private static BufferedImage zoom(BufferedImage src, ImageSettings s, double k) {
		int w = src.getWidth();
		int h = src.getHeight();
		int[] target = ImageEdit.cropRect(w, h, s);
		double aspect = target[2] / (double) target[3];
		double startW = Math.min(w, h * aspect);
		double startH = startW / aspect;
		double rw = startW + (target[2] - startW) * k;
		double rh = startH + (target[3] - startH) * k;
		double rx = (w - startW) / 2 + (target[0] - (w - startW) / 2) * k;
		double ry = (h - startH) / 2 + (target[1] - (h - startH) / 2) * k;
		BufferedImage out = new BufferedImage(target[2], target[3], BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		AffineTransform at = AffineTransform.getScaleInstance(target[2] / rw, target[3] / rh);
		at.translate(-rx, -ry);
		g.drawImage(src, at, null);
		g.dispose();
		return out;
	}

	/** Quarter turns become a continuous rotation, mirrors a card turning over; the canvas has the final shape */
	private static BufferedImage turn(BufferedImage src, ImageSettings s, double k) {
		if (s.rotation == 0 && !s.flipH && !s.flipV) {
			return src;
		}
		if (k > 0.99999) {
			return ImageEdit.rotateFlip(src, s.rotation, s.flipH, s.flipV); // exactly the static picture
		}
		int w = src.getWidth();
		int h = src.getHeight();
		boolean quarter = s.rotation == 90 || s.rotation == 270;
		int cw = quarter ? h : w;
		int ch = quarter ? w : h;
		double angle = Math.toRadians((s.rotation > 180 ? s.rotation - 360 : s.rotation) * k);
		double boxW = w * Math.abs(Math.cos(angle)) + h * Math.abs(Math.sin(angle));
		double boxH = w * Math.abs(Math.sin(angle)) + h * Math.abs(Math.cos(angle));
		double fit = Math.min(1.0, Math.min(cw / boxW, ch / boxH));
		double fx = s.flipH ? Math.cos(Math.PI * k) : 1;
		double fy = s.flipV ? Math.cos(Math.PI * k) : 1;
		BufferedImage out = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_ARGB);
		if (Math.abs(fx) < 0.001 || Math.abs(fy) < 0.001) {
			return out; // seen edge on
		}
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		AffineTransform at = AffineTransform.getTranslateInstance(cw / 2.0, ch / 2.0);
		at.scale(fit, fit);
		at.rotate(angle);
		at.scale(fx, fy); // mirrored on the source axes, like the static result
		at.translate(-w / 2.0, -h / 2.0);
		g.drawImage(src, at, null);
		g.dispose();
		return out;
	}

	/** Size of the static result, without rendering it */
	private static int[] outputSize(int w, int h, ImageSettings s) {
		int[] crop = ImageEdit.cropRect(w, h, s);
		boolean quarter = s.rotation == 90 || s.rotation == 270;
		int[] size = { quarter ? crop[3] : crop[2], quarter ? crop[2] : crop[3] };
		if (s.resizeMode != ImageSettings.ResizeMode.NONE) {
			size = ImageEdit.targetSize(size[0], size[1], s);
		}
		return new int[] { size[0] + 2 * s.borderWidth, size[1] + 2 * s.borderWidth };
	}
}
