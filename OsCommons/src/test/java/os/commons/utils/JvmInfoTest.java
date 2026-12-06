/**
 *
 * =========================================================================================
 *  Copyright (C) 2019-2020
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
package os.commons.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class JvmInfoTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private File home(String name, String release, String... binFiles) throws IOException {
		File home = new File(tmp.getRoot(), name);
		new File(home, "bin").mkdirs();
		new File(home, "lib").mkdirs();
		for (String f : binFiles) {
			assertTrue(new File(home, f).createNewFile());
		}
		if (release != null) {
			Files.write(new File(home, "release").toPath(), release.getBytes(StandardCharsets.ISO_8859_1));
		}
		return home;
	}

	@Test
	public void releaseFileGivesVersionVendorArchitectureAndFlavor() throws IOException {
		File h = home("x", "JAVA_VERSION=\"21.0.2\"\nIMPLEMENTOR=\"Eclipse Adoptium\"\nOS_ARCH=\"aarch64\"\n", "bin/java", "bin/javac");
		JvmInfo info = JvmInfo.of(h.getPath());
		assertEquals(h.getPath(), info.home);
		assertEquals("21.0.2", info.version);
		assertEquals(21, info.major);
		assertEquals("Adoptium", info.vendor);
		assertTrue(info.jdk);
		assertEquals("aarch64", info.architecture);
		assertEquals("OpenJDK", info.flavor);
		assertTrue(info.hasJavaExecutable);
		assertEquals("jdk Adoptium 21 OpenJDK", info.displayName());
		assertEquals("https://docs.oracle.com/en/java/javase/21/", info.documentationUrl());
		assertEquals("https://adoptium.net/documentation/", info.vendorUrl());
	}

	@Test
	public void withoutReleaseTheFolderNameIsUsed() throws IOException {
		JvmInfo jre = JvmInfo.of(home("jre1.8.0_401", null, "bin/java.exe").getPath());
		assertEquals("jre1.8.0_401", jre.version);
		assertEquals(0, jre.major);
		assertFalse(jre.jdk);
		assertTrue(jre.hasJavaExecutable);
		assertEquals("Java SE", jre.flavor);
		assertEquals("jre Java Java SE", jre.displayName());
		assertEquals("https://docs.oracle.com/javase/8/docs/", jre.documentationUrl());
		assertNull(jre.vendorUrl());

		JvmInfo pkg = JvmInfo.of(home("java-17-openjdk-amd64", null).getPath());
		assertEquals("17", pkg.version);
		assertEquals("OpenJDK", pkg.flavor);
		assertFalse(pkg.hasJavaExecutable);
		assertEquals("", pkg.architecture);
	}

	@Test
	public void toolsJarOrJavacExeMakeAJdkAnd32BitFoldersAreX86() throws IOException {
		assertTrue(JvmInfo.of(home("a", "JAVA_VERSION=\"1.8.0_162\"", "lib/tools.jar").getPath()).jdk);
		assertTrue(JvmInfo.of(home("b", "JAVA_VERSION=\"17\"", "bin/javac.exe").getPath()).jdk);
		assertEquals("x86", JvmInfo.of(home("x86/jdk8", "JAVA_VERSION=\"1.8\"").getPath()).architecture);
		assertEquals("", JvmInfo.of(home("x86_64/jdk8", "JAVA_VERSION=\"1.8\"").getPath()).architecture);
	}

	@Test
	public void aMalformedReleaseFileIsIgnored() throws IOException {
		JvmInfo info = JvmInfo.of(home("broken-9", "JAVA_VERSION=\\u00zz\n").getPath());
		assertEquals("the raw line is still read by the locator", "\\u00zz", info.version);
		assertEquals("Java", info.vendor);
	}

	@Test
	public void releaseTextDecidesTheFlavor() throws IOException {
		for (String word : new String[] {"OpenJDK", "temurin", "corretto", "zulu", "liberica", "semeru", "microsoft"}) {
			File h = home("f-" + word, "JAVA_VERSION=\"17\"\nSOURCE=\"" + word + "\"\n");
			assertEquals(word, "OpenJDK", JvmInfo.of(h.getPath()).flavor);
		}
		assertEquals("Java SE", JvmInfo.of(home("plain", "JAVA_VERSION=\"17\"\nIMPLEMENTOR=\"Oracle Corporation\"\n").getPath()).flavor);
		assertEquals("OpenJDK", JvmInfo.of(home("rt", "JAVA_VERSION=\"17\"\nJAVA_RUNTIME_VERSION=\"17+35 OpenJDK\"\n").getPath()).flavor);
	}

	@Test
	public void vendorsAreRecognisedFromImplementorOrPath() {
		assertEquals("Adoptium", JvmInfo.vendorName("", "c:\\program files\\adoptopenjdk\\jdk"));
		assertEquals("Adoptium", JvmInfo.vendorName("Temurin", ""));
		assertEquals("Corretto", JvmInfo.vendorName("Amazon.com Inc.", ""));
		assertEquals("Corretto", JvmInfo.vendorName("", "/opt/corretto-17"));
		assertEquals("Zulu", JvmInfo.vendorName("Azul Systems, Inc.", ""));
		assertEquals("Zulu", JvmInfo.vendorName("", "/zulu17"));
		assertEquals("Microsoft", JvmInfo.vendorName("Microsoft", ""));
		assertEquals("Liberica", JvmInfo.vendorName("BellSoft", ""));
		assertEquals("Liberica", JvmInfo.vendorName("", "/liberica"));
		assertEquals("IBM", JvmInfo.vendorName("IBM Corporation", ""));
		assertEquals("IBM", JvmInfo.vendorName("", "/semeru-17"));
		assertEquals("GraalVM", JvmInfo.vendorName("GraalVM Community", ""));
		assertEquals("SapMachine", JvmInfo.vendorName("SAP SE", "/sapmachine-17"));
		assertEquals("Red Hat", JvmInfo.vendorName("Red Hat, Inc.", ""));
		assertEquals("Red Hat", JvmInfo.vendorName("", "/redhat-jdk"));
		assertEquals("Oracle", JvmInfo.vendorName("Oracle Corporation", ""));
		assertEquals("Oracle", JvmInfo.vendorName("", "c:\\program files\\java\\jdk1.8"));
		assertEquals("Oracle", JvmInfo.vendorName("", "/library/java/javavirtualmachines/jdk-21.jdk"));
		assertEquals("Java", JvmInfo.vendorName("", "/somewhere"));
		assertEquals("Acme", JvmInfo.vendorName("Acme Corporation", "/x"));
		assertEquals("Foo", JvmInfo.vendorName("Foo Inc.", "/x"));
	}

	@Test
	public void vendorSitesAreKnownForTheMainVendors() throws IOException {
		String[][] cases = {
				{"Amazon.com Inc.", "https://docs.aws.amazon.com/corretto/"},
				{"Azul Systems", "https://docs.azul.com/core/"},
				{"Microsoft", "https://learn.microsoft.com/java/openjdk/"},
				{"BellSoft", "https://bell-sw.com/documentation/"},
				{"Oracle Corporation", "https://www.oracle.com/java/technologies/downloads/"},
				{"IBM Corporation", null},
		};
		int i = 0;
		for (String[] c : cases) {
			File h = home("v" + i++, "JAVA_VERSION=\"17\"\nIMPLEMENTOR=\"" + c[0] + "\"\n");
			assertEquals(c[0], c[1], JvmInfo.of(h.getPath()).vendorUrl());
		}
	}

	@Test
	public void featureVersionOfEveryNumberingScheme() {
		assertEquals(8, JvmInfo.majorOf("1.8.0_162"));
		assertEquals(8, JvmInfo.majorOf("1.8"));
		assertEquals(7, JvmInfo.majorOf(" 1.7.0 "));
		assertEquals(17, JvmInfo.majorOf("17.0.2+8"));
		assertEquals(21, JvmInfo.majorOf("21"));
		assertEquals(22, JvmInfo.majorOf("22-ea"));
		assertEquals(0, JvmInfo.majorOf("jdk"));
		assertEquals(0, JvmInfo.majorOf(""));
		assertEquals(0, JvmInfo.majorOf(null));
		assertEquals(0, JvmInfo.majorOf("1.x"));
	}

	@Test
	public void labelsNumberOnlyTheRepeatedNames() throws IOException {
		String a = home("a1", "JAVA_VERSION=\"21\"\nIMPLEMENTOR=\"Oracle Corporation\"\n").getPath();
		String b = home("b1", "JAVA_VERSION=\"21\"\nIMPLEMENTOR=\"Oracle Corporation\"\n").getPath();
		String c = home("c1", "JAVA_VERSION=\"17\"\nIMPLEMENTOR=\"Oracle Corporation\"\n").getPath();
		assertEquals(Arrays.asList("jre Oracle 21 Java SE (1)", "jre Oracle 17 Java SE", "jre Oracle 21 Java SE (2)"),
				JvmInfo.uniqueLabels(Arrays.asList(a, c, b)));
		assertTrue(JvmInfo.uniqueLabels(Collections.<String> emptyList()).isEmpty());
	}
}
