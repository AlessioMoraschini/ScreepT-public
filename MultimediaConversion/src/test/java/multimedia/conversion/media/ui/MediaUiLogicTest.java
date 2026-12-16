package multimedia.conversion.media.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import multimedia.conversion.media.MediaEngine;
import multimedia.conversion.media.OutputFormat;
import multimedia.conversion.media.ui.Playlist.Repeat;

/** Queue, time codes, range of the export: no windows and no sound */
public class MediaUiLogicTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private final Playlist list = new Playlist();

	private static List<File> files(String... names) {
		List<File> out = new ArrayList<File>();
		for (String n : names) {
			out.add(new File(n));
		}
		return out;
	}

	private String order() {
		StringBuilder out = new StringBuilder();
		for (Playlist.Entry e : list.entries()) {
			out.append(e.file.getName());
		}
		return out.toString();
	}

	@Before
	public void four() {
		list.add(files("a", "b", "c", "d"));
	}

	@Test
	public void withoutRepeatItStopsAfterTheLast() {
		list.select(2);
		assertEquals(3, list.afterEnd());
		list.select(3);
		assertEquals(-1, list.afterEnd());
	}

	@Test
	public void repeatAllGoesAround() {
		list.setRepeat(Repeat.ALL);
		list.select(3);
		assertEquals(0, list.afterEnd());
		list.select(0);
		assertEquals(3, list.previous());
	}

	@Test
	public void repeatOneStaysButTheButtonsStillMove() {
		list.setRepeat(Repeat.ONE);
		list.select(1);
		assertEquals(1, list.afterEnd());
		assertEquals(2, list.next());
		assertEquals(0, list.previous());
	}

	@Test
	public void theRepeatButtonCyclesThroughTheThreeModes() {
		assertEquals(Repeat.ONE, Repeat.OFF.following());
		assertEquals(Repeat.ALL, Repeat.ONE.following());
		assertEquals(Repeat.OFF, Repeat.ALL.following());
	}

	@Test
	public void moveDownAndUp() {
		assertEquals(2, list.move(new int[] { 0 }, 3));
		assertEquals("bcad", order());
		assertEquals(0, list.move(new int[] { 3 }, 0));
		assertEquals("dbca", order());
	}

	@Test
	public void moveASparseSelectionToTheEnd() {
		assertEquals(2, list.move(new int[] { 0, 2 }, 4));
		assertEquals("bdac", order());
	}

	@Test
	public void theFileOnStaysOnWhenItIsMoved() {
		list.select(0);
		list.move(new int[] { 0 }, 4);
		assertEquals(3, list.currentIndex());
	}

	@Test
	public void removingOthersKeepsTheCurrent() {
		list.select(2);
		list.remove(new int[] { 0, 3 });
		assertEquals("bc", order());
		assertEquals(1, list.currentIndex());
	}

	@Test
	public void afterRemovingTheCurrentItGoesOnFromThere() {
		list.select(2);
		list.remove(new int[] { 0, 2 });
		assertNull(list.current());
		assertEquals("d is next", 1, list.next());
		assertEquals("b is before", 0, list.previous());
	}

	@Test
	public void theSameFileTwiceIsTwoEntries() {
		list.clear();
		list.add(files("x", "x"));
		list.select(1);
		assertEquals(1, list.currentIndex());
		list.remove(new int[] { 0 });
		assertEquals(0, list.currentIndex());
	}

	@Test
	public void emptyQueue() {
		list.clear();
		assertEquals(-1, list.next());
		assertEquals(-1, list.previous());
		assertEquals(-1, list.afterEnd());
	}

	@Test
	public void timeCodes() {
		assertEquals("01:05.3", TimeCode.format(65_300));
		assertEquals("1:00:00.0", TimeCode.format(3_600_000));
		assertEquals(65_300, TimeCode.parse("01:05.3"));
		assertEquals(3_723_450, TimeCode.parse("1:02:03,45"));
		assertEquals(7_000, TimeCode.parse("7"));
		assertEquals(-1, TimeCode.parse("soon"));
		assertEquals(-1, TimeCode.parse(""));
	}

	@Test
	public void theRangeStaysInsideTheFile() {
		RangeSlider range = new RangeSlider(10_000);
		range.setRange(-500, 99_999);
		assertEquals(0, range.start());
		assertEquals(10_000, range.end());
		range.setRange(9_999, 2_000);
		assertEquals(9_900, range.start());
		assertEquals(10_000, range.end());
		range.setRange(5_000, 4_000);
		assertEquals(5_100, range.end());
	}

	@Test
	public void draggingTheHandlesAndTheRange() {
		RangeSlider range = new RangeSlider(10_000);
		range.setSize(1032, 100);
		range.press(16);
		range.drag(216);
		assertEquals(2_000, range.start());
		range.press(1016);
		range.drag(616);
		assertEquals(6_000, range.end());
		range.press(416);
		range.drag(516);
		assertEquals(3_000, range.start());
		assertEquals(7_000, range.end());
	}

	@Test
	public void theExtensionIsAddedOnlyWhenMissing() {
		assertEquals("clip.mp4", SectionExportDialog.withExtension(new File("clip"), "mp4").getName());
		assertEquals("clip.MP4", SectionExportDialog.withExtension(new File("clip.MP4"), "mp4").getName());
	}

	@Test
	public void theSourceIsRecognisedAsTarget() throws IOException {
		File source = tmp.newFile("v.mp4");
		assertTrue(SectionExportDialog.sameFile(new File(tmp.getRoot(), "v.mp4"), source));
		assertFalse(SectionExportDialog.sameFile(new File(tmp.getRoot(), "w.mp4"), source));
	}

	@Test
	public void aFailedExportLeavesTheExistingTargetAlone() throws IOException {
		File target = tmp.newFile("out.mp3");
		Files.write(target.toPath(), "before".getBytes(StandardCharsets.UTF_8));
		MediaEngine failing = (MediaEngine) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { MediaEngine.class },
				(proxy, method, args) -> {
					Files.write(((File) args[1]).toPath(), "half".getBytes(StandardCharsets.UTF_8));
					throw new IOException("boom");
				});
		try {
			SectionExportDialog.export(failing, new File("in.mp4"), target, new OutputFormat("mp3", "MP3", OutputFormat.Kind.AUDIO), 0, -1,
					false, null);
			fail();
		} catch (IOException expected) {
			assertEquals("before", new String(Files.readAllBytes(target.toPath()), StandardCharsets.UTF_8));
			assertEquals("no partial file stays", 1, tmp.getRoot().list().length);
		}
	}
}
