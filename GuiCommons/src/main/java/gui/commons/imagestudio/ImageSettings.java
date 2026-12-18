/**
 *
 * =========================================================================================
 *  Copyright (C) 2019-2020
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
import java.util.ArrayList;
import java.util.List;

/**
 * Everything the Image Studio can do to an image, as plain data: the side panel edits it, the live preview and the
 * batch run apply it with {@link ImageEdit#apply}. Defaults mean "leave the image as it is".
 */
public class ImageSettings {

	public enum ResizeMode {
		NONE("Keep size"), PERCENT("Percentage"), FIT_BOX("Fit in a box"), WIDTH("Width, keep ratio"), HEIGHT("Height, keep ratio"), EXACT("Exact size (stretch)");

		private final String label;

		ResizeMode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	public enum Resampling {
		AREA("Best for reducing (area)"), BICUBIC("Smooth (bicubic)"), BILINEAR("Fast (bilinear)"), NEAREST("Pixels (nearest)");

		private final String label;

		Resampling(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	/** Shape of the crop: the biggest centered area with this ratio inside the margins */
	public enum CropRatio {
		FREE("Free", 0, 0), SQUARE("1:1 square", 1, 1), R43("4:3", 4, 3), R32("3:2", 3, 2), R169("16:9", 16, 9),
		R54("5:4", 5, 4), R45("4:5 portrait", 4, 5), R916("9:16 story", 9, 16), R21("2:1 banner", 2, 1);

		private final String label;
		public final int w;
		public final int h;

		CropRatio(String label, int w, int h) {
			this.label = label;
			this.w = w;
			this.h = h;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	/** Shape of the psychedelic warp */
	public enum PsyMode {
		NONE("Off"), KALEIDOSCOPE("Kaleidoscope"), MANDALA("Endless mandala"), TUNNEL("Tunnel"), VORTEX("Vortex"), LIQUID("Liquid"),
		BUBBLES("Glass bubbles"), FRACTAL("Fractal folds");

		private final String label;

		PsyMode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	public enum TextPosition {
		BOTTOM_RIGHT("Bottom right"), BOTTOM_LEFT("Bottom left"), TOP_RIGHT("Top right"), TOP_LEFT("Top left"), CENTER("Center"),
		BOTTOM_CENTER("Bottom center"), TOP_CENTER("Top center");

		private final String label;

		TextPosition(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	// color
	public int brightness;
	public int contrast;
	public int saturation;
	/** 1.0 = unchanged */
	public double gamma = 1.0;
	/** negative: cooler, positive: warmer */
	public int temperature;
	/** degrees, -180..180 */
	public int hue;
	/** -100..100: about 2 stops each way */
	public int exposure;
	/** -100..100: lifts (+) or deepens (-) the dark tones */
	public int shadows;
	/** -100..100: brightens (+) or recovers (-) the light tones */
	public int highlights;
	/** -100..100: saturation that protects the colors already strong */
	public int vibrance;
	/** negative: green, positive: magenta */
	public int tint;

	// detail and effects, applied after the color adjustments
	/** 0..100 */
	public int sharpness;
	/** 0..20 pixels of radius */
	public int blur;
	/** 0..100 */
	public int vignette;
	/** 0..100 */
	public int grain;

	// psychedelia, after the filters
	public PsyMode psyMode = PsyMode.NONE;
	/** 0..100: opacity, how much of the result shows over the picture */
	public int psyAmount = 100;
	/** 0..100: how much of every distortion (shape, curvature, twist, waves, zoom, RGB split) is left, from its maximum */
	public int psyDistortion = 100;
	/** 2..24 mirrored slices, repetitions or bubbles */
	public int psySegments = 6;
	/** -100..100: spiral, growing with the distance from the centre */
	public int psyTwist;
	/** -100..100: lens curvature */
	public int psyCurve;
	/** 0..100: height of the waves */
	public int psyWave;
	/** 1..40 */
	public int psyFrequency = 8;
	/** 25..400 percent */
	public int psyZoom = 100;
	/** 0..359 degrees: turns the effect, the slider the animation moves */
	public int psyPhase;
	/** 0..100: rainbow rotation of the colors, by angle and distance */
	public int psyColor;
	/** 0..40: red and blue pulled apart */
	public int psySplit;
	/** -50..50 percent of the side: the centre of the effect */
	public int psyX;
	public int psyY;

	// filters, applied in order after the color adjustments
	public final List<ImageEdit.Filter> filters = new ArrayList<ImageEdit.Filter>();
	/** 0..100: how much of the filters shows (the rest is the image before them) */
	public int filterStrength = 100;

	// geometry
	public CropRatio cropRatio = CropRatio.FREE;
	/** margins cut away, percent of the side, 0..45 */
	public int cropLeft;
	public int cropTop;
	public int cropRight;
	public int cropBottom;
	/** -45..45 degrees: levels the horizon, the image is enlarged just enough to leave no empty corner */
	public int straighten;
	/** 0, 90, 180, 270 clockwise */
	public int rotation;
	public boolean flipH;
	public boolean flipV;
	public ResizeMode resizeMode = ResizeMode.NONE;
	public int percent = 100;
	public int width = 1920;
	public int height = 1080;
	public Resampling resampling = Resampling.AREA;

	// decoration, the last step
	/** frame around the image, in pixels */
	public int borderWidth;
	public Color borderColor = Color.WHITE;
	/** 0..50: rounded corners, percent of the shorter side */
	public int corners;
	public String watermark = "";
	public TextPosition watermarkPosition = TextPosition.BOTTOM_RIGHT;
	/** text height, percent of the image height */
	public int watermarkSize = 5;
	/** 5..100 */
	public int watermarkOpacity = 70;
	public Color watermarkColor = Color.WHITE;

	// output
	public String format = "png";
	/** JPEG quality 1..100 */
	public int quality = 90;
	public boolean progressive;
	/** Used instead of transparency for formats without alpha (JPEG, BMP) */
	public Color background = Color.WHITE;

	public boolean hasColorChanges() {
		return brightness != 0 || contrast != 0 || saturation != 0 || temperature != 0 || hue != 0 || Math.abs(gamma - 1.0) > 0.001
				|| exposure != 0 || shadows != 0 || highlights != 0 || vibrance != 0 || tint != 0;
	}

	public boolean hasEffects() {
		return sharpness != 0 || blur != 0 || vignette != 0 || grain != 0;
	}

	public boolean hasPsychedelia() {
		return psyAmount > 0 && (psyMode != PsyMode.NONE || psyTwist != 0 || psyCurve != 0 || psyWave != 0 || psyColor != 0 || psySplit != 0
				|| psyZoom != 100);
	}

	public boolean hasCrop() {
		return cropRatio != CropRatio.FREE || cropLeft != 0 || cropTop != 0 || cropRight != 0 || cropBottom != 0;
	}

	public boolean hasWatermark() {
		return watermark != null && !watermark.trim().isEmpty();
	}

	public boolean hasDecoration() {
		return borderWidth > 0 || corners > 0 || hasWatermark();
	}

	public boolean isIdentity() {
		return !hasColorChanges() && !hasEffects() && !hasPsychedelia() && !hasCrop() && !hasDecoration() && filters.isEmpty() && straighten == 0
				&& rotation == 0 && !flipH && !flipV && resizeMode == ResizeMode.NONE;
	}

	/** Resets the editing part, keeps the output choices */
	public void resetEdits() {
		resetColor();
		resetEffects();
		resetPsychedelia();
		filters.clear();
		filterStrength = 100;
		resetCrop();
		straighten = 0;
		rotation = 0;
		flipH = false;
		flipV = false;
		resizeMode = ResizeMode.NONE;
		borderWidth = 0;
		corners = 0;
		watermark = "";
	}

	public void resetColor() {
		brightness = 0;
		contrast = 0;
		saturation = 0;
		gamma = 1.0;
		temperature = 0;
		hue = 0;
		exposure = 0;
		shadows = 0;
		highlights = 0;
		vibrance = 0;
		tint = 0;
	}

	public void resetEffects() {
		sharpness = 0;
		blur = 0;
		vignette = 0;
		grain = 0;
	}

	public void resetPsychedelia() {
		ImageSettings none = new ImageSettings();
		psyMode = none.psyMode;
		psyAmount = none.psyAmount;
		psyDistortion = none.psyDistortion;
		psySegments = none.psySegments;
		psyTwist = none.psyTwist;
		psyCurve = none.psyCurve;
		psyWave = none.psyWave;
		psyFrequency = none.psyFrequency;
		psyZoom = none.psyZoom;
		psyPhase = none.psyPhase;
		psyColor = none.psyColor;
		psySplit = none.psySplit;
		psyX = none.psyX;
		psyY = none.psyY;
	}

	public void resetCrop() {
		cropRatio = CropRatio.FREE;
		cropLeft = 0;
		cropTop = 0;
		cropRight = 0;
		cropBottom = 0;
	}

	public ImageSettings copy() {
		ImageSettings c = new ImageSettings();
		c.set(this);
		return c;
	}

	/** The edits alone, without the output choices: what the history compares */
	ImageSettings edits() {
		ImageSettings c = copy();
		ImageSettings none = new ImageSettings();
		c.format = none.format;
		c.quality = none.quality;
		c.progressive = none.progressive;
		c.background = none.background;
		return c;
	}

	/** Takes every value of another instance (the object is shared with the controls, it cannot be replaced) */
	public void set(ImageSettings other) {
		ImageSettings c = this;
		if (other == this) {
			return;
		}
		c.brightness = other.brightness;
		c.contrast = other.contrast;
		c.saturation = other.saturation;
		c.gamma = other.gamma;
		c.temperature = other.temperature;
		c.hue = other.hue;
		c.exposure = other.exposure;
		c.shadows = other.shadows;
		c.highlights = other.highlights;
		c.vibrance = other.vibrance;
		c.tint = other.tint;
		c.sharpness = other.sharpness;
		c.blur = other.blur;
		c.vignette = other.vignette;
		c.grain = other.grain;
		c.psyMode = other.psyMode;
		c.psyAmount = other.psyAmount;
		c.psyDistortion = other.psyDistortion;
		c.psySegments = other.psySegments;
		c.psyTwist = other.psyTwist;
		c.psyCurve = other.psyCurve;
		c.psyWave = other.psyWave;
		c.psyFrequency = other.psyFrequency;
		c.psyZoom = other.psyZoom;
		c.psyPhase = other.psyPhase;
		c.psyColor = other.psyColor;
		c.psySplit = other.psySplit;
		c.psyX = other.psyX;
		c.psyY = other.psyY;
		c.filters.clear();
		c.filters.addAll(other.filters);
		c.filterStrength = other.filterStrength;
		c.cropRatio = other.cropRatio;
		c.cropLeft = other.cropLeft;
		c.cropTop = other.cropTop;
		c.cropRight = other.cropRight;
		c.cropBottom = other.cropBottom;
		c.straighten = other.straighten;
		c.rotation = other.rotation;
		c.flipH = other.flipH;
		c.flipV = other.flipV;
		c.resizeMode = other.resizeMode;
		c.percent = other.percent;
		c.width = other.width;
		c.height = other.height;
		c.resampling = other.resampling;
		c.borderWidth = other.borderWidth;
		c.borderColor = other.borderColor;
		c.corners = other.corners;
		c.watermark = other.watermark;
		c.watermarkPosition = other.watermarkPosition;
		c.watermarkSize = other.watermarkSize;
		c.watermarkOpacity = other.watermarkOpacity;
		c.watermarkColor = other.watermarkColor;
		c.format = other.format;
		c.quality = other.quality;
		c.progressive = other.progressive;
		c.background = other.background;
	}
}
