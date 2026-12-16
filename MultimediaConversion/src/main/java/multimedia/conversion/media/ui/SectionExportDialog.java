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
package multimedia.conversion.media.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Window;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JRadioButton;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

import gui.commons.dialogutils.NativeFileChooser;
import gui.commons.imagestudio.DialogFit;
import multimedia.conversion.media.MediaEngine;
import multimedia.conversion.media.MediaEngines;
import multimedia.conversion.media.OutputFormat;
import various.common.light.i18n.I18n;

/** Export of the whole file or of a section of it: as video, as video without its audio, or as audio only */
final class SectionExportDialog extends JDialog {

	private static final long serialVersionUID = 1L;

	private final File source;
	private final transient MediaEngine engine;
	private final transient List<OutputFormat> outputs;
	private final JRadioButton whole = new JRadioButton(I18n.t("media.export_whole"));
	private final JRadioButton section = new JRadioButton(I18n.t("media.export_only_section"), true);
	final JRadioButton videoAndAudio = new JRadioButton(I18n.t("media.export_video_audio"));
	final JRadioButton videoOnly = new JRadioButton(I18n.t("media.export_video_only"));
	final JRadioButton audioOnly = new JRadioButton(I18n.t("media.export_audio_only"));
	final JComboBox<OutputFormat> formats = new JComboBox<OutputFormat>();
	final RangeSlider range;
	private final JTextField from = new JTextField(8);
	private final JTextField to = new JTextField(8);
	private final JPanel rangePanel = new JPanel(new BorderLayout());
	private final JButton export = new JButton(I18n.t("media.export_go"));
	private final JButton cancel = new JButton(I18n.t("common.cancel"));
	private final JProgressBar progress = new JProgressBar(0, 1000);
	private volatile boolean cancelled;
	private boolean running;

	/** The first engine that reads the file and can cut it; null if none */
	static MediaEngine cutterFor(File file) {
		for (MediaEngine candidate : MediaEngines.all()) {
			if (candidate.supportsSections() && candidate.canRead(file)) {
				return candidate;
			}
		}
		return null;
	}

	static void open(Component parent, File source, long duration, long position) {
		MediaEngine engine = cutterFor(source);
		if (engine == null) {
			JOptionPane.showMessageDialog(parent, I18n.t("media.export_needs_plugin"), I18n.t("media.export_section"),
					JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		Window owner = SwingUtilities.getWindowAncestor(parent);
		SectionExportDialog dialog = new SectionExportDialog(owner, engine, source, duration, position);
		DialogFit.apply(dialog, owner, 640, 430);
		dialog.setVisible(true);
	}

	SectionExportDialog(Window owner, MediaEngine engine, File source, long duration, long position) {
		super(owner, I18n.t("media.export_section") + " - " + source.getName());
		setName("SectionExportDialog");
		this.engine = engine;
		this.source = source;
		outputs = engine.outputsFor(source);
		range = new RangeSlider(duration);
		build();
		range.onChange(() -> {
			from.setText(TimeCode.format(range.start()));
			to.setText(TimeCode.format(range.end()));
		});
		range.setRange(position < duration - 1000 ? position : 0, duration);
		boolean hasVideo = has(OutputFormat.Kind.VIDEO);
		videoAndAudio.setEnabled(hasVideo);
		videoOnly.setEnabled(hasVideo);
		audioOnly.setEnabled(has(OutputFormat.Kind.AUDIO));
		(hasVideo ? videoAndAudio : audioOnly).setSelected(true);
		refreshFormats();
	}

	private boolean has(OutputFormat.Kind kind) {
		for (OutputFormat format : outputs) {
			if (format.getKind() == kind) {
				return true;
			}
		}
		return false;
	}

	private void refreshFormats() {
		OutputFormat.Kind kind = audioOnly.isSelected() ? OutputFormat.Kind.AUDIO : OutputFormat.Kind.VIDEO;
		formats.removeAllItems();
		for (OutputFormat format : outputs) {
			if (format.getKind() == kind) {
				formats.addItem(format);
			}
		}
		export.setEnabled(formats.getItemCount() > 0 && !running);
	}

	private void build() {
		JPanel content = new JPanel();
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));

		content.add(group("media.export_what", whole, section));
		whole.addActionListener(e -> showRange());
		section.addActionListener(e -> showRange());

		JPanel fields = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 4));
		fields.add(new JLabel(I18n.t("media.export_from")));
		fields.add(from);
		fields.add(new JLabel(I18n.t("media.export_to")));
		fields.add(to);
		FocusAdapter typed = new FocusAdapter() {
			@Override
			public void focusLost(FocusEvent e) {
				applyTyped();
			}
		};
		from.addFocusListener(typed);
		to.addFocusListener(typed);
		from.addActionListener(e -> applyTyped());
		to.addActionListener(e -> applyTyped());
		rangePanel.add(range, BorderLayout.CENTER);
		rangePanel.add(fields, BorderLayout.SOUTH);
		rangePanel.setAlignmentX(LEFT_ALIGNMENT);
		content.add(rangePanel);
		content.add(Box.createVerticalStrut(10));

		content.add(group("media.export_content", videoAndAudio, videoOnly, audioOnly));
		videoAndAudio.addActionListener(e -> refreshFormats());
		videoOnly.addActionListener(e -> refreshFormats());
		audioOnly.addActionListener(e -> refreshFormats());

		JPanel format = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 6));
		format.add(new JLabel(I18n.t("media.export_format")));
		format.add(formats);
		format.setAlignmentX(LEFT_ALIGNMENT);
		content.add(format);
		progress.setVisible(false);
		progress.setStringPainted(true);
		progress.setAlignmentX(LEFT_ALIGNMENT);
		content.add(progress);

		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		buttons.add(cancel);
		buttons.add(export);
		buttons.setAlignmentX(LEFT_ALIGNMENT);
		content.add(buttons);
		cancel.addActionListener(e -> {
			if (running) {
				cancelled = true;
			} else {
				dispose();
			}
		});
		export.addActionListener(e -> chooseAndRun());
		setContentPane(content);
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
	}

	private static JComponent group(String titleId, JRadioButton... choices) {
		JPanel panel = new JPanel(new GridLayout(0, 1));
		panel.setBorder(BorderFactory.createTitledBorder(I18n.t(titleId)));
		ButtonGroup group = new ButtonGroup();
		for (JRadioButton choice : choices) {
			group.add(choice);
			panel.add(choice);
		}
		panel.setAlignmentX(LEFT_ALIGNMENT);
		return panel;
	}

	private void showRange() {
		rangePanel.setVisible(section.isSelected());
		revalidate();
	}

	private void applyTyped() {
		long a = TimeCode.parse(from.getText());
		long b = TimeCode.parse(to.getText());
		range.setRange(a < 0 ? range.start() : a, b < 0 ? range.end() : b);
	}

	private void chooseAndRun() {
		OutputFormat format = (OutputFormat) formats.getSelectedItem();
		if (format == null) {
			return;
		}
		applyTyped();
		NativeFileChooser chooser = new NativeFileChooser();
		chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
		String base = source.getName().replaceFirst("\\.[^.]+$", "");
		chooser.setSelectedFile(new File(source.getParentFile(), base + (section.isSelected() ? "_cut." : ".") + format.getExtension()));
		if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
			return; // cancelled by user
		}
		File target = withExtension(chooser.getSelectedFile(), format.getExtension());
		if (sameFile(target, source)) {
			JOptionPane.showMessageDialog(this, I18n.t("media.export_same_file"), getTitle(), JOptionPane.WARNING_MESSAGE);
			return;
		}
		if (target.exists() && JOptionPane.showConfirmDialog(this, I18n.fmt("media.export_overwrite", target.getName()), getTitle(),
				JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
			return;
		}
		run(format, target);
	}

	static File withExtension(File file, String extension) {
		return file.getName().toLowerCase().endsWith("." + extension.toLowerCase()) ? file
				: new File(file.getParentFile(), file.getName() + "." + extension);
	}

	static boolean sameFile(File a, File b) {
		try {
			return a.exists() && b.exists() ? Files.isSameFile(a.toPath(), b.toPath()) : a.getAbsoluteFile().equals(b.getAbsoluteFile());
		} catch (IOException e) {
			return true; // in doubt the source is not risked
		}
	}

	private void run(OutputFormat format, File target) {
		final long start = section.isSelected() ? range.start() : 0;
		final long end = section.isSelected() ? range.end() : -1;
		final boolean removeAudio = videoOnly.isSelected();
		setRunning(true);
		cancelled = false;
		Thread worker = new Thread(() -> {
			String message;
			try {
				export(engine, source, target, format, start, end, removeAudio, new MediaEngine.ProgressSink() {
					@Override
					public void progress(double fraction) {
						SwingUtilities.invokeLater(() -> {
							progress.setIndeterminate(fraction < 0);
							progress.setValue((int) (Math.max(0, fraction) * 1000));
						});
					}

					@Override
					public boolean isCancelled() {
						return cancelled;
					}
				});
				message = I18n.fmt("media.export_done", target.getName());
			} catch (MediaEngine.CancelledException e) {
				message = null; // cancelled by user
			} catch (IOException | RuntimeException e) {
				message = I18n.t("media.export_failed") + "\n" + e.getMessage();
			}
			final String shown = message;
			SwingUtilities.invokeLater(() -> {
				setRunning(false);
				if (shown != null && isDisplayable()) {
					JOptionPane.showMessageDialog(this, shown, getTitle(), JOptionPane.INFORMATION_MESSAGE);
				}
			});
		}, "media-export");
		worker.setDaemon(true);
		worker.start();
	}

	/** Written beside the target and moved there at the end: a failure or a cancel leaves what was there before */
	static void export(MediaEngine engine, File source, File target, OutputFormat format, long start, long end, boolean removeAudio,
			MediaEngine.ProgressSink sink) throws IOException {
		File partial = File.createTempFile(".screept-export", "." + format.getExtension(), target.getAbsoluteFile().getParentFile());
		try {
			engine.convertSection(source, partial, format, start, end, removeAudio, sink);
			Files.move(partial.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(partial.toPath());
		}
	}

	private void setRunning(boolean value) {
		running = value;
		progress.setVisible(value);
		progress.setValue(0);
		List<JComponent> locked = new ArrayList<JComponent>();
		locked.add(export);
		locked.add(formats);
		for (JComponent c : locked) {
			c.setEnabled(!value);
		}
		revalidate();
	}

	@Override
	public void dispose() {
		cancelled = true;
		super.dispose();
	}
}
