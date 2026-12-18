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

import java.util.Map;
import java.util.Set;

/**
 * Shape and speed of the movement of one section. The speed is a whole number of cycles in one loop, or a fraction that
 * stretches the loop (1/2, 1/4), so the loop always closes on itself.
 */
public final class AnimationStyle {

	/** Speeds offered: cycles per 4 seconds */
	public static final double[] SPEEDS = { 0.25, 0.5, 1, 2, 3, 4 };

	public static final AnimationStyle DEFAULT = new AnimationStyle(AnimationCurve.COSINE, 1);

	public final AnimationCurve curve;
	public final double speed;

	public AnimationStyle(AnimationCurve curve, double speed) {
		this.curve = curve;
		this.speed = speed;
	}

	/** Position in this section's own cycle for the position t (0..1) of a loop that lasts period cycles */
	public double phase(double t, int period) {
		double p = t * period * speed;
		return p - Math.floor(p + 1e-9);
	}

	/** The style of a section that was never set: psychedelia turns at a constant speed, the others go out and back as a cosine */
	public static AnimationStyle defaultFor(Animation animation) {
		return animation == Animation.PSYCHEDELIA ? new AnimationStyle(AnimationCurve.CONSTANT, 1) : DEFAULT;
	}

	/** How far a turning section has got (0..1) at the position t of the loop */
	public double turn(double t, int period) {
		return curve.progress(phase(t, period));
	}

	/** Strength of the effect at the position t of the loop */
	public double strength(double t, int period) {
		return curve.at(phase(t, period));
	}

	/** Label of a speed: 1/4, 1/2, 1x, 2x... */
	public static String speedLabel(double speed) {
		return speed < 1 ? "\u00d7 1/" + Math.round(1 / speed) : "\u00d7 " + Math.round(speed);
	}

	/** Cycles in the loop: the slowest section sets it, the others fit in whole times */
	public static int period(Set<Animation> active, Map<Animation, AnimationStyle> styles) {
		int period = 1;
		for (Animation animation : active) {
			AnimationStyle style = styles == null ? null : styles.get(animation);
			if (style != null && style.speed < 1) {
				period = Math.max(period, (int) Math.round(1 / style.speed));
			}
		}
		return period;
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof AnimationStyle && ((AnimationStyle) o).curve == curve && ((AnimationStyle) o).speed == speed;
	}

	@Override
	public int hashCode() {
		return curve.hashCode() * 31 + Double.valueOf(speed).hashCode();
	}

	@Override
	public String toString() {
		return curve + "@" + speed;
	}
}
