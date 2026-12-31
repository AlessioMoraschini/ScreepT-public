package gui.commons.utils.ntfs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** The table is a small image written here: no administrator rights needed */
public class FastFileTreeTest {

	private static final int CLUSTER = 4096, RECORD = 1024, MOUNT_POINT = 0xA0000003, SYMLINK = 0xA000000C, CLOUD = 0x9000001A;

	@Rule
	public TemporaryFolder temp = new TemporaryFolder();

	/** Image of an NTFS volume with only the table in it */
	private static final class Image {
		final TreeMap<Integer, ByteBuffer> records = new TreeMap<Integer, ByteBuffer>();

		Image() {
			record(NtfsTable.ROOT, 0, 3, 0, name(NtfsTable.ROOT, ".", 3, 0));
		}

		void record(int number, int base, int flags, int tag, byte[]... attributes) {
			ByteBuffer b = ByteBuffer.allocate(RECORD).order(ByteOrder.LITTLE_ENDIAN);
			b.putInt(0, 0x454C4946).putShort(4, (short) 0x30).putShort(6, (short) 3).putShort(0x14, (short) 0x38);
			b.putShort(0x16, (short) flags).putLong(0x20, base == 0 ? 0 : 7L << 48 | base);
			b.position(0x38);
			for (byte[] a : attributes) {
				b.put(a);
			}
			if (tag != 0) {
				b.put(resident(NtfsTable.REPARSE_POINT, ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(0, tag).array()));
			}
			b.putInt(-1);
			b.putShort(0x30, (short) 1);
			for (int sector = 1; sector <= 2; sector++) { // the end of each sector goes in the update sequence array
				b.putShort(0x30 + sector * 2, b.getShort(sector * 512 - 2)).putShort(sector * 512 - 2, (short) 1);
			}
			records.put(number, b);
		}

		void folder(int number, int parent, String name) {
			record(number, 0, 3, 0, name(parent, name, 1, 0));
		}

		void file(int number, int parent, String name) {
			record(number, 0, 1, 0, name(parent, name, 1, 0));
		}

		static byte[] name(int parent, String name, int namespace, int tag) {
			ByteBuffer v = ByteBuffer.allocate(0x42 + name.length() * 2).order(ByteOrder.LITTLE_ENDIAN);
			v.putLong(0, 9L << 48 | parent).putInt(0x38, tag == 0 ? 0 : 0x400).putInt(0x3C, tag);
			v.put(0x40, (byte) name.length()).put(0x41, (byte) namespace);
			for (int i = 0; i < name.length(); i++) {
				v.putChar(0x42 + i * 2, name.charAt(i));
			}
			return resident(NtfsTable.FILE_NAME, v.array());
		}

		static byte[] resident(int type, byte[] value) {
			int length = (0x18 + value.length + 7) / 8 * 8;
			ByteBuffer a = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN);
			a.putInt(type).putInt(length).putInt(0x10, value.length).putShort(0x14, (short) 0x18);
			a.position(0x18);
			a.put(value);
			return a.array();
		}

		String write(File file) throws IOException {
			int count = records.lastKey() + 1, clusters = (count * RECORD + CLUSTER - 1) / CLUSTER;
			ByteBuffer data = ByteBuffer.allocate(0x48).order(ByteOrder.LITTLE_ENDIAN); // $DATA of the table: one run from cluster 1
			data.putInt(NtfsTable.DATA).putInt(0x48).put((byte) 1).putShort(0x20, (short) 0x40).putLong(0x30, count * RECORD);
			data.put(0x40, (byte) 0x11).put(0x41, (byte) clusters).put(0x42, (byte) 1);
			record(0, 0, 1, 0, data.array());
			ByteBuffer boot = ByteBuffer.allocate(CLUSTER).order(ByteOrder.LITTLE_ENDIAN);
			boot.putLong(3, 0x202020205346544EL).putShort(0x0B, (short) 512).put(0x0D, (byte) 8).putLong(0x30, 1).put(0x40, (byte) -10);
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			out.write(boot.array());
			for (int i = 0; i < clusters * CLUSTER / RECORD; i++) {
				out.write(records.containsKey(i) ? records.get(i).array() : new byte[RECORD]);
			}
			Files.write(file.toPath(), out.toByteArray());
			return file.getPath();
		}
	}

	private static List<String> names(NtfsNames table, int folder) {
		List<String> names = new ArrayList<String>();
		for (NtfsNames.Child c : table.children(folder)) {
			names.add(c.name);
		}
		return names;
	}

	@Test
	public void theTableGivesEveryNameOfAFile() throws Exception {
		Image image = new Image();
		image.record(11, 0, 3, 0, Image.name(NtfsTable.ROOT, "$Extend", 3, 0));
		image.record(24, 0, 1, 0, Image.name(11, "$Quota", 3, 0));
		image.folder(30, NtfsTable.ROOT, "one");
		image.folder(31, NtfsTable.ROOT, "Two");
		image.record(32, 0, 1, 0, Image.name(30, "LONGNA~1.TXT", 2, 0), Image.name(30, "long name.txt", 1, 0), Image.name(31, "hard link.txt", 0, 0));
		image.record(33, 32, 1, 0, Image.name(31, "link in another record.txt", 0, 0));
		image.record(34, 0, 0, 0, Image.name(30, "deleted.txt", 1, 0));
		image.record(35, 0, 3, MOUNT_POINT, Image.name(30, "junction", 1, MOUNT_POINT));
		image.record(36, 0, 1, SYMLINK, Image.name(30, "symlink", 1, SYMLINK));
		image.record(37, 0, 3, CLOUD, Image.name(30, "cloud", 1, CLOUD));
		NtfsNames table = NtfsNames.read(image.write(temp.newFile()), () -> false);

		assertEquals("no $Extend, no system files", Arrays.asList("one", "Two"), names(table, NtfsTable.ROOT));
		assertEquals("no 8.3 names, no deleted files", Arrays.asList("cloud", "junction", "long name.txt", "symlink"), names(table, 30));
		assertEquals(Arrays.asList("hard link.txt", "link in another record.txt"), names(table, 31));
		NtfsNames.Child[] c = table.children(30);
		assertTrue("a cloud folder is a folder", c[0].kind == (NtfsNames.USED | NtfsNames.DIRECTORY));
		assertTrue((c[1].kind & NtfsNames.JUNCTION) != 0);
		assertTrue((c[3].kind & NtfsNames.SYMLINK) != 0);
		assertEquals("links are not followed", -1, table.folderIn(30, "junction"));
		assertEquals(30, table.folderIn(NtfsTable.ROOT, "one"));
	}

	/** Visits; at the first folder waits for the table, so that from there on the names come from it */
	private static List<String> walk(Path root, String device, String skipped) throws IOException {
		List<String> seen = new ArrayList<String>();
		FastFileTree.walk(root, new SimpleFileVisitor<Path>() {
			@Override
			public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attributes) {
				if (!dir.equals(root)) {
					for (Thread t : Thread.getAllStackTraces().keySet()) {
						if (t.getName().equals("mft-names")) {
							try {
								t.join();
							} catch (InterruptedException e) {
								throw new IllegalStateException(e);
							}
						}
					}
				}
				seen.add("+" + root.relativize(dir));
				return dir.endsWith(skipped) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
				seen.add(root.relativize(file).toString().replace('\\', '/'));
				return FileVisitResult.CONTINUE;
			}
		}, device, 0);
		return seen;
	}

	private Path tree() throws IOException {
		Path root = temp.newFolder("tree").toPath().toRealPath();
		for (String f : new String[] { "a/1.txt", "b/2.txt", "c/3.txt", "d/4.txt" }) {
			Files.createDirectories(root.resolve(f).getParent());
			Files.write(root.resolve(f), new byte[] { 1, 2, 3 });
		}
		return root;
	}

	@Test
	public void theWalkGoesOnFromTheTable() throws Exception {
		assumeTrue(File.separatorChar == '\\');
		Path root = tree();
		Image image = new Image();
		int parent = NtfsTable.ROOT, next = 30;
		for (Path name : root) {
			image.folder(next, parent, name.toString());
			parent = next++;
		}
		String[] folders = { "a", "b", "c" }; // d is newer than the table
		for (String f : folders) {
			image.folder(next, parent, f);
			image.file(next + 1, next, "only in the table.txt");
			next += 2;
		}
		String device = image.write(temp.newFile());
		assertEquals("the table does not know a folder of the root: it is not trusted",
				Arrays.asList("+", "+a", "a/1.txt", "+b", "b/2.txt", "+c", "c/3.txt", "+d", "d/4.txt"), walk(root, device, "-"));

		image.folder(next, parent, "d");
		image.file(next + 1, next, "only in the table.txt");
		device = image.write(temp.newFile());
		assertEquals(Arrays.asList("+", "+a", "a/1.txt", "+b", "b/only in the table.txt", "+c", "+d", "d/only in the table.txt"), walk(root, device, "c"));
	}

	@Test
	public void withoutATableItIsThePlainWalk() throws Exception {
		Path root = tree();
		List<String> plain = Arrays.asList("+", "+a", "a/1.txt", "+b", "+c", "c/3.txt", "+d", "d/4.txt");
		assertEquals(plain, sorted(walk(root, new File(temp.getRoot(), "missing").getPath(), "b")));
		File notNtfs = temp.newFile();
		Files.write(notNtfs.toPath(), new byte[8192]);
		assertEquals(plain, sorted(walk(root, notNtfs.getPath(), "b")));
		assertFalse(plain.isEmpty());
	}

	/** Other systems do not list the folders by name */
	private static List<String> sorted(List<String> seen) {
		if (File.separatorChar == '\\') {
			return seen;
		}
		List<String> out = new ArrayList<String>(seen);
		out.sort((a, b) -> a.replaceAll("^\\+(.*)", "$1").compareTo(b.replaceAll("^\\+(.*)", "$1")));
		return out;
	}
}
