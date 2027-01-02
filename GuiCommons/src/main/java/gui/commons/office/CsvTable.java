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
package gui.commons.office;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

import javax.swing.table.AbstractTableModel;

import gui.commons.utils.Csv;

/** A csv or tsv file as an editable table. It is written back with its separator, encoding and line endings. */
final class CsvTable extends AbstractTableModel {

	private static final long serialVersionUID = 1L;
	static final long MAX_BYTES = 20L * 1024 * 1024;
	private static final Charset LATIN = Charset.forName("windows-1252");

	private final List<List<String>> rows;
	private final char separator;
	private final String lineEnd;
	private final boolean bom;
	private Charset charset;
	private int columns;
	private boolean modified;
	private transient Runnable listener = () -> {
	};

	private CsvTable(List<List<String>> rows, char separator, String lineEnd, boolean bom, Charset charset) {
		this.rows = rows;
		this.separator = separator;
		this.lineEnd = lineEnd;
		this.bom = bom;
		this.charset = charset;
		for (List<String> row : rows) {
			columns = Math.max(columns, row.size());
		}
		columns = Math.max(1, columns);
	}

	static CsvTable load(File file) throws IOException {
		if (file.length() > MAX_BYTES) {
			throw new IOException("Too large for the table view: open it as text");
		}
		byte[] bytes = Files.readAllBytes(file.toPath());
		Charset charset = utf16(bytes);
		String text;
		try {
			text = charset.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
		} catch (CharacterCodingException notUtf8) {
			charset = LATIN;
			text = new String(bytes, LATIN);
		}
		boolean bom = text.startsWith("﻿");
		if (bom) {
			text = text.substring(1);
		}
		char separator = file.getName().toLowerCase().endsWith(".tsv") ? '\t' : Csv.guessSeparator(text);
		int newLine = text.indexOf('\n');
		String lineEnd = newLine < 0 || (newLine > 0 && text.charAt(newLine - 1) == '\r') ? "\r\n" : "\n";
		return new CsvTable(Csv.parse(text, separator), separator, lineEnd, bom, charset);
	}

	/** The "Unicode text" of Excel is UTF-16 and says it in its first two bytes; anything else is tried as UTF-8 */
	private static Charset utf16(byte[] bytes) {
		int start = bytes.length < 2 ? 0 : (bytes[0] & 0xff) << 8 | bytes[1] & 0xff;
		return start == 0xFFFE ? StandardCharsets.UTF_16LE : start == 0xFEFF ? StandardCharsets.UTF_16BE : StandardCharsets.UTF_8;
	}

	void save(File file) throws IOException {
		String text = (bom ? "﻿" : "") + Csv.format(rows, separator, lineEnd);
		CharsetEncoder encoder = charset.newEncoder();
		if (!encoder.canEncode(text)) {
			// something was typed that the old encoding cannot hold
			charset = StandardCharsets.UTF_8;
		}
		File target = file.getCanonicalFile();
		File partial = File.createTempFile(".screept-table", ".partial", target.getParentFile());
		try {
			Files.write(partial.toPath(), text.getBytes(charset));
			Files.move(partial.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(partial.toPath());
		}
		setModified(false);
	}

	void onChange(Runnable changed) {
		listener = changed;
	}

	boolean isModified() {
		return modified;
	}

	private void setModified(boolean value) {
		modified = value;
		listener.run();
	}

	@Override
	public int getRowCount() {
		return rows.size();
	}

	@Override
	public int getColumnCount() {
		return columns;
	}

	@Override
	public boolean isCellEditable(int row, int column) {
		return true;
	}

	@Override
	public Object getValueAt(int row, int column) {
		List<String> line = rows.get(row);
		return column < line.size() ? line.get(column) : "";
	}

	@Override
	public void setValueAt(Object value, int row, int column) {
		String text = value == null ? "" : value.toString();
		if (text.equals(getValueAt(row, column))) {
			return;
		}
		List<String> line = rows.get(row);
		while (line.size() <= column) {
			line.add("");
		}
		line.set(column, text);
		fireTableCellUpdated(row, column);
		setModified(true);
	}

	void insertRow(int at) {
		List<String> line = new ArrayList<String>();
		for (int i = 0; i < columns; i++) {
			line.add("");
		}
		rows.add(Math.max(0, Math.min(at, rows.size())), line);
		fireTableDataChanged();
		setModified(true);
	}

	/** @param selected ascending row indexes */
	void deleteRows(int[] selected) {
		for (int i = selected.length - 1; i >= 0; i--) {
			rows.remove(selected[i]);
		}
		if (selected.length > 0) {
			fireTableDataChanged();
			setModified(true);
		}
	}

	void insertColumn(int at) {
		int where = Math.max(0, Math.min(at, columns));
		for (List<String> line : rows) {
			if (where <= line.size()) {
				line.add(where, "");
			}
		}
		columns++;
		fireTableStructureChanged();
		setModified(true);
	}

	/** @param selected ascending column indexes */
	void deleteColumns(int[] selected) {
		if (selected.length == 0) {
			return;
		}
		for (int i = selected.length - 1; i >= 0; i--) {
			for (List<String> line : rows) {
				if (selected[i] < line.size()) {
					line.remove(selected[i]);
				}
			}
		}
		columns = Math.max(1, columns - selected.length);
		fireTableStructureChanged();
		setModified(true);
	}
}
