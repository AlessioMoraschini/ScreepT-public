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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.imageio.ImageIO;
import javax.swing.DefaultListModel;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JProgressBar;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import various.common.light.i18n.I18n;

/** The workers of the two batch windows, without the windows: with "overwrite" no picture of the list takes the place of another one */
public class BatchKeepsTheOriginalsTest {

	private static final int OVERWRITE = 1;

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	////////////////////////////////// pictures //////////////////////////////////

	private File picture(String name, Color color) throws Exception {
		BufferedImage image = new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB);
		Graphics g = image.getGraphics();
		g.setColor(color);
		g.fillRect(0, 0, 20, 20);
		g.dispose();
		File file = new File(tmp.getRoot(), name);
		assertTrue(ImageIO.write(image, name.substring(name.lastIndexOf('.') + 1), file));
		return file;
	}

	private static String color(File file) throws Exception {
		Color c = new Color(ImageIO.read(file).getRGB(10, 10));
		return c.getRed() > 200 ? "red" : c.getGreen() > 200 ? "green" : c.getBlue() > 200 ? "blue" : c.toString();
	}

	////////////////////////////////// workers //////////////////////////////////

	/** A window cannot be built without a display: only the fields that the worker reads are there */
	private static Object windowless(Class<?> type) throws Exception {
		Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
		field.setAccessible(true);
		Object window = ((sun.misc.Unsafe) field.get(null)).allocateInstance(type);
		set(window, "progress", new JProgressBar());
		set(window, "lblProgress", new JLabel());
		return window;
	}

	private static void set(Object owner, String name, Object value) throws Exception {
		Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
		unsafe.setAccessible(true);
		sun.misc.Unsafe u = (sun.misc.Unsafe) unsafe.get(null);
		u.putObject(owner, u.objectFieldOffset(owner.getClass().getDeclaredField(name)), value);
	}

	private static Class<?> inner(String name) throws Exception {
		return Class.forName("gui.commons.imagestudio." + name);
	}

	private static Object create(Class<?> type, Object... arguments) throws Exception {
		Constructor<?> constructor = type.getDeclaredConstructors()[0];
		constructor.setAccessible(true);
		return constructor.newInstance(arguments);
	}

	private static Object run(Object worker) throws Exception {
		Method work = worker.getClass().getDeclaredMethod("doInBackground");
		work.setAccessible(true);
		return work.invoke(worker);
	}

	private int[] batch(String pattern, File... sources) throws Exception {
		Object window = windowless(BatchDialog.class);
		set(window, "fieldPattern", new JTextField(pattern));
		set(window, "comboDigits", new JComboBox<String>(new String[] { "1", "2" }));
		set(window, "spinStart", new JSpinner(new SpinnerNumberModel(1, 0, 999, 1)));
		DefaultListModel<File> model = new DefaultListModel<File>();
		for (File source : sources) {
			model.addElement(source);
		}
		set(window, "listModel", model);
		ImageSettings settings = new ImageSettings();
		settings.format = "jpg";
		return (int[]) run(create(inner("BatchDialog$BatchWorker"), window, Arrays.asList(sources), tmp.getRoot(), settings, OVERWRITE));
	}

	private static List<Object> entries(File root, File... files) throws Exception {
		List<Object> list = new ArrayList<Object>();
		for (File file : files) {
			list.add(create(inner("MetadataCleanerDialog$Entry"), file, root));
		}
		return list;
	}

	private static Object cleaner(List<Object> list, MetadataStripper.Options options, boolean replace, File target, String pattern) throws Exception {
		return create(inner("MetadataCleanerDialog$CleanWorker"), windowless(MetadataCleanerDialog.class), list, options, replace, target, null, pattern, OVERWRITE, true, true,
				false);
	}

	private static String result(Object entry) throws Exception {
		Field field = entry.getClass().getDeclaredField("result");
		field.setAccessible(true);
		return String.valueOf(field.get(entry));
	}

	////////////////////////////////// batch //////////////////////////////////

	@Test
	public void twoPicturesWithTheSameNameAndAnotherExtensionAreBothKept() throws Exception {
		File bmp = picture("a.bmp", Color.RED);
		File jpg = picture("a.jpg", Color.BLUE);
		assertEquals(2, batch("{name}", bmp, jpg)[0]);
		assertEquals("the other picture of the list", "blue", color(jpg));
		assertEquals("red", color(new File(tmp.getRoot(), "a_1.jpg")));
	}

	@Test
	public void numbersGivenToThePicturesNeverTakeTheNameOfAnotherOne() throws Exception {
		File one = picture("1.jpg", Color.BLUE);
		File ten = picture("10.jpg", Color.RED);
		File two = picture("2.jpg", Color.GREEN);
		assertEquals(3, batch("{n}", one, ten, two)[0]);
		assertEquals("blue", color(one));
		assertEquals("green", color(two));
		assertEquals("red", color(new File(tmp.getRoot(), "2_1.jpg")));
	}

	@Test
	public void overwriteStillReplacesThePictureItselfAndTheFilesOutOfTheList() throws Exception {
		File mine = picture("a.jpg", Color.BLUE);
		File old = picture("b.jpg", Color.GREEN);
		File source = picture("b.bmp", Color.RED);
		assertEquals(2, batch("{name}", mine, source)[0]);
		assertEquals("red", color(old));
		assertEquals("no copies with a number", 3, tmp.getRoot().list().length);
	}

	////////////////////////////////// metadata cleaner //////////////////////////////////

	@Test
	public void cleanedCopiesNeverTakeTheNameOfAnotherPicture() throws Exception {
		File one = picture("1.jpg", Color.BLUE);
		File ten = picture("10.jpg", Color.RED);
		File two = picture("2.jpg", Color.GREEN);
		run(cleaner(entries(null, one, ten, two), new MetadataStripper.Options(), false, tmp.getRoot(), "{n}"));
		assertEquals("blue", color(one));
		assertEquals("green", color(two));
		assertEquals("red", color(new File(tmp.getRoot(), "2_1.jpg")));
	}

	/** The same folder reached by a link, as a network drive would be */
	private File link() throws Exception {
		File link = new File(tmp.newFolder(), "link");
		try {
			Files.createSymbolicLink(link.toPath(), tmp.getRoot().toPath());
		} catch (java.io.IOException e) { // on Windows only for who can: a junction is for everybody
			Process junction = new ProcessBuilder("cmd", "/c", "mklink", "/J", link.getPath(), tmp.getRoot().getPath()).redirectErrorStream(true)
					.redirectOutput(tmp.newFile()).start();
			junction.waitFor();
		}
		org.junit.Assume.assumeTrue(link.isDirectory());
		return link;
	}

	@Test
	public void theOriginalsAreKeptAlsoWhenTheFolderIsWrittenInAnotherWay() throws Exception {
		File one = picture("1.jpg", Color.BLUE);
		File ten = picture("10.jpg", Color.RED);
		File two = picture("2.jpg", Color.GREEN);
		File link = link();
		try {
			run(cleaner(entries(null, one, ten, two), new MetadataStripper.Options(), false, link, "{n}"));
			assertEquals("green", color(two));
			assertEquals("red", color(new File(tmp.getRoot(), "2_1.jpg")));
		} finally {
			assertTrue(link.delete()); // only the link
		}
		assertEquals("blue", color(one));
	}

	@Test
	public void aCopyIsNeverWrittenOverItsOwnOriginal() throws Exception {
		File jpg = picture("a.jpg", Color.BLUE);
		byte[] before = Files.readAllBytes(jpg.toPath());
		byte[] tagged = Arrays.copyOf(before, before.length + 4); // something to remove after the picture
		Files.write(jpg.toPath(), tagged);
		List<Object> list = entries(null, jpg);
		run(cleaner(list, new MetadataStripper.Options(), false, new File(tmp.newFolder("sub"), ".."), "{name}"));
		assertEquals(result(list.get(0)), tagged.length, jpg.length());
		assertEquals(I18n.t("batch.skipped_same_file_as_the_original"), result(list.get(0)));
	}

	@Test
	public void aFileTooBigForTheMemoryDoesNotStopTheOthers() throws Exception {
		File huge = new File(tmp.getRoot(), "huge.jpg") {
			private static final long serialVersionUID = 1L;

			@Override
			public Path toPath() {
				throw new OutOfMemoryError("Required array size too large");
			}
		};
		List<Object> list = entries(null, huge, picture("b.jpg", Color.RED));
		run(cleaner(list, new MetadataStripper.Options(), true, null, "{name}"));
		assertTrue(result(list.get(0)), result(list.get(0)).contains("too large"));
		assertEquals(I18n.t("batch.nothing_to_remove"), result(list.get(1)));
	}

	@Test
	public void theFoldersOfAWholeDriveKeepTheirNames() throws Exception {
		File root = tmp.getRoot().toPath().getRoot().toFile();
		File target = new File(tmp.getRoot(), "out");
		Object worker = cleaner(entries(root), new MetadataStripper.Options(), false, target, "{name}");
		Method destination = worker.getClass().getDeclaredMethod("destinationOf", inner("MetadataCleanerDialog$Entry"), int.class, String.class);
		destination.setAccessible(true);
		File photo = new File(new File(root, "photos"), "x.jpg");
		assertEquals(new File(new File(target, "photos"), "x.jpg"), destination.invoke(worker, entries(root, photo).get(0), 1, ""));
		File sub = new File(new File(new File(root, "photos"), "2026"), "x.jpg");
		assertEquals(new File(new File(target, "2026"), "x.jpg"), destination.invoke(worker, entries(new File(root, "photos"), sub).get(0), 1, ""));
		File top = new File(root, "x.jpg");
		assertEquals(new File(target, "x.jpg"), destination.invoke(worker, entries(root, top).get(0), 1, ""));
	}

	@Test
	public void aLocationLeftAfterThePictureIsTold() throws Exception {
		File photo = picture("motion.jpg", Color.RED);
		Files.write(photo.toPath(), "....\u00a9xyz\0\u0012\u0015\u00c7+45.6495+009.6053/".getBytes("ISO-8859-1"), java.nio.file.StandardOpenOption.APPEND);
		MetadataStripper.Options location = new MetadataStripper.Options();
		location.mode = MetadataStripper.Mode.LOCATION;
		List<Object> list = entries(null, photo);
		run(cleaner(list, location, true, null, "{name}"));
		assertTrue(result(list.get(0)), result(list.get(0)).endsWith(I18n.t("batch.location_left")));
	}
}
