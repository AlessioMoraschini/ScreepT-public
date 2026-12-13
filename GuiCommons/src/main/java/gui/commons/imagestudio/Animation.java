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

/** The settings sections that can move. Each one goes from the untouched picture to the values set, and back */
public enum Animation {
	CROP("Crop", StudioMode.CLASSIC), ADJUSTMENTS("Adjustments", StudioMode.CLASSIC), EFFECTS("Effects", StudioMode.CLASSIC),
	FILTERS("Filters", StudioMode.CLASSIC), PSYCHEDELIA("Psychedelia", StudioMode.CLASSIC), TRANSFORM("Rotate & flip", StudioMode.CLASSIC),
	DECORATE("Border & text", StudioMode.NERD);

	/** Title of the section */
	public final String title;
	final StudioMode minimumMode;

	Animation(String title, StudioMode minimumMode) {
		this.title = title;
		this.minimumMode = minimumMode;
	}

	/** True if the section holds something that an animation would show */
	public boolean isConfigured(ImageSettings s) {
		switch (this) {
		case CROP:
			return s.hasCrop();
		case ADJUSTMENTS:
			return s.hasColorChanges();
		case EFFECTS:
			return s.hasEffects();
		case FILTERS:
			return !s.filters.isEmpty() && s.filterStrength > 0;
		case PSYCHEDELIA:
			return s.hasPsychedelia();
		case TRANSFORM:
			return s.straighten != 0 || s.rotation != 0 || s.flipH || s.flipV;
		default:
			return s.hasDecoration();
		}
	}
}
