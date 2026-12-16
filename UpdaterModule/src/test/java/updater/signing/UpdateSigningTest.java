package updater.signing;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.PrivateKey;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import updater.signing.UploadSigner.Choice;

public class UpdateSigningTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private final byte[] manifest = "version=0.9.200\nupdates.zip=abc\n".getBytes(StandardCharsets.UTF_8);

	private TestKeys work;
	private TestKeys reserve;
	private TestKeys stranger;
	private List<String> trusted;

	@Before
	public void keys() throws Exception {
		work = new TestKeys("work");
		reserve = new TestKeys("reserve");
		stranger = new TestKeys("stranger");
		trusted = Arrays.asList(work.publicKey, reserve.publicKey);
	}

	// ------------------------------------------------------------------ verification

	@Test
	public void theWorkKeyIsAccepted() throws Exception {
		assertTrue(UpdateTrust.isSignedBy(manifest, work.sign(manifest), trusted));
	}

	@Test
	public void theReserveKeyIsAccepted() throws Exception {
		assertTrue(UpdateTrust.isSignedBy(manifest, reserve.sign(manifest), trusted));
	}

	@Test
	public void anotherKeyIsRefused() throws Exception {
		assertFalse(UpdateTrust.isSignedBy(manifest, stranger.sign(manifest), trusted));
	}

	@Test
	public void everySingleAlteredByteIsRefused() throws Exception {
		byte[] signature = work.sign(manifest);
		for (int i = 0; i < manifest.length; i++) {
			byte[] altered = manifest.clone();
			altered[i] ^= 1;
			assertFalse("byte " + i, UpdateTrust.isSignedBy(altered, signature, trusted));
		}
	}

	@Test
	public void appendedAndTruncatedContentIsRefused() throws Exception {
		byte[] signature = work.sign(manifest);
		assertFalse(UpdateTrust.isSignedBy(Arrays.copyOf(manifest, manifest.length + 1), signature, trusted));
		assertFalse(UpdateTrust.isSignedBy(Arrays.copyOf(manifest, manifest.length - 1), signature, trusted));
	}

	@Test
	public void missingEmptyOrGarbageSignaturesAreRefused() {
		assertFalse(UpdateTrust.isSignedBy(manifest, null, trusted));
		assertFalse(UpdateTrust.isSignedBy(manifest, new byte[0], trusted));
		assertFalse(UpdateTrust.isSignedBy(manifest, "not base64 !!!".getBytes(), trusted));
		assertFalse(UpdateTrust.isSignedBy(manifest, "AAAA".getBytes(), trusted));
		assertFalse(UpdateTrust.isSignedBy(manifest, "<html>404</html>".getBytes(), trusted));
	}

	@Test
	public void noTrustedKeysMeansNothingIsAccepted() throws Exception {
		assertFalse(UpdateTrust.isSignedBy(manifest, work.sign(manifest), Collections.<String>emptyList()));
		assertFalse(UpdateTrust.isSignedBy(manifest, work.sign(manifest), Collections.singletonList("broken key")));
	}

	@Test
	public void theApplicationShipsTwoDifferentValidKeys() throws Exception {
		List<String> embedded = UpdateTrust.embeddedKeys();
		assertEquals(2, embedded.size());
		assertFalse(embedded.get(0).equals(embedded.get(1)));
		for (String key : embedded) {
			assertEquals("EC", UpdateTrust.parsePublic(key).getAlgorithm());
		}
	}

	@Test
	public void theApplicationKeysDoNotAcceptOtherSigners() throws Exception {
		assertFalse(UpdateTrust.isSignedBy(manifest, stranger.sign(manifest), UpdateTrust.embeddedKeys()));
	}

	// ------------------------------------------------------------------ key files

	@Test
	public void anExistingKeyIsNeverOverwritten() throws Exception {
		byte[] before = Files.readAllBytes(work.file.toPath());
		try {
			SigningKeys.generate(work.file, false);
			fail();
		} catch (IOException expected) {
			assertArrayEquals(before, Files.readAllBytes(work.file.toPath()));
		}
	}

	@Test
	public void aDpapiKeyDoesNotContainThePrivateKeyInClearAndSigns() throws Exception {
		Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
		File file = new File(tmp.getRoot(), "protected" + SigningKeys.EXTENSION);
		String pub = SigningKeys.generate(file, true);
		String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
		assertTrue(text.contains("format=dpapi"));
		PrivateKey key = SigningKeys.load(file);
		assertFalse(text.contains(java.util.Base64.getEncoder().encodeToString(key.getEncoded()).replace("=", "")));
		assertTrue(UpdateTrust.isSignedBy(manifest, SigningKeys.sign(manifest, key), Collections.singletonList(pub)));
	}

	@Test
	public void thePublicKeyWrittenInAFileIsNotBelieved() throws Exception {
		String forged = new String(Files.readAllBytes(stranger.file.toPath()), StandardCharsets.UTF_8)
				.replace(stranger.publicKey.replace("=", "\\="), work.publicKey.replace("=", "\\="));
		File dir = tmp.newFolder();
		Files.write(new File(dir, "forged" + SigningKeys.EXTENSION).toPath(), forged.getBytes(StandardCharsets.UTF_8));
		assertNull(SigningKeys.findUsable(dir, trusted));
	}

	@Test
	public void damagedFilesAreSkipped() throws Exception {
		File dir = tmp.newFolder();
		Files.write(new File(dir, "a" + SigningKeys.EXTENSION).toPath(), "garbage".getBytes());
		Files.copy(work.file.toPath(), new File(dir, "b" + SigningKeys.EXTENSION).toPath());
		assertNotNull(SigningKeys.findUsable(dir, trusted));
	}

	// ------------------------------------------------------------------ the check of the uploader

	/** Answers with the scripted choices, doing something on the way (like the author dropping the key in the folder) */
	private static class ScriptedPrompt implements UploadSigner.Prompt {
		final List<Object> script = new ArrayList<Object>();
		final List<String> messages = new ArrayList<String>();
		File opened;

		@Override
		public Choice ask(String message) {
			messages.add(message);
			while (!script.isEmpty() && script.get(0) instanceof Runnable) {
				((Runnable) script.remove(0)).run();
			}
			return script.isEmpty() ? Choice.ABORT : (Choice) script.remove(0);
		}

		@Override
		public void openFolder(File dir) {
			opened = dir;
		}
	}

	private UploadSigner signer(File dir, ScriptedPrompt prompt) {
		return new UploadSigner(dir, trusted, prompt);
	}

	private static void put(TestKeys key, File dir) {
		try {
			Files.copy(key.file.toPath(), new File(dir, key.file.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	@Test
	public void withTheRightKeyNothingIsAsked() throws Exception {
		File dir = tmp.newFolder();
		put(work, dir);
		ScriptedPrompt prompt = new ScriptedPrompt();
		assertNotNull(signer(dir, prompt).requireKey());
		assertTrue(prompt.messages.isEmpty());
	}

	@Test
	public void withoutAKeyTheAuthorIsWarnedAndCanGiveUp() throws Exception {
		ScriptedPrompt prompt = new ScriptedPrompt();
		assertNull(signer(tmp.newFolder(), prompt).requireKey());
		assertEquals(1, prompt.messages.size());
		assertTrue(prompt.messages.get(0).contains("NON potranno fare l'aggiornamento automatico"));
	}

	@Test
	public void aKeyThatDoesNotMatchTheLastReleaseIsAProblem() throws Exception {
		File dir = tmp.newFolder();
		put(stranger, dir);
		ScriptedPrompt prompt = new ScriptedPrompt();
		assertNull(signer(dir, prompt).requireKey());
		assertEquals(1, prompt.messages.size());
	}

	@Test
	public void retryPicksUpTheKeyPutInTheFolderMeanwhile() throws Exception {
		final File dir = tmp.newFolder();
		ScriptedPrompt prompt = new ScriptedPrompt();
		prompt.script.add((Runnable) () -> put(work, dir));
		prompt.script.add(Choice.RETRY);
		assertNotNull(signer(dir, prompt).requireKey());
		assertEquals(1, prompt.messages.size());
	}

	@Test
	public void openFolderOpensTheKeyFolderAndAsksAgain() throws Exception {
		File dir = tmp.newFolder();
		ScriptedPrompt prompt = new ScriptedPrompt();
		prompt.script.add(Choice.OPEN_FOLDER);
		prompt.script.add(Choice.ABORT);
		assertNull(signer(dir, prompt).requireKey());
		assertEquals(dir, prompt.opened);
		assertEquals(2, prompt.messages.size());
	}

	@Test
	public void theKeysOfTheLastReleaseWinOverTheKeysOfThisBuild() throws Exception {
		File dir = tmp.newFolder();
		put(work, dir);
		// the last published ScreepT trusted only another key: signing with this build's key would strand the users
		new UploadSigner(dir, Collections.singletonList(stranger.publicKey), new ScriptedPrompt()).rememberPublishedKeys();
		assertNull(signer(dir, new ScriptedPrompt()).requireKey());
		put(stranger, dir);
		assertNotNull(signer(dir, new ScriptedPrompt()).requireKey());
	}

	@Test
	public void theReserveKeyIsEnoughWhenTheWorkKeyIsLost() throws Exception {
		File dir = tmp.newFolder();
		new UploadSigner(dir, trusted, new ScriptedPrompt()).rememberPublishedKeys();
		put(reserve, dir);
		assertNotNull(signer(dir, new ScriptedPrompt()).requireKey());
	}

	@Test
	public void theSignatureFileVerifiesAgainstTheManifestOnDisk() throws Exception {
		File dir = tmp.newFolder();
		put(work, dir);
		File file = new File(tmp.newFolder(), "manifest.properties");
		Files.write(file.toPath(), manifest);
		UploadSigner signer = signer(dir, new ScriptedPrompt());
		File signature = signer.sign(file, signer.requireKey());
		assertEquals("manifest.properties.sig", signature.getName());
		assertTrue(UpdateTrust.isSignedBy(manifest, Files.readAllBytes(signature.toPath()), trusted));
	}
}
