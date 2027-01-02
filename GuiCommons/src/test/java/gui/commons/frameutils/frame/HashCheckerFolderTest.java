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
package gui.commons.frameutils.frame;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.JProgressBar;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import various.common.light.i18n.I18n;

/** The hash of a folder, without the window: what could not be read is counted and told */
public class HashCheckerFolderTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	/** A folder with the given contents, whatever is on the disk; null: it cannot be listed */
	private File folder(final File... contents) {
		return new File(tmp.getRoot(), "folder") {
			private static final long serialVersionUID = 1L;

			@Override
			public boolean isDirectory() {
				return true;
			}

			@Override
			public File[] listFiles() {
				return contents;
			}
		};
	}

	private static String hash(File folder, long[] stats) throws Exception {
		Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
		field.setAccessible(true);
		sun.misc.Unsafe unsafe = (sun.misc.Unsafe) field.get(null);
		Object frame = unsafe.allocateInstance(HashCheckerFrame.class); // no display: only what the calculation reads
		unsafe.putObject(frame, unsafe.objectFieldOffset(HashCheckerFrame.class.getDeclaredField("generation")), new AtomicInteger(1));
		unsafe.putObject(frame, unsafe.objectFieldOffset(HashCheckerFrame.class.getDeclaredField("progressBar")), new JProgressBar());
		Constructor<?> algorithm = Class.forName("gui.commons.frameutils.frame.HashCheckerFrame$Algo").getDeclaredConstructors()[0];
		algorithm.setAccessible(true);
		Method method = HashCheckerFrame.class.getDeclaredMethod("hashFolder", File.class, List.class, boolean.class, int.class, long[].class);
		method.setAccessible(true);
		return ((Map<?, ?>) method.invoke(frame, folder, Arrays.asList(algorithm.newInstance("MD5", true, true, 32, "")), false, 1, stats)).values().toString();
	}

	private static String summary(long[] stats) throws Exception {
		Method method = HashCheckerFrame.class.getDeclaredMethod("summary", boolean.class, long[].class, double.class);
		method.setAccessible(true);
		return (String) method.invoke(null, true, stats, 0.1);
	}

	@Test
	public void filesAndFoldersThatCannotBeReadAreCountedAndTheHashStaysTheSame() throws Exception {
		File read = tmp.newFile("a.txt");
		Files.write(read.toPath(), "a".getBytes("UTF-8"));
		long[] all = new long[3];
		String alone = hash(folder(read), all);
		assertEquals(0, all[2]);
		assertTrue(summary(all), !summary(all).contains(I18n.fmt("ui.files_not_read", 0)));

		long[] some = new long[3];
		assertEquals("the value is the one of always", alone, hash(folder(read, new File(tmp.getRoot(), "gone.txt")), some));
		assertEquals(1, some[1]);
		assertEquals(1, some[2]);
		assertTrue(summary(some), summary(some).endsWith(I18n.fmt("ui.files_not_read", 1)));

		long[] closed = new long[3];
		hash(folder(read, folder((File[]) null)), closed);
		assertEquals(1, closed[2]);
	}
}
