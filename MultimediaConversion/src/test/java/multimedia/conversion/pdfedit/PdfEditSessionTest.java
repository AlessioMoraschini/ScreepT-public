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
package multimedia.conversion.pdfedit;

import static multimedia.conversion.pdfedit.PdfFixtures.pageTexts;
import static multimedia.conversion.pdfedit.PdfFixtures.rotation;
import static multimedia.conversion.pdfedit.PdfFixtures.textPdf;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.rules.Timeout;

public class PdfEditSessionTest {

	@Rule
	public final TemporaryFolder temp = new TemporaryFolder();
	@Rule
	public final Timeout timeout = Timeout.seconds(25);

	private File original;
	private PdfEditSession session;

	@Before
	public void open() throws Exception {
		original = textPdf(temp.getRoot(), "doc.pdf", "A", "B", "C");
		session = new PdfEditSession(original);
	}

	@After
	public void close() {
		session.close();
	}

	private void rotateFirstPage() throws IOException {
		session.apply((doc, resources) -> PdfTools.rotate(doc, new int[] { 0 }, 90));
	}

	////////////////////////////////// start //////////////////////////////////

	@Test
	public void startsOnACopyAndIsNotModified() throws Exception {
		assertNotEquals(original, session.current());
		assertTrue(session.current().isFile());
		assertArrayEquals(Files.readAllBytes(original.toPath()), Files.readAllBytes(session.current().toPath()));
		assertFalse(session.isModified());
		assertFalse(session.canUndo());
		assertFalse(session.canRedo());
		assertEquals(original, session.getTarget());
		assertNull(session.getWarning());
		assertFalse(session.isTargetChangedOutside());
	}

	@Test
	public void unreadableFilesAreRefused() throws Exception {
		File empty = temp.newFile("empty.pdf");
		File garbage = temp.newFile("garbage.pdf");
		Files.write(garbage.toPath(), "not a pdf".getBytes(StandardCharsets.UTF_8));
		for (File bad : new File[] { empty, garbage, new File(temp.getRoot(), "missing.pdf") }) {
			try {
				new PdfEditSession(bad);
				fail("opened " + bad.getName());
			} catch (IOException expected) {
				// message shown to the user by the editor
			}
		}
	}

	@Test
	public void aDocumentWithoutPagesCanBeOpened() throws Exception {
		File none = new File(temp.getRoot(), "none.pdf");
		try (PDDocument doc = new PDDocument()) {
			doc.save(none);
		}
		PdfEditSession empty = new PdfEditSession(none);
		try {
			assertFalse(empty.isModified());
			assertEquals(0, PdfFixtures.pageCount(empty.current()));
		} finally {
			empty.close();
		}
	}

	@Test
	public void aPdfThatNeedsAPasswordIsRefused() throws Exception {
		File locked = PdfFixtures.encrypted(original, new File(temp.getRoot(), "locked.pdf"), "owner", "secret", true);
		try {
			new PdfEditSession(locked);
			fail();
		} catch (IOException e) {
			assertTrue(e.getMessage(), e.getMessage().contains("needs a password"));
		}
	}

	@Test
	public void aPdfThatForbidsChangesIsRefused() throws Exception {
		File locked = PdfFixtures.encrypted(original, new File(temp.getRoot(), "locked.pdf"), "owner", "", false);
		try {
			new PdfEditSession(locked);
			fail();
		} catch (IOException e) {
			assertTrue(e.getMessage(), e.getMessage().contains("does not allow changing"));
		}
	}

	@Test
	public void aProtectedPdfThatAllowsChangesWarnsAndIsSavedUnprotected() throws Exception {
		File open = PdfFixtures.encrypted(original, new File(temp.getRoot(), "open.pdf"), "owner", "", true);
		PdfEditSession protectedSession = new PdfEditSession(open);
		try {
			assertTrue(protectedSession.getWarning(), protectedSession.getWarning().contains("protected"));
			protectedSession.apply((doc, resources) -> PdfTools.rotate(doc, new int[] { 1 }, 90));
			try (PDDocument result = PDDocument.load(protectedSession.current())) {
				assertFalse(result.isEncrypted());
				assertEquals(90, result.getPage(1).getRotation());
			}
		} finally {
			protectedSession.close();
		}
	}

	@Test
	public void aSignedPdfWarnsThatTheSignatureWillBreak() throws Exception {
		File signed = new File(temp.getRoot(), "signed.pdf");
		try (PDDocument doc = PDDocument.load(original)) {
			doc.addSignature(new PDSignature());
			doc.save(signed);
		}
		PdfEditSession signedSession = new PdfEditSession(signed);
		try {
			assertNotNull(signedSession.getWarning());
			assertTrue(signedSession.getWarning(), signedSession.getWarning().contains("signed"));
		} finally {
			signedSession.close();
		}
	}

	////////////////////////////////// history //////////////////////////////////

	@Test
	public void applyWritesANewVersionAndLeavesTheOriginalAlone() throws Exception {
		byte[] before = Files.readAllBytes(original.toPath());
		File first = session.current();
		rotateFirstPage();
		assertNotEquals(first, session.current());
		assertTrue(session.isModified());
		assertTrue(session.canUndo());
		assertFalse(session.canRedo());
		assertEquals(90, rotation(session.current(), 0));
		assertEquals(0, rotation(first, 0));
		assertArrayEquals(before, Files.readAllBytes(original.toPath()));
	}

	@Test
	public void undoAndRedoWalkTheHistory() throws Exception {
		File first = session.current();
		rotateFirstPage();
		File second = session.current();
		session.apply((doc, resources) -> PdfTools.delete(doc, new int[] { 2 }));
		File third = session.current();
		assertEquals(2, PdfFixtures.pageCount(third));

		session.undo();
		assertEquals(second, session.current());
		assertTrue(session.canRedo());
		session.undo();
		assertEquals(first, session.current());
		assertFalse(session.isModified());
		assertFalse(session.canUndo());
		session.undo(); // nothing before the start
		assertEquals(first, session.current());

		session.redo();
		session.redo();
		assertEquals(third, session.current());
		assertFalse(session.canRedo());
		session.redo(); // nothing after the end
		assertEquals(third, session.current());
	}

	@Test
	public void aChangeAfterUndoDropsTheRedoHistory() throws Exception {
		rotateFirstPage();
		File dropped = session.current();
		session.undo();
		assertTrue(session.canRedo());
		session.apply((doc, resources) -> PdfTools.rotate(doc, new int[] { 1 }, 180));
		assertFalse(session.canRedo());
		assertFalse("the dropped version is deleted", dropped.exists());
		assertEquals(180, rotation(session.current(), 1));
		assertEquals(0, rotation(session.current(), 0));
	}

	@Test
	public void aFailingChangeLeavesTheHistoryAndTheFilesAsTheyWere() throws Exception {
		File before = session.current();
		int files = before.getParentFile().list().length;
		try {
			session.apply((doc, resources) -> PdfTools.delete(doc, new int[] { 0, 1, 2 }));
			fail();
		} catch (IllegalArgumentException expected) {
			// a document keeps one page
		}
		try {
			session.apply((doc, resources) -> {
				throw new IOException("boom");
			});
			fail();
		} catch (IOException e) {
			assertEquals("boom", e.getMessage());
		}
		assertEquals(before, session.current());
		assertFalse(session.isModified());
		assertFalse(session.canUndo());
		assertEquals(files, before.getParentFile().list().length);
	}

	@Test
	public void resourcesOfAChangeAreClosedAfterwardsEvenWhenItFails() throws Exception {
		final AtomicBoolean closedOnSuccess = new AtomicBoolean();
		final AtomicBoolean closedOnFailure = new AtomicBoolean();
		session.apply((doc, resources) -> resources.add(() -> closedOnSuccess.set(true)));
		assertTrue(closedOnSuccess.get());
		try {
			session.apply((doc, resources) -> {
				resources.add(() -> closedOnFailure.set(true));
				throw new IOException("boom");
			});
			fail();
		} catch (IOException expected) {
			assertTrue(closedOnFailure.get());
		}
	}

	@Test
	public void theHistoryIsLimitedToTheLastVersions() throws Exception {
		for (int i = 0; i < 45; i++) {
			session.apply((doc, resources) -> PdfTools.rotate(doc, new int[] { 0 }, 90));
		}
		int steps = 0;
		while (session.canUndo()) {
			session.undo();
			steps++;
		}
		assertEquals(40, steps);
		assertTrue("the saved version is gone, so even the oldest one differs from it", session.isModified());
		assertTrue(session.current().getParentFile().list().length <= 41);
		// 45 quarter turns = 1 turn and a quarter; the oldest kept version has 5 turns done
		assertEquals(90 * 5 % 360, rotation(session.current(), 0));
	}

	////////////////////////////////// save //////////////////////////////////

	@Test
	public void saveWritesTheCurrentVersionAndResetsTheModifiedState() throws Exception {
		rotateFirstPage();
		File destination = new File(temp.getRoot(), "saved.pdf");
		session.save(destination);
		assertFalse(session.isModified());
		assertEquals(destination, session.getTarget());
		assertFalse(session.isTargetChangedOutside());
		assertArrayEquals(Files.readAllBytes(session.current().toPath()), Files.readAllBytes(destination.toPath()));
		assertTrue("undo still works after saving", session.canUndo());
		session.undo();
		assertTrue(session.isModified());
	}

	@Test
	public void saveOverTheOriginalReplacesIt() throws Exception {
		rotateFirstPage();
		session.save(original);
		assertEquals(90, rotation(original, 0));
		assertFalse(session.isModified());
	}

	@Test
	public void saveInAMissingFolderFailsAndKeepsTheState() throws Exception {
		rotateFirstPage();
		try {
			session.save(new File(temp.getRoot(), "no/such/folder/x.pdf"));
			fail();
		} catch (IOException expected) {
			assertTrue(session.isModified());
			assertEquals(original, session.getTarget());
		}
	}

	@Test
	public void changesMadeToTheTargetByOthersAreDetected() throws Exception {
		assertFalse(session.isTargetChangedOutside());
		Files.write(original.toPath(), "changed".getBytes(StandardCharsets.UTF_8));
		assertTrue(session.isTargetChangedOutside());
	}

	@Test
	public void sameLengthChangesAreDetectedThroughTheDate() throws Exception {
		long time = original.lastModified();
		assertTrue(original.setLastModified(time + 60000));
		assertTrue(session.isTargetChangedOutside());
	}

	@Test
	public void aDeletedTargetIsNotAChangeToOverwrite() throws Exception {
		assertTrue(original.delete());
		assertFalse(session.isTargetChangedOutside());
	}

	////////////////////////////////// close //////////////////////////////////

	@Test
	public void closeDeletesTheTemporaryFilesAndCanBeRepeated() throws Exception {
		rotateFirstPage();
		File folder = session.current().getParentFile();
		session.close();
		assertFalse(folder.exists());
		session.close();
		assertTrue("the original is never touched", original.isFile());
		assertEquals(3, pageTexts(original).length);
	}
}
