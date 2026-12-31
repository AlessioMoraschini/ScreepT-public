/*
   JMeld is a visual diff and merge tool.
   Copyright (C) 2007  Kees Kuip
   This library is free software; you can redistribute it and/or
   modify it under the terms of the GNU Lesser General Public
   License as published by the Free Software Foundation; either
   version 2.1 of the License, or (at your option) any later version.
   This library is distributed in the hope that it will be useful,
   but WITHOUT ANY WARRANTY; without even the implied warranty of
   MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
   Lesser General Public License for more details.
   You should have received a copy of the GNU Lesser General Public
   License along with this library; if not, write to the Free Software
   Foundation, Inc., 51 Franklin Street, Fifth Floor,
   Boston, MA  02110-1301  USA
 */
package org.jmeld.ui.text;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import java.io.File;
import java.nio.file.Files;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Comparing and saving must not change the encoding and the line ends of the files */
public class FileDocumentTest
{
  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  private byte[] savedAfterAdding(String added, byte[] content) throws Exception
  {
    File file = tmp.newFile();
    Files.write(file.toPath(), content);
    FileDocument document = new FileDocument(file);
    document.read();
    document.getDocument().insertString(document.getDocument().getLength(), added, null);
    document.write();
    return Files.readAllBytes(file.toPath());
  }

  @Test
  public void theEncodingAndTheLineEndsAreKept() throws Exception
  {
    for (String encoding : new String[] { "UTF-8", "windows-1252" })
    {
      for (String eol : new String[] { "\n", "\r\n" })
      {
        String text = "Citt\u00E0 perch\u00E9 \u20AC" + eol + "due" + eol;
        assertArrayEquals(encoding, (text + "x").getBytes(encoding), savedAfterAdding("x", text.getBytes(encoding)));
      }
    }
    String wide = "\uFEFF\u65E5\u672C\r\ndue\r\n";
    assertArrayEquals((wide + "x").getBytes("UTF-16LE"), savedAfterAdding("x", wide.getBytes("UTF-16LE")));
  }

  @Test
  public void aCharacterTheEncodingDoesNotHaveIsNotLost() throws Exception
  {
    assertEquals("citt\u00E0 \u65E5\u672C", new String(savedAfterAdding(" \u65E5\u672C", "citt\u00E0".getBytes("windows-1252")), "UTF-8"));
  }
}
