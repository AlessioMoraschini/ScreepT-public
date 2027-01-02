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
 *	 http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the
 * License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language governing permissions
 * and limitations under the License.
 */
package various.common.light.cli;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * {@code scpt hash}: checksums of files (or of the standard input) in the format of sha256sum, and their check.
 * Only the algorithms of Java 8: MD5, SHA-1, SHA-256 (default), SHA-512.
 */
public class HashCliTool implements CliTool {

	static final String USAGE = String.join(System.lineSeparator(),
			"scpt hash - checksum of files, in the format of sha256sum",
			"",
			"USAGE",
			"  scpt hash [options] [FILE...]      one line per file: HASH  PATH   (no FILE or -: the standard input)",
			"  scpt hash -c SUMFILE               checks the lines of a file made by scpt hash / sha256sum",
			"",
			"OPTIONS",
			"  -a, --algorithm NAME     md5, sha1, sha256 (default), sha512",
			"  -c, --check SUMFILE      verify: OK / FAILED for each line, the algorithm comes from the length of the hash",
			"  -q, --quiet              with -c: print only the failures",
			"  -h, --help               this help",
			"",
			"EXAMPLES",
			"  scpt hash setup.zip",
			"  scpt hash -a sha512 a.bin b.bin > sums.txt   then   scpt hash -c sums.txt",
			"  type notes.txt | scpt hash",
			"",
			"EXIT CODE",
			"  0 done (check: all OK), 1 check with a mismatch or a missing file, 2 error",
			"");

	@Override
	public String name() {
		return "hash";
	}

	@Override
	public String summary() {
		return "checksum of files (md5, sha1, sha256, sha512) and their check";
	}

	@Override
	public int run(String[] args, OutputStream rawOut, PrintStream err) {
		PrintStream out = new PrintStream(rawOut, false);
		try {
			String algorithm = "SHA-256";
			boolean quiet = false, check = false;
			List<String> files = new ArrayList<String>();
			for (int i = 0; i < args.length; i++) {
				String a = args[i];
				if ("-h".equals(a) || "--help".equals(a)) {
					out.print(USAGE);
					return 0;
				} else if ("-a".equals(a) || "--algorithm".equals(a)) {
					if (++i >= args.length)
						return fail(err, a + " needs a value");
					algorithm = normalize(args[i]);
					if (algorithm == null)
						return fail(err, "unknown algorithm \"" + args[i] + "\" (md5, sha1, sha256, sha512)");
				} else if ("-c".equals(a) || "--check".equals(a)) {
					check = true;
				} else if ("-q".equals(a) || "--quiet".equals(a)) {
					quiet = true;
				} else if (a.length() > 1 && a.startsWith("-")) {
					return fail(err, "unknown option " + a);
				} else {
					files.add(a);
				}
			}
			if (check) {
				if (files.isEmpty())
					return fail(err, "-c needs a file");
				int worst = 0;
				for (String sums : files)
					worst = Math.max(worst, check(new File(sums), quiet, out, err));
				return worst;
			}
			if (files.isEmpty())
				files.add("-");
			int code = 0;
			for (String f : files) {
				try {
					if ("-".equals(f)) {
						out.print(hex(digest(System.in, algorithm)) + "  -\n"); // never \r: sha256sum would look for a file with it in the name
					} else {
						File file = new File(f);
						if (!file.isFile()) {
							err.println("scpt hash: " + f + ": not a file");
							code = 2;
							continue;
						}
						try (InputStream in = new FileInputStream(file)) {
							out.print(hex(digest(in, algorithm)) + "  " + f + "\n");
						}
					}
				} catch (IOException e) {
					err.println("scpt hash: " + f + ": " + e.getMessage());
					code = 2;
				}
			}
			return code;
		} catch (NoSuchAlgorithmException e) {
			return fail(err, e.getMessage());
		} finally {
			out.flush();
		}
	}

	/** The sum file as text: ">" in Windows PowerShell writes UTF-16, other tools put a mark in front of UTF-8 */
	private static BufferedReader openSums(File sums) throws IOException {
		byte[] bytes = Files.readAllBytes(sums.toPath());
		Charset charset = StandardCharsets.UTF_8;
		int mark = 0;
		if (startsWith(bytes, 0xFF, 0xFE)) {
			charset = StandardCharsets.UTF_16LE;
			mark = 2;
		} else if (startsWith(bytes, 0xFE, 0xFF)) {
			charset = StandardCharsets.UTF_16BE;
			mark = 2;
		} else if (startsWith(bytes, 0xEF, 0xBB, 0xBF)) {
			mark = 3;
		}
		return new BufferedReader(new InputStreamReader(new ByteArrayInputStream(bytes, mark, bytes.length - mark), charset));
	}

	private static boolean startsWith(byte[] bytes, int... mark) {
		if (bytes.length < mark.length)
			return false;
		for (int i = 0; i < mark.length; i++) {
			if (bytes[i] != (byte) mark[i])
				return false;
		}
		return true;
	}

	private static int check(File sums, boolean quiet, PrintStream out, PrintStream err) {
		if (!sums.isFile())
			return fail(err, sums + ": not a file");
		int bad = 0, total = 0;
		try (BufferedReader r = openSums(sums)) {
			String line;
			while ((line = r.readLine()) != null) {
				if (line.trim().isEmpty() || line.startsWith("#"))
					continue;
				int sep = line.indexOf("  ");
				if (sep < 0)
					sep = line.indexOf(" *");
				if (sep < 0)
					return fail(err, "not a checksum line: " + line);
				String expected = line.substring(0, sep).trim().toLowerCase(Locale.ROOT);
				String path = line.substring(sep + 2);
				String algorithm = byLength(expected.length());
				total++;
				if (algorithm == null) {
					err.println("scpt hash: " + path + ": the hash has an unknown length");
					bad++;
					continue;
				}
				File file = new File(path);
				if (!file.isFile()) {
					out.println(path + ": MISSING");
					bad++;
					continue;
				}
				try (InputStream in = new FileInputStream(file)) {
					boolean ok = hex(digest(in, algorithm)).equals(expected);
					if (!ok || !quiet)
						out.println(path + ": " + (ok ? "OK" : "FAILED"));
					if (!ok)
						bad++;
				}
			}
		} catch (IOException | NoSuchAlgorithmException e) {
			return fail(err, e.getMessage());
		}
		if (total == 0)
			return fail(err, sums + ": no checksum lines, nothing was checked");
		if (bad > 0)
			err.println("scpt hash: " + bad + " of " + total + " do not match");
		return bad > 0 ? 1 : 0;
	}

	static String normalize(String name) {
		switch (name.toLowerCase(Locale.ROOT).replace("-", "")) {
		case "md5":
			return "MD5";
		case "sha1":
			return "SHA-1";
		case "sha256":
			return "SHA-256";
		case "sha512":
			return "SHA-512";
		default:
			return null;
		}
	}

	static String byLength(int hexLength) {
		switch (hexLength) {
		case 32:
			return "MD5";
		case 40:
			return "SHA-1";
		case 64:
			return "SHA-256";
		case 128:
			return "SHA-512";
		default:
			return null;
		}
	}

	static byte[] digest(InputStream in, String algorithm) throws IOException, NoSuchAlgorithmException {
		MessageDigest md = MessageDigest.getInstance(algorithm);
		byte[] buffer = new byte[1 << 16];
		int n;
		while ((n = in.read(buffer)) > 0)
			md.update(buffer, 0, n);
		return md.digest();
	}

	static String hex(byte[] bytes) {
		StringBuilder sb = new StringBuilder(bytes.length * 2);
		for (byte b : bytes)
			sb.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
		return sb.toString();
	}

	private static int fail(PrintStream err, String message) {
		err.println("scpt hash: " + message);
		err.println("Try scpt hash --help");
		return 2;
	}
}
