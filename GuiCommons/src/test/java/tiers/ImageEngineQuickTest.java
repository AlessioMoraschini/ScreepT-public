package tiers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.Properties;

import javax.imageio.ImageIO;

import org.junit.Test;

import gui.commons.imagestudio.ImageEdit;
import gui.commons.imagestudio.ImageSettings;
import gui.commons.imagestudio.ImageSettingsStore;
import gui.commons.tabs.TabContent;
import gui.commons.tabs.TabImplementor;
import gui.commons.tabs.TabImplementors;

/** QUICK tier: pure logic, no window, a few seconds in total. Runs on every build. */
public class ImageEngineQuickTest {

	private static BufferedImage sample(int w, int h) {
		BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				img.setRGB(x, y, 0xFF000000 | ((x * 255 / w) << 16) | ((y * 255 / h) << 8) | 0x80);
			}
		}
		return img;
	}

	@Test
	public void targetSizeFollowsTheResizeMode() {
		ImageSettings s = new ImageSettings();
		s.resizeMode = ImageSettings.ResizeMode.PERCENT;
		s.percent = 50;
		assertEquals(50, ImageEdit.targetSize(100, 80, s)[0]);
		assertEquals(40, ImageEdit.targetSize(100, 80, s)[1]);
		s.resizeMode = ImageSettings.ResizeMode.FIT_BOX;
		s.width = 50;
		s.height = 50;
		assertEquals(50, ImageEdit.targetSize(100, 80, s)[0]);
		assertEquals(40, ImageEdit.targetSize(100, 80, s)[1]);
		s.resizeMode = ImageSettings.ResizeMode.WIDTH;
		s.width = 200;
		assertEquals(160, ImageEdit.targetSize(100, 80, s)[1]);
		s.resizeMode = ImageSettings.ResizeMode.EXACT;
		s.width = 7;
		s.height = 9;
		assertEquals(7, ImageEdit.targetSize(100, 80, s)[0]);
		assertEquals(9, ImageEdit.targetSize(100, 80, s)[1]);
	}

	@Test
	public void rotationSwapsTheSidesAndEveryFilterKeepsTheSize() {
		BufferedImage img = sample(40, 20);
		BufferedImage rotated = ImageEdit.rotateFlip(img, 90, false, false);
		assertEquals(20, rotated.getWidth());
		assertEquals(40, rotated.getHeight());
		for (ImageEdit.Filter filter : ImageEdit.Filter.values()) {
			BufferedImage out = ImageEdit.filter(img, filter);
			assertEquals(filter.name(), 40, out.getWidth());
			assertEquals(filter.name(), 20, out.getHeight());
		}
	}

	/** "Neon edges" gave a black picture whatever the photo was: here only the size was checked */
	@Test
	public void everyFilterShowsSomethingOfThePicture() {
		BufferedImage photo = new BufferedImage(240, 160, BufferedImage.TYPE_INT_RGB);
		java.awt.Graphics2D g = photo.createGraphics();
		g.setPaint(new java.awt.GradientPaint(0, 0, new java.awt.Color(255, 150, 60), 240, 160, new java.awt.Color(30, 50, 140)));
		g.fillRect(0, 0, 240, 160);
		g.setColor(new java.awt.Color(40, 200, 90));
		g.fillOval(30, 30, 80, 80);
		g.setColor(java.awt.Color.WHITE);
		g.fillRect(140, 60, 60, 50);
		g.dispose();
		for (ImageEdit.Filter filter : ImageEdit.Filter.values()) {
			BufferedImage out = ImageEdit.filter(photo, filter);
			java.util.Map<Integer, Integer> colors = new java.util.HashMap<>();
			int changed = 0;
			for (int y = 0; y < 160; y++) {
				for (int x = 0; x < 240; x++) {
					colors.merge(out.getRGB(x, y), 1, Integer::sum);
					changed += out.getRGB(x, y) != photo.getRGB(x, y) ? 1 : 0;
				}
			}
			assertTrue(filter + " gives one color only", colors.size() > 1);
			assertTrue(filter + " changes nothing", changed > 0);
			assertTrue(filter + " is almost empty: " + java.util.Collections.max(colors.values()), java.util.Collections.max(colors.values()) < 240 * 160 * 99 / 100);
		}
	}

	/** Computed here and no more by ConvolveOp, which ran out of memory on big photos with half of it free */
	@Test
	public void sharpenAndBlurGiveTheExactValues() {
		BufferedImage img = new BufferedImage(300, 200, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 200; y++) {
			for (int x = 0; x < 300; x++) {
				img.setRGB(x, y, 0xff646464);
			}
		}
		img.setRGB(150, 100, 0xff786450); // 120, 100, 80 on a flat 100
		BufferedImage sharp = ImageEdit.filter(img, ImageEdit.Filter.SHARPEN);
		assertEquals(0xffc86400, sharp.getRGB(150, 100)); // 5 * 120 - 400, 100, 5 * 80 - 400
		assertEquals(0xff506478, sharp.getRGB(151, 100));
		assertEquals(0xff646464, sharp.getRGB(151, 101));
		BufferedImage soft = ImageEdit.filter(img, ImageEdit.Filter.BLUR);
		assertEquals(0xff69645f, soft.getRGB(150, 100)); // a quarter of the difference
		BufferedImage softer = ImageEdit.filter(img, ImageEdit.Filter.BLUR_STRONG);
		assertEquals("flat and opaque up to the edges", 0xff646464, softer.getRGB(0, 0));
		assertEquals(0xff646464, softer.getRGB(299, 199));
		assertEquals("smaller than the kernel", 0xff102030, ImageEdit.filter(dot(), ImageEdit.Filter.BLUR_STRONG).getRGB(0, 0));
	}

	private static BufferedImage dot() {
		BufferedImage dot = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
		dot.setRGB(0, 0, 0xff102030);
		return dot;
	}

	@Test
	public void identitySettingsChangeNothing() {
		ImageSettings s = new ImageSettings();
		assertTrue(s.isIdentity());
		BufferedImage img = sample(10, 10);
		BufferedImage out = ImageEdit.apply(img, s);
		assertEquals(img.getRGB(3, 4), out.getRGB(3, 4));
		s.brightness = 10;
		assertFalse(s.isIdentity());
	}

	@Test
	public void formatsAndLossyQualityBehave() throws Exception {
		assertTrue(ImageEdit.writableFormats().contains("png"));
		assertTrue(ImageEdit.writableFormats().contains("jpg"));
		BufferedImage img = sample(200, 150);
		ImageSettings low = new ImageSettings();
		low.format = "jpg";
		low.quality = 10;
		ImageSettings high = low.copy();
		high.quality = 95;
		ByteArrayOutputStream a = new ByteArrayOutputStream();
		ByteArrayOutputStream b = new ByteArrayOutputStream();
		ImageEdit.write(img, a, low);
		ImageEdit.write(img, b, high);
		assertTrue("higher quality must weigh more", b.size() > a.size());
		assertNotNull(ImageIO.read(new java.io.ByteArrayInputStream(b.toByteArray())));
	}

	@Test
	public void presetRoundTripKeepsEverythingAndOutputOnlyKeepsJustTheOutput() throws Exception {
		ImageSettings s = new ImageSettings();
		s.format = "jpg";
		s.quality = 72;
		s.brightness = 15;
		s.gamma = 1.4;
		s.filters.add(ImageEdit.Filter.SEPIA);
		s.rotation = 90;
		s.flipH = true;
		s.background = new Color(10, 20, 30);
		File file = File.createTempFile("preset", ".properties");
		try {
			ImageSettingsStore.write(file, s);
			ImageSettings whole = new ImageSettings();
			ImageSettingsStore.load(file, whole, false);
			assertEquals(ImageSettingsStore.fingerprint(s), ImageSettingsStore.fingerprint(whole));
			ImageSettings output = new ImageSettings();
			ImageSettingsStore.load(file, output, true);
			assertEquals("jpg", output.format);
			assertEquals(72, output.quality);
			assertEquals(0, output.brightness);
			assertTrue(output.filters.isEmpty());
		} finally {
			file.delete();
		}
	}

	@Test
	public void unknownFilterAndBadValuesInAPresetAreIgnored() {
		Properties p = new Properties();
		p.setProperty("format", "png");
		p.setProperty("filters", "SEPIA,FILTER_OF_THE_FUTURE");
		p.setProperty("quality", "not a number");
		ImageSettings s = new ImageSettings();
		ImageSettingsStore.read(p, s, false);
		assertEquals(1, s.filters.size());
		assertEquals(90, s.quality);
	}

	/** Viewer used only to test the registry */
	private static class FakeViewer implements TabImplementor {
		private final String id;
		private final String ext;

		FakeViewer(String id, String ext) {
			this.id = id;
			this.ext = ext;
		}

		@Override
		public String getId() {
			return id;
		}

		@Override
		public String getDisplayName() {
			return id;
		}

		@Override
		public java.util.Set<String> getDefaultExtensions() {
			return java.util.Collections.singleton(ext);
		}

		@Override
		public boolean canOpen(File file) {
			return true;
		}

		@Override
		public TabContent open(File file) {
			return null;
		}
	}

	@Test
	public void associationsKeepOnlyTheDifferencesFromTheDefaults() {
		TabImplementors.register(new FakeViewer("fakeviewer", "zzfake"));
		TabImplementors.setOverrides(null);
		assertEquals("fakeviewer", TabImplementors.effectiveIdFor("zzfake"));
		assertEquals(TabImplementors.TEXT_ID, TabImplementors.effectiveIdFor("zzunknown"));
		TabImplementors.associate("zzfake", TabImplementors.TEXT_ID);
		assertEquals(TabImplementors.TEXT_ID, TabImplementors.effectiveIdFor("zzfake"));
		assertEquals("zzfake=text", TabImplementors.serializeOverrides());
		TabImplementors.associate("zzfake", "fakeviewer"); // back to the default: nothing to keep
		assertEquals("", TabImplementors.serializeOverrides());
		TabImplementors.loadOverrides("zzfake=text;broken;=x");
		assertEquals(1, TabImplementors.getOverrides().size());
		TabImplementors.setOverrides(null);
	}
}
