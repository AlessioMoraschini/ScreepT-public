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

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import gui.commons.dialogutils.NativeFileChooser;
import gui.commons.imagestudio.DialogFit;
import gui.commons.tabs.TabContent;
import gui.commons.tabs.TabImplementor;
import various.common.light.i18n.I18n;

/** The office viewer, as a window of its own ({@link #open(Component, File)}) and as a tab of the editor ({@link Implementor}) */
public final class OfficeViewer extends JFrame {

	private static final long serialVersionUID = 1L;
	static final Set<String> EXTENSIONS = Collections
			.unmodifiableSet(new HashSet<String>(Arrays.asList("docx", "odt", "xlsx", "xlsm", "ods", "csv", "tsv")));

	private OfficePanel panel;
	private final JPanel holder = new JPanel(new BorderLayout());

	/** Opens the window; with a null file it waits for one to be chosen */
	public static void open(Component parent, File file) {
		OfficeViewer viewer = new OfficeViewer();
		if (file != null) {
			viewer.show(file);
		}
		DialogFit.apply(viewer, parent == null ? null : parent instanceof Window ? (Window) parent : SwingUtilities.getWindowAncestor(parent), 1000, 700);
		viewer.setVisible(true);
	}

	private OfficeViewer() {
		super(I18n.t("office.title"));
		setName("OfficeViewer");
		setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
		JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
		JButton choose = new JButton(I18n.t("office.open"));
		choose.addActionListener(e -> choose());
		top.add(choose);
		holder.add(new JLabel(I18n.t("office.empty"), JLabel.CENTER), BorderLayout.CENTER);
		getContentPane().add(top, BorderLayout.NORTH);
		getContentPane().add(holder, BorderLayout.CENTER);
		addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosing(WindowEvent e) {
				if (panel == null || panel.confirmClose(OfficeViewer.this)) {
					dispose();
				}
			}
		});
	}

	/** Before the application closes: every window with changes asks about them; false = the user wants to stay */
	public static boolean confirmUnsavedTables() {
		for (Window window : Window.getWindows()) {
			if (window instanceof OfficeViewer && window.isDisplayable() && ((OfficeViewer) window).panel != null
					&& !((OfficeViewer) window).panel.confirmClose(window)) {
				return false;
			}
		}
		return true;
	}

	private void choose() {
		NativeFileChooser chooser = new NativeFileChooser();
		chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
		if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION && chooser.getSelectedFile() != null) {
			show(chooser.getSelectedFile());
		}
	}

	private void show(File file) {
		if (panel != null && !panel.confirmClose(this)) {
			return;
		}
		panel = new OfficePanel(file);
		holder.removeAll();
		holder.add(panel, BorderLayout.CENTER);
		holder.revalidate();
		holder.repaint();
		setTitle(file.getName() + " - " + I18n.t("office.title"));
	}

	public static final class Implementor implements TabImplementor {

		@Override
		public String getId() {
			return "office";
		}

		@Override
		public String getDisplayName() {
			return I18n.t("office.title");
		}

		@Override
		public Set<String> getDefaultExtensions() {
			return EXTENSIONS;
		}

		@Override
		public boolean canOpen(File file) {
			if (file == null || !file.isFile() || !file.canRead() || !EXTENSIONS.contains(OfficePanel.extension(file))) {
				return false;
			}
			String extension = OfficePanel.extension(file);
			// a huge table stays in the text editor, which streams it
			return !(extension.equals("csv") || extension.equals("tsv")) || file.length() <= CsvTable.MAX_BYTES;
		}

		@Override
		public TabContent open(File file) {
			return new Content(new OfficePanel(file));
		}
	}

	static final class Content implements TabContent {
		private final OfficePanel panel;

		Content(OfficePanel panel) {
			this.panel = panel;
		}

		@Override
		public JComponent getComponent() {
			return panel;
		}

		@Override
		public String getTitle() {
			return panel.file().getName();
		}

		@Override
		public File getFile() {
			return panel.file();
		}

		@Override
		public boolean isModified() {
			return panel.isModified();
		}

		@Override
		public boolean save() {
			return panel.save();
		}

		@Override
		public boolean confirmClose(Component parent) {
			return panel.confirmClose(parent);
		}

		@Override
		public void onSelected() {
			(panel.table != null ? panel.table : panel).requestFocusInWindow();
		}

		@Override
		public void dispose() {
			// nothing is kept open: files are read whole and closed
		}

		@Override
		public void setChangeListener(Runnable listener) {
			panel.setChangeListener(listener);
		}
	}
}
