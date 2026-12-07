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
 *	 http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the
 * License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language governing permissions
 * and limitations under the License.
 */
package gui.commons.imagestudio.cli;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Random;

import javax.imageio.ImageIO;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** {@code scpt image}: edit, strip, info, naming rules and exit codes on small generated pictures */
public class ImageCliToolTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private File png;
	private File jpgWithComment;

	@Before
	public void pictures() throws Exception {
		BufferedImage bi = new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB);
		Random r = new Random(5);
		for (int y = 0; y < 100; y++)
			for (int x = 0; x < 200; x++)
				bi.setRGB(x, y, r.nextInt(0xFFFFFF));
		png = new File(tmp.getRoot(), "pic.png");
		ImageIO.write(bi, "png", png);
		ByteArrayOutputStream jpg = new ByteArrayOutputStream();
		ImageIO.write(bi, "jpg", jpg);
		byte[] j = jpg.toByteArray();
		byte[] comment = "hello-secret".getBytes(StandardCharsets.US_ASCII);
		ByteArrayOutputStream withComment = new ByteArrayOutputStream();
		withComment.write(j, 0, 2); // SOI
		withComment.write(new byte[] { (byte) 0xFF, (byte) 0xFE, 0, (byte) (comment.length + 2) });
		withComment.write(comment);
		withComment.write(j, 2, j.length - 2);
		jpgWithComment = new File(tmp.getRoot(), "photo.jpg");
		Files.write(jpgWithComment.toPath(), withComment.toByteArray());
	}

	private static final class Run {
		int code;
		String out;
		String err;
	}

	private static Run run(String... args) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ByteArrayOutputStream err = new ByteArrayOutputStream();
		Run r = new Run();
		r.code = new ImageCliTool().run(args, out, new PrintStream(err, true));
		r.out = new String(out.toByteArray(), StandardCharsets.UTF_8).trim();
		r.err = new String(err.toByteArray(), StandardCharsets.UTF_8);
		return r;
	}

	@Test
	public void resizeAndConvert() throws Exception {
		File dir = new File(tmp.getRoot(), "out");
		Run r = run("edit", "--resize", "50%", "--format", "jpg", "--quality", "80", png.getPath(), "-o", dir.getPath());
		assertEquals(r.err, 0, r.code);
		File made = new File(r.out);
		assertEquals("pic-edit.jpg", made.getName());
		BufferedImage back = ImageIO.read(made);
		assertEquals(100, back.getWidth());
		assertEquals(50, back.getHeight());
		assertTrue(png.isFile()); // the source stays
	}

	@Test
	public void sizesFiltersAndNeverOverwrites() throws Exception {
		Run a = run("edit", "--resize", "x40", "--filter", "sepia", "--filter-strength", "60", "--border", "2", png.getPath());
		assertEquals(a.err, 0, a.code);
		Run b = run("edit", "--resize", "x40", png.getPath());
		assertTrue(b.out, b.out.endsWith("pic-edit (1).png"));
		BufferedImage img = ImageIO.read(new File(b.out));
		assertEquals(80, img.getWidth());
		assertEquals(40, img.getHeight());
		Run geo = run("edit", "--resize", "10x10!", "--crop", "3:2", "--rotate", "90", png.getPath(), "--suffix", "-x");
		assertEquals(geo.err, 0, geo.code);
		assertTrue(geo.out.endsWith("pic-x.png"));
		assertTrue(run("filters").out.contains("sepia"));
	}

	@Test
	public void stripRemovesTheCommentWithoutReencoding() throws Exception {
		Run r = run("strip", jpgWithComment.getPath());
		assertEquals(r.err, 0, r.code);
		assertTrue(r.out.endsWith("photo-clean.jpg"));
		byte[] clean = Files.readAllBytes(new File(r.out).toPath());
		assertTrue(new String(Files.readAllBytes(jpgWithComment.toPath()), StandardCharsets.ISO_8859_1).contains("hello-secret"));
		assertTrue(!new String(clean, StandardCharsets.ISO_8859_1).contains("hello-secret"));
		Run again = run("strip", r.out);
		assertEquals("", again.out);
		assertTrue(again.err.contains("no metadata"));
	}

	@Test
	public void infoShowsSizeAndMetadata() {
		Run r = run("info", jpgWithComment.getPath());
		assertEquals(r.err, 0, r.code);
		assertTrue(r.out, r.out.contains("200x100"));
		assertTrue(r.out.contains("metadata:"));
	}

	@Test
	public void wrongUsageIsExitCodeTwo() {
		assertEquals(2, run("edit", png.getPath()).code); // nothing to do
		assertEquals(2, run("edit", "--filter", "nonsense", png.getPath()).code);
		assertEquals(2, run("edit", "--resize", "big", png.getPath()).code);
		assertEquals(2, run("edit", "--rotate", "45", png.getPath()).code);
		assertEquals(2, run("edit", "--format", "xyz", png.getPath()).code);
		assertEquals(2, run("edit", "--blur", "9", new File(tmp.getRoot(), "missing.png").getPath()).code);
		assertEquals(2, run("explode", png.getPath()).code);
		assertEquals(2, run("edit", "--blur", "5").code); // no file
		assertEquals(0, run("--help").code);
	}
}
