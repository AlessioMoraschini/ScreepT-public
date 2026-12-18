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
package gui.commons.imagestudio;

import java.awt.Component;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingWorker;
import javax.swing.Timer;

import org.apache.log4j.Logger;

import gui.commons.dialogutils.NativeFileChooser;
import gui.commons.dialogutils.SaveTarget;
import gui.commons.frameutils.frame.arch.ToolStyle;
import net.miginfocom.swing.MigLayout;
import various.common.light.i18n.I18n;
import various.common.light.utility.manipulation.ConversionUtils;

/** Choice of what moves, format and length of the animation to save, with the size it will roughly have */
class AnimationExportDialog extends JDialog {
	private static final long serialVersionUID = 1L;
	private static final Logger logger = Logger.getLogger(AnimationExportDialog.class);
	/** Frames encoded to guess the size of the file */
	private static final int SAMPLE = 12;

	private final transient BufferedImage source;
	private final transient ImageSettings settings;
	private final File file;
	private final Map<Animation, JCheckBox> boxes = new EnumMap<Animation, JCheckBox>(Animation.class);
	private final JComboBox<AnimationFormat> format;
	private final JSpinner seconds = new JSpinner(new SpinnerNumberModel(4, 1, 60, 1));
	private final JSpinner fps = new JSpinner(new SpinnerNumberModel(15, 5, 30, 1));
	/** Longest side; 0: as the static export */
	private final JComboBox<Integer> side = new JComboBox<Integer>(new Integer[] { 320, 480, 640, 1080, 1920, 0 });
	private final JLabel estimate = ToolStyle.mutedLabel(" ");
	private final JProgressBar bar = new JProgressBar(0, 1000);
	private final JButton export;
	private final Timer estimateTimer = new Timer(400, e -> estimate());
	private AtomicBoolean estimating = new AtomicBoolean();
	private AtomicBoolean exporting;

	private final Map<Animation, AnimationStyle> styles;

	/**
	 * @param available the sections that can move in the mode of the studio
	 * @param styles    shape and speed of each section
	 */
	AnimationExportDialog(Window owner, BufferedImage source, ImageSettings settings, Set<Animation> available,
			Map<Animation, AnimationStyle> styles, File file) {
		super(owner, I18n.t("anim.export"), ModalityType.APPLICATION_MODAL);
		setName("AnimationExportDialog");
		this.source = source;
		this.settings = settings;
		this.file = file;
		this.styles = styles;
		estimateTimer.setRepeats(false);

		JPanel content = new JPanel(new MigLayout("insets 12, wrap 2, gapy 6, hidemode 3", "[][240:280:, grow, fill]", ""));
		content.add(new JLabel(I18n.t("anim.include")), "span 2");
		// the sections with something set start ticked; an empty one has nothing to show, so it stays off
		for (Animation animation : available) {
			boolean configured = animation.isConfigured(settings);
			JCheckBox box = new JCheckBox(animation.title, configured);
			box.setEnabled(configured);
			if (!configured) {
				box.setToolTipText(I18n.t("anim.nothing_set"));
			}
			box.addActionListener(e -> changed());
			boxes.put(animation, box);
			content.add(box, "span 2, gapleft 8");
		}

		List<AnimationFormat> formats = AnimationFormats.all();
		format = new JComboBox<AnimationFormat>(formats.toArray(new AnimationFormat[0]));
		format.setRenderer(new DefaultListCellRenderer() {
			private static final long serialVersionUID = 1L;

			@Override
			public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
				return super.getListCellRendererComponent(list, value == null ? "" : ((AnimationFormat) value).label(), index, selected, focus);
			}
		});
		side.setRenderer(new DefaultListCellRenderer() {
			private static final long serialVersionUID = 1L;

			@Override
			public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
				String text = Integer.valueOf(0).equals(value) ? I18n.t("anim.original") : value + " px";
				return super.getListCellRendererComponent(list, text, index, selected, focus);
			}
		});
		side.setSelectedItem(640);

		content.add(new JLabel(I18n.t("common.format")), "gaptop 6");
		content.add(format);
		if (formats.size() == 1) {
			content.add(ToolStyle.mutedLabel("<html><body width=300>" + I18n.t("anim.video_hint") + "</body></html>"), "span 2");
		}
		content.add(new JLabel(I18n.t("anim.duration")));
		content.add(seconds);
		content.add(new JLabel(I18n.t("anim.fps")));
		content.add(fps);
		content.add(new JLabel(I18n.t("anim.size")));
		content.add(side);
		content.add(estimate, "span 2, growx, wmin 0, h 36!"); // room for two lines
		bar.setStringPainted(true);
		bar.setVisible(false);
		content.add(bar, "span 2, growx");

		export = ToolStyle.accent(ToolStyle.button(I18n.t("gui.export"), null, null), ToolStyle.GREEN);
		export.addActionListener(e -> chooseAndExport());
		JButton cancel = ToolStyle.button(I18n.t("common.cancel"), null, null);
		cancel.addActionListener(e -> close());
		JPanel buttons = new JPanel(new MigLayout("insets 0", "push[120!, fill][120!, fill]", ""));
		buttons.add(export);
		buttons.add(cancel);
		content.add(buttons, "span 2, growx, gaptop 6");

		format.addActionListener(e -> changed());
		side.addActionListener(e -> changed());
		seconds.addChangeListener(e -> changed());
		fps.addChangeListener(e -> changed());

		setContentPane(content);
		setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
		addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosing(WindowEvent e) {
				close();
			}
		});
		DialogFit.apply(this, owner);
		changed();
	}

	/** Cancel stops a running export; without one it closes */
	private void close() {
		if (exporting != null) {
			exporting.set(true);
			return;
		}
		estimateTimer.stop();
		estimating.set(true);
		dispose();
	}

	private Set<Animation> selected() {
		Set<Animation> result = EnumSet.noneOf(Animation.class);
		for (Map.Entry<Animation, JCheckBox> entry : boxes.entrySet()) {
			if (entry.getValue().isSelected()) {
				result.add(entry.getKey());
			}
		}
		return result;
	}

	private void changed() {
		export.setEnabled(exporting == null && !selected().isEmpty());
		estimating.set(true); // the running guess is old
		if (selected().isEmpty()) {
			estimate.setText(" ");
			estimateTimer.stop();
		} else {
			estimate.setText(I18n.t("anim.estimating"));
			estimateTimer.restart();
		}
	}

	/** Frames of the choices made now: whole cycles fill the duration, so the loop has no jump */
	private Frames frames() {
		int rate = (Integer) fps.getValue();
		int length = (Integer) seconds.getValue();
		Set<Animation> chosen = selected();
		long loop = (long) AnimationRenderer.CYCLE_MS * AnimationStyle.period(chosen, styles);
		return new Frames(source, settings.copy(), chosen, (Integer) side.getSelectedItem(), rate, rate * length,
				Math.max(1, (int) Math.round(length * 1000.0 / loop)), styles);
	}

	static final class Frames {
		private final BufferedImage source;
		private final ImageSettings snapshot;
		private final Set<Animation> animations;
		private final int maxSide;
		final int rate;
		final int count;
		private final int cycles;
		private final Map<Animation, AnimationStyle> styles;
		private AnimationRenderer renderer;

		Frames(BufferedImage source, ImageSettings snapshot, Set<Animation> animations, int maxSide, int rate, int count, int cycles) {
			this(source, snapshot, animations, maxSide, rate, count, cycles, null);
		}

		Frames(BufferedImage source, ImageSettings snapshot, Set<Animation> animations, int maxSide, int rate, int count, int cycles,
				Map<Animation, AnimationStyle> styles) {
			this.styles = styles;
			this.source = source;
			this.snapshot = snapshot;
			this.animations = animations;
			this.maxSide = maxSide;
			this.rate = rate;
			this.count = count;
			this.cycles = cycles;
		}

		/** Built on the worker thread: the first use scales the picture */
		synchronized AnimationRenderer renderer() {
			if (renderer == null) {
				renderer = new AnimationRenderer(source, snapshot, animations, maxSide, snapshot.background, styles);
			}
			return renderer;
		}

		AnimationFormat.Source source(final int first, final int length) {
			return new AnimationFormat.Source() {
				@Override
				public int count() {
					return length;
				}

				@Override
				public int fps() {
					return rate;
				}

				@Override
				public BufferedImage frame(int index) {
					return renderer().frame((first + index) * (double) cycles / count);
				}
			};
		}
	}

	/** Encodes a few frames and scales up: the first frame costs more, so two lengths are compared */
	static long estimateSize(AnimationFormat format, Frames frames, AtomicBoolean stop) throws IOException {
		int longRun = Math.min(SAMPLE, frames.count);
		long many = encodedSize(format, frames, longRun, stop);
		if (frames.count <= longRun) {
			return many;
		}
		long few = encodedSize(format, frames, 2, stop);
		return few + Math.round((frames.count - 2) * Math.max(0, many - few) / (double) (longRun - 2));
	}

	private static long encodedSize(AnimationFormat format, Frames frames, int length, AtomicBoolean stop) throws IOException {
		File sample = File.createTempFile("screept_sample", "." + format.extension());
		try {
			// a quarter into the cycle, where things move most
			format.write(frames.source(frames.count / 4, length), sample, new AnimationFormat.Progress() {
				@Override
				public void progress(double fraction) {
					// nothing to show
				}

				@Override
				public boolean isCancelled() {
					return stop.get();
				}
			});
			return sample.length();
		} finally {
			Files.deleteIfExists(sample.toPath());
		}
	}

	private void estimate() {
		final AnimationFormat chosen = (AnimationFormat) format.getSelectedItem();
		final Frames frames = frames();
		final AtomicBoolean stop = new AtomicBoolean();
		estimating = stop;
		new SwingWorker<String, Void>() {
			@Override
			protected String doInBackground() throws Exception {
				long total = estimateSize(chosen, frames, stop);
				AnimationRenderer renderer = frames.renderer();
				return I18n.fmt("anim.estimate", ConversionUtils.coolFileSize(total),
						renderer.getWidth() + " x " + renderer.getHeight(), frames.count);
			}

			@Override
			protected void done() {
				if (stop.get()) {
					return;
				}
				try {
					estimate.setText("<html><body width=300>" + get() + "</body></html>");
				} catch (Exception e) {
					logger.warn("Size estimate failed", e);
					estimate.setText(" ");
				}
			}
		}.execute();
	}

	private void chooseAndExport() {
		AnimationFormat chosen = (AnimationFormat) format.getSelectedItem();
		NativeFileChooser chooser = new NativeFileChooser();
		String baseName = file != null ? file.getName().replaceAll("\\.[^.]+$", "") : "image";
		File dir = file != null ? file.getParentFile() : new File(".");
		chooser.setSelectedFile(new File(dir, baseName + "_anim." + chosen.extension()));
		chooser.setDialogTitle(I18n.t("anim.export"));
		if (chooser.showSaveDialog(this) != NativeFileChooser.APPROVE_OPTION || chooser.getSelectedFile() == null) {
			return; // cancelled by user
		}
		File target = chooser.getSelectedFile();
		if (!target.getName().toLowerCase(Locale.ROOT).endsWith("." + chosen.extension())) {
			target = new File(target.getParentFile(), target.getName() + "." + chosen.extension());
		}
		target = SaveTarget.confirm(this, target);
		if (target != null) {
			export(chosen, target);
		}
	}

	private void export(final AnimationFormat chosen, final File target) {
		final Frames frames = frames();
		final AtomicBoolean stop = new AtomicBoolean();
		exporting = stop;
		estimating.set(true);
		estimateTimer.stop();
		export.setEnabled(false);
		bar.setValue(0);
		bar.setVisible(true);
		pack();
		new SwingWorker<Void, Integer>() {
			@Override
			protected Void doInBackground() throws Exception {
				// written aside: a failure or a cancel does not touch an existing file
				File part = File.createTempFile("screept_anim", "." + chosen.extension(), target.getAbsoluteFile().getParentFile());
				try {
					chosen.write(frames.source(0, frames.count), part, new AnimationFormat.Progress() {
						@Override
						public void progress(double fraction) {
							publish((int) (Math.max(0, Math.min(1, fraction)) * 1000));
						}

						@Override
						public boolean isCancelled() {
							return stop.get();
						}
					});
					Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
				} finally {
					Files.deleteIfExists(part.toPath());
				}
				return null;
			}

			@Override
			protected void process(List<Integer> values) {
				bar.setValue(values.get(values.size() - 1));
			}

			@Override
			protected void done() {
				exporting = null;
				try {
					get();
					dispose();
					JOptionPane.showMessageDialog(getOwner(), I18n.fmt("anim.done", target.getAbsolutePath()), I18n.t("anim.export"),
							JOptionPane.INFORMATION_MESSAGE);
				} catch (Exception e) {
					bar.setVisible(false);
					changed();
					if (stop.get() || e.getCause() instanceof InterruptedIOException) {
						return; // cancelled by user
					}
					logger.error("Animation export failed", e);
					String why = e.getCause() != null && e.getCause().getMessage() != null ? e.getCause().getMessage() : e.getMessage();
					JOptionPane.showMessageDialog(AnimationExportDialog.this, I18n.fmt("anim.failed", why), I18n.t("anim.export"),
							JOptionPane.ERROR_MESSAGE);
				}
			}
		}.execute();
	}
}
