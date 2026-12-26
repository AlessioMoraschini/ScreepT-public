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
package various.common.light.utility.xml;

import static org.junit.Assert.assertFalse;

import java.io.File;
import java.nio.file.Files;

import org.junit.Test;

public class XmlWorkerTest {

	@Test
	public void aDocumentCannotReadOtherFiles() throws Exception {
		File secret = File.createTempFile("secret", ".txt");
		Files.write(secret.toPath(), "TOP-SECRET".getBytes("US-ASCII"));
		String xml = "<!DOCTYPE a [<!ENTITY x SYSTEM \"" + secret.toURI() + "\">]><a>&x;</a>";
		assertFalse(XmlWorker.loadXMLfromString(xml).getDocumentElement().getTextContent().contains("SECRET"));
		File file = File.createTempFile("theme", ".xml");
		Files.write(file.toPath(), xml.getBytes("US-ASCII"));
		assertFalse(XmlWorker.loadXMLfromFile(file.getPath()).getDocumentElement().getTextContent().contains("SECRET"));
	}
}
