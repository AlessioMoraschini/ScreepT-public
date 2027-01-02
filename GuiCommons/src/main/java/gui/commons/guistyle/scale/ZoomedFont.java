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
package gui.commons.guistyle.scale;

import java.awt.Font;

import com.formdev.flatlaf.util.UIScale;

/**
 * A font made from one of the look and feel, that FlatLaf has already zoomed: {@link UiScaleManager} must not count the zoom twice.
 * Who paints with it directly needs to know nothing.
 */
final class ZoomedFont extends Font {

	private static final long serialVersionUID = 1L;

	final float zoom;

	private ZoomedFont(Font font, float zoom) {
		super(font);
		this.zoom = zoom;
	}

	static Font of(Font font) {
		float zoom = UIScale.getZoomFactor();
		return font == null || zoom == 1f || font instanceof ZoomedFont ? font : new ZoomedFont(font, zoom);
	}

	@Override
	public Font deriveFont(float size) {
		return new ZoomedFont(super.deriveFont(size), zoom);
	}

	@Override
	public Font deriveFont(int style) {
		return new ZoomedFont(super.deriveFont(style), zoom);
	}

	@Override
	public Font deriveFont(int style, float size) {
		return new ZoomedFont(super.deriveFont(style, size), zoom);
	}
}
