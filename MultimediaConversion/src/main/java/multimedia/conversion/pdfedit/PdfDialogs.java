/**
 *
 * =========================================================================================
 *  Copyright (C) 2019-2026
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
package multimedia.conversion.pdfedit;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dialog;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Window;
import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListModel;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;

import org.apache.log4j.Logger;

import gui.commons.dialogutils.NativeFileChooser;
import gui.commons.imagestudio.DialogFit;

/** File choosers, messages and the dialog merging several PDF in one */
public final class PdfDialogs {

	private static final Logger logger = Logger.getLogger(PdfDialogs.class);

	private PdfDialogs() {
	}

	static List<File> choose(Component parent, File folder, boolean several, String description, String... extensions) {
		NativeFileChooser chooser = new NativeFileChooser();
		chooser.setCurrentDirectory(folder);
		chooser.setFileFilter(new FileNameExtensionFilter(description, extensions));
		chooser.setMultiSelectionEnabled(several);
		List<File> files = new ArrayList<>();
		if (chooser.showOpenDialog(parent) == NativeFileChooser.APPROVE_OPTION) {
			if (several) {
				java.util.Collections.addAll(files, chooser.getSelectedFiles());
			}
			if (files.isEmpty() && chooser.getSelectedFile() != null) {
				files.add(chooser.getSelectedFile());
			}
		}
		return files; // empty: cancelled by user
	}

	/** The PDF to write, or null if cancelled */
	static File chooseOutput(Component parent, File proposed) {
		NativeFileChooser chooser = new NativeFileChooser();
		chooser.setCurrentDirectory(proposed.getParentFile());
		chooser.setFileFilter(new FileNameExtensionFilter("PDF", "pdf"));
		chooser.setSelectedFile(proposed);
		if (chooser.showSaveDialog(parent) != NativeFileChooser.APPROVE_OPTION || chooser.getSelectedFile() == null) {
			return null; // cancelled by user
		}
		File chosen = chooser.getSelectedFile();
		if (!chosen.getName().toLowerCase().endsWith(".pdf")) {
			chosen = new File(chosen.getParentFile(), chosen.getName() + ".pdf");
			if (chosen.exists() && !confirm(parent, chosen.getName() + " already exists. Overwrite it?")) {
				return null;
			}
		}
		return chosen;
	}

	static boolean confirm(Component parent, String question) {
		return JOptionPane.showConfirmDialog(parent, question, "PDF", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
	}

	static void error(Component parent, Throwable problem) {
		Throwable cause = problem instanceof ExecutionException && problem.getCause() != null ? problem.getCause() : problem;
		logger.error("PDF operation failed", cause);
		String message = cause instanceof OutOfMemoryError ? "Not enough memory for this document." : cause.getMessage();
		JOptionPane.showMessageDialog(parent, message != null ? message : cause.toString(), "PDF", JOptionPane.ERROR_MESSAGE);
	}

	/** Runs a file operation in background, then says what was written */
	static void inBackground(final Component parent, final File written, final PdfTools.Writer work) {
		final Cursor before = parent.getCursor();
		parent.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
		new SwingWorker<Void, Void>() {
			@Override
			protected Void doInBackground() throws Exception {
				work.writeTo(written);
				return null;
			}

			@Override
			protected void done() {
				parent.setCursor(before);
				try {
					get();
					JOptionPane.showMessageDialog(parent, "Created " + written.getAbsolutePath(), "PDF", JOptionPane.INFORMATION_MESSAGE);
				} catch (InterruptedException | ExecutionException e) {
					error(parent, e);
				}
			}
		}.execute();
	}

	/** Lets the user choose and order several PDF and writes them as one new file; first is proposed in the list (or null) */
	public static void merge(final Component parent, File first) {
		Window owner = parent instanceof Window ? (Window) parent : SwingUtilities.getWindowAncestor(parent);
		final JDialog dialog = new JDialog(owner, "Merge PDF files", Dialog.ModalityType.APPLICATION_MODAL);
		final DefaultListModel<File> files = new DefaultListModel<>();
		if (first != null) {
			files.addElement(first);
		}
		final JList<File> list = new JList<>(files);
		list.setVisibleRowCount(12);
		final JLabel status = new JLabel(" ");
		final JCheckBox recursive = new JCheckBox("Include subfolders when adding a folder", true);

		JButton add = new JButton("Add...");
		add.setToolTipText("Add PDF files, or a folder: all the PDF found in it are added");
		add.addActionListener(e -> addChosen(dialog, files, recursive.isSelected(), status));
		JButton remove = new JButton("Remove");
		remove.addActionListener(e -> list.getSelectedValuesList().forEach(files::removeElement));
		JButton up = new JButton("Up");
		up.addActionListener(e -> shift(list, files, -1));
		JButton down = new JButton("Down");
		down.addActionListener(e -> shift(list, files, 1));

		// name of the source file written on each page: Word-like icons choose where
		final JCheckBox label = new JCheckBox("Write the source file name on every page");
		final JToggleButton[] vertical = { toggle(new PlaceIcon(true), "Top of the page", true), toggle(new PlaceIcon(false), "Bottom of the page", false) };
		final JToggleButton[] horizontal = { toggle(new AlignIcon(0), "Align left", false), toggle(new AlignIcon(1), "Center", false),
				toggle(new AlignIcon(2), "Align right", true) };
		ButtonGroup verticalGroup = new ButtonGroup();
		ButtonGroup horizontalGroup = new ButtonGroup();
		JPanel place = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 0));
		place.add(Box.createHorizontalStrut(18));
		for (JToggleButton button : vertical) {
			verticalGroup.add(button);
			place.add(button);
		}
		place.add(Box.createHorizontalStrut(10));
		for (JToggleButton button : horizontal) {
			horizontalGroup.add(button);
			place.add(button);
		}
		java.util.function.Consumer<Boolean> enablePlace = on -> {
			for (JToggleButton button : vertical) {
				button.setEnabled(on);
			}
			for (JToggleButton button : horizontal) {
				button.setEnabled(on);
			}
		};
		enablePlace.accept(false);
		label.addActionListener(e -> enablePlace.accept(label.isSelected()));

		JButton merge = new JButton("Merge...");
		merge.addActionListener(e -> {
			if (files.size() < 2) {
				JOptionPane.showMessageDialog(dialog, "Add at least two files.", "PDF", JOptionPane.INFORMATION_MESSAGE);
				return;
			}
			File output = chooseOutput(dialog, new File(files.firstElement().getParentFile(), "merged.pdf"));
			if (output != null) {
				List<File> sources = java.util.Collections.list(files.elements());
				final PdfTools.LabelPlace where = label.isSelected()
						? PdfTools.LabelPlace.of(vertical[0].isSelected(), horizontal[0].isSelected() ? 0 : horizontal[1].isSelected() ? 1 : 2)
						: null;
				dialog.dispose();
				inBackground(parent, output, target -> PdfTools.merge(sources, target, where));
			}
		});

		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
		for (JButton button : new JButton[] { add, remove, up, down, merge }) {
			buttons.add(button);
		}
		JPanel options = new JPanel();
		options.setLayout(new BoxLayout(options, BoxLayout.Y_AXIS));
		for (JComponent row : new JComponent[] { status, recursive, label, place, buttons }) {
			row.setAlignmentX(Component.LEFT_ALIGNMENT);
			options.add(row);
		}
		JPanel content = new JPanel(new BorderLayout(0, 6));
		content.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
		content.add(new JScrollPane(list), BorderLayout.CENTER);
		content.add(options, BorderLayout.SOUTH);
		dialog.setContentPane(content);
		DialogFit.apply(dialog, owner, 560, 0);
		dialog.setVisible(true);
	}

	private static JToggleButton toggle(Icon icon, String tip, boolean selected) {
		JToggleButton button = new JToggleButton(icon, selected);
		button.setToolTipText(tip);
		button.setFocusable(false);
		button.setMargin(new Insets(2, 4, 2, 4));
		return button;
	}

	/** Same file, however it is written: used to keep each PDF in the list once */
	private static String keyOf(File file) {
		try {
			return file.getCanonicalPath();
		} catch (IOException e) {
			return file.getAbsolutePath();
		}
	}

	/** Chooses files and/or folders and adds the PDF found, skipping the ones already in the list */
	private static void addChosen(final Dialog dialog, final DefaultListModel<File> files, final boolean recursive, final JLabel status) {
		NativeFileChooser chooser = new NativeFileChooser();
		chooser.setCurrentDirectory(files.isEmpty() ? null : files.lastElement().getParentFile());
		chooser.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
		chooser.setFileFilter(new FileNameExtensionFilter("PDF", "pdf"));
		chooser.setMultiSelectionEnabled(true);
		if (chooser.showOpenDialog(dialog) != NativeFileChooser.APPROVE_OPTION) {
			return; // cancelled by user
		}
		final List<File> picked = new ArrayList<>();
		java.util.Collections.addAll(picked, chooser.getSelectedFiles());
		if (picked.isEmpty() && chooser.getSelectedFile() != null) {
			picked.add(chooser.getSelectedFile());
		}
		boolean hasFolder = false;
		for (File item : picked) {
			hasFolder |= item.isDirectory();
		}
		if (!hasFolder) {
			addNew(files, collect(picked, recursive), status); // plain files: nothing slow to wait for
			return;
		}
		final Cursor before = dialog.getCursor();
		dialog.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
		new SwingWorker<List<File>, Void>() {
			@Override
			protected List<File> doInBackground() {
				return collect(picked, recursive);
			}

			@Override
			protected void done() {
				dialog.setCursor(before);
				try {
					addNew(files, get(), status);
				} catch (InterruptedException | ExecutionException e) {
					error(dialog, e);
				}
			}
		}.execute();
	}

	private static List<File> collect(List<File> picked, boolean recursive) {
		List<File> found = new ArrayList<>();
		for (File item : picked) {
			if (item.isDirectory()) {
				found.addAll(pdfIn(item, recursive));
			} else if (isPdf(item)) {
				found.add(item);
			}
		}
		return found;
	}

	/** Adds what is not in the list yet and says how many were new */
	private static void addNew(DefaultListModel<File> files, List<File> found, JLabel status) {
		Set<String> known = new HashSet<>();
		for (Object file : files.toArray()) {
			known.add(keyOf((File) file));
		}
		int added = 0;
		int skipped = 0;
		for (File file : found) {
			if (known.add(keyOf(file))) {
				files.addElement(file);
				added++;
			} else {
				skipped++;
			}
		}
		status.setText(added + " added" + (skipped > 0 ? ", " + skipped + " already in the list" : "") + (added + skipped == 0 ? " (no PDF found)" : ""));
	}

	private static boolean isPdf(File file) {
		return file.getName().toLowerCase().endsWith(".pdf");
	}

	/** The PDF of a folder, in alphabetical order of path; unreadable parts and links are skipped */
	static List<File> pdfIn(File folder, final boolean recursive) {
		final List<File> found = new ArrayList<>();
		try {
			Files.walkFileTree(folder.toPath(), java.util.Collections.<FileVisitOption>emptySet(), recursive ? Integer.MAX_VALUE : 1, new SimpleFileVisitor<Path>() {
				@Override
				public FileVisitResult visitFile(Path path, BasicFileAttributes attributes) {
					if (attributes.isRegularFile() && isPdf(path.toFile())) {
						found.add(path.toFile());
					}
					return FileVisitResult.CONTINUE;
				}

				@Override
				public FileVisitResult visitFileFailed(Path path, IOException problem) {
					return FileVisitResult.CONTINUE;
				}
			});
		} catch (IOException e) {
			logger.warn("Cannot scan " + folder, e);
		}
		found.sort((a, b) -> a.getPath().compareToIgnoreCase(b.getPath()));
		return found;
	}

	/** Alignment icon as in a word processor: four lines flush left, centered or flush right */
	private static final class AlignIcon implements Icon {
		private final int align;

		AlignIcon(int align) {
			this.align = align;
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y) {
			g.setColor(c.isEnabled() ? c.getForeground() : java.awt.Color.GRAY);
			int[] widths = { 14, 9, 14, 6 };
			for (int i = 0; i < widths.length; i++) {
				int left = align == 0 ? 0 : align == 1 ? (14 - widths[i]) / 2 : 14 - widths[i];
				g.fillRect(x + 1 + left, y + 2 + i * 3, widths[i], 1);
			}
		}

		@Override
		public int getIconWidth() {
			return 16;
		}

		@Override
		public int getIconHeight() {
			return 16;
		}
	}

	/** A page with a bar at its top or bottom */
	private static final class PlaceIcon implements Icon {
		private final boolean top;

		PlaceIcon(boolean top) {
			this.top = top;
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y) {
			g.setColor(c.isEnabled() ? c.getForeground() : java.awt.Color.GRAY);
			g.drawRect(x + 2, y + 1, 11, 14);
			g.fillRect(x + 4, y + (top ? 3 : 11), 7, 2);
		}

		@Override
		public int getIconWidth() {
			return 16;
		}

		@Override
		public int getIconHeight() {
			return 16;
		}
	}

	private static void shift(JList<File> list, DefaultListModel<File> files, int direction) {
		int index = list.getSelectedIndex();
		int other = index + direction;
		if (index >= 0 && other >= 0 && other < files.size()) {
			File moved = files.remove(index);
			files.add(other, moved);
			list.setSelectedIndex(other);
		}
	}
}
