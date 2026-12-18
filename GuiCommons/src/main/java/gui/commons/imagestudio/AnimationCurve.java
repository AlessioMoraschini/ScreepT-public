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

import various.common.light.i18n.I18n;

/**
 * How a section moves over one cycle: the position in the cycle (0..1) becomes the strength of the effect (0..1). Every
 * shape starts at 0 and, but the sawtooth, is back at 0 at the end, so the loop has no jump.
 */
public enum AnimationCurve {
	COSINE, SINE, LINEAR, STEPS, HYPERBOLA, ROOT, SQUARE, SAWTOOTH,
	/** Only for what turns round (psychedelia): the same speed all the time */
	CONSTANT;

	private double[] progress;

	/**
	 * For what turns round instead of coming back: the shape is the speed, and this is how far it has got (0..1) at the position p,
	 * so it is a full turn at the end whatever the shape.
	 */
	public double progress(double p) {
		if (this == CONSTANT || p <= 0) {
			return Math.max(0, p);
		}
		if (p >= 1) {
			return 1;
		}
		double[] table = progress;
		if (table == null) {
			int n = 256;
			table = new double[n + 1];
			for (int i = 1; i <= n; i++) {
				table[i] = table[i - 1] + (at((i - 1) / (double) n) + at(i / (double) n)) / 2;
			}
			double total = table[n];
			for (int i = 0; i <= n; i++) {
				table[i] = total > 0 ? table[i] / total : i / (double) n;
			}
			progress = table;
		}
		double x = p * 256;
		int i = (int) x;
		return table[i] + (table[Math.min(256, i + 1)] - table[i]) * (x - i);
	}

	/** @param p position in the cycle, 0..1 */
	public double at(double p) {
		double tri = 1 - Math.abs(2 * p - 1);
		switch (this) {
		case SINE:
			return Math.sin(Math.PI * p);
		case LINEAR:
			return tri;
		case STEPS:
			return Math.round(tri * 4) / 4.0;
		case HYPERBOLA:
			return 2 * tri / (1 + tri);
		case ROOT:
			return Math.sqrt(tri);
		case SQUARE:
			return tri * tri;
		case SAWTOOTH:
			return p;
		case CONSTANT:
			return 1;
		default:
			return (1 - Math.cos(2 * Math.PI * p)) / 2;
		}
	}

	@Override
	public String toString() {
		return I18n.t("anim.curve." + name().toLowerCase());
	}
}
