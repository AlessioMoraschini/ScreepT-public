package gui.commons.panel.clipboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;

import javax.swing.JComboBox;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import initializer.configs.impl.om.TextEditorOption;

/** The clipboards are texts of the user: changing file never loses what was typed */
public class ClipboardViewTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private static JComboBox<?> combo(Container parent) {
		for (Component child : parent.getComponents()) {
			JComboBox<?> found = child instanceof JComboBox ? (JComboBox<?>) child : child instanceof Container ? combo((Container) child) : null;
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	private static void write(File file, String text) throws Exception {
		Files.write(file.toPath(), text.getBytes("UTF-8"));
	}

	private static String read(File file) throws Exception {
		return new String(Files.readAllBytes(file.toPath()), "UTF-8");
	}

	@Test
	public void changingFileSavesTheText() throws Exception {
		File a = tmp.newFile("a.txt");
		write(tmp.newFile("b.txt"), "text of b");
		SwingUtilities.invokeAndWait(() -> {
			JTextArea area = new JTextArea();
			ClipboardView view = new ClipboardView(area, null, null, tmp.getRoot());
			view.select("a.txt");
			area.setText("typed");
			combo(view).setSelectedItem("b.txt");
			assertEquals("text of b", area.getText());
		});
		assertEquals("typed", read(a));
	}

	@Test
	public void renamingCanChangeOnlyUpperAndLowerCase() throws Exception {
		write(tmp.newFile("notes.txt"), "text");
		write(tmp.newFile("other.txt"), "other");
		SwingUtilities.invokeAndWait(() -> {
			JTextArea area = new JTextArea();
			ClipboardView view = new ClipboardView(area, null, new TextEditorOption(), tmp.getRoot());
			view.select("notes.txt");
			assertEquals(null, view.rename("Notes.txt"));
			assertEquals("Notes.txt", view.getLoadedName());
			assertEquals("Notes.txt", combo(view).getSelectedItem());
			assertEquals("text", area.getText());
			assertNotNull("the name of another one", view.rename("other.txt"));
		});
		assertTrue(Arrays.asList(tmp.getRoot().list()).contains("Notes.txt"));
		assertEquals("other", read(new File(tmp.getRoot(), "other.txt")));
	}

	@Test
	public void aTextThatCannotBeSavedStaysOnScreen() throws Exception {
		File a = tmp.newFile("a.txt");
		tmp.newFile("b.txt");
		Assume.assumeTrue(a.setReadOnly() && !Files.isWritable(a.toPath()));
		try {
			SwingUtilities.invokeAndWait(() -> {
				JTextArea area = new JTextArea();
				ClipboardView view = new ClipboardView(area, null, null, tmp.getRoot());
				view.select("a.txt");
				area.setText("typed");
				combo(view).setSelectedItem("b.txt");
				assertEquals("a.txt", view.getLoadedName());
				assertEquals("a.txt", combo(view).getSelectedItem());
				assertEquals("typed", area.getText());
			});
		} finally {
			a.setWritable(true);
		}
	}

	/** Written in place, a full disk or a crash cut the text kept before */
	@Test
	public void theTextIsReplacedNotWrittenInPlace() throws Exception {
		File a = tmp.newFile("a.txt"), link = new File(tmp.newFolder("links"), "link"); // the link changes too when the file is written in place
		write(a, "kept before");
		tmp.newFile("b.txt");
		Files.createLink(link.toPath(), a.toPath());
		SwingUtilities.invokeAndWait(() -> {
			JTextArea area = new JTextArea();
			ClipboardView view = new ClipboardView(area, null, null, tmp.getRoot());
			view.select("a.txt");
			area.setText("typed");
			combo(view).setSelectedItem("b.txt");
		});
		assertEquals("typed", read(a));
		assertEquals("kept before", read(link));
	}
}
