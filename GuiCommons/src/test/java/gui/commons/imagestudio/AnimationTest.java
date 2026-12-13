package gui.commons.imagestudio;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.swing.AbstractButton;
import javax.swing.SwingUtilities;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Animations of the settings: the frames, the GIF and the switches of the studio */
public class AnimationTest {

	@Rule
	public final TemporaryFolder tmp = new TemporaryFolder();

	private static BufferedImage picture(int w, int h) {
		BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		g.setColor(Color.RED);
		g.fillRect(0, 0, w / 2, h);
		g.setColor(Color.BLUE);
		g.fillRect(w / 2, 0, w - w / 2, h / 2);
		g.setColor(Color.GREEN);
		g.fillRect(w / 2, h / 2, w - w / 2, h - h / 2);
		g.dispose();
		return image;
	}

	private static int[] pixels(BufferedImage image) {
		return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
	}

	private static ImageSettings everything() {
		ImageSettings s = new ImageSettings();
		s.cropLeft = 20;
		s.cropTop = 10;
		s.brightness = 40;
		s.vignette = 50;
		s.blur = 3;
		s.filters.add(ImageEdit.Filter.SEPIA);
		s.psyMode = ImageSettings.PsyMode.VORTEX;
		s.rotation = 90;
		s.flipH = true;
		s.straighten = 5;
		s.borderWidth = 10;
		s.corners = 20;
		s.watermark = "ScreepT";
		return s;
	}

	@Test
	public void theLoopClosesAndEveryFrameHasTheSameSize() {
		ImageSettings settings = everything();
		for (Animation animation : Animation.values()) {
			assertTrue(animation.name(), animation.isConfigured(settings));
			assertFalse(animation.name(), animation.isConfigured(new ImageSettings()));
		}
		AnimationRenderer renderer = new AnimationRenderer(picture(200, 120), settings, EnumSet.allOf(Animation.class), 0, Color.WHITE);
		BufferedImage first = renderer.frame(0);
		for (int i = 0; i <= 8; i++) {
			BufferedImage frame = renderer.frame(i / 8.0);
			assertEquals(renderer.getWidth(), frame.getWidth());
			assertEquals(renderer.getHeight(), frame.getHeight());
		}
		assertArrayEquals(pixels(first), pixels(renderer.frame(1)));
	}

	/** Half way the picture is the one of the static export */
	@Test
	public void thePeakIsTheStaticResult() {
		ImageSettings settings = new ImageSettings();
		settings.brightness = 30;
		settings.rotation = 90;
		settings.flipH = true;
		BufferedImage source = picture(90, 60);
		AnimationRenderer renderer = new AnimationRenderer(source, settings,
				EnumSet.of(Animation.ADJUSTMENTS, Animation.TRANSFORM), 0, null);
		BufferedImage still = ImageEdit.apply(source, settings);
		assertEquals(still.getWidth(), renderer.getWidth());
		assertEquals(still.getHeight(), renderer.getHeight());
		assertArrayEquals(pixels(still), pixels(renderer.frame(0.5)));
	}

	@Test
	public void theLongestSideIsLimited() {
		ImageSettings settings = new ImageSettings();
		settings.vignette = 40;
		AnimationRenderer renderer = new AnimationRenderer(picture(800, 400), settings, EnumSet.of(Animation.EFFECTS), 320, null);
		assertEquals(320, renderer.getWidth());
		assertEquals(160, renderer.getHeight());
	}

	@Test
	public void theGifLoopsWithItsColorsAndLength() throws Exception {
		ImageSettings settings = new ImageSettings();
		settings.brightness = -60;
		BufferedImage source = picture(64, 48);
		AnimationExportDialog.Frames frames = new AnimationExportDialog.Frames(source, settings,
				EnumSet.of(Animation.ADJUSTMENTS), 0, 15, 30, 1);
		File gif = tmp.newFile("a.gif");
		AnimationFormats.all().get(0).write(frames.source(0, 30), gif, new AnimationFormat.Progress() {
			@Override
			public void progress(double fraction) {
				// not checked
			}

			@Override
			public boolean isCancelled() {
				return false;
			}
		});
		// the block that makes it play for ever
		String bytes = new String(java.nio.file.Files.readAllBytes(gif.toPath()), java.nio.charset.StandardCharsets.ISO_8859_1);
		assertTrue(bytes.contains("NETSCAPE2.0\u0003\u0001\u0000\u0000"));
		ImageReader reader = ImageIO.getImageReadersByFormatName("gif").next();
		try (ImageInputStream in = ImageIO.createImageInputStream(gif)) {
			reader.setInput(in);
			assertEquals(30, reader.getNumImages(true));
			int total = 0;
			for (int i = 0; i < 30; i++) {
				org.w3c.dom.Node tree = reader.getImageMetadata(i).getAsTree("javax_imageio_gif_image_1.0");
				for (org.w3c.dom.Node node = tree.getFirstChild(); node != null; node = node.getNextSibling()) {
					if ("GraphicControlExtension".equals(node.getNodeName())) {
						total += Integer.parseInt(node.getAttributes().getNamedItem("delayTime").getNodeValue());
					}
				}
			}
			assertEquals(200, total); // two seconds
			assertColor(new Color(255, 0, 0), reader.read(0).getRGB(5, 5));
			// the middle frame has its own palette, darker
			Color dark = new Color(frames.renderer().frame(0.5).getRGB(5, 5));
			assertColor(dark, reader.read(15).getRGB(5, 5));
		} finally {
			reader.dispose();
		}
		long guess = AnimationExportDialog.estimateSize(AnimationFormats.all().get(0), frames, new AtomicBoolean());
		assertTrue("guess " + guess + " for " + gif.length(), guess > gif.length() / 2 && guess < gif.length() * 2);
	}

	private static void assertColor(Color expected, int rgb) {
		Color found = new Color(rgb);
		assertEquals(expected.getRed(), found.getRed(), 8);
		assertEquals(expected.getGreen(), found.getGreen(), 8);
		assertEquals(expected.getBlue(), found.getBlue(), 8);
	}

	// ------------------------------------------------------------------ studio

	private static List<AbstractButton> buttons(Container root, String name) {
		List<AbstractButton> found = new ArrayList<AbstractButton>();
		for (Component child : root.getComponents()) {
			if (child instanceof AbstractButton && child.getName() != null && child.getName().startsWith(name)) {
				found.add((AbstractButton) child);
			}
			if (child instanceof Container) {
				found.addAll(buttons((Container) child, name));
			}
		}
		return found;
	}

	private ImageStudioPanel panel;

	private Object get(String name) throws Exception {
		Field field = ImageStudioPanel.class.getDeclaredField(name);
		field.setAccessible(true);
		return field.get(panel);
	}

	/** Psychedelia switched off by hand stays at the phase reached */
	@Test
	public void switchingPsychedeliaOffKeepsThePicture() throws Exception {
		File file = tmp.newFile("e.png");
		ImageIO.write(picture(60, 40), "png", file);
		final javax.swing.JFrame[] frame = new javax.swing.JFrame[1];
		SwingUtilities.invokeAndWait(() -> {
			panel = new ImageStudioPanel(file);
			// displayable, never shown: the preview timer lives only inside a window
			frame[0] = new javax.swing.JFrame();
			frame[0].add(panel);
			frame[0].pack();
		});
		for (int i = 0; i < 250 && get("committed") == null; i++) {
			Thread.sleep(20);
		}
		SwingUtilities.invokeAndWait(() -> {
			try {
				ImageSettingsPanel side = (ImageSettingsPanel) get("settingsPanel");
				side.getSettings().psyMode = ImageSettings.PsyMode.VORTEX;
				side.syncFromSettings();
				buttons(panel, "animate.PSYCHEDELIA").get(0).doClick();
			} catch (Exception e) {
				throw new AssertionError(e);
			}
		});
		Thread.sleep(700);
		SwingUtilities.invokeAndWait(() -> {
			try {
				ImageSettingsPanel side = (ImageSettingsPanel) get("settingsPanel");
				buttons(panel, "animate.PSYCHEDELIA").get(0).doClick();
				assertTrue("phase " + side.getSettings().psyPhase, side.getSettings().psyPhase > 30);
			} catch (Exception e) {
				throw new AssertionError(e);
			} finally {
				panel.dispose();
				frame[0].dispose();
			}
		});
	}

	@Test
	public void exportIsOnOnlyWhileSomethingIsAnimated() throws Exception {
		File file = tmp.newFile("d.png");
		ImageIO.write(picture(60, 40), "png", file);
		SwingUtilities.invokeAndWait(() -> panel = new ImageStudioPanel(file));
		for (int i = 0; i < 250 && get("committed") == null; i++) {
			Thread.sleep(20);
		}
		SwingUtilities.invokeAndWait(() -> {
			try {
				ImageSettingsPanel side = (ImageSettingsPanel) get("settingsPanel");
				AbstractButton export = buttons(panel, "exportAnimation").get(0);
				AbstractButton effects = buttons(panel, "animate.EFFECTS").get(0);
				AbstractButton adjust = buttons(panel, "animate.ADJUSTMENTS").get(0);
				assertFalse(export.isEnabled());
				assertFalse(effects.isEnabled());
				side.getSettings().vignette = 30;
				side.getSettings().brightness = 20;
				side.syncFromSettings();
				assertTrue(effects.isEnabled());
				effects.doClick();
				adjust.doClick();
				// both stay on, though only one section can be open
				assertEquals(EnumSet.of(Animation.EFFECTS, Animation.ADJUSTMENTS), side.activeAnimations());
				assertTrue(export.isEnabled());
				// an emptied section stops moving
				side.getSettings().resetEffects();
				side.syncFromSettings();
				assertEquals(EnumSet.of(Animation.ADJUSTMENTS), side.activeAnimations());
				adjust.doClick();
				assertFalse(export.isEnabled());
			} catch (Exception e) {
				throw new AssertionError(e);
			} finally {
				panel.dispose();
			}
		});
	}
}
