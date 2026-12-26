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
package gui.commons.guistyle.laf;

/**
 * Prepares in background what the first dark window needs (native access for the title bar), while the start goes on.
 * Not in {@link ScreepTDarkLaf}: calling it must not load the look and feel on the calling thread.
 */
public final class LafWarmUp {

	private LafWarmUp() {
	}

	/** Call it as early as possible; a problem here only means that the first window waits for it, as without it */
	public static void start() {
		Thread warmUp = new Thread(() -> {
			try {
				DarkTitleBar.loadNativeAccess();
			} catch (Throwable e) {
				// done by the first window
			}
		}, "laf-warm-up");
		warmUp.setDaemon(true);
		warmUp.start();
	}
}
