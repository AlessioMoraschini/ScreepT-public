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
package org.jmeld.util;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.jmeld.settings.EditorSettings;
import org.jmeld.settings.JMeldSettings;

import various.common.light.files.EncodingDetector;

/**
 * ScreepT: replaces the class of JMeld, that read every file with the default encoding: an ANSI file lost its accents,
 * also on disk after a save. The encoding is now detected as in the file editor, unless a specific one is chosen in the settings.
 */
public class CharsetDetector
{
  /** Bytes looked at: the beginning of a big file tells enough */
  private static final int SAMPLE = 512 * 1024;
  private static final CharsetDetector instance = new CharsetDetector();

  private final Map<String, Charset> charsetMap = Charset.availableCharsets();

  private CharsetDetector()
  {
  }

  public static CharsetDetector getInstance()
  {
    return instance;
  }

  public Charset getCharset(BufferedInputStream in)
  {
    EditorSettings settings = JMeldSettings.getInstance().getEditor();
    if (settings.getSpecificFileEncodingEnabled())
    {
      Charset chosen = charsetMap.get(settings.getSpecificFileEncodingName());
      if (chosen != null)
      {
        return chosen;
      }
    }
    return detect(in);
  }

  /** The stream is still to be read from its beginning afterwards */
  static Charset detect(BufferedInputStream in)
  {
    String fallback = Charset.defaultCharset().name();
    try
    {
      in.mark(SAMPLE + 1);
      byte[] bytes = new byte[SAMPLE];
      int total = 0;
      int read;
      while (total < SAMPLE && (read = in.read(bytes, total, SAMPLE - total)) > 0)
      {
        total += read;
      }
      in.reset();
      return Charset.forName(EncodingDetector.detect(bytes, total, fallback, total < SAMPLE));
    }
    catch (IOException e)
    {
      return Charset.defaultCharset();
    }
  }

  public Charset getDefaultCharset()
  {
    return Charset.defaultCharset();
  }

  public List<String> getCharsetNameList()
  {
    return new ArrayList<String>(charsetMap.keySet());
  }
}
