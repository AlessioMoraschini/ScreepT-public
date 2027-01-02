package resources;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** The properties without which nothing starts, after an update that was cut: the ones put aside come back */
public class RecoverMappingsTest {

	@Rule
	public final TemporaryFolder tmp = new TemporaryFolder();

	private String after(String mappings, String putAside) throws Exception {
		File folder = tmp.newFolder(), file = new File(folder, "m.properties"), aside = new File(folder, "UPDATES/previous/m.properties");
		if (mappings != null) {
			Files.write(file.toPath(), mappings.getBytes(StandardCharsets.UTF_8));
		}
		if (putAside != null) {
			aside.getParentFile().mkdirs();
			Files.write(aside.toPath(), putAside.getBytes(StandardCharsets.UTF_8));
		}
		GeneralConfig.recoverMappings(file, aside);
		return file.exists() ? new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8) : null;
	}

	@Test
	public void missingOrEmptyTheOldOnesComeBack() throws Exception {
		assertEquals("old", after(null, "old"));
		assertEquals("old", after("", "old"));
	}

	@Test
	public void theOnesThatAreThereStay() throws Exception {
		assertEquals("new", after("new", "old"));
		assertEquals("new", after("new", null));
		assertEquals("nothing to take them from: nothing is invented", null, after(null, null));
	}
}
