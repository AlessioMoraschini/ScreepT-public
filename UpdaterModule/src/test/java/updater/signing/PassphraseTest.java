package updater.signing;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Only throwaway keys in a temp folder, and no dialogs */
public class PassphraseTest {

	private static final String GOOD = "quattro gatti sul tetto";

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private int realIterations;
	private File file;
	private String publicKey;

	private static class Typed implements Passphrases {
		final Deque<String> answers = new ArrayDeque<String>();
		int asked;

		Typed(String... answers) {
			this.answers.addAll(Arrays.asList(answers));
		}

		@Override
		public char[] ask(File keyFile, boolean wrongBefore) {
			asked++;
			String next = answers.poll();
			return next == null ? null : next.toCharArray();
		}

		@Override
		public char[] choose(File keyFile) {
			String next = answers.poll();
			return next == null ? null : next.toCharArray();
		}
	}

	@Before
	public void protectedKey() throws Exception {
		realIterations = SigningKeys.iterations;
		SigningKeys.iterations = 1000;
		file = new File(tmp.getRoot(), "k" + SigningKeys.EXTENSION);
		publicKey = SigningKeys.generate(file, false);
		SigningKeys.protect(file, GOOD.toCharArray(), null);
	}

	@After
	public void restore() {
		SigningKeys.iterations = realIterations;
	}

	@Test
	public void theDefaultWorkFactorIsHigh() {
		assertTrue(realIterations >= 600000);
	}

	@Test
	public void theRightPassphraseSigns() throws Exception {
		PrivateKey key = SigningKeys.load(file, new Typed(GOOD));
		byte[] data = "manifest".getBytes(StandardCharsets.UTF_8);
		assertTrue(UpdateTrust.isSignedBy(data, SigningKeys.sign(data, key), Collections.singletonList(publicKey)));
	}

	@Test
	public void withoutAPassphraseTheKeyIsNotReadable() throws Exception {
		try {
			SigningKeys.load(file);
			fail();
		} catch (GeneralSecurityException expected) {
			assertNull(SigningKeys.findUsable(tmp.getRoot(), Collections.singletonList(publicKey)));
		}
	}

	@Test
	public void aTypoIsAskedAgainThreeTimesAtMost() throws Exception {
		assertNotNull(SigningKeys.load(file, new Typed("sbagliata", GOOD)));
		Typed wrong = new Typed("a", "b", "c", GOOD);
		assertNull(SigningKeys.findUsable(tmp.getRoot(), Collections.singletonList(publicKey), wrong));
		assertEquals(3, wrong.asked);
	}

	@Test
	public void aKeyThatIsNotTrustedIsNotAskedFor() throws Exception {
		Typed typed = new Typed(GOOD);
		assertNull(SigningKeys.findUsable(tmp.getRoot(), Collections.singletonList("someone else"), typed));
		assertEquals(0, typed.asked);
	}

	@Test
	public void changingItNeedsTheOldOne() throws Exception {
		byte[] before = Files.readAllBytes(file.toPath());
		try {
			SigningKeys.protect(file, "una nuova frase".toCharArray(), new Typed("no", "no", "no"));
			fail();
		} catch (GeneralSecurityException expected) {
			assertArrayEquals(before, Files.readAllBytes(file.toPath()));
		}
		SigningKeys.protect(file, "una nuova frase".toCharArray(), new Typed(GOOD));
		assertNotNull(SigningKeys.load(file, new Typed("una nuova frase")));
		assertArrayEquals("no temporary files stay", new String[] { file.getName() }, tmp.getRoot().list());
	}

	@Test
	public void theUploaderAsksAndStopsIfItIsNotGiven() {
		UploadSigner.Prompt abort = new UploadSigner.Prompt() {
			@Override
			public UploadSigner.Choice ask(String message) {
				assertTrue(message, message.contains("passphrase"));
				return UploadSigner.Choice.ABORT;
			}

			@Override
			public void openFolder(File dir) {
			}
		};
		assertNull(new UploadSigner(tmp.getRoot(), Collections.singletonList(publicKey), abort, new Typed()).requireKey());
		assertNotNull(new UploadSigner(tmp.getRoot(), Collections.singletonList(publicKey), abort, new Typed(GOOD)).requireKey());
	}

	@Test
	public void windowsProtectionGoesAroundThePassphrase() throws Exception {
		org.junit.Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
		File both = new File(tmp.newFolder(), "w" + SigningKeys.EXTENSION);
		SigningKeys.generate(both, true);
		SigningKeys.protect(both, GOOD.toCharArray(), null);
		String text = new String(Files.readAllBytes(both.toPath()), StandardCharsets.UTF_8);
		assertTrue(text, text.contains("format=dpapi-passphrase"));
		assertNotNull(SigningKeys.load(both, new Typed(GOOD)));
	}

	@Test
	public void theToolProtectsWorkAndReserve() throws Exception {
		File dir = tmp.newFolder();
		File work = new File(dir, SigningKeyTool.WORK_FILE);
		File reserve = new File(new File(dir, SigningKeyTool.RESERVE_DIR), SigningKeyTool.RESERVE_FILE);
		SigningKeys.generate(work, false);
		SigningKeys.generate(reserve, false);
		System.setProperty("screept.signing.noPrompt", "true");
		try {
			SigningKeyTool.setPassphrase(dir, new Typed(GOOD, "la riserva ha la sua"));
		} finally {
			System.clearProperty("screept.signing.noPrompt");
		}
		assertNotNull(SigningKeys.load(work, new Typed(GOOD)));
		assertNotNull(SigningKeys.load(reserve, new Typed("la riserva ha la sua")));
		try {
			SigningKeys.load(reserve, new Typed(GOOD));
			fail("each key has its own passphrase");
		} catch (GeneralSecurityException expected) {
			// as it should
		}
		assertFalse(new File(work.getPath() + ".new").exists());
	}
}
