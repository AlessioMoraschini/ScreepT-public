package plugin.external.root.media;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.List;

import org.junit.Test;

import multimedia.conversion.media.OutputFormat;

public class FfmpegSectionArgumentsTest {

	private static String args(String extension, long start, long end, boolean removeAudio) throws Exception {
		List<String> a = FfmpegEngine.arguments(new File("in.mkv"), new File("out." + extension),
				new OutputFormat(extension, extension, OutputFormat.Kind.VIDEO), start, end, removeAudio);
		return String.join(" ", a);
	}

	@Test
	public void theStartGoesBeforeTheInputAndTheLengthAfter() throws Exception {
		String a = args("mp3", 12500, 20000, false);
		assertTrue(a, a.indexOf("-ss") >= 0 && a.indexOf("-ss") < a.indexOf("-i"));
		assertTrue(a, a.indexOf("-t ") > a.indexOf("-i"));
		assertTrue(a, a.contains("7.5"));
	}

	@Test
	public void theWholeFileHasNoCut() throws Exception {
		String a = args("mp3", 0, -1, false);
		assertFalse(a, a.contains("-ss"));
		assertFalse(a, a.contains("-t "));
	}

	@Test
	public void withoutAudio() throws Exception {
		assertTrue(args("gif", 0, -1, true).contains("-an"));
	}
}
