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

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.RandomAccessFile;
import java.io.Reader;
import java.io.SyncFailedException;
import java.io.Writer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFileAttributeView;

import javax.swing.text.BadLocationException;

import org.jmeld.JMeldException;
import org.jmeld.util.CharsetDetector;

/**
 * ScreepT: replaces the class of JMeld, that wrote a "?" for every character the encoding of the file does not have
 * (a Japanese word merged into an ANSI file): such a file is now saved as UTF-8. It also emptied the file before writing it:
 * on a full disk the text was lost. SafeOutput is here, and not in FileWorker, because the plugin also runs in older ScreepT.
 */
public class FileDocument extends AbstractBufferDocument
{
  private final File file;
  private Charset charset = StandardCharsets.UTF_8;

  public FileDocument(File file)
  {
    this.file = file;
    String name;
    try
    {
      name = file.getCanonicalPath();
    }
    catch (IOException e)
    {
      name = file.getName();
    }
    setName(name);
    setShortName(file.getName());
  }

  @Override
  public int getBufferSize()
  {
    return (int) file.length();
  }

  @Override
  public Reader getReader() throws JMeldException
  {
    if (!file.isFile() || !file.canRead())
    {
      throw new JMeldException("Could not open file: " + file.getAbsolutePath());
    }
    try
    {
      BufferedInputStream in = new BufferedInputStream(new FileInputStream(file));
      charset = CharsetDetector.getInstance().getCharset(in);
      return new BufferedReader(new InputStreamReader(in, charset));
    }
    catch (IOException e)
    {
      throw new JMeldException("Could not create FileReader for : " + file.getName(), e);
    }
  }

  @Override
  protected Writer getWriter() throws JMeldException
  {
    try
    {
      if (!charset.canEncode() || !charset.newEncoder().canEncode(getDocument().getText(0, getDocument().getLength())))
      {
        charset = StandardCharsets.UTF_8;
      }
      return new BufferedWriter(new OutputStreamWriter(new SafeOutput(file), charset));
    }
    catch (IOException | BadLocationException e)
    {
      throw new JMeldException("Cannot create FileWriter for file:" + file.getName(), e);
    }
  }

  /** Keeps the text until it is closed, then writes it beside the file and puts it in its place */
  private static final class SafeOutput extends ByteArrayOutputStream
  {
    private final File target;
    private boolean closed;

    SafeOutput(File file) throws IOException
    {
      target = Files.isSymbolicLink(file.toPath()) ? file.getCanonicalFile() : file.getAbsoluteFile();
      if (target.isDirectory() || (target.exists() && !target.canWrite()))
      {
        throw new IOException("Cannot be written: " + target);
      }
    }

    @Override
    public void close() throws IOException
    {
      if (closed)
      {
        return;
      }
      closed = true;
      File copy;
      try
      {
        copy = File.createTempFile("save", ".tmp", target.getParentFile());
      }
      catch (IOException e) // no new files in this folder
      {
        writeInPlace(e);
        return;
      }
      try
      {
        try (FileOutputStream out = new FileOutputStream(copy))
        {
          writeTo(out);
          try
          {
            out.getFD().sync(); // on the disk before the old one goes: a power cut must not leave an empty file
          }
          catch (SyncFailedException e)
          {
            // some network disks cannot
          }
        }
        keepPermissions(copy);
        try
        {
          Files.move(copy.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE);
        }
        catch (IOException e) // another program is reading it
        {
          copy.delete(); // room for the text
          writeInPlace(e);
        }
      }
      finally
      {
        copy.delete(); // already gone when it took the place of the file
      }
    }

    /** Linux and Mac: a new file would be readable by everybody and not executable */
    private void keepPermissions(File copy)
    {
      try
      {
        PosixFileAttributeView view = Files.getFileAttributeView(copy.toPath(), PosixFileAttributeView.class);
        if (view != null && target.exists())
        {
          view.setPermissions(Files.getPosixFilePermissions(target.toPath()));
        }
      }
      catch (IOException | UnsupportedOperationException e)
      {
        // a disk without them
      }
    }

    private void writeInPlace(IOException notReplaced) throws IOException
    {
      byte[] old = target.exists() ? Files.readAllBytes(target.toPath()) : null;
      if (Files.getFileStore((old == null ? target.getParentFile() : target).toPath()).getUsableSpace() + target.length() < size())
      {
        throw notReplaced;
      }
      try (RandomAccessFile out = new RandomAccessFile(target, "rw"))
      {
        try
        {
          out.write(toByteArray()); // not emptied first
          out.setLength(size());
        }
        catch (IOException e)
        {
          if (old != null)
          {
            out.seek(0);
            out.write(old);
            out.setLength(old.length);
          }
          throw e;
        }
      }
    }
  }
}
