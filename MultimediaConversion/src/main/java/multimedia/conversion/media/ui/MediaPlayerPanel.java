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
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;

import javax.swing.AbstractAction;
import javax.swing.ActionMap;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.InputMap;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import gui.commons.dialogutils.NativeFileChooser;
import gui.commons.imagestudio.DialogFit;
import multimedia.conversion.media.MediaEngine;
import multimedia.conversion.media.MediaEngines;
import multimedia.conversion.media.MediaPlayback;
import plugin.external.arch.PluginPanel;
import various.common.light.i18n.I18n;

/** The player: it lives in a window of its own or in a tab of the file editor */
public class MediaPlayerPanel extends JPanel implements PluginPanel {

	private static final long serialVersionUID = 1L;
	private static final int SEEK_STEP = 5000;
	private static final int SLIDER_MAX = 1000;

	private final Screen screen = new Screen();
	private final JPanel controls = new JPanel();
	private final JButton playButton = new JButton();
	private final JSlider position = new JSlider(0, SLIDER_MAX, 0);
	private final JSlider volume = new JSlider(0, 100, 80);
	private final JLabel time = new JLabel();
	private final Timer timer;

	private transient MediaPlayback playback;
	private File file;
	private transient Runnable changeListener;
	private JFrame fullScreen;
	private boolean followingClock;

	public MediaPlayerPanel(File initial) {
		super(new BorderLayout());
		buildControls();
		add(screen, BorderLayout.CENTER);
		add(controls, BorderLayout.SOUTH);
		bindKeys(this);
		setTransferHandler(new FileDrop(files -> load(files.get(0))));
		timer = new Timer(200, new ActionListener() {
			@Override
			public void actionPerformed(ActionEvent e) {
				refreshControls();
			}
		});
		timer.start();
		if (initial != null) {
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
		panel.setChangeListener(new Runnable() {
			@Override
			public void run() {
				frame.setTitle(panel.getFile() == null ? I18n.t("media.player")
						: panel.getTitle() + " - " + I18n.t("media.player"));
			}
		});
		frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
		frame.setContentPane(panel);
		Window ownerWindow = owner == null ? null
				: owner instanceof Window ? (Window) owner : SwingUtilities.getWindowAncestor(owner);
		DialogFit.apply(frame, ownerWindow, 960, 600);
		frame.setVisible(true);
		panel.changed();
		return panel;
	}

	private void buildControls() {
		controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));
		controls.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
		JPanel seekRow = new JPanel(new BorderLayout(8, 0));
		seekRow.add(position, BorderLayout.CENTER);
		seekRow.add(time, BorderLayout.EAST);
		controls.add(seekRow);

		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 2));
		buttons.add(button("media.open", new Runnable() {
			@Override
			public void run() {
				choose();
			}
		}));
		setUp(playButton, new Runnable() {
			@Override
			public void run() {
				toggle();
			}
		});
		buttons.add(playButton);
		buttons.add(button("media.stop", new Runnable() {
			@Override
			public void run() {
				stop();
			}
		}));
		buttons.add(button("media.fullscreen", new Runnable() {
			@Override
			public void run() {
				toggleFullScreen();
			}
		}));
		buttons.add(button("media.convert", new Runnable() {
			@Override
			public void run() {
				MediaConverterFrame.open(MediaPlayerPanel.this, file);
			}
		}));
		buttons.add(Box.createHorizontalStrut(12));
		buttons.add(new JLabel(I18n.t("media.volume")));
		volume.setPreferredSize(new Dimension(110, volume.getPreferredSize().height));
		volume.setFocusable(false);
		volume.addChangeListener(e -> {
			if (playback != null) {
				playback.setVolume(volume.getValue() / 100f);
			}
		});
		buttons.add(volume);
		controls.add(buttons);

		position.setFocusable(false);
		position.addChangeListener(e -> {
			// only the user: the timer moves the slider too
			if (!followingClock && !position.getValueIsAdjusting() && playback != null && playback.durationMillis() > 0) {
				playback.seek(playback.durationMillis() * position.getValue() / SLIDER_MAX);
			}
		});
	}

	private JButton button(String id, Runnable action) {
		JButton button = new JButton(I18n.t(id));
		setUp(button, action);
		return button;
	}

	private void setUp(JButton button, final Runnable action) {
		button.setFocusable(false);
		button.addActionListener(e -> action.run());
	}

	private void bindKeys(JComponent component) {
		bind(component, KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), "toggle", this::toggle);
		bind(component, KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, 0), "back", () -> skip(-SEEK_STEP));
		bind(component, KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, 0), "forward", () -> skip(SEEK_STEP));
		bind(component, KeyStroke.getKeyStroke(KeyEvent.VK_UP, 0), "louder", () -> volume.setValue(volume.getValue() + 5));
		bind(component, KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0), "quieter", () -> volume.setValue(volume.getValue() - 5));
		bind(component, KeyStroke.getKeyStroke(KeyEvent.VK_F, 0), "full", this::toggleFullScreen);
		bind(component, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "leave", () -> {
			if (fullScreen != null) {
				toggleFullScreen();
			}
		});
	}

	private static void bind(JComponent component, KeyStroke stroke, String name, final Runnable action) {
		InputMap inputs = component.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
		ActionMap actions = component.getActionMap();
		inputs.put(stroke, "media." + name);
		actions.put("media." + name, new AbstractAction() {
			private static final long serialVersionUID = 1L;

			@Override
			public void actionPerformed(ActionEvent e) {
				action.run();
			}
		});
	}

	private void choose() {
		NativeFileChooser chooser = new NativeFileChooser();
		chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
		if (file != null) {
			chooser.setCurrentDirectory(file.getParentFile());
		}
		if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
			load(chooser.getSelectedFile());
			if (playback != null) {
				playback.play();
			}
			refreshControls();
		}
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
				playback.setVolume(volume.getValue() / 100f);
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

	private void refreshControls() {
		boolean ready = playback != null;
		long duration = ready ? playback.durationMillis() : -1;
		long now = ready ? playback.positionMillis() : 0;
		playButton.setText(I18n.t(ready && playback.isPlaying() ? "media.pause" : "media.play"));
		playButton.setEnabled(ready);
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
			fullScreen = new JFrame(getTitle());
			fullScreen.setName("MediaPlayerFrame");
			fullScreen.setUndecorated(true);
			remove(screen);
			fullScreen.getContentPane().add(screen);
			bindKeys((JComponent) fullScreen.getContentPane());
			fullScreen.setBounds(bounds);
			fullScreen.setVisible(true);
			fullScreen.setExtendedState(Frame.MAXIMIZED_BOTH);
			screen.requestFocusInWindow();
		} else {
			fullScreen.getContentPane().remove(screen);
			fullScreen.dispose();
			fullScreen = null;
			add(screen, BorderLayout.CENTER);
			requestFocusInWindow();
		}
		revalidate();
		repaint();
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
			addMouseListener(new MouseAdapter() {
				@Override
				public void mouseClicked(MouseEvent e) {
					requestFocusInWindow();
					if (e.getClickCount() == 2) {
						toggleFullScreen();
					}
				}
			});
		}

		@Override
		public void frame(BufferedImage image) {
			picture = image;
			repaint();
		}

		@Override
		public void ended() {
			// the timer refreshes the controls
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
