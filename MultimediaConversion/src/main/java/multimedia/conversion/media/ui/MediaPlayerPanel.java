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
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import javax.swing.AbstractAction;
import javax.swing.ActionMap;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.InputMap;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.JSplitPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import gui.commons.dialogutils.NativeFileChooser;
import gui.commons.imagestudio.DialogFit;
import multimedia.conversion.media.MediaEngine;
import multimedia.conversion.media.MediaEngines;
import multimedia.conversion.media.MediaPlayback;
import multimedia.conversion.media.ui.PlayerButton.Glyph;
import plugin.external.arch.PluginPanel;
import various.common.light.i18n.I18n;

/**
 * The player, with its queue: it lives in a window of its own or in a tab of the file editor. In full screen the same
 * controls float over the picture and get out of the way when the mouse rests.
 */
public class MediaPlayerPanel extends JPanel implements PluginPanel {

	private static final long serialVersionUID = 1L;
	private static final int SEEK_STEP = 5000;
	private static final int SLIDER_MAX = 1000;
	private static final int IDLE_MILLIS = 2500;
	private static final int BUTTON = 36;
	private static final Float[] SPEEDS = { 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f };

	private final Screen screen = new Screen();
	private final JPanel controls = new JPanel();
	private final JSlider position = new JSlider(0, SLIDER_MAX, 0);
	private final JSlider volume = new JSlider(0, 100, 80);
	private final JComboBox<Float> speed = new JComboBox<Float>(SPEEDS);
	private final JLabel time = new JLabel();
	private final transient Playlist playlist = new Playlist();
	private final PlaylistView playlistView;
	private final JSplitPane split;
	private final Timer timer;
	private final Timer idle;

	private PlayerButton playButton;
	private PlayerButton repeatButton;
	private PlayerButton muteButton;
	private PlayerButton previousButton;
	private PlayerButton nextButton;
	private PlayerButton playlistButton;
	private PlayerButton exportButton;
	private transient MediaPlayback playback;
	private File file;
	private transient Runnable changeListener;
	private JFrame fullScreen;
	private PlayerButton closeFullScreen;
	private boolean followingClock;
	private boolean muted;
	private int playlistWidth = 260;

	public MediaPlayerPanel(File initial) {
		super(new BorderLayout());
		playlistView = new PlaylistView(playlist, this::playEntry, this::addFiles, this::chooseToAdd);
		buildControls();
		split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, true, screen, playlistView);
		split.setResizeWeight(1);
		split.setBorder(null);
		screen.setMinimumSize(new Dimension(160, 90));
		add(split, BorderLayout.CENTER);
		add(controls, BorderLayout.SOUTH);
		setPlaylistVisible(false);
		bindKeys(this);
		setTransferHandler(new FileDrop(this::addFiles));
		screen.setTransferHandler(new FileDrop(this::addFiles));
		timer = new Timer(200, e -> refreshControls());
		timer.start();
		idle = new Timer(IDLE_MILLIS, e -> setOverlayVisible(false));
		idle.setRepeats(false);
		if (initial != null) {
			playlist.add(Arrays.asList(initial));
			playlist.select(0);
			playlistView.reload();
			load(initial);
		}
		refreshControls();
	}

	/** Opens a window of its own with the player */
	public static MediaPlayerPanel openWindow(Component owner, File file) {
		MediaEngines.refresh();
		final MediaPlayerPanel panel = new MediaPlayerPanel(file);
		final JFrame frame = new JFrame(I18n.t("media.player")) {
			private static final long serialVersionUID = 1L;

			@Override
			public void dispose() {
				panel.dispose();
				super.dispose();
			}
		};
		frame.setName("MediaPlayerFrame");
		panel.setChangeListener(() -> frame.setTitle(panel.getFile() == null ? I18n.t("media.player")
				: panel.getTitle() + " - " + I18n.t("media.player")));
		frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
		frame.setContentPane(panel);
		Window ownerWindow = owner == null ? null
				: owner instanceof Window ? (Window) owner : SwingUtilities.getWindowAncestor(owner);
		DialogFit.apply(frame, ownerWindow, 1040, 640);
		frame.setVisible(true);
		panel.changed();
		return panel;
	}

	private void buildControls() {
		controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));
		controls.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
		controls.setBackground(new Color(30, 31, 35));
		JPanel seekRow = new JPanel(new BorderLayout(10, 0));
		seekRow.setOpaque(false);
		seekRow.add(position, BorderLayout.CENTER);
		time.setForeground(new Color(190, 193, 198));
		seekRow.add(time, BorderLayout.EAST);
		position.setOpaque(false);
		controls.add(seekRow);

		JPanel row = new JPanel(new BorderLayout());
		row.setOpaque(false);
		JPanel left = group(FlowLayout.LEFT);
		left.add(new PlayerButton(Glyph.OPEN, "media.open", BUTTON, this::choose));
		left.add(new PlayerButton(Glyph.CONVERT, "media.convert", BUTTON, () -> MediaConverterFrame.open(this, file)));
		exportButton = new PlayerButton(Glyph.EXPORT, "media.export_section", BUTTON, this::exportSection);
		left.add(exportButton);
		row.add(left, BorderLayout.WEST);

		JPanel center = group(FlowLayout.CENTER);
		repeatButton = new PlayerButton(Glyph.REPEAT, "media.repeat_off", BUTTON, this::cycleRepeat);
		previousButton = new PlayerButton(Glyph.PREVIOUS, "media.previous", BUTTON, () -> playEntry(playlist.previous()));
		playButton = new PlayerButton(Glyph.PLAY, "media.play", BUTTON + 8, this::toggle);
		nextButton = new PlayerButton(Glyph.NEXT, "media.next", BUTTON, () -> playEntry(playlist.next()));
		center.add(repeatButton);
		center.add(previousButton);
		center.add(playButton);
		center.add(nextButton);
		center.add(new PlayerButton(Glyph.STOP, "media.stop", BUTTON, this::stop));
		row.add(center, BorderLayout.CENTER);

		JPanel right = group(FlowLayout.RIGHT);
		speed.setSelectedItem(1f);
		speed.setFocusable(false);
		speed.setToolTipText(I18n.t("media.speed"));
		speed.setRenderer(new DefaultListCellRenderer() {
			private static final long serialVersionUID = 1L;

			@Override
			public Component getListCellRendererComponent(JList<?> l, Object value, int index, boolean sel, boolean focus) {
				String text = value == null ? "" : value.toString().replaceAll("\\.0$", "") + "×";
				return super.getListCellRendererComponent(l, text, index, sel, focus);
			}
		});
		speed.addActionListener(e -> {
			if (playback != null) {
				playback.setSpeed((Float) speed.getSelectedItem());
			}
		});
		right.add(speed);
		muteButton = new PlayerButton(Glyph.VOLUME, "media.mute", BUTTON, () -> setMuted(!muted));
		right.add(muteButton);
		volume.setPreferredSize(new Dimension(96, volume.getPreferredSize().height));
		volume.setFocusable(false);
		volume.setOpaque(false);
		volume.setToolTipText(I18n.t("media.volume"));
		volume.addChangeListener(e -> {
			muted = false;
			applyVolume();
		});
		right.add(volume);
		wheelSetsVolume(volume);
		wheelSetsVolume(muteButton);
		playlistButton = new PlayerButton(Glyph.PLAYLIST, "media.playlist", BUTTON, () -> setPlaylistVisible(!playlistView.isVisible()));
		right.add(playlistButton);
		right.add(new PlayerButton(Glyph.FULLSCREEN, "media.fullscreen", BUTTON, this::toggleFullScreen));
		row.add(right, BorderLayout.EAST);
		controls.add(row);

		position.setFocusable(false);
		position.addChangeListener(e -> {
			// only the user: the timer moves the slider too
			if (!followingClock && !position.getValueIsAdjusting() && playback != null && playback.durationMillis() > 0) {
				playback.seek(playback.durationMillis() * position.getValue() / SLIDER_MAX);
			}
		});
	}

	private void exportSection() {
		if (file == null || playback == null || playback.durationMillis() <= 0) {
			return;
		}
		if (playback.isPlaying()) {
			playback.pause();
		}
		if (fullScreen != null) {
			toggleFullScreen();
		}
		SectionExportDialog.open(this, file, playback.durationMillis(), playback.positionMillis());
	}

	private static JPanel group(int align) {
		JPanel panel = new JPanel(new FlowLayout(align, 4, 2));
		panel.setOpaque(false);
		return panel;
	}

	/** The mouse wheel over the component moves the volume, one notch = 5% */
	private void wheelSetsVolume(Component component) {
		component.addMouseWheelListener(e -> {
			double notches = e.getPreciseWheelRotation();
			int step = (int) Math.round(-notches * 5);
			if (step == 0 && notches != 0) {
				step = notches < 0 ? 1 : -1; // touchpads scroll by fractions
			}
			volume.setValue(volume.getValue() + step);
			if (muted && step > 0) {
				setMuted(false);
			}
			e.consume();
		});
	}

	private void applyVolume() {
		if (playback != null) {
			playback.setVolume(muted ? 0f : volume.getValue() / 100f);
		}
		if (muteButton != null) {
			muteButton.show(muted || volume.getValue() == 0 ? Glyph.MUTED : Glyph.VOLUME, "media.mute");
		}
	}

	void setMuted(boolean value) {
		muted = value;
		applyVolume();
	}

	private void cycleRepeat() {
		playlist.setRepeat(playlist.repeat().following());
		refreshControls();
	}

	void setPlaylistVisible(boolean visible) {
		if (!visible && playlistView.isVisible() && split.getWidth() > 0) {
			playlistWidth = Math.max(160, split.getWidth() - split.getDividerLocation());
		}
		playlistView.setVisible(visible);
		split.setDividerSize(visible ? 6 : 0);
		split.resetToPreferredSizes();
		if (visible && split.getWidth() > 0) {
			split.setDividerLocation(Math.max(160, split.getWidth() - playlistWidth));
		}
		playlistButton.setHighlighted(visible);
		revalidate();
	}

	private void bindKeys(JComponent component) {
		bind(component, KeyEvent.VK_SPACE, "toggle", this::toggle);
		bind(component, KeyEvent.VK_LEFT, "back", () -> skip(-SEEK_STEP));
		bind(component, KeyEvent.VK_RIGHT, "forward", () -> skip(SEEK_STEP));
		bind(component, KeyEvent.VK_UP, "louder", () -> volume.setValue(volume.getValue() + 5));
		bind(component, KeyEvent.VK_DOWN, "quieter", () -> volume.setValue(volume.getValue() - 5));
		bind(component, KeyEvent.VK_F, "full", this::toggleFullScreen);
		bind(component, KeyEvent.VK_M, "mute", () -> setMuted(!muted));
		bind(component, KeyEvent.VK_N, "next", () -> playEntry(playlist.next()));
		bind(component, KeyEvent.VK_P, "previous", () -> playEntry(playlist.previous()));
		bind(component, KeyEvent.VK_ESCAPE, "leave", () -> {
			if (fullScreen != null) {
				toggleFullScreen();
			}
		});
	}

	private static void bind(JComponent component, int key, String name, final Runnable action) {
		InputMap inputs = component.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
		ActionMap actions = component.getActionMap();
		inputs.put(KeyStroke.getKeyStroke(key, 0), "media." + name);
		actions.put("media." + name, new AbstractAction() {
			private static final long serialVersionUID = 1L;

			@Override
			public void actionPerformed(ActionEvent e) {
				action.run();
			}
		});
	}

	private List<File> pick() {
		NativeFileChooser chooser = new NativeFileChooser();
		chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
		chooser.setMultiSelectionEnabled(true);
		if (file != null) {
			chooser.setCurrentDirectory(file.getParentFile());
		}
		if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
			return new ArrayList<File>(); // cancelled by user
		}
		File[] chosen = chooser.getSelectedFiles();
		return chosen != null && chosen.length > 0 ? Arrays.asList(chosen) : Arrays.asList(chooser.getSelectedFile());
	}

	private void choose() {
		List<File> files = pick();
		if (!files.isEmpty()) {
			int first = playlist.add(files);
			playlistView.reload();
			playEntry(first);
		}
	}

	private void chooseToAdd() {
		addFiles(pick());
	}

	/** Dropped or chosen files join the queue; if nothing is on, the first one starts. A folder gives its media files. */
	void addFiles(List<File> dropped) {
		List<File> files = expand(dropped);
		if (files.isEmpty()) {
			return;
		}
		int first = playlist.add(files);
		playlistView.reload();
		if (playlist.size() > 1) {
			setPlaylistVisible(true);
		}
		if (playback == null || (!playback.isPlaying() && playlist.current() == null)) {
			playEntry(first);
		}
	}

	static List<File> expand(List<File> dropped) {
		List<File> files = new ArrayList<File>();
		for (File f : dropped) {
			if (f.isDirectory()) {
				File[] children = f.listFiles();
				if (children != null) {
					Arrays.sort(children);
					for (File child : children) {
						if (child.isFile() && MediaEngines.forFile(child) != null) {
							files.add(child);
						}
					}
				}
			} else {
				files.add(f);
			}
		}
		return files;
	}

	private void playEntry(int index) {
		if (index < 0 || index >= playlist.size()) {
			return;
		}
		load(playlist.select(index));
		playlistView.list.repaint();
		if (playback != null) {
			playback.play();
		}
		refreshControls();
	}

	/** Opens the file, paused on its first picture. A file nobody can read leaves a message on the screen. */
	public void load(File target) {
		release();
		file = target;
		screen.picture = null;
		screen.message = null;
		MediaEngine engine = MediaEngines.forFile(target);
		if (engine == null || !MediaEngines.ensureReady(this, target)) {
			screen.message = I18n.t("media.unsupported");
		} else {
			try {
				playback = engine.open(target);
				playback.setListener(screen);
				applyVolume();
				playback.setSpeed((Float) speed.getSelectedItem());
				playback.seek(0);
				if (!playback.hasVideo()) {
					screen.message = "♫ " + target.getName();
				}
			} catch (Exception e) {
				screen.message = e.getMessage();
			}
		}
		screen.repaint();
		changed();
	}

	private void toggle() {
		if (playback == null) {
			playEntry(playlist.next());
			return;
		}
		if (playback.isPlaying()) {
			playback.pause();
		} else {
			playback.play();
		}
		refreshControls();
	}

	private void stop() {
		if (playback != null) {
			playback.pause();
			playback.seek(0);
			refreshControls();
		}
	}

	private void skip(long millis) {
		if (playback != null) {
			playback.seek(playback.positionMillis() + millis);
			refreshControls();
		}
	}

	/** The file reached its end by itself */
	void onEnded(MediaPlayback finished) {
		if (finished == null || finished != playback) {
			return; // another file was opened meanwhile
		}
		int following = playlist.afterEnd();
		if (following < 0) {
			refreshControls();
		} else if (following == playlist.currentIndex()) {
			playback.seek(0);
			playback.play();
		} else {
			playEntry(following);
		}
	}

	private void refreshControls() {
		boolean ready = playback != null;
		long duration = ready ? playback.durationMillis() : -1;
		long now = ready ? playback.positionMillis() : 0;
		if (ready && playback.isPlaying()) {
			playButton.show(Glyph.PAUSE, "media.pause");
		} else {
			playButton.show(Glyph.PLAY, "media.play");
		}
		playButton.setEnabled(ready || playlist.size() > 0);
		exportButton.setEnabled(duration > 0);
		previousButton.setEnabled(playlist.previous() >= 0);
		nextButton.setEnabled(playlist.next() >= 0);
		Playlist.Repeat repeat = playlist.repeat();
		String repeatId = "media.repeat_" + repeat.name().toLowerCase(Locale.ROOT);
		repeatButton.show(repeat == Playlist.Repeat.ONE ? Glyph.REPEAT_ONE : Glyph.REPEAT, repeatId);
		repeatButton.setToolTipText(I18n.t(repeatId));
		repeatButton.setHighlighted(repeat != Playlist.Repeat.OFF);
		position.setEnabled(duration > 0);
		if (!position.getValueIsAdjusting()) {
			followingClock = true;
			position.setValue(duration > 0 ? (int) (now * SLIDER_MAX / duration) : 0);
			followingClock = false;
		}
		time.setText(format(now) + " / " + (duration > 0 ? format(duration) : "--:--"));
	}

	static String format(long millis) {
		long seconds = millis / 1000;
		long hours = seconds / 3600;
		String minutes = String.format("%02d:%02d", seconds / 60 % 60, seconds % 60);
		return hours > 0 ? hours + ":" + minutes : minutes;
	}

	private void toggleFullScreen() {
		if (fullScreen == null) {
			Window window = SwingUtilities.getWindowAncestor(this);
			Rectangle bounds = window != null ? window.getGraphicsConfiguration().getBounds() : new Rectangle(0, 0, 800, 600);
			fullScreen = new JFrame(getTitle()) {
				private static final long serialVersionUID = 1L;

				@Override
				public void dispose() {
					// closed by the system (Alt+F4): the picture and the controls go back first
					if (fullScreen == this) {
						toggleFullScreen();
					} else {
						super.dispose();
					}
				}
			};
			fullScreen.setName("MediaPlayerFrame");
			fullScreen.setUndecorated(true);
			fullScreen.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
			fullScreen.setContentPane(buildFullScreenContent());
			fullScreen.setBounds(bounds);
			fullScreen.setVisible(true);
			fullScreen.setExtendedState(Frame.MAXIMIZED_BOTH);
			screen.requestFocusInWindow();
			setOverlayVisible(true);
		} else {
			JFrame closing = fullScreen;
			fullScreen = null;
			idle.stop();
			closing.setContentPane(new JPanel());
			closing.dispose();
			closeFullScreen = null;
			screen.setCursor(null);
			controls.setVisible(true);
			split.setLeftComponent(screen);
			add(controls, BorderLayout.SOUTH);
			setPlaylistVisible(playlistView.isVisible());
			requestFocusInWindow();
		}
		revalidate();
		repaint();
	}

	/** The picture on the whole screen, with the controls floating at the bottom and a close button at the top right */
	JLayeredPane buildFullScreenContent() {
		split.remove(screen);
		remove(controls);
		closeFullScreen = new PlayerButton(Glyph.CLOSE, "media.close", 48, this::toggleFullScreen);
		JLayeredPane layers = new JLayeredPane() {
			private static final long serialVersionUID = 1L;

			@Override
			public void doLayout() {
				int w = getWidth(), h = getHeight();
				screen.setBounds(0, 0, w, h);
				int barW = Math.min(w - 32, 980);
				int barH = controls.getPreferredSize().height;
				controls.setBounds((w - barW) / 2, h - barH - 24, barW, barH);
				if (closeFullScreen != null) {
					closeFullScreen.setBounds(w - 64, 16, 48, 48);
				}
			}
		};
		layers.add(screen, JLayeredPane.DEFAULT_LAYER);
		layers.add(controls, JLayeredPane.PALETTE_LAYER);
		layers.add(closeFullScreen, JLayeredPane.PALETTE_LAYER);
		bindKeys(layers);
		return layers;
	}

	void setOverlayVisible(boolean visible) {
		if (fullScreen == null) {
			return;
		}
		Point pointer = controls.isShowing() ? controls.getMousePosition(true) : null;
		if (!visible && (pointer != null || speed.isPopupVisible() || position.getValueIsAdjusting())) {
			idle.restart(); // somebody is using the controls
			return;
		}
		controls.setVisible(visible);
		closeFullScreen.setVisible(visible);
		screen.setCursor(visible ? null : Toolkit.getDefaultToolkit()
				.createCustomCursor(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), new Point(), "hidden"));
		if (visible) {
			idle.restart();
		}
	}

	private void release() {
		if (playback != null) {
			playback.close();
			playback = null;
		}
	}

	private void changed() {
		if (changeListener != null) {
			changeListener.run();
		}
	}

	@Override
	public JComponent getComponent() {
		return this;
	}

	@Override
	public String getTitle() {
		return file == null ? I18n.t("media.player") : file.getName();
	}

	@Override
	public File getFile() {
		return file;
	}

	@Override
	public boolean isModified() {
		return false;
	}

	@Override
	public boolean save() {
		return true;
	}

	@Override
	public boolean confirmClose(Component parent) {
		return true;
	}

	@Override
	public void onSelected() {
		requestFocusInWindow();
	}

	@Override
	public void setChangeListener(Runnable listener) {
		changeListener = listener;
	}

	@Override
	public void dispose() {
		if (fullScreen != null) {
			toggleFullScreen();
		}
		timer.stop();
		idle.stop();
		release();
	}

	/** The picture, scaled keeping its proportions */
	private final class Screen extends JComponent implements MediaPlayback.Listener {

		private static final long serialVersionUID = 1L;

		private volatile BufferedImage picture;
		private volatile String message;

		Screen() {
			setPreferredSize(new Dimension(640, 360));
			setFocusable(true);
			MouseAdapter mouse = new MouseAdapter() {
				@Override
				public void mouseClicked(MouseEvent e) {
					requestFocusInWindow();
					if (e.getClickCount() == 2) {
						toggleFullScreen();
					}
				}

				@Override
				public void mouseMoved(MouseEvent e) {
					setOverlayVisible(true);
				}
			};
			addMouseListener(mouse);
			addMouseMotionListener(mouse);
		}

		@Override
		public void frame(BufferedImage image) {
			picture = image;
			repaint();
		}

		@Override
		public void ended() {
			final MediaPlayback finished = playback;
			SwingUtilities.invokeLater(() -> onEnded(finished));
		}

		@Override
		public void error(String text) {
			message = text;
			picture = null;
			repaint();
		}

		@Override
		protected void paintComponent(Graphics g) {
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setColor(Color.BLACK);
			g2.fillRect(0, 0, getWidth(), getHeight());
			BufferedImage image = picture;
			if (image != null) {
				double scale = Math.min((double) getWidth() / image.getWidth(), (double) getHeight() / image.getHeight());
				int width = (int) Math.round(image.getWidth() * scale);
				int height = (int) Math.round(image.getHeight() * scale);
				g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
				g2.drawImage(image, (getWidth() - width) / 2, (getHeight() - height) / 2, width, height, null);
			} else {
				String text = message != null ? message : I18n.t("media.drop_hint");
				g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
				g2.setColor(Color.LIGHT_GRAY);
				g2.setFont(getFont() != null ? getFont().deriveFont(15f) : new Font(Font.DIALOG, Font.PLAIN, 15));
				FontMetrics metrics = g2.getFontMetrics();
				g2.drawString(text, Math.max(8, (getWidth() - metrics.stringWidth(text)) / 2), getHeight() / 2);
			}
			g2.dispose();
		}
	}
}
