package gui.commons.frameutils.frame;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.AbstractButton;
import javax.swing.JDialog;
import javax.swing.JPasswordField;
import javax.swing.SwingUtilities;

import org.junit.Assume;
import org.junit.Test;

import various.common.light.gui.PasswordPicker;

/** The generator with its Insert button, and the key button of the password fields. Nothing is shown. */
public class PasswordInsertTest {

	private static AbstractButton find(Container root, String name) {
		for (Component child : root.getComponents()) {
			if (child instanceof AbstractButton && name.equals(child.getName())) {
				return (AbstractButton) child;
			}
			if (child instanceof Container) {
				AbstractButton found = find((Container) child, name);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}

	@Test
	public void insertHandsOverAPasswordOfTheForcedLength() throws Exception {
		Assume.assumeFalse(GraphicsEnvironment.isHeadless());
		AtomicReference<String> received = new AtomicReference<String>();
		SwingUtilities.invokeAndWait(() -> {
			GeneratePasswordFrame before = GeneratePasswordFrame.singletonInstance;
			JDialog dialog = GeneratePasswordFrame.insertDialog(null, 12, received::set);
			assertEquals("the window of the Tools menu is another one", before, GeneratePasswordFrame.singletonInstance);
			AbstractButton insert = find(dialog.getRootPane(), "password.insert");
			assertNotNull(insert);
			assertNull("the vault button belongs next to the field, not in the generator", find(dialog.getRootPane(), "passwordPicker"));
			insert.doClick();
			assertFalse(dialog.isDisplayable());
		});
		assertEquals(12, received.get().length());
	}

	@Test
	public void theKeyButtonFillsTheField() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			JPasswordField field = new JPasswordField();
			AbstractButton key = PasswordPicker.install(field);
			try {
				PasswordPicker.register(owner -> "from the vault".toCharArray());
				key.doClick();
				assertEquals("from the vault", new String(field.getPassword()));
				field.setText("kept");
				PasswordPicker.register(owner -> null);
				key.doClick();
				assertEquals("nothing chosen, nothing touched", "kept", new String(field.getPassword()));
			} finally {
				PasswordPicker.register(null);
			}
		});
	}

	@Test
	public void withoutASourceTheButtonStaysHidden() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			PasswordPicker.register(null);
			JPasswordField field = new JPasswordField();
			AbstractButton key = PasswordPicker.install(field);
			field.setSize(200, 28);
			field.doLayout();
			assertFalse(key.isVisible());
			assertNull(null);
		});
	}
}
