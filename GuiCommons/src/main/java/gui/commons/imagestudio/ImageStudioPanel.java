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
package gui.commons.imagestudio;

import gui.commons.guistyle.scale.UiScaleManager;
import gui.commons.help.GuideHelp;
import gui.commons.help.GuideAnchors;
import various.common.light.i18n.I18n;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.Locale;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.ScrollPaneConstants;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;

import gui.commons.dialogutils.NativeFileChooser;
import gui.commons.dialogutils.SaveTarget;
import gui.commons.frameutils.frame.ImageViewerFrame;
import gui.commons.frameutils.frame.arch.ToolIcons;
import gui.commons.frameutils.frame.arch.ToolStyle;
import gui.commons.tabs.TabContent;
import net.miginfocom.swing.MigLayout;
import various.common.light.gui.ShortcutKeys;
import various.common.light.utility.log.SafeLogger;
import various.common.light.utility.manipulation.ConversionUtils;

/**
 * One image of the Image Studio: canvas with zoom and pan, tools bar, and on the right the accordion with conversion,
 * resize, adjustments, filters and transform. The preview is rendered in the background while the controls move;
 * "Apply" bakes the edits in the image (with undo), "Export" writes the result in any format.
 * Used both in the studio window (one panel per tab) and as an integrated tab of the editor.
 */
public class ImageStudioPanel extends JPanel implements TabContent {
	private static final long serialVersionUID = 1L;
	private static final SafeLogger logger = new SafeLogger(ImageStudioPanel.class);
	/** Images kept by the history (the steps that change only the controls share the image and cost nothing) */
	private static final int MAX_UNDO = 8;
	private static final int MAX_STEPS = 200;
	/** Pause after the last change before it becomes a step: a slider being dragged is one step */
	private static final int HISTORY_DELAY_MS = 350;
	private static final int PREVIEW_DELAY_MS = 120;
	private static final int ESTIMATE_DELAY_MS = 900;

	private final ImageSettings settings = new ImageSettings();
	private final ImageSettingsPanel settingsPanel;
	private final ImageCanvas canvas = new ImageCanvas();
	private final HistogramView histogram = new HistogramView();
	private final JLabel lblStatus = ToolStyle.mutedLabel(" ");
	private final JLabel lblPixel = ToolStyle.mutedLabel(" ");
	private final JLabel lblZoom = ToolStyle.mutedLabel(" ");
	private final JLabel lblInfo = new JLabel("-");
	private final JPanel toolsBar;
	private final Runnable modeListener;
	private final boolean readOnly;
	private final AccordionPanel infoAccordion = new AccordionPanel();
	private JButton btnApply;
	private JButton btnPsdSettings;
	private PsdReader.Psd psdInfo;
	private JLabel lblMetaSummary;
	private Runnable closeHandler;
	private boolean comparing;
	private javax.swing.JToggleButton btnCompare;
	private JButton btnRevert;

	private File file;
	private String title = "Image";
	private BufferedImage original;
	private BufferedImage base;
	private BufferedImage preview;
	/** The Crop section is open: the canvas shows the whole image (no crop, no rotation) with the crop drawn on it */
	private boolean cropEditing;
	private String cropEditFingerprint;
	private final LinkedList<Step> undo = new LinkedList<Step>();
	private final LinkedList<Step> redo = new LinkedList<Step>();
	/** What is shown now, as last recorded */
	private Step committed;
	private final Timer historyTimer = new Timer(HISTORY_DELAY_MS, e -> commit());
	private boolean restoring;
	private JButton btnRedo;

	/** A point of the history: the image and the values of the controls */
	private static final class Step {
		final BufferedImage image;
		final ImageSettings settings;
		final String fingerprint;

		Step(BufferedImage image, ImageSettings settings) {
			this.image = image;
			this.settings = settings.copy();
			this.fingerprint = ImageSettingsStore.fingerprint(settings.edits());
		}
	}
	/** The last state written by "Export" */
	private Step exported;
	private boolean pasted;
	private Runnable changeListener;

	private final Timer previewTimer;
	private final Timer estimateTimer;
	private int previewSequence;
	/** One render at a time: the changes made while it runs are taken together by the next one */
	private boolean rendering;
	private boolean renderAgain;
	/** Psychedelia is moved live: meanwhile a small copy of the picture is rendered, the full size one when the controls stop */
	/**
	 * Preview quality, for big pictures and heavy effects: 0 fast, 1 balanced, 2 sharp. Kept while the program runs; it does not
	 * touch the picture or the settings, only how soon and how coarse the first look is.
	 */
	private static volatile int previewQuality = 1;
	private static final int[] DRAFT_SIDES = { 640, 1000, 1000 };
	private static final int[] ANIMATION_SIDES = { 480, 800, 1200 };
	private static final int[] PREVIEW_DELAYS = { 350, 200, 120 };

	private static int draftSide() {
		return DRAFT_SIDES[previewQuality];
	}

	private static int animationSide() {
		return ANIMATION_SIDES[previewQuality];
	}
	private BufferedImage draftSource;
	private BufferedImage draftOf;
	private boolean drafting;
	private boolean draftAgain;
	private int estimateSequence;
	private JButton btnUndo;

	/** Preview of the animations switched on in the sections */
	private final Timer animationTimer = new Timer(60, e -> animationTick());
	private long animationStart;
	/** The full screen view open now, so it gets the frames of the animation too */
	private ImageFullScreenView fullScreen;
	/** Where the last preview stopped: asked after the switch has already stopped the timer */
	private double animationStoppedAt;
	private AnimationRenderer animationRenderer;
	private String animationKey;
	private BufferedImage animationSource;
	private BufferedImage animationFrame;
	private boolean animationBusy;
	private boolean exportingAnimation;
	private JComboBox<String> exportKind;

	/** Full studio, with the edit panel on the right: the Image Studio window */
	public ImageStudioPanel(File imageFile) {
		this(imageFile, false);
	}

	/**
	 * @param readOnly true: viewer for the editor tab (zoom, pan, details, histogram, copy), without edit panel and
	 *                 with a button that opens the image in the studio window
	 */
	public ImageStudioPanel(File imageFile, boolean readOnly) {
		super(new MigLayout("insets 6, gapy 6, hidemode 3", "[grow,fill,shrink]", "[grow,fill,shrink][]"));
		this.readOnly = readOnly;
		this.file = imageFile;
		if (imageFile != null) {
			this.title = imageFile.getName();
		}

		settingsPanel = new ImageSettingsPanel(settings, this::onSettingsChanged);
		infoAccordion.setExclusive(false);
		toolsBar = buildToolsBar();
		buildExtraSections();

		JPanel picture = new JPanel(new MigLayout("insets 0, wrap 1, gapy 6, hidemode 3", "[grow,fill,shrink]", "[][grow,fill,shrink]"));
		picture.setOpaque(false);
		picture.add(toolsBar, "wmin 0");
		picture.add(canvas, "grow, wmin 0, hmin 0");
		picture.setMinimumSize(new java.awt.Dimension(420, 0)); // the tool bar stays whole
		JPanel side = buildSidebar();
		java.awt.Font font = UiScaleManager.derived(javax.swing.UIManager.getFont("Label.font"));
		int sideWidth = readOnly ? 270 : Math.max(340, font == null ? 0 : font.getSize() * 24);
		add(new SidebarSplit(picture, side, sideWidth), "cell 0 0, grow, wmin 0, hmin 0");

		JPanel status = new JPanel(new MigLayout("insets 0, gapx 16", "[grow,fill,shrink][][]", "[]"));
		status.setOpaque(false);
		status.add(lblStatus, "wmin 0");
		status.add(lblPixel);
		status.add(lblZoom);
		add(status, "cell 0 1, growx, wmin 0");

		canvas.setPixelListener(lblPixel::setText);
		canvas.setZoomListener(lblZoom::setText);
		canvas.setCropOverlay(new ImageCanvas.CropOverlay() {
			@Override
			public double[] rect() {
				BufferedImage shown = canvas.getImage();
				if (!cropEditing || shown == null) {
					return null;
				}
				int[] r = ImageEdit.cropRect(shown.getWidth(), shown.getHeight(), settings);
				return new double[] {r[0] / (double) shown.getWidth(), r[1] / (double) shown.getHeight(),
						(r[0] + r[2]) / (double) shown.getWidth(), (r[1] + r[3]) / (double) shown.getHeight()};
			}

			@Override
			public void dragged(double[] rect, boolean finished) {
				settingsPanel.applyCropRect(rect);
				onSettingsChanged();
			}
		});


		historyTimer.setRepeats(false);
		previewTimer = new Timer(PREVIEW_DELAY_MS, e -> renderPreview());
		previewTimer.setRepeats(false);
		previewTimer.setInitialDelay(PREVIEW_DELAYS[previewQuality]);
		estimateTimer = new Timer(ESTIMATE_DELAY_MS, e -> renderEstimate());
		estimateTimer.setRepeats(false);
		settingsPanel.setCropEditListener(open -> {
			cropEditing = open && !settingsPanel.activeAnimations().contains(Animation.CROP);
			cropEditFingerprint = cropEditing ? fingerprintWithoutCrop() : null;
			previewTimer.stop();
			renderPreview();
			canvas.repaint();
		});

		if (readOnly) {
			modeListener = null;
		} else {
			modeListener = () -> SwingUtilities.invokeLater(this::applyMode);
			StudioMode.addListener(modeListener);
		}
		applyMode();
		bindKeys();
		if (!readOnly) {
			settingsPanel.enableAnimations(this::animationsChanged, this::animationPosition);
		}

		if (imageFile != null) {
			loadFile(imageFile);
		}
	}

	// ------------------------------------------------------------------ UI

	private JPanel buildToolsBar() {
		final JPanel bar = new JPanel(new MigLayout("insets 0, gapx 4, hidemode 3", "", "[]"));
		bar.setOpaque(false);
		bar.add(tool("Fit", null, "Fit the image in the window (F)", () -> canvas.fit()));
		bar.add(tool("100%", null, "Actual size, one image pixel per screen pixel (1)", () -> canvas.actualSize()));
		bar.add(tool("-", null, "Zoom out (Ctrl+-)", () -> canvas.zoomBy(1 / 1.25, null)));
		bar.add(tool("+", null, "Zoom in (Ctrl++)", () -> canvas.zoomBy(1.25, null)));
		bar.add(tool(I18n.t("gui.full_screen"), null, I18n.t("gui.full_screen_tip"), this::openFullScreen));
		bar.add(new javax.swing.JSeparator(javax.swing.SwingConstants.VERTICAL), "growy, gapx 6 6, hmin 16");
		bar.add(tool("Copy", ToolIcons.Kind.COPY, "Copy the image shown to the clipboard (Ctrl+C)", this::copyToClipboard));
		if (!readOnly) {
			bar.add(tool("Paste", ToolIcons.Kind.PASTE, "Open the image in the clipboard (Ctrl+V)", this::pasteFromClipboard));
			btnCompare = new javax.swing.JToggleButton("Original");
			btnCompare.putClientProperty("JButton.buttonType", "toolBarButton");
			btnCompare.setMargin(new java.awt.Insets(3, 5, 3, 5));
			btnCompare.setToolTipText(I18n.t("gui.show_the_image_without_the_pending"));
			ToolStyle.hand(btnCompare);
			btnCompare.addActionListener(e -> {
				comparing = btnCompare.isSelected();
				if (base != null) {
					canvas.setImage(comparing ? base : current(), false);
				}
			});
			bar.add(btnCompare, "gapleft 4");
		}
		bar.add(new JLabel(), "growx, pushx, wmin 0");
		final JLabel caption = ToolStyle.mutedLabel(I18n.t("common.background"));
		bar.add(caption);
		final JComboBox<String> background = new JComboBox<String>(new String[] {"Checker", "Dark", "Gray", "Light", "Black", "White"});
		ToolStyle.hand(background);
		background.setToolTipText("Background behind the image");
		background.addActionListener(e -> canvas.setBackgroundStyle((String) background.getSelectedItem()));
		bar.add(background, "wmin 0");
		final JComboBox<String> quality = new JComboBox<String>(new String[] { I18n.t("studio.quality_fast"), I18n.t("studio.quality_balanced"), I18n.t("studio.quality_sharp") });
		quality.setName("previewQuality");
		quality.setSelectedIndex(previewQuality);
		quality.setToolTipText(I18n.t("studio.quality_tip"));
		ToolStyle.hand(quality);
		quality.addActionListener(e -> setPreviewQuality(quality.getSelectedIndex()));
		if (!readOnly) {
			bar.add(quality, "wmin 0");
		}
		bar.add(GuideHelp.button(GuideAnchors.IMAGE_STUDIO));
		// narrow window or tab: the background choice gives way, the bar never overflows
		bar.addComponentListener(new java.awt.event.ComponentAdapter() {
			@Override
			public void componentResized(java.awt.event.ComponentEvent e) {
				int width = bar.getWidth();
				caption.setVisible(width > 900); // before the list gets cut
				background.setVisible(width > 420);
				quality.setVisible(width > 560);
			}
		});
		return bar;
	}

	/** Faster look at big pictures and heavy effects, or the full render at once */
	private void setPreviewQuality(int quality) {
		if (quality < 0 || quality >= DRAFT_SIDES.length || quality == previewQuality) {
			return;
		}
		previewQuality = quality;
		previewTimer.setInitialDelay(PREVIEW_DELAYS[quality]);
		previewTimer.restart();
		renderDraft();
	}

	private JButton tool(String text, ToolIcons.Kind icon, String tooltip, final Runnable run) {
		JButton button = ToolStyle.button(text, icon, tooltip);
		button.putClientProperty("JButton.buttonType", "toolBarButton");
		button.setMargin(new java.awt.Insets(3, 5, 3, 5));
		button.addActionListener(e -> run.run());
		return button;
	}

	/** Right column: the edit panel and the actions (studio), or details and the way to the studio (read-only viewer) */
	private JPanel buildSidebar() {
		JPanel side = new JPanel(new MigLayout("insets 0, wrap 1, gapy 8, hidemode 3", "[grow,fill]", "[grow,fill][]"));
		side.setOpaque(false);
		if (readOnly) {
			JPanel holder = new ImageSettingsPanel.ScrollableHolder(new MigLayout("insets 0 0 0 6, aligny top", "[grow,fill]", ""));
			holder.setOpaque(false);
			holder.add(infoAccordion, "growx");
			JScrollPane scroll = new JScrollPane(holder, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
			scroll.setBorder(null);
			scroll.setOpaque(false);
			scroll.getViewport().setOpaque(false);
			scroll.getVerticalScrollBar().setUnitIncrement(16);
			side.add(scroll, "grow");
			JButton edit = ToolStyle.accent(ToolStyle.button(I18n.t("gui.edit_in_image_studio"), null, "Open this image in the Image Studio window: edits, filters, resize and export"), ToolStyle.BLUE);
			edit.setEnabled(file != null);
			edit.addActionListener(e -> {
				ImageViewerFrame.loadIntoLastExistingInstance(file);
				// the tab stays open: the studio window opens in front of it, no question asked
			});
			side.add(edit, "growx, hmin 32");
		} else {
			side.add(settingsPanel, "grow");
			side.add(buildActions(), "growx");
		}
		return side;
	}

	private JPanel buildActions() {
		JPanel actions = new JPanel(new MigLayout("insets 0, gapx 6, gapy 6", "[grow,fill,sg a][grow,fill,sg a]", ""));
		actions.setOpaque(false);
		actions.add(new javax.swing.JSeparator(), "span 2, growx, wrap");
		JButton export = ToolStyle.accent(ToolStyle.button(I18n.t("gui.export"), null, "Write the result in any format, with the quality set above (Ctrl+Shift+S)"), ToolStyle.GREEN);
		exportKind = new JComboBox<String>(new String[] { I18n.t("anim.kind_image"), I18n.t("anim.kind_animation") });
		exportKind.setName("exportKind");
		exportKind.setToolTipText(I18n.t("anim.kind_tip"));
		ToolStyle.hand(exportKind);
		export.addActionListener(e -> {
			if (exportKind.getSelectedIndex() == 1) {
				exportAnimation();
			} else {
				exportAs();
			}
		});
		JPanel exportRow = new JPanel(new MigLayout("insets 0, gapx 4", "[grow,fill][]", "[32::,fill]"));
		exportRow.setOpaque(false);
		exportRow.add(export, "hmin pref");
		exportRow.add(exportKind, "hmin pref");
		actions.add(exportRow, "span 2, growx, wrap");
		btnApply = ToolStyle.button(I18n.t("gui.apply"), null, "Bake the adjustments, filters, rotation and resize in the image (with undo)");
		btnApply.addActionListener(e -> applyEdits());
		btnUndo = ToolStyle.button(I18n.t("gui.undo"), null, "Undo the last change (Ctrl+Z)");
		btnUndo.addActionListener(e -> undoLast());
		btnRedo = ToolStyle.button(I18n.t("misc.redo"), null, "Redo the change just undone (Ctrl+Y)");
		btnRedo.addActionListener(e -> redoLast());
		btnRevert = ToolStyle.button(I18n.t("gui.revert"), null, "Discard every edit and reload the original image");
		btnRevert.addActionListener(e -> revertToOriginal());
		actions.add(btnApply, "wmin 0");
		actions.add(btnRevert, "wmin 0, wrap");
		actions.add(btnUndo, "wmin 0");
		actions.add(btnRedo, "wmin 0");
		for (JButton b : new JButton[] { btnApply, btnUndo, btnRedo, btnRevert }) {
			b.setMargin(new java.awt.Insets(2, 2, 2, 2)); // three in a narrow column: room for longer languages
		}
		updateActions();
		return actions;
	}

	/** Apply, Undo and Revert are on only when they have something to do */
	private void updateActions() {
		if (btnApply == null) {
			return;
		}
		btnApply.setEnabled(base != null && !settings.isIdentity());
		btnUndo.setEnabled(!undo.isEmpty() || historyTimer.isRunning());
		btnRedo.setEnabled(!redo.isEmpty());
		btnRevert.setEnabled(original != null && (base != original || !settings.isIdentity()));
	}

	// ------------------------------------------------------------------ animations

	private double animationPosition() {
		if (!animationTimer.isRunning()) {
			return animationStoppedAt;
		}
		long loop = (long) AnimationRenderer.CYCLE_MS * settingsPanel.animationPeriod();
		return (System.currentTimeMillis() - animationStart) % loop / (double) loop;
	}

	private void animationsChanged() {
		java.util.Set<Animation> active = settingsPanel.activeAnimations();
		// an animated crop is seen on the result, not as a rectangle to drag
		boolean editing = settingsPanel.isCropEditing() && !active.contains(Animation.CROP);
		if (editing != cropEditing) {
			cropEditing = editing;
			cropEditFingerprint = editing ? fingerprintWithoutCrop() : null;
			previewTimer.restart();
		}
		if (active.isEmpty()) {
			animationStoppedAt = animationPosition();
			animationTimer.stop();
			animationFrame = null;
			animationRenderer = null;
			animationKey = null;
			animationSource = null;
			canvas.setDraft(null);
			if (fullScreen != null && fullScreen.isDisplayable()) {
				fullScreen.showFrame(null);
			}
			previewTimer.restart();
		} else if (!animationTimer.isRunning()) {
			animationStart = System.currentTimeMillis();
			animationTimer.start();
		}
		updateActions();
	}

	/** One frame at a time, from a small copy of the picture: the settings are not touched */
	private void animationTick() {
		if (!isDisplayable()) {
			animationTimer.stop();
			return;
		}
		if (animationBusy || exportingAnimation || base == null || cropEditing || comparing || !isShowing()) {
			return;
		}
		final BufferedImage source = base;
		final java.util.Set<Animation> active = settingsPanel.activeAnimations();
		final ImageSettings snapshot = settings.copy();
		final java.util.Map<Animation, AnimationStyle> styles = settingsPanel.animationStyles();
		final int side = animationSide();
		final String key = ImageSettingsStore.fingerprint(snapshot) + active + styles + side;
		final AnimationRenderer known = source == animationSource && key.equals(animationKey) ? animationRenderer : null;
		final double position = animationPosition();
		animationBusy = true;
		new SwingWorker<BufferedImage, Void>() {
			private AnimationRenderer renderer;

			@Override
			protected BufferedImage doInBackground() {
				renderer = known != null ? known : new AnimationRenderer(source, snapshot, active, side, null, styles);
				return renderer.frame(position);
			}

			@Override
			protected void done() {
				animationBusy = false;
				try {
					BufferedImage frame = get();
					if (animationTimer.isRunning() && base == source && !cropEditing && !comparing) {
						animationRenderer = renderer;
						animationKey = key;
						animationSource = source;
						animationFrame = frame;
						canvas.setDraft(frame);
						if (fullScreen != null) {
							if (fullScreen.isDisplayable()) {
								fullScreen.showFrame(frame);
							} else {
								fullScreen = null;
							}
						}
					}
				} catch (Exception e) {
					logger.error("Animation preview failed", e);
					settingsPanel.stopAnimations();
				}
			}
		}.execute();
	}

	private void exportAnimation() {
		if (base == null) {
			return;
		}
		java.util.Set<Animation> available = java.util.EnumSet.noneOf(Animation.class);
		for (Animation animation : Animation.values()) {
			if (StudioMode.current().atLeast(animation.minimumMode)) {
				available.add(animation);
			}
		}
		exportingAnimation = true;
		try {
			new AnimationExportDialog(SwingUtilities.getWindowAncestor(this), base, settings.copy(), available, settingsPanel.animationStyles(), file)
					.setVisible(true);
		} finally {
			exportingAnimation = false;
		}
	}

	private void addInfoSection(String title, JComponent content, StudioMode minimumMode, boolean expanded) {
		if (readOnly) {
			infoAccordion.addSection(title, content, StudioMode.BASIC, expanded);
		} else {
			settingsPanel.addExtraSection(title, content, minimumMode, expanded);
		}
	}

	private void buildExtraSections() {
		JPanel details = new JPanel(new MigLayout("insets 0, wrap 1, gapy 6", "[grow,fill]", ""));
		details.setOpaque(false);
		lblInfo.setFont(ToolStyle.mono(-1f));
		details.add(lblInfo, "wmin 0");
		details.add(histogram, "h 90!");
		JButton metadata = ToolStyle.button(I18n.t("gui.image_metadata"), null, "Format and metadata read by ImageIO");
		metadata.addActionListener(e -> showMetadata());
		details.add(metadata);
		btnPsdSettings = ToolStyle.button("Camera Raw settings of the PSD...", null, "The XMP of this Photoshop file holds Camera Raw settings: read them as Image Studio settings");
		btnPsdSettings.setVisible(false);
		btnPsdSettings.addActionListener(e -> usePsdSettings());
		if (!readOnly) {
			details.add(btnPsdSettings);
		}
		addInfoSection("Details & histogram", details, StudioMode.NERD, true);

		JPanel view = new JPanel(new MigLayout("insets 0, wrap 1, gapy 4", "[grow,fill]", ""));
		view.setOpaque(false);
		final JComboBox<String> interpolation = new JComboBox<String>(new String[] {"Smooth (bilinear)", "Best (bicubic)", "Pixels (nearest)"});
		ToolStyle.hand(interpolation);
		interpolation.addActionListener(e -> canvas.setInterpolation(interpolation.getSelectedIndex()));
		view.add(interpolation, "wmin 0");
		final JCheckBox grid = new JCheckBox("Pixel grid (800% zoom and up)");
		ToolStyle.hand(grid);
		grid.addActionListener(e -> canvas.setGrid(grid.isSelected()));
		view.add(grid, "wmin 0");
		addInfoSection("View", view, StudioMode.NERD, true);
		addMetadataSection();
	}

	private void applyMode() {
		if (readOnly) {
			toolsBar.setVisible(true);
			lblPixel.setVisible(true);
			canvas.setPixelReadout(true);
			return;
		}
		StudioMode mode = StudioMode.current();
		toolsBar.setVisible(mode != StudioMode.BASIC);
		lblPixel.setVisible(mode != StudioMode.BASIC);
		canvas.setPixelReadout(mode != StudioMode.BASIC);
		settingsPanel.applyMode(mode);
		revalidate();
	}

	/** Full screen preview of the image shown (window or tab): zoom, rotation and pin in a menu that hides by itself */
	private void openFullScreen() {
		BufferedImage shown = canvas.getImage();
		if (shown != null) {
			fullScreen = ImageFullScreenView.show(SwingUtilities.getWindowAncestor(this), shown);
		}
	}

	private void bindKeys() {
		key(java.awt.event.KeyEvent.VK_F, 0, "fit", () -> canvas.fit());
		key(java.awt.event.KeyEvent.VK_F11, 0, "fullscreen", this::openFullScreen);
		key(java.awt.event.KeyEvent.VK_1, 0, "actual", () -> canvas.actualSize());
		key(java.awt.event.KeyEvent.VK_EQUALS, ShortcutKeys.MENU_DOWN_MASK, "zin", () -> canvas.zoomBy(1.25, null));
		key(java.awt.event.KeyEvent.VK_ADD, ShortcutKeys.MENU_DOWN_MASK, "zin2", () -> canvas.zoomBy(1.25, null));
		key(java.awt.event.KeyEvent.VK_MINUS, ShortcutKeys.MENU_DOWN_MASK, "zout", () -> canvas.zoomBy(1 / 1.25, null));
		key(java.awt.event.KeyEvent.VK_SUBTRACT, ShortcutKeys.MENU_DOWN_MASK, "zout2", () -> canvas.zoomBy(1 / 1.25, null));
		key(java.awt.event.KeyEvent.VK_C, ShortcutKeys.MENU_DOWN_MASK, "copy", this::copyToClipboard);
		if (readOnly) {
			return;
		}
		key(java.awt.event.KeyEvent.VK_B, 0, "compare", () -> btnCompare.doClick(0));
		key(java.awt.event.KeyEvent.VK_R, 0, "rotR", () -> settingsPanel.rotate(90));
		key(java.awt.event.KeyEvent.VK_L, 0, "rotL", () -> settingsPanel.rotate(270));
		key(java.awt.event.KeyEvent.VK_H, 0, "flipH", () -> settingsPanel.flip(true));
		key(java.awt.event.KeyEvent.VK_V, 0, "flipV", () -> settingsPanel.flip(false));
		key(java.awt.event.KeyEvent.VK_V, ShortcutKeys.MENU_DOWN_MASK, "paste", this::pasteFromClipboard);
		key(java.awt.event.KeyEvent.VK_Z, ShortcutKeys.MENU_DOWN_MASK, "undo", this::undoLast);
		key(java.awt.event.KeyEvent.VK_Y, ShortcutKeys.MENU_DOWN_MASK, "redo", this::redoLast);
		key(java.awt.event.KeyEvent.VK_Z, ShortcutKeys.MENU_DOWN_MASK | java.awt.event.InputEvent.SHIFT_DOWN_MASK, "redo2", this::redoLast);
		// the history works wherever the focus is in the studio window, also after a click outside the panel
		for (String history : new String[] {"undo", "redo", "redo2"}) {
			for (KeyStroke stroke : getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).keys()) {
				if (history.equals(getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(stroke))) {
					getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(stroke, history);
				}
			}
		}
		key(java.awt.event.KeyEvent.VK_S, ShortcutKeys.MENU_DOWN_MASK, "save", () -> save());
		key(java.awt.event.KeyEvent.VK_S, ShortcutKeys.MENU_DOWN_MASK | java.awt.event.InputEvent.SHIFT_DOWN_MASK, "export", this::exportAs);
	}

	private void key(int code, int modifiers, String name, final Runnable run) {
		getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(code, modifiers), name);
		getActionMap().put(name, new AbstractAction() {
			private static final long serialVersionUID = 1L;

			@Override
			public void actionPerformed(java.awt.event.ActionEvent e) {
				Component focus = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
				if (modifiers == 0 && focus instanceof javax.swing.text.JTextComponent) {
					return;
				}
				run.run();
			}
		});
	}

	// ------------------------------------------------------------------ loading

	private void loadFile(final File source) {
		lblStatus.setText("Loading " + source.getName() + "...");
		new SwingWorker<BufferedImage, Void>() {
			@Override
			protected BufferedImage doInBackground() throws Exception {
				if (PsdReader.isPsd(source)) {
					psdInfo = PsdReader.read(source);
					return psdInfo.image;
				}
				return ImageEdit.read(source);
			}

			@Override
			protected void done() {
				try {
					BufferedImage read = get();
					if (read == null) {
						throw new IOException(I18n.fmt("app.img_format_unsupported", fileExtension(source)));
					}
					canvas.setMessage(null);
					setBaseImage(read, true);
					original = read;
					resetHistory();
					String ext = fileExtension(source);
					if (ImageEdit.writableFormats().contains(ext)) {
						settings.format = ext;
						settingsPanel.syncFromSettings();
					}
					refreshInfo();
					refreshMetadataSummary();
					if (psdInfo != null) {
						if (!psdInfo.note.isEmpty()) {
							lblStatus.setText(lblStatus.getText() + "  -  " + psdInfo.note.split("\n")[0]);
						}
						if (btnPsdSettings != null) {
							btnPsdSettings.setVisible(psdInfo.hasCameraRaw());
						}
					}
				} catch (Exception e) {
					logger.error("Cannot load image " + source, e);
					canvas.setImage(null, true);
					String why = e.getCause() != null && e.getCause().getMessage() != null ? e.getCause().getMessage() : e.getMessage();
					canvas.setMessage(I18n.t("app.img_cannot_show") + "\n" + (why == null ? "" : I18n.tr(why)));
					lblStatus.setText("Cannot load the image: " + source.getName());
				}
			}
		}.execute();
	}

	private static String fileExtension(File f) {
		String name = f.getName().toLowerCase(Locale.ROOT);
		int dot = name.lastIndexOf('.');
		String ext = dot < 0 ? "" : name.substring(dot + 1);
		return ext.equals("jpeg") ? "jpg" : ext.equals("tif") ? "tiff" : ext;
	}

	private void setBaseImage(BufferedImage image, boolean refit) {
		base = image;
		preview = null;
		settingsPanel.setBaseSize(image.getWidth(), image.getHeight());
		if (!readOnly) {
			settingsPanel.setThumbnailSource(image);
		}
		canvas.setImage(image, refit);
		histogram.setImage(image);
		scheduleEstimate();
		refreshInfo();
		fireChanged();
	}

	/** The image as it would be exported: base with the pending edits */
	private BufferedImage current() {
		return preview != null ? preview : base;
	}

	private void refreshInfo() {
		BufferedImage shown = current();
		if (shown == null) {
			lblInfo.setText("-");
			return;
		}
		int w = shown.getWidth();
		int h = shown.getHeight();
		String size = file != null ? ConversionUtils.coolFileSize(file) : "-";
		lblInfo.setText("<html>" + w + " x " + h + " px (" + String.format(Locale.ROOT, "%.2f", w * (double) h / 1e6) + " MP)<br>"
				+ "File: " + (file != null ? fileExtension(file).toUpperCase(Locale.ROOT) : "-") + ", " + size + "<br>"
				+ "Alpha: " + (shown.getColorModel().hasAlpha() ? "yes" : "no") + ", " + shown.getColorModel().getPixelSize() + " bit<br>"
				+ (isModified() ? "<font color='#d68c26'>edited, not saved</font>" : "unchanged") + "</html>");
		lblStatus.setText((file != null ? file.getName() : title) + "  -  " + w + " x " + h + " px  -  " + size);
	}

	// ------------------------------------------------------------------ preview

	private String fingerprintWithoutCrop() {
		ImageSettings copy = settings.copy();
		copy.resetCrop();
		return ImageSettingsStore.fingerprint(copy);
	}

	private void onSettingsChanged() {
		if (!restoring && !readOnly && committed != null) {
			historyTimer.restart();
		}
		if (cropEditing) {
			// the crop is drawn live on the canvas: the image itself is rendered again only when something else changes
			canvas.repaint();
			String fp = fingerprintWithoutCrop();
			if (!fp.equals(cropEditFingerprint)) {
				cropEditFingerprint = fp;
				previewTimer.restart();
			}
			refreshInfo();
			scheduleEstimate();
			fireChanged();
			return;
		}
		previewTimer.restart();
		renderDraft();
		scheduleEstimate();
		fireChanged();
		}

		private void renderDraft() {
			// psychedelia even on small pictures; any other edit only on big ones, when fast or balanced is chosen. While animating the
			// controls never stop, so the full render does not start
			if (base == null || cropEditing || comparing || animationTimer.isRunning()) {
				return;
			}
			boolean big = previewQuality < 2 && Math.max(base.getWidth(), base.getHeight()) > draftSide() && !settings.isIdentity();
			if (!settings.hasPsychedelia() && !big) {
				return;
			}
			if (drafting) {
				draftAgain = true;
				return;
			}
			drafting = true;
			final BufferedImage source = base;
			final double ratio = Math.min(1.0, draftSide() / (double) Math.max(source.getWidth(), source.getHeight()));
			final ImageSettings snapshot = settings.copy();
			// sizes in pixels follow the smaller picture; resizing is left to the full render
			snapshot.resizeMode = ImageSettings.ResizeMode.NONE;
			snapshot.blur = (int) Math.round(snapshot.blur * ratio);
			snapshot.borderWidth = (int) Math.round(snapshot.borderWidth * ratio);
			new SwingWorker<BufferedImage, Void>() {
				@Override
				protected BufferedImage doInBackground() {
					if (draftOf != source) {
						BufferedImage small = new BufferedImage(Math.max(1, (int) Math.round(source.getWidth() * ratio)),
								Math.max(1, (int) Math.round(source.getHeight() * ratio)), BufferedImage.TYPE_INT_ARGB);
						Graphics2D g = small.createGraphics();
						g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
						g.drawImage(source, 0, 0, small.getWidth(), small.getHeight(), null);
						g.dispose();
						draftSource = small;
						draftOf = source;
					}
					return ImageEdit.apply(draftSource, snapshot);
				}

				@Override
				protected void done() {
					drafting = false;
					try {
						// only while the full picture is behind the controls
						if (base == source && (previewTimer.isRunning() || rendering)) {
							canvas.setDraft(get());
						}
					} catch (Exception e) {
						logger.error("Live preview failed", e);
					}
					if (draftAgain) {
						draftAgain = false;
						renderDraft();
					}
				}
			}.execute();
		}

		private void renderPreview() {
		if (base == null) {
			return;
		}
		if (rendering) {
			previewSequence++; // what is being rendered is already old
			renderAgain = true;
			return;
		}
		final BufferedImage source = base;
		final ImageSettings snapshot = settings.copy();
		final boolean editingCrop = cropEditing;
		if (editingCrop) {
			// crop is applied first in the pipeline: show the image before it, so the rectangle matches what will be cut
			snapshot.resetCrop();
			snapshot.straighten = 0;
			snapshot.rotation = 0;
			snapshot.flipH = false;
			snapshot.flipV = false;
		}
		final int sequence = ++previewSequence;
		if (snapshot.isIdentity()) {
			preview = null;
			canvas.setImage(base, false);
			refreshInfo();
			return;
		}
		rendering = true;
		new SwingWorker<BufferedImage, Void>() {
			@Override
			protected BufferedImage doInBackground() {
				return ImageEdit.apply(source, snapshot);
			}

			@Override
			protected void done() {
				rendering = false;
				if (renderAgain) {
					renderAgain = false;
					renderPreview();
					return;
				}
				if (sequence != previewSequence) {
					return; // a newer render is on its way
				}
				try {
					BufferedImage result = get();
					if (editingCrop != cropEditing) {
						return;
					}
					if (editingCrop) {
						preview = null; // export and estimate must not use the image without crop
						canvas.setImage(comparing ? base : result, false);
						return;
					}
					preview = result;
					canvas.setImage(comparing ? base : preview, false);
					if (!comparing && animationTimer.isRunning()) {
						canvas.setDraft(animationFrame); // no flash of the still picture
					}
					histogram.setImage(preview);
					refreshInfo();
				} catch (Exception e) {
					logger.error("Preview failed", e);
					Throwable cause = e;
					while (cause.getCause() != null) {
						cause = cause.getCause();
					}
					lblStatus.setText(cause instanceof OutOfMemoryError ? I18n.t("err.out_of_memory") : "Preview failed: " + cause.getMessage());
				}
			}
		}.execute();
	}

	private void scheduleEstimate() {
		if (readOnly) {
			return;
		}
		estimateTimer.restart();
	}

	/** Estimated size of the exported file, encoded in the background */
	private void renderEstimate() {
		if (rendering || previewTimer.isRunning()) {
			estimateTimer.restart(); // the picture is still on its way: encoding it now would slow both down
			return;
		}
		final BufferedImage shown = current();
		if (shown == null) {
			return;
		}
		final ImageSettings snapshot = settings.copy();
		final int sequence = ++estimateSequence;
		settingsPanel.setEstimate("Estimating file size...");
		new SwingWorker<Integer, Void>() {
			@Override
			protected Integer doInBackground() throws Exception {
				ByteArrayOutputStream out = new ByteArrayOutputStream();
				ImageEdit.write(shown, out, snapshot);
				return out.size();
			}

			@Override
			protected void done() {
				if (sequence != estimateSequence) {
					return;
				}
				try {
					settingsPanel.setEstimate("Output: " + shown.getWidth() + " x " + shown.getHeight() + " px, about " + ConversionUtils.coolFileSize((long) get()));
				} catch (Exception e) {
					settingsPanel.setEstimate("This format cannot be written: " + snapshot.format);
				}
			}
		}.execute();
	}

	// ------------------------------------------------------------------ edits

	/** Bakes the pending edits in the image; the output choices (format, quality) stay */
	public void applyEdits() {
		if (base == null || settings.isIdentity()) {
			return;
		}
		commit();
		// a preview still being rendered belongs to older values: then the edits are applied here
		boolean upToDate = preview != null && !rendering && !previewTimer.isRunning();
		BufferedImage result = upToDate ? preview : ImageEdit.apply(base, settings);
		previewSequence++;
		renderAgain = false;
		settings.resetEdits();
		settingsPanel.syncFromSettings();
		setBaseImage(result, false);
		commit();
	}

	// ------------------------------------------------------------------ history

	/** Records the current state, if it differs from the last recorded one */
	private void commit() {
		historyTimer.stop();
		if (base == null || committed == null) {
			return;
		}
		Step now = new Step(base, settings);
		if (now.image == committed.image && now.fingerprint.equals(committed.fingerprint)) {
			updateActions(); // only a setting of the export changed: nothing to undo
			return;
		}
		undo.addLast(committed);
		committed = now;
		redo.clear();
		trimHistory();
		updateActions();
	}

	/** The oldest steps go first: too many, or holding too many different images */
	private void trimHistory() {
		while (undo.size() > MAX_STEPS) {
			undo.removeFirst();
		}
		java.util.Set<BufferedImage> images = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<BufferedImage, Boolean>());
		for (java.util.Iterator<Step> newest = undo.descendingIterator(); newest.hasNext();) {
			Step step = newest.next();
			if (step.image != base) {
				images.add(step.image);
			}
			if (images.size() > MAX_UNDO) {
				newest.remove();
			}
		}
	}

	private void resetHistory() {
		historyTimer.stop();
		undo.clear();
		redo.clear();
		committed = base == null ? null : new Step(base, settings);
		updateActions();
	}

	public void undoLast() {
		commit(); // a change still waiting is the one to undo
		if (undo.isEmpty()) {
			return;
		}
		redo.addLast(committed);
		show(undo.removeLast());
	}

	public void redoLast() {
		commit();
		if (redo.isEmpty()) {
			return;
		}
		undo.addLast(committed);
		show(redo.removeLast());
	}

	/** Brings back a step: the controls and, if it changes, the image */
	private void show(Step step) {
		committed = step;
		restoring = true;
		try {
			ImageSettings restored = step.settings.copy();
			restored.format = settings.format;
			restored.quality = settings.quality;
			restored.progressive = settings.progressive;
			restored.background = settings.background;
			settings.set(restored);
			settingsPanel.syncFromSettings();
			if (base != step.image) {
				setBaseImage(step.image, false);
			}
			previewTimer.stop();
			renderPreview();
			scheduleEstimate();
				fireChanged();
				committed = new Step(base, settings); // what the controls really hold now
			} finally {
				restoring = false;
		}
	}

	public void revertToOriginal() {
		if (original == null) {
			return;
		}
		settings.resetEdits();
		settingsPanel.syncFromSettings();
		setBaseImage(original, false);
		resetHistory();
	}

	@Override
	public boolean supportsEditHistory() {
		return !readOnly;
	}

	@Override
	public void undo() {
		undoLast();
	}

	@Override
	public void redo() {
		redoLast();
	}

	// ------------------------------------------------------------------ clipboard, files

	private void copyToClipboard() {
		final BufferedImage shown = current();
		if (shown == null) {
			return;
		}
		try {
			java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new Transferable() {
				@Override
				public DataFlavor[] getTransferDataFlavors() {
					return new DataFlavor[] {DataFlavor.imageFlavor};
				}

				@Override
				public boolean isDataFlavorSupported(DataFlavor flavor) {
					return DataFlavor.imageFlavor.equals(flavor);
				}

				@Override
				public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
					if (!isDataFlavorSupported(flavor)) {
						throw new UnsupportedFlavorException(flavor);
					}
					return shown;
				}
			}, null);
			lblStatus.setText(I18n.t("gui.image_copied_to_the_clipboard"));
		} catch (IllegalStateException e) {
			lblStatus.setText(I18n.t("gui.the_clipboard_is_busy_try_again"));
		}
	}

	private void pasteFromClipboard() {
		try {
			Transferable data = java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().getContents(null);
			if (data != null && data.isDataFlavorSupported(DataFlavor.imageFlavor)) {
				if (!confirmClose(this)) { // it takes the place of the open picture, without undo
					return;
				}
				java.awt.Image image = (java.awt.Image) data.getTransferData(DataFlavor.imageFlavor);
				BufferedImage buffered = new BufferedImage(image.getWidth(null), image.getHeight(null), BufferedImage.TYPE_INT_ARGB);
				Graphics2D g = buffered.createGraphics();
				g.drawImage(image, 0, 0, null);
				g.dispose();
				file = null;
				pasted = true;
				title = "Clipboard image";
				original = buffered;
				settings.resetEdits();
				settingsPanel.syncFromSettings();
				setBaseImage(buffered, true);
				resetHistory();
			} else {
				lblStatus.setText(I18n.t("gui.no_image_in_the_clipboard"));
			}
		} catch (Exception e) {
			logger.error("Cannot paste the clipboard image", e);
			lblStatus.setText("Cannot read the clipboard image");
		}
	}

	/** Writes the shown result to a file chosen by the user, in the format of the export settings */
	/** Returns true only if the image was written */
	public boolean exportAs() {
		BufferedImage result;
		try {
			result = currentResult();
		} catch (OutOfMemoryError e) {
			logger.error("Cannot export the image", e);
			lblStatus.setText("Cannot export the image: " + e.getMessage());
			return false;
		}
		if (result == null) {
			return false;
		}
		NativeFileChooser chooser = new NativeFileChooser();
		String baseName = file != null ? file.getName().replaceAll("\\.[^.]+$", "") : "image";
		File dir = file != null ? file.getParentFile() : new File(".");
		chooser.setSelectedFile(new File(dir, baseName + "_edit." + settings.format));
		chooser.setDialogTitle("Export image");
		if (chooser.showSaveDialog(this) != NativeFileChooser.APPROVE_OPTION || chooser.getSelectedFile() == null) {
			return false; // cancelled by user
		}
		File target = chooser.getSelectedFile();
		String chosenExt = fileExtension(target);
		ImageSettings out = settings.copy();
		if (ImageEdit.writableFormats().contains(chosenExt)) {
			out.format = chosenExt; // the extension typed by the user wins
		} else {
			target = new File(target.getParentFile(), target.getName() + "." + settings.format);
		}
		target = SaveTarget.confirm(this, target);
		if (target == null) {
			return false;
		}
		try {
			ImageEdit.write(result, target, out);
			exported = new Step(base, settings);
			lblStatus.setText("Exported: " + target.getAbsolutePath() + " (" + ConversionUtils.coolFileSize(target) + ")");
			return true;
		} catch (IOException | OutOfMemoryError e) {
			logger.error("Cannot export the image", e);
			lblStatus.setText("Cannot export the image: " + e.getMessage());
			return false;
		}
	}

	/** Base image with every pending edit, rendered now (the preview may still be on its way) */
	/** The picture with the edits, as it would be exported; null while it is loading */
	public BufferedImage currentResult() {
		if (base == null) {
			return null;
		}
		return settings.isIdentity() ? base : ImageEdit.apply(base, settings);
	}

	/** Accordion section "Metadata": what the file carries that can be removed, and the same removal tools as the window header */
	private void addMetadataSection() {
		JPanel meta = new JPanel(new MigLayout("insets 0, wrap 1, gapy 4", "[grow,fill]", ""));
		meta.setOpaque(false);
		lblMetaSummary = new JLabel("-");
		lblMetaSummary.setFont(ToolStyle.font(-1f, java.awt.Font.PLAIN));
		meta.add(lblMetaSummary, "wmin 0");
		JButton show = ToolStyle.button(I18n.t("gui.show_all_metadata"), null, "Every tag the file carries (you can also clean from there)");
		show.addActionListener(e -> showMetadata());
		JButton copy = ToolStyle.button(I18n.t("gui.save_a_clean_copy"), null, "A copy of the file without metadata; the original stays");
		copy.addActionListener(e -> saveCleanCopy());
		JButton remove = ToolStyle.button("Remove from this file...", null, "Removes the metadata from the file itself (asks first)");
		remove.addActionListener(e -> cleanThisFile());
		JButton tool = ToolStyle.button(I18n.t("gui.cleaning_tool"), null, "Remove the metadata from many files: folders, filters, drag and drop");
		tool.addActionListener(e -> new MetadataCleanerDialog(SwingUtilities.getWindowAncestor(this), file).setVisible(true));
		for (JButton b : new JButton[] {show, copy, remove, tool}) {
			meta.add(b, "wmin 0");
		}
		addInfoSection("Metadata", meta, StudioMode.BASIC, false);
	}

	/** Fills the summary of the Metadata section in the background */
	private void refreshMetadataSummary() {
		if (lblMetaSummary == null || file == null) {
			return;
		}
		final File target = file;
		new SwingWorker<MetadataStripper.Result, Void>() {
			@Override
			protected MetadataStripper.Result doInBackground() throws Exception {
				return MetadataStripper.analyze(target);
			}

			@Override
			protected void done() {
				String text;
				try {
					MetadataStripper.Result r = get();
					if (!r.supported) {
						text = I18n.t("msg.format_not_cleanable");
					} else if (r.removed.isEmpty()) {
						text = I18n.t("msg.no_metadata");
					} else {
						StringBuilder t = new StringBuilder("<html><body style='width:190px'>");
						for (String item : r.removed) {
							t.append("&bull; ").append(MetadataStripper.inUserLanguage(item).replace("&", "&amp;").replace("<", "&lt;")).append("<br>");
						}
						text = t.append("</body></html>").toString();
					}
				} catch (Exception e) {
					text = I18n.t("msg.metadata_unreadable");
				}
				lblMetaSummary.setText(text);
			}
		}.execute();
	}

	/** Settings stored in the XMP of a PSD: read them (after a warning, the picture already contains these edits) */
	private void usePsdSettings() {
		if (psdInfo == null || !psdInfo.hasCameraRaw()) {
			return;
		}
		Object[] options = {"Cancel", "Read the settings"};
		int choice = JOptionPane.showOptionDialog(this, "<html>The merged picture of a Photoshop file already shows these Camera Raw edits:<br>applying them again would double the effect.<br>"
				+ "Use them to see what was done, or to copy the look to another image.</html>", "Camera Raw settings of the PSD", JOptionPane.DEFAULT_OPTION,
				JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
		if (choice != 1) {
			return;
		}
		try {
			settingsPanel.applyAdobeSettings(PhotoshopPresets.parseXmp(psdInfo.xmp), "Photoshop file " + (file != null ? file.getName() : ""));
		} catch (IOException e) {
			lblStatus.setText("Cannot read the Camera Raw settings: " + e.getMessage());
		}
	}

	private void showMetadata() {
		if (file == null) {
			return;
		}
		StringBuilder text = new StringBuilder();
		text.append("File: ").append(file.getAbsolutePath()).append('\n');
		MetadataStripper.Result removable = null;
		try {
			removable = MetadataStripper.analyze(file);
		} catch (IOException | RuntimeException e) {
			// shown below as not readable
		}
		if (removable != null && removable.supported) {
			text.append("\nRemovable metadata: ").append(removable.removed.isEmpty() ? "none" : "").append('\n');
			for (String item : removable.removed) {
				text.append("  - ").append(item).append('\n');
			}
		}
		if (PsdReader.isPsd(file)) {
			try {
				text.append('\n').append(PsdReader.readInfo(file).describe());
			} catch (IOException e) {
				text.append("\nPhotoshop information not readable: ").append(e.getMessage());
			}
		} else {
			try (ImageInputStream in = ImageIO.createImageInputStream(file)) {
				Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
				if (readers.hasNext()) {
					ImageReader reader = readers.next();
					text.append("\nFormat: ").append(reader.getFormatName()).append('\n');
					reader.setInput(in);
					javax.imageio.metadata.IIOMetadata meta = reader.getImageMetadata(0);
					if (meta != null) {
						for (String format : meta.getMetadataFormatNames()) {
							text.append("\n[").append(format).append("]\n");
							dump(meta.getAsTree(format), 0, text);
						}
					}
					reader.dispose();
				}
			} catch (Exception e) {
				text.append("\nMetadata not readable: ").append(e.getMessage());
			}
		}
		JTextArea area = new JTextArea(text.toString(), 22, 70);
		area.setEditable(false);
		area.setFont(ToolStyle.mono(0f));
		area.setCaretPosition(0);
		Object[] options = {"Save a clean copy...", "Remove from this file...", "Cleaning tool...", "Close"};
		int choice = JOptionPane.showOptionDialog(this, new JScrollPane(area), "Image metadata", JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, options, options[3]);
		if (choice == 0) {
			saveCleanCopy();
		} else if (choice == 1) {
			cleanThisFile();
		} else if (choice == 2) {
			new MetadataCleanerDialog(SwingUtilities.getWindowAncestor(this), file).setVisible(true);
		}
	}

	/** A copy of the file without metadata (everything, keeping the color profile and the orientation), the original stays */
	private void saveCleanCopy() {
		try {
			MetadataStripper.Result r = MetadataStripper.processFile(file, new MetadataStripper.Options());
			if (!r.supported) {
				JOptionPane.showMessageDialog(this, I18n.t("msg.metadata_needs_resave"), I18n.t("msg.clean_metadata"), JOptionPane.INFORMATION_MESSAGE);
				return;
			}
			NativeFileChooser chooser = new NativeFileChooser();
			String name = file.getName();
			int dot = name.lastIndexOf('.');
			chooser.setSelectedFile(new File(file.getParentFile(), (dot < 0 ? name : name.substring(0, dot)) + "_clean" + (dot < 0 ? "" : name.substring(dot))));
			chooser.setDialogTitle("Save a clean copy");
			if (chooser.showSaveDialog(this) != NativeFileChooser.APPROVE_OPTION || chooser.getSelectedFile() == null) {
				return;
			}
			File target = chooser.getSelectedFile();
			target = SaveTarget.confirm(this, target);
			if (target == null) {
				return;
			}
			MetadataStripper.writeSafely(r.changed() ? r.output : java.nio.file.Files.readAllBytes(file.toPath()), target);
			lblStatus.setText((r.changed() ? "Clean copy saved: " : "No metadata to remove, copy saved: ") + target.getAbsolutePath());
		} catch (IOException | RuntimeException e) {
			logger.error("Cannot save the clean copy", e);
			lblStatus.setText("Cannot save the clean copy: " + e.getMessage());
		}
	}

	/** Removes the metadata from the file itself, after a confirmation (cancel is the default) */
	private void cleanThisFile() {
		try {
			MetadataStripper.Result r = MetadataStripper.processFile(file, new MetadataStripper.Options());
			if (!r.supported) {
				JOptionPane.showMessageDialog(this, I18n.t("msg.metadata_needs_resave"), I18n.t("msg.clean_metadata"), JOptionPane.INFORMATION_MESSAGE);
				return;
			}
			if (!r.changed()) {
				JOptionPane.showMessageDialog(this, I18n.t("msg.metadata_nothing_to_remove"), I18n.t("msg.clean_metadata"), JOptionPane.INFORMATION_MESSAGE);
				return;
			}
			Object[] options = {"Cancel", "Remove the metadata"};
			int choice = JOptionPane.showOptionDialog(this, "<html>The metadata will be removed <b>from " + file.getName() + " itself</b> (the picture is not touched).<br>This cannot be undone.</html>",
					"Clean this file", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
			if (choice != 1) {
				return;
			}
			long modified = file.lastModified();
			MetadataStripper.writeSafely(r.output, file);
			file.setLastModified(modified);
			lblStatus.setText("Metadata removed from " + file.getName() + " (" + ConversionUtils.coolFileSize(file) + ")");
			refreshInfo();
			refreshMetadataSummary();
		} catch (IOException | RuntimeException e) {
			logger.error("Cannot clean the file", e);
			lblStatus.setText("Cannot clean the file: " + e.getMessage());
		}
	}

	private static void dump(org.w3c.dom.Node node, int depth, StringBuilder out) {
		for (int i = 0; i < depth; i++) {
			out.append("  ");
		}
		out.append(node.getNodeName());
		org.w3c.dom.NamedNodeMap attributes = node.getAttributes();
		if (attributes != null) {
			for (int i = 0; i < attributes.getLength(); i++) {
				org.w3c.dom.Node attribute = attributes.item(i);
				String value = attribute.getNodeValue();
				out.append(' ').append(attribute.getNodeName()).append("=\"").append(value.length() > 120 ? value.substring(0, 120) + "..." : value).append('"');
			}
		}
		out.append('\n');
		for (org.w3c.dom.Node child = node.getFirstChild(); child != null; child = child.getNextSibling()) {
			dump(child, depth + 1, out);
		}
	}

	// ------------------------------------------------------------------ TabContent

	@Override
	public JComponent getComponent() {
		return this;
	}

	@Override
	public String getTitle() {
		return title;
	}

	@Override
	public File getFile() {
		return file;
	}

	@Override
	public boolean isModified() {
		return !readOnly && (base != original || !settings.isIdentity() || pasted);
	}

	/** What is shown is already in the last exported file: nothing is lost by closing */
	private boolean isExported() {
		return exported != null && exported.image == base && exported.fingerprint.equals(ImageSettingsStore.fingerprint(settings.edits()));
	}

	/** Saves the result over the original file, in its own format (after asking); a pasted image goes to Export */
	@Override
	public boolean save() {
		if (readOnly || base == null) {
			return true;
		}
		if (file == null || !ImageEdit.writableFormats().contains(fileExtension(file))) {
			return exportAs();
		}
		if (JOptionPane.showConfirmDialog(this, "Overwrite " + file.getName() + " with the edited image?", "Save image", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
			return false;
		}
		try {
			ImageSettings out = settings.copy();
			out.format = fileExtension(file);
			BufferedImage saved = currentResult();
			ImageEdit.write(saved, file, out);
			// the file now holds the edits: they become the new original
			settings.resetEdits();
			settingsPanel.syncFromSettings();
			original = saved;
			setBaseImage(saved, false);
			resetHistory();
			lblStatus.setText("Saved: " + file.getAbsolutePath());
			return true;
		} catch (IOException | OutOfMemoryError e) {
			logger.error("Cannot save the image", e);
			lblStatus.setText("Cannot save the image: " + e.getMessage());
			return false;
		}
	}

	@Override
	public boolean confirmClose(Component parent) {
		if (readOnly) {
			return true;
		}
		if (!settingsPanel.confirmPresetOnClose(parent)) {
			return false;
		}
		if (!isModified() || isExported()) {
			return true;
		}
		Object[] options = {"Save", "Discard", "Cancel"};
		int choice = JOptionPane.showOptionDialog(parent, "\"" + title + "\" has edits that were not saved.", "Unsaved image",
				JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
		if (choice == 0) {
			return save();
		}
		return choice == 1;
	}

	@Override
	public void onSelected() {
		canvas.requestFocusInWindow();
	}

	@Override
	public void dispose() {
		if (modeListener != null) {
			StudioMode.removeListener(modeListener);
		}
		previewTimer.stop();
		estimateTimer.stop();
		historyTimer.stop();
		previewSequence++;
		estimateSequence++;
		undo.clear();
		redo.clear();
		committed = null;
		exported = null;
		draftSource = null;
		draftOf = null;
		base = null;
		preview = null;
		original = null;
	}

	@Override
	public void setCloseHandler(Runnable closeTab) {
		this.closeHandler = closeTab;
	}

	@Override
	public void setChangeListener(Runnable listener) {
		this.changeListener = listener;
	}

	private void fireChanged() {
		updateActions();
		if (changeListener != null) {
			changeListener.run();
		}
	}

	/** Used by the window host to show the image of a file already open in another place */
	public void reload() {
		if (file != null) {
			loadFile(file);
		}
	}
}
