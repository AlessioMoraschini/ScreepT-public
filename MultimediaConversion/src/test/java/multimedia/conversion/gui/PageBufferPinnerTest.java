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
package multimedia.conversion.gui;

import static org.junit.Assert.assertEquals;

import java.awt.Component;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.Map;

import javax.swing.JPanel;

import org.junit.Test;

public class PageBufferPinnerTest {

	/** Closing the document detaches its pages before the viewer is disposed: one of them held the closed window and its images */
	@Test
	@SuppressWarnings("unchecked")
	public void aClosedViewerLeavesNoPageInMemory() throws Exception {
		Field field = PageBufferPinner.class.getDeclaredField("pinned");
		field.setAccessible(true);
		Map<Component, BufferedImage> pinned = (Map<Component, BufferedImage>) field.get(null);
		Component ofAnotherViewer = new JPanel() {
			@Override
			public boolean isDisplayable() {
				return true;
			}
		};
		pinned.clear();
		try {
			pinned.put(new JPanel(), new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB));
			pinned.put(ofAnotherViewer, new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB));
			new PageBufferPinner(new JPanel()).stop();
			assertEquals(Collections.singleton(ofAnotherViewer), pinned.keySet());
		} finally {
			pinned.clear();
		}
	}
}
