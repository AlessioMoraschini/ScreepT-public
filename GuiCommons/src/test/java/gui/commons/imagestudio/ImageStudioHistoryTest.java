/*
 * =============================================================================
 *
 *   Copyright (c) 2019, AM-Design-Development (Alessio Moraschini)
 *
 * =============================================================================
 */
package gui.commons.imagestudio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Undo and redo of the studio: every change of the controls and every applied edit */
public class ImageStudioHistoryTest {

	@Rule
	public final TemporaryFolder tmp = new TemporaryFolder();

	private ImageStudioPanel panel;

	private Object get(String name) throws Exception {
		Field field = ImageStudioPanel.class.getDeclaredField(name);
		field.setAccessible(true);
		return field.get(panel);
	}

	private void call(String name) throws Exception {
		Method method = ImageStudioPanel.class.getDeclaredMethod(name);
		method.setAccessible(true);
		method.invoke(panel);
	}

	/** The dark theme replaces light backgrounds: the white of a chosen color was shown as gray */
	@Test
	public void theChosenColorsAreShownAsTheyAreInTheDarkTheme() throws Exception {
		javax.swing.LookAndFeel before = javax.swing.UIManager.getLookAndFeel();
		File file = tmp.newFile("c.png");
		ImageIO.write(new BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB), "png", file);
		java.util.List<javax.swing.JButton> swatches = new java.util.ArrayList<>();
		try {
			javax.swing.UIManager.setLookAndFeel(new gui.commons.guistyle.laf.ScreepTDarkLaf());
			Method adapt = gui.commons.guistyle.laf.DarkColorAdapter.class.getDeclaredMethod("adaptTree", java.awt.Component.class);
			adapt.setAccessible(true);
			SwingUtilities.invokeAndWait(() -> {
				panel = new ImageStudioPanel(file);
				swatchesIn(panel, swatches);
				swatches.forEach(swatch -> swatch.setBackground(java.awt.Color.WHITE)); // whatever the last used colors are
				try {
					adapt.invoke(null, panel);
				} catch (ReflectiveOperationException e) {
					throw new IllegalStateException(e);
				}
			});
		} finally {
			javax.swing.UIManager.setLookAndFeel(before);
		}
		assertEquals(3, swatches.size());
		swatches.forEach(swatch -> assertEquals(java.awt.Color.WHITE.getRGB(), swatch.getBackground().getRGB()));
	}

	private static void swatchesIn(java.awt.Container parent, java.util.List<javax.swing.JButton> found) {
		for (java.awt.Component child : parent.getComponents()) {
			if (child instanceof javax.swing.JButton && "  ".equals(((javax.swing.JButton) child).getText())) {
				found.add((javax.swing.JButton) child);
			} else if (child instanceof java.awt.Container) {
				swatchesIn((java.awt.Container) child, found);
			}
		}
	}

	/** While a control keeps moving (Animate) the preview must follow even on a small picture */
	@Test
	public void psychedeliaIsShownWhileTheControlsKeepMoving() throws Exception {
		File file = tmp.newFile("b.png");
		ImageIO.write(new BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB), "png", file);
		SwingUtilities.invokeAndWait(() -> panel = new ImageStudioPanel(file));
		for (int i = 0; i < 250 && get("committed") == null; i++) {
			Thread.sleep(20);
		}
		ImageCanvas canvas = (ImageCanvas) get("canvas");
		Field draft = ImageCanvas.class.getDeclaredField("draft");
		draft.setAccessible(true);
		boolean shown = false;
		for (int tick = 0; tick < 100 && !shown; tick++) {
			final int phase = tick;
			SwingUtilities.invokeAndWait(() -> {
				try {
					ImageSettings settings = (ImageSettings) get("settings");
					settings.psyMode = ImageSettings.PsyMode.VORTEX;
					settings.psyPhase = phase;
					call("onSettingsChanged");
				} catch (Exception e) {
					throw new AssertionError(e);
				}
			});
			Thread.sleep(30);
			shown = draft.get(canvas) != null;
		}
		assertTrue(shown);
		SwingUtilities.invokeAndWait(() -> panel.dispose());
	}

	/** Applied psychedelia is part of the picture: the controls go back to zero, and undo brings both back */
	@Test
	public void appliedPsychedeliaIsNotAppliedTwice() throws Exception {
		File file = tmp.newFile("c.png");
		ImageIO.write(new BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB), "png", file);
		SwingUtilities.invokeAndWait(() -> panel = new ImageStudioPanel(file));
		for (int i = 0; i < 250 && get("committed") == null; i++) {
			Thread.sleep(20);
		}
		SwingUtilities.invokeAndWait(() -> {
			try {
				ImageSettings settings = (ImageSettings) get("settings");
				settings.psyMode = ImageSettings.PsyMode.TUNNEL;
				settings.psySegments = 9;
				call("onSettingsChanged");
				panel.applyEdits();
				assertFalse(settings.hasPsychedelia());
				panel.undoLast();
				assertEquals(ImageSettings.PsyMode.TUNNEL, settings.psyMode);
				assertEquals(9, settings.psySegments);
			} catch (Exception e) {
				throw new AssertionError(e);
			} finally {
				panel.dispose();
			}
		});
	}

	@Test
	public void undoAndRedoFollowControlsAndAppliedEdits() throws Exception {
		File file = tmp.newFile("a.png");
		ImageIO.write(new BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB), "png", file);
		SwingUtilities.invokeAndWait(() -> panel = new ImageStudioPanel(file));
		for (int i = 0; i < 250 && get("committed") == null; i++) {
			Thread.sleep(20);
		}
		SwingUtilities.invokeAndWait(() -> {
			try {
				ImageSettings settings = (ImageSettings) get("settings");
				assertFalse(panel.isModified());
				settings.brightness = 30;
				call("onSettingsChanged");
				panel.undoLast(); // still waiting to be recorded: it is the step to undo
				assertEquals(0, settings.brightness);
				panel.redoLast();
				assertEquals(30, settings.brightness);

				settings.rotation = 90;
				call("onSettingsChanged");
				panel.applyEdits();
				assertEquals(40, ((BufferedImage) get("base")).getWidth());
				panel.undoLast();
				assertEquals(60, ((BufferedImage) get("base")).getWidth());
				assertEquals(90, settings.rotation);
				panel.redoLast();
				assertEquals(40, ((BufferedImage) get("base")).getWidth());
				assertTrue(panel.isModified());
				panel.revertToOriginal();
				assertFalse(panel.isModified());
			} catch (Exception e) {
				throw new AssertionError(e);
			} finally {
				panel.dispose();
			}
		});
	}

	@Test
	public void aPictureTooBigForTheMemoryIsToldInsteadOfDoingNothing() throws Exception {
		File file = tmp.newFile("big.png");
		ImageIO.write(new BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB), "png", file);
		SwingUtilities.invokeAndWait(() -> panel = new ImageStudioPanel(file));
		Field base = ImageStudioPanel.class.getDeclaredField("base");
		base.setAccessible(true);
		boolean[] exported = { true };
		SwingUtilities.invokeAndWait(() -> {
			try {
				((ImageSettings) get("settings")).flipH = true;
				base.set(panel, new BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB) {
					@Override
					public int getWidth() {
						throw new OutOfMemoryError("Java heap space");
					}
				});
				exported[0] = panel.exportAs();
				base.set(panel, null);
			} catch (Exception e) {
				throw new IllegalStateException(e);
			}
		});
		org.junit.Assert.assertFalse(exported[0]);
		String status = ((javax.swing.JLabel) get("lblStatus")).getText();
		org.junit.Assert.assertTrue(status, status.contains("Java heap space"));
	}
}
