/*
 * =============================================================================
 *
 *   Copyright (c) 2019, AM-Design-Development (Alessio Moraschini)
 *
 * =============================================================================
 */
package gui.commons.imagestudio;

import java.awt.image.BufferedImage;
import java.util.stream.IntStream;

/**
 * Psychedelic warps. Every output pixel looks up where it comes from: lens curvature, twist, the shape of the mode, waves,
 * then color. Coordinates are relative to the picture, so a small preview looks exactly like the full size result.
 */
final class PsychedelicEffects {

	private static final double TAU = Math.PI * 2;

	private PsychedelicEffects() {
	}

	static BufferedImage apply(BufferedImage source, ImageSettings s) {
		final int w = source.getWidth();
		final int h = source.getHeight();
		BufferedImage argb = source;
		if (source.getType() != BufferedImage.TYPE_INT_ARGB) {
			argb = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D g = argb.createGraphics();
			g.drawImage(source, 0, 0, null);
			g.dispose();
		}
		final int[] in = (int[]) argb.getRaster().getDataElements(0, 0, w, h, new int[w * h]);
		final int[] out = new int[in.length];
		IntStream.range(0, h).parallel().forEach(y -> {
			Warp warp = new Warp(in, w, h, s);
			for (int x = 0; x < w; x++) {
				out[y * w + x] = warp.pixel(x, y);
			}
		});
		BufferedImage result = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		result.getRaster().setDataElements(0, 0, w, h, out);
		return result;
	}

	/** The work of one row (not shared between threads) */
	private static final class Warp {
		private final int[] in;
		private final int w;
		private final int h;
		private final ImageSettings s;
		private final double cx;
		private final double cy;
		private final double unit;
		private final double phase;
		private double u;
		private double v;
		/** Shading of the shape (1 = none) */
		private double light;

		Warp(int[] in, int w, int h, ImageSettings s) {
			this.in = in;
			this.w = w;
			this.h = h;
			this.s = s;
			cx = (w - 1) / 2.0 + s.psyX / 100.0 * w;
			cy = (h - 1) / 2.0 + s.psyY / 100.0 * h;
			unit = Math.max(1.0, Math.min(w, h) / 2.0);
			phase = Math.toRadians(s.psyPhase);
		}

		int pixel(int x, int y) {
			u = (x - cx) / unit;
			v = (y - cy) / unit;
			double radius = Math.sqrt(u * u + v * v);
			double angle = Math.atan2(v, u);

			double r = radius * Math.max(0.05, 1 + s.psyCurve / 100.0 * 0.8 * radius * radius);
			double a = angle + s.psyTwist / 100.0 * 4 * r;
			light = 1;
			shape(r, a);
			if (s.psyWave != 0) {
				double amplitude = s.psyWave / 100.0 * 0.15;
				double du = amplitude * Math.sin(s.psyFrequency * v * Math.PI + phase);
				v += amplitude * Math.sin(s.psyFrequency * u * Math.PI + phase);
				u += du;
			}
			// distortion: every deviation from the plain picture shrinks to this share of its full size
			double distortion = s.psyDistortion / 100.0;
			if (distortion < 1) {
				double plainU = (x - cx) / unit;
				double plainV = (y - cy) / unit;
				u = plainU + (u - plainU) * distortion;
				v = plainV + (v - plainV) * distortion;
			}
			double zoom = 100.0 / Math.max(1, 100 + (s.psyZoom - 100) * distortion);
			double sx = cx + u * zoom * unit;
			double sy = cy + v * zoom * unit;

			int color = sample(sx, sy);
			if (s.psySplit != 0) {
				double shift = s.psySplit / 1000.0 * distortion;
				int red = sample(cx + (sx - cx) * (1 + shift), cy + (sy - cy) * (1 + shift));
				int blue = sample(cx + (sx - cx) * (1 - shift), cy + (sy - cy) * (1 - shift));
				color = (color & 0xFF00FF00) | (red & 0x00FF0000) | (blue & 0x000000FF);
			}
			if (light != 1) {
				color = shade(color, light);
			}
			if (s.psyColor != 0) {
				color = rotateHue(color, s.psyColor / 100.0 * (radius * TAU + angle) + phase);
			}
			return s.psyAmount >= 100 ? color : mix(in[y * w + x], color, s.psyAmount / 100.0);
		}

		/** Sets u, v: the point of the picture that ends up at this polar position */
		private void shape(double r, double a) {
			switch (s.psyMode) {
			case KALEIDOSCOPE:
				polar(r, fold(a + phase, s.psySegments) + phase * 0.5);
				break;
			case MANDALA: {
				// rings that repeat toward the centre, each one mirrored: an endless spiral
				double ring = mirror(Math.log(r + 1e-4) * s.psyFrequency / 8.0 - s.psyPhase / 180.0, 1);
				polar(0.15 * Math.exp(ring * 2), fold(a, s.psySegments) + phase);
				break;
			}
			case TUNNEL: {
				double around = mirror(a / TAU * s.psySegments + phase / TAU, 1);
				double depth = mirror(0.35 / (r + 0.05) + s.psyPhase / 180.0, 1);
				u = (around * w - cx) / unit;
				v = (depth * h - cy) / unit;
				break;
			}
			case VORTEX:
				polar(r, a + 1.5 / (r + 0.25) + phase);
				break;
			case LIQUID: {
				double bu = r * Math.cos(a);
				double bv = r * Math.sin(a);
				u = bu + 0.12 * Math.sin(bv * s.psyFrequency + phase) + 0.05 * Math.sin((bu + bv) * s.psyFrequency * 1.7 - phase * 2);
				v = bv + 0.12 * Math.sin(bu * s.psyFrequency * 0.8 + phase) + 0.05 * Math.cos((bu - bv) * s.psyFrequency * 1.3 + phase);
				break;
			}
			case BUBBLES: {
				// a grid of glass marbles, each one a small lens
				double size = 2.0 / s.psySegments;
				double bu = r * Math.cos(a) + s.psyPhase / 360.0 * size;
				double bv = r * Math.sin(a);
				double lu = bu / size - Math.floor(bu / size) - 0.5;
				double lv = bv / size - Math.floor(bv / size) - 0.5;
				double d = Math.min(1.0, (lu * lu + lv * lv) * 4);
				u = bu - lu * size * (1 - d) * 1.6;
				v = bv - lv * size * (1 - d) * 1.6;
				// darker toward the rim, a glint on the upper left
				double glint = Math.max(0, 1 - ((lu + 0.17) * (lu + 0.17) + (lv + 0.17) * (lv + 0.17)) * 60);
				light = d < 1 ? 1.12 - 0.6 * d * d * d + glint * 0.9 : 0.4;
				break;
			}
			case FRACTAL: {
				// fold, turn, scale: a kaleidoscope inside a kaleidoscope
				double fu = r * Math.cos(a);
				double fv = r * Math.sin(a);
				double cos = Math.cos(phase * 0.5 + Math.PI / s.psySegments);
				double sin = Math.sin(phase * 0.5 + Math.PI / s.psySegments);
				for (int i = 0; i < 4; i++) {
					fu = Math.abs(fu) - 0.45;
					fv = Math.abs(fv) - 0.45;
					double turned = fu * cos - fv * sin;
					fv = fu * sin + fv * cos;
					fu = turned;
					fu *= 1.35;
					fv *= 1.35;
				}
				u = fu * 0.6;
				v = fv * 0.6;
				break;
			}
			default:
				polar(r, a);
				break;
			}
		}

		private void polar(double r, double a) {
			u = r * Math.cos(a);
			v = r * Math.sin(a);
		}

		/** Bilinear, the picture mirrored beyond its edges */
		private int sample(double x, double y) {
			x = mirror(x, w - 1);
			y = mirror(y, h - 1);
			int x0 = (int) x;
			int y0 = (int) y;
			int x1 = Math.min(w - 1, x0 + 1);
			int y1 = Math.min(h - 1, y0 + 1);
			int fx = (int) ((x - x0) * 256);
			int fy = (int) ((y - y0) * 256);
			if (fx == 0 && fy == 0) {
				return in[y0 * w + x0];
			}
			int p00 = in[y0 * w + x0];
			int p10 = in[y0 * w + x1];
			int p01 = in[y1 * w + x0];
			int p11 = in[y1 * w + x1];
			int result = 0;
			for (int shift = 0; shift < 32; shift += 8) {
				int top = ((p00 >>> shift) & 0xff) * (256 - fx) + ((p10 >>> shift) & 0xff) * fx;
				int bottom = ((p01 >>> shift) & 0xff) * (256 - fx) + ((p11 >>> shift) & 0xff) * fx;
				result |= ((top * (256 - fy) + bottom * fy) >>> 16) << shift;
			}
			return result;
		}
	}

	/** 0..size and back, forever */
	private static double mirror(double value, double size) {
		if (size <= 0) {
			return 0;
		}
		double m = value % (2 * size);
		if (m < 0) {
			m += 2 * size;
		}
		return m > size ? 2 * size - m : m;
	}

	/** The angle folded into one of the mirrored slices */
	private static double fold(double angle, int segments) {
		return mirror(angle, Math.PI / Math.max(1, segments));
	}

	private static int mix(int from, int to, double amount) {
		int result = 0;
		for (int shift = 0; shift < 32; shift += 8) {
			int a = (from >>> shift) & 0xff;
			int b = (to >>> shift) & 0xff;
			result |= ((int) Math.round(a + (b - a) * amount)) << shift;
		}
		return result;
	}

	private static int shade(int argb, double light) {
		return (argb & 0xFF000000) | (clamp(((argb >> 16) & 0xff) * light) << 16) | (clamp(((argb >> 8) & 0xff) * light) << 8)
				| clamp((argb & 0xff) * light);
	}

	/** Rotation around the grey axis of the RGB cube */
	private static int rotateHue(int argb, double angle) {
		double cos = Math.cos(angle);
		double sin = Math.sin(angle) * 0.57735;
		double keep = (1 - cos) / 3;
		int r = (argb >> 16) & 0xff;
		int g = (argb >> 8) & 0xff;
		int b = argb & 0xff;
		int nr = clamp(r * (cos + keep) + g * (keep - sin) + b * (keep + sin));
		int ng = clamp(r * (keep + sin) + g * (cos + keep) + b * (keep - sin));
		int nb = clamp(r * (keep - sin) + g * (keep + sin) + b * (cos + keep));
		return (argb & 0xFF000000) | (nr << 16) | (ng << 8) | nb;
	}

	private static int clamp(double value) {
		return value < 0 ? 0 : value > 255 ? 255 : (int) Math.round(value);
	}
}
