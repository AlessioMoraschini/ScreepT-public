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
package plugin.external.root.speech;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.sun.net.httpserver.HttpServer;

import multimedia.conversion.media.MediaEngine.ProgressSink;
import multimedia.conversion.speech.SpeechEngine.Choice;
import multimedia.conversion.speech.SpeechEngine.Task;
import various.common.light.i18n.I18n;

/** What can be checked without the network and without the downloaded engine */
public class SpeechPluginTest {

	@Rule
	public final TemporaryFolder folder = new TemporaryFolder();

	@Test
	public void everyLanguageOfTheApplicationHasAVoice() {
		for (I18n.Language language : I18n.LANGUAGES) {
			assertFalse(language.code, Catalogue.voices(language.code).isEmpty());
		}
	}

	@Test
	public void everyDownloadIsPinnedAndDeclaresItsLicense() {
		Set<String> paths = new HashSet<String>();
		for (String language : Catalogue.languages()) {
			for (Choice voice : Catalogue.voices(language)) {
				assertNotNull(voice.description, I18n.getLanguageInfo(language));
				assertFalse("no text for " + voice.description, I18n.t(voice.description).equals(voice.description));
				for (Catalogue.Part part : Catalogue.needed(Task.READ, voice.id, "win-x64")) {
					check(part);
				}
				assertTrue("two voices in one folder", paths.add(Catalogue.voice(voice.id).folder()));
			}
		}
		for (Choice model : Catalogue.models()) {
			for (Catalogue.Part part : Catalogue.needed(Task.DICTATE, model.id, "linux-x64")) {
				check(part);
			}
		}
	}

	private static void check(Catalogue.Part part) {
		assertFalse(part.name, part.license.isEmpty() || part.source.isEmpty() || part.bytes <= 0);
		for (Catalogue.Item item : part.items) {
			assertTrue(item.url, item.url.startsWith("https://"));
			assertFalse("a branch can change: " + item.url, item.url.contains("/main/") || item.url.contains("/master/"));
			assertTrue(item.url, item.sha256.matches("[0-9a-f]{64}"));
			assertFalse(item.path, item.path.contains(".."));
		}
	}

	@Test
	public void theComputerIsRecognized() {
		assertEquals("win-x64", Catalogue.platform("Windows 11", "amd64"));
		assertEquals("osx-aarch64", Catalogue.platform("Mac OS X", "aarch64"));
		assertEquals("linux-x64", Catalogue.platform("Linux", "amd64"));
		assertNull("32 bit Java", Catalogue.platform("Windows 10", "x86"));
		assertNull(Catalogue.platform("SunOS", "amd64"));
	}

	@Test
	public void theSignsOfTheTextGuideThePauses() {
		List<String[]> clauses = Phonemes.clauses("Ciao, come va? Bene...\n(davvero)");
		assertArrayEquals(new String[] { "Ciao", "," }, clauses.get(0));
		assertArrayEquals(new String[] { "come va", "?" }, clauses.get(1));
		assertTrue(Phonemes.clauses(" ... !? ").isEmpty());
	}

	@Test
	public void symbolsUnknownToTheVoiceAreLeftOut() {
		assertArrayEquals(new int[] { 'a', 'b' }, Phonemes.encode("a#b", "ab"));
	}

	@Test
	public void theSymbolsOfTheVoiceAreReadFromItsDescription() throws Exception {
		assertEquals("a 5\n\" 7\n\u00e9 9\n", Installer.tokens("{\"phoneme_id_map\": {\"a\": [5], \"\\\"\": [ 7 ], \"\\u00e9\": [9], \"notacluster\": [11]}, \"x\": 1}", true));
	}

	@Test
	public void theDescriptionAddedToTheModelIsValidProtobuf() {
		byte[] bytes = Installer.metadata("k", "vv");
		assertArrayEquals(new byte[] { 14 << 3 | 2, 7, 10, 1, 'k', 18, 2, 'v', 'v' }, bytes);
	}

	@Test
	public void onlyTheLibrariesLeaveTheArchiveAndNeverOutsideTheFolder() throws Exception {
		File jar = folder.newFile("native.jar");
		try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar.toPath()))) {
			for (String name : Arrays.asList("../../evil.dll", "a/b/good.dll", "a/readme.txt", "x.class")) {
				zip.putNextEntry(new ZipEntry(name));
				zip.write(1);
			}
		}
		File target = folder.newFolder("target");
		Installer.unpackLibraries(jar, target);
		assertEquals(new HashSet<String>(Arrays.asList("evil.dll", "good.dll")), new HashSet<String>(Arrays.asList(target.list())));
		assertFalse(new File(folder.getRoot().getParentFile(), "evil.dll").exists());
	}

	@Test
	public void aFileThatIsNotTheExpectedOneIsRefused() throws Exception {
		byte[] other = "not the voice".getBytes(StandardCharsets.UTF_8);
		HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.createContext("/", exchange -> {
			exchange.sendResponseHeaders(200, other.length);
			exchange.getResponseBody().write(other);
			exchange.close();
		});
		server.start();
		File home = folder.newFolder("home");
		Catalogue.Part part = new Catalogue.Part("Voice", "CC0", "here", 13,
				new Catalogue.Item("http://127.0.0.1:" + server.getAddress().getPort() + "/voice.json", "voices/x/voice.json", "0000000000000000000000000000000000000000000000000000000000000000"));
		try {
			new Installer(home).install(Arrays.asList(part), new ProgressSink() {
				@Override
				public void progress(double fraction) {
					// not needed here
				}

				@Override
				public boolean isCancelled() {
					return false;
				}
			});
		} catch (java.io.IOException expected) {
			assertFalse(new File(home, "voices/x/voice.json").exists());
			assertFalse(Catalogue.marker(home, part).exists());
			return;
		} finally {
			server.stop(0);
		}
		throw new AssertionError("A changed file was accepted");
	}

	@Test
	public void theZipKeepsTheNameOfTheOldPlugin() {
		SpeechPlugin plugin = new SpeechPlugin();
		assertEquals("TextToSpeech.zip", plugin.getPluginZipName());
		assertFalse(plugin.isTestPlugin());
	}
}
