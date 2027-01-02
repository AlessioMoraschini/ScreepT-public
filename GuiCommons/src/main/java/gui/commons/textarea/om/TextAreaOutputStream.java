package gui.commons.textarea.om;

import java.awt.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.List;
import javax.swing.*;

public class TextAreaOutputStream extends OutputStream {

	static private final String EOL1 = "\n";
	static private final String EOL2 = System.getProperty("line.separator", EOL1);
	
	private byte[] oneByte; // array for write(int val);
	private final CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
			.onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE);
	private byte[] half = new byte[0]; // first bytes of a letter that ends in the next write
	public Appender appender; // most recent action

	public TextAreaOutputStream(JTextArea txtara) {
		this(txtara, 1000);
	}

	public TextAreaOutputStream(JTextArea txtara, int maxlin) {
		if (maxlin < 1) {
			throw new IllegalArgumentException("TextAreaOutputStream maximum lines must be positive (value=" + maxlin + ")");
		}
		oneByte = new byte[1];
		appender = new Appender(txtara, maxlin);
	}

	/** Clear the current console text area. */
	public synchronized void clear() {
		if (appender != null) {
			appender.clear();
		}
	}

	public synchronized void close() {
		if (appender != null && half.length > 0) {
			appender.append(decode(new byte[0], 0, 0, true));
		}
		appender = null;
	}

	public synchronized void flush() {
	}

	public synchronized void write(int val) {
		oneByte[0] = (byte) val;
		write(oneByte, 0, 1);
	}

	public synchronized void write(byte[] ba) {
		write(ba, 0, ba.length);
	}

	public synchronized void write(byte[] ba, int str, int len) {
		if (appender != null) {
			String text = decode(ba, str, len, false);
			if (!text.isEmpty()) {
				appender.append(text);
			}
		}
	}

	private String decode(byte[] ba, int str, int len, boolean end) {
		ByteBuffer in = ByteBuffer.allocate(half.length + len);
		in.put(half).put(ba, str, len).flip();
		CharBuffer out = CharBuffer.allocate(in.remaining() + 1);
		decoder.reset().decode(in, out, end);
		half = new byte[in.remaining()];
		in.get(half);
		out.flip();
		return out.toString();
	}


	
	public class Appender implements Runnable {
		
		private final JTextArea textArea;
		private final int maxLines; // maximum lines allowed in text area
		private final LinkedList<Integer> lengths; // length of lines within text area
		private final List<String> values; // values waiting to be appended

		private int curLength; // length of current line
		private boolean clear;
		private boolean queue;

		Appender(JTextArea txtara, int maxlin) {
			textArea = txtara;
			maxLines = maxlin;
			lengths = new LinkedList<Integer>();
			values = new ArrayList<String>();

			curLength = 0;
			clear = false;
			queue = true;
		}

		public synchronized void append(String val) {
			values.add(val);
			if (queue) {
				queue = false;
				EventQueue.invokeLater(this);
			}
		}

		public synchronized void clear() {
			clear = true;
			curLength = 0;
			lengths.clear();
			values.clear();
			if (queue) {
				queue = false;
				EventQueue.invokeLater(this);
			}
		}

		// MUST BE THE ONLY METHOD THAT TOUCHES textArea!
		public synchronized void run() {
			if (clear) {
				textArea.setText("");
			}
			for (String val : values) {
				curLength += val.length();
				if (val.endsWith(EOL1) || val.endsWith(EOL2)) {
					if (lengths.size() >= maxLines) {
						textArea.replaceRange("", 0, lengths.removeFirst());
					}
					lengths.addLast(curLength);
					curLength = 0;
				}
				textArea.append(val);
			}
			values.clear();
			clear = false;
			queue = true;
		}
	}
}
