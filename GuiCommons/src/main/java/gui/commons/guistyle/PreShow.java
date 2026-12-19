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
package gui.commons.guistyle;

import java.awt.AWTEvent;
import java.awt.Window;
import java.awt.event.HierarchyEvent;

/**
 * Tells when a window is about to be shown for the first time. {@code WINDOW_OPENED} comes after the window is already on
 * screen, so a style applied then is seen being applied (first the raw colors and sizes, then the themed ones). A window
 * becomes displayable (its native peer is created) inside {@code setVisible}/{@code pack}, before anything is painted:
 * styling it there makes it appear complete. The same work can safely run again on {@code WINDOW_OPENED} for what was added
 * in between.
 */
public final class PreShow {

	/** Mask to add to the listener */
	public static final long MASK = AWTEvent.HIERARCHY_EVENT_MASK;

	private PreShow() {
	}

	/** The window that has just become displayable, or null if the event is something else */
	public static Window windowOf(AWTEvent event) {
		if (event.getID() == HierarchyEvent.HIERARCHY_CHANGED && event instanceof HierarchyEvent) {
			HierarchyEvent hierarchy = (HierarchyEvent) event;
			if ((hierarchy.getChangeFlags() & HierarchyEvent.DISPLAYABILITY_CHANGED) != 0
					&& hierarchy.getChanged() instanceof Window && hierarchy.getChanged().isDisplayable()) {
				return (Window) hierarchy.getChanged();
			}
		}
		return null;
	}
}
