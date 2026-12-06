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
package gui.commons.frameutils.frame;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.AbstractButton;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import various.common.light.i18n.I18n;

/** The file properties window fills its rows from the background passes and compares a pasted hash */
public class FilePropertiesFrameTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private FilePropertiesFrame frame;
	private long limit;

	@Before
	public void display() {
		Assume.assumeFalse(GraphicsEnvironment.isHeadless());
		limit = FilePropertiesFrame.autoHashLimit;
	}

	@After
	public void close() throws Exception {
		FilePropertiesFrame.autoHashLimit = limit;
		if (frame != null) {
			SwingUtilities.invokeAndWait(frame::dispose);
		}
	}

	@Test
	public void textFileShowsChecksumsLinesAndEndingsAndComparesAHash() throws Exception {
		byte[] data = "alpha\r\nbeta\r\ngamma".getBytes(StandardCharsets.UTF_8);
		File file = tmp.newFile("notes.txt");
		Files.write(file.toPath(), data);
		open(file);
		String sha256 = FileInspector.hex(MessageDigest.getInstance("SHA-256").digest(data));
		waitFor(() -> sha256.equals(value("SHA-256")));
		assertEquals(FileInspector.hex(MessageDigest.getInstance("MD5").digest(data)), value("MD5"));
		assertEquals("3", value(I18n.t("props.lines")));
		assertEquals("CRLF (Windows)", value(I18n.t("props.line_endings")));
		assertEquals("ASCII", value(I18n.t("props.encoding")));
		assertEquals("txt", value(I18n.t("props.extension")));
		assertEquals("notes.txt", onEdt(frame::getTitle));

		// a pasted hash, with spaces and upper case, is recognised
		onEdt(() -> {
			compareField().setText(" " + sha256.toUpperCase() + " ");
			return null;
		});
		assertEquals("✓ SHA-256", onEdt(() -> compareResult().getText()));
		onEdt(() -> {
			compareField().setText("deadbeef");
			return null;
		});
		assertEquals("✗", onEdt(() -> compareResult().getText()));
		onEdt(() -> {
			compareField().setText("");
			return null;
		});
		assertEquals(" ", onEdt(() -> compareResult().getText()));

		// refresh after a change reads the file again
		byte[] changed = "x\ny\n".getBytes(StandardCharsets.UTF_8);
		Files.write(file.toPath(), changed);
		click(I18n.t("props.refresh"));
		String md5 = FileInspector.hex(MessageDigest.getInstance("MD5").digest(changed));
		waitFor(() -> md5.equals(value("MD5")));
		assertEquals("LF (Unix)", value(I18n.t("props.line_endings")));
		paint();
	}

	@Test
	public void bigFileWaitsForTheUserThenComputes() throws Exception {
		FilePropertiesFrame.autoHashLimit = 1;
		File file = tmp.newFile("big.bin");
		byte[] data = { 1, 0, 2, 0 };
		Files.write(file.toPath(), data);
		open(file);
		assertEquals(I18n.t("props.hash_on_request"), value("MD5"));
		click(I18n.t("props.compute"));
		String md5 = FileInspector.hex(MessageDigest.getInstance("MD5").digest(data));
		waitFor(() -> md5.equals(value("MD5")));
		assertEquals(I18n.t("props.binary"), value(I18n.t("props.encoding")));
		// stop with nothing running only hides the progress
		click(I18n.t("props.stop"));
	}

	@Test
	public void folderShowsItsItemsAndSize() throws Exception {
		File dir = tmp.newFolder("project");
		Files.write(new File(dir, "a.txt").toPath(), new byte[2048]);
		assertTrue(new File(dir, "src").mkdir());
		Files.write(new File(dir, "src/b.txt").toPath(), new byte[1024]);
		open(dir);
		String items = I18n.fmt("props.items_value", FileInspector.grouped(2), FileInspector.grouped(1));
		waitFor(() -> items.equals(value(I18n.t("props.items"))));
		assertTrue(value(I18n.t("props.total_size")).contains(FileInspector.grouped(3072)));
		assertFalse("no checksums for a folder", onEdt(() -> field("MD5").isShowing()));
		paint();
	}

	@Test
	public void imageShowsItsSizeAndMissingFileChangesNothing() throws Exception {
		File png = tmp.newFile("pic.png");
		javax.imageio.ImageIO.write(new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB), "png", png);
		open(png);
		waitFor(() -> value(I18n.t("props.dimensions")).startsWith("40 × 30 px"));
		onEdt(() -> {
			frame.refreshValues(new File(tmp.getRoot(), "missing"));
			frame.refreshValues(null);
			return null;
		});
		assertEquals(png, frame.fileUnderAnalysis);
	}

	////////// HELPERS ////////////////

	private void open(File file) throws Exception {
		frame = onEdt(() -> {
			FilePropertiesFrame f = new FilePropertiesFrame(file, false);
			f.setVisible(true);
			return f;
		});
	}

	private void paint() throws Exception {
		onEdt(() -> {
			BufferedImage image = new BufferedImage(frame.getWidth(), frame.getHeight(), BufferedImage.TYPE_INT_ARGB);
			frame.getContentPane().paint(image.getGraphics());
			return null;
		});
	}

	private List<Component> all() {
		List<Component> list = new ArrayList<>();
		collect(frame.getContentPane(), list);
		return list;
	}

	private static void collect(Container c, List<Component> list) {
		for (Component child : c.getComponents()) {
			list.add(child);
			if (child instanceof Container) {
				collect((Container) child, list);
			}
		}
	}

	/** The value field right after the label with that text */
	private JTextField field(String label) {
		List<Component> list = all();
		for (int i = 0; i < list.size(); i++) {
			if (list.get(i) instanceof JLabel && label.equals(((JLabel) list.get(i)).getText())) {
				for (int k = i + 1; k < list.size(); k++) {
					if (list.get(k) instanceof JTextField) {
						return (JTextField) list.get(k);
					}
				}
			}
		}
		throw new AssertionError("no row " + label);
	}

	private String value(String label) throws Exception {
		return onEdt(() -> field(label).getText());
	}

	private JTextField compareField() {
		return field(I18n.t("props.compare"));
	}

	private JLabel compareResult() {
		List<Component> list = all();
		return (JLabel) list.get(list.indexOf(compareField()) + 1);
	}

	private void click(String text) throws Exception {
		onEdt(() -> {
			for (Component c : all()) {
				if (c instanceof AbstractButton && text.equals(((AbstractButton) c).getText())) {
					((AbstractButton) c).doClick();
					return null;
				}
			}
			throw new AssertionError("no button " + text);
		});
	}

	private static void waitFor(Callable<Boolean> condition) throws Exception {
		long end = System.currentTimeMillis() + 10000;
		while (!onEdt(condition)) {
			assertTrue("timed out", System.currentTimeMillis() < end);
			Thread.sleep(30);
		}
		assertNotNull(condition);
	}

	private static <T> T onEdt(Callable<T> task) throws Exception {
		if (SwingUtilities.isEventDispatchThread()) {
			return task.call();
		}
		AtomicReference<T> result = new AtomicReference<>();
		AtomicReference<Exception> error = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> {
			try {
				result.set(task.call());
			} catch (Exception e) {
				error.set(e);
			}
		});
		if (error.get() != null) {
			throw error.get();
		}
		return result.get();
	}
}
