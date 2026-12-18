package updater.signing;

import java.io.File;
import java.nio.file.Files;
import java.security.PrivateKey;

/** A throwaway signing key for the tests (plain file in a temporary folder) */
public final class TestKeys {

	public final File dir;
	public final File file;
	public final String publicKey;
	private final PrivateKey key;

	public TestKeys(String name) throws Exception {
		dir = Files.createTempDirectory("screept-test-keys").toFile();
		dir.deleteOnExit();
		file = new File(dir, name + SigningKeys.EXTENSION);
		file.deleteOnExit();
		publicKey = SigningKeys.generate(file, false);
		key = SigningKeys.load(file);
	}

	/** Lists and signs the program files of a folder, as the release does (ScreepT_authenticity.txt and its signature) */
	public void signProgramFiles(File appDir, String version) throws Exception {
		AppIntegrity.write(appDir, version, key);
	}

	public byte[] sign(byte[] content) throws Exception {
		return SigningKeys.sign(content, key);
	}
}
