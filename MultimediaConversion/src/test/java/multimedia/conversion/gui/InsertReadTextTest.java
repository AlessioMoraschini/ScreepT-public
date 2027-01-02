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

import javax.swing.JTextArea;

import org.junit.Test;

public class InsertReadTextTest {

	/** Only a part of the text read is selected: pressing the button twice changed the text of the user after it */
	@Test
	public void insertedTwiceTheRestOfTheDocumentStays() {
		JTextArea read = new JTextArea("one two three four five");
		JTextArea document = new JTextArea("before after, a long text of the user");
		document.setCaretPosition("before ".length());
		read.select(4, 7);
		ImageSelector2TextFrame.insert(read, document);
		assertEquals("before twoafter, a long text of the user", document.getText());
		assertEquals("two", document.getSelectedText());
		ImageSelector2TextFrame.insert(read, document);
		assertEquals("before twoafter, a long text of the user", document.getText());
		read.select(0, 0);
		ImageSelector2TextFrame.insert(read, document);
		assertEquals("before one two three four fiveafter, a long text of the user", document.getText());
	}
}
