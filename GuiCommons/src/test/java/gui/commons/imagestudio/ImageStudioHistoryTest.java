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
}
