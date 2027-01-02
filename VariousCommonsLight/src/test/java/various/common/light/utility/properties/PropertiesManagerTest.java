package various.common.light.utility.properties;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import java.io.File;
import java.nio.file.Files;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class PropertiesManagerTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	/** The paths of the application and the list of the plugins are kept this way: a full disk or a crash must not empty them */
	@Test
	public void theFileIsReplacedNotWrittenInPlace() throws Exception {
		File file = tmp.newFile("paths.properties"), link = new File(tmp.getRoot(), "link"); // the link changes too when the file is written in place
		Files.write(file.toPath(), "one=1\ntwo=2\n".getBytes("UTF-8"));
		Files.createLink(link.toPath(), file.toPath());
		byte[] before = Files.readAllBytes(link.toPath());
		new PropertiesManager(file.getPath()).saveProperty("one", "changed");
		assertArrayEquals(before, Files.readAllBytes(link.toPath()));
		assertEquals("changed", new PropertiesManager(file.getPath()).getProperty("one"));
		assertEquals("2", new PropertiesManager(file.getPath()).getProperty("two"));
	}
}
