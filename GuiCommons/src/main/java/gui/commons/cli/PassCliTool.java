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
package gui.commons.cli;

import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.UnsupportedEncodingException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import gui.commons.utils.PasswordStrength;
import various.common.light.cli.CliTool;
import various.common.light.utility.manipulation.ConversionUtils;

/**
 * {@code scpt pass}: random passwords (SecureRandom, the alphabets of the Password Generator window) and the strength check of
 * {@link PasswordStrength}. A password to check never comes from the arguments: standard input, an environment variable or a hidden prompt.
 */
public class PassCliTool implements CliTool {

	static final String USAGE = String.join(System.lineSeparator(),
			"scpt pass - random passwords and password strength (same rules as the Password Generator window)",
			"",
			"USAGE",
			"  scpt pass [options]                one random password (letters, digits, @&#$%), 20 characters",
			"  scpt pass --check [options]        strength of a password, read from the standard input or asked (hidden) on a console",
			"",
			"GENERATE",
			"  -l, --length N             characters, 4 to 512 (default 20)",
			"  -n, --count N              how many passwords, one per line (default 1)",
			"      --no-digits            without 0-9",
			"      --no-symbols           without @&#$%",
			"      --specials             add the other symbols: !\"'()*+,-./:;<=>?[]^_`{|}~",
			"      --letters-only         only letters (same as --no-digits --no-symbols)",
			"      --copy                 put the password in the clipboard instead of printing it (only one)",
			"      --strength             also print level and bits of each password, on the error stream",
			"  Every chosen kind (lower, upper, digits, symbols) is present at least once, in a random place.",
			"",
			"CHECK",
			"      --check                judge a password: bits and level on the output, tips on the error stream",
			"      --env NAME             read it from the environment variable NAME (never from the arguments)",
			"      --min-bits N           exit code 1 when it has fewer bits than N (for scripts)",
			"  -h, --help                 this help",
			"",
			"EXAMPLES",
			"  scpt pass --copy -l 24                    a password in the clipboard, never on screen",
			"  scpt pass -n 5 --letters-only -l 12       five 12-letter passwords",
			"  scpt pass --check                         asks the password without showing it",
			"  echo hunter2 | scpt pass --check --min-bits 56",
			"",
			"EXIT CODE",
			"  0 done, 1 --check below --min-bits, 2 error",
			"");

	private static final SecureRandom RANDOM = new SecureRandom();

	@Override
	public String name() {
		return "pass";
	}

	@Override
	public String summary() {
		return "random passwords and password strength";
	}

	@Override
	public int run(String[] args, OutputStream rawOut, PrintStream err) {
		PrintStream out;
		try {
			out = new PrintStream(rawOut, false, "UTF-8");
		} catch (UnsupportedEncodingException e) {
			out = new PrintStream(rawOut, false);
		}
		try {
			return execute(args, out, err);
		} finally {
			out.flush();
		}
	}

	private static int execute(String[] args, PrintStream out, PrintStream err) {
		int length = 20, count = 1, minBits = -1;
		boolean digits = true, symbols = true, specials = false, copy = false, strength = false, check = false;
		String env = null;
		for (int i = 0; i < args.length; i++) {
			String a = args[i];
			try {
				if ("-h".equals(a) || "--help".equals(a)) {
					out.print(USAGE);
					return 0;
				} else if ("-l".equals(a) || "--length".equals(a)) {
					length = Integer.parseInt(next(args, ++i, a));
					if (length < 4 || length > 512)
						return fail(err, "the length must be between 4 and 512");
				} else if ("-n".equals(a) || "--count".equals(a)) {
					count = Integer.parseInt(next(args, ++i, a));
					if (count < 1 || count > 1000)
						return fail(err, "the count must be between 1 and 1000");
				} else if ("--min-bits".equals(a)) {
					minBits = Integer.parseInt(next(args, ++i, a));
				} else if ("--env".equals(a)) {
					env = next(args, ++i, a);
				} else if ("--no-digits".equals(a)) {
					digits = false;
				} else if ("--no-symbols".equals(a)) {
					symbols = false;
				} else if ("--specials".equals(a)) {
					specials = true;
				} else if ("--letters-only".equals(a)) {
					digits = false;
					symbols = false;
					specials = false;
				} else if ("--copy".equals(a)) {
					copy = true;
				} else if ("--strength".equals(a)) {
					strength = true;
				} else if ("--check".equals(a)) {
					check = true;
				} else {
					return fail(err, "unknown option " + a);
				}
			} catch (NumberFormatException e) {
				return fail(err, "not a number in " + a);
			} catch (IllegalArgumentException e) {
				return fail(err, e.getMessage());
			}
		}
		if (check || env != null || minBits >= 0)
			return check(env, minBits, out, err);
		if (copy && count > 1)
			return fail(err, "--copy puts one password in the clipboard: leave out --count");

		List<char[]> classes = classes(digits, symbols, specials);
		if (length < classes.size())
			return fail(err, "the length must be at least " + classes.size() + " to hold one character of each kind");
		for (int n = 0; n < count; n++) {
			char[] password = generate(length, classes);
			String text = new String(password);
			Arrays.fill(password, '\0');
			if (copy) {
				try {
					various.common.light.utility.SystemClipboardUtils.setClipobardString(text);
				} catch (Throwable e) {
					return fail(err, "the clipboard is not available here: " + e.getMessage());
				}
				err.println("scpt pass: password copied to the clipboard (" + length + " characters)");
			} else {
				out.println(text);
			}
			if (strength) {
				PasswordStrength.Result r = PasswordStrength.analyze(text);
				err.println(r.getBits() + " bits - " + r.getLevel().getTitle());
			}
		}
		return 0;
	}

	/** The kinds of characters to use: lower and upper case always, the others as chosen */
	static List<char[]> classes(boolean digits, boolean symbols, boolean specials) {
		List<char[]> classes = new ArrayList<char[]>();
		classes.add(ConversionUtils.baseLowercase);
		classes.add(ConversionUtils.baseUppercase);
		if (digits)
			classes.add(ConversionUtils.numberCharacters);
		if (symbols)
			classes.add(ConversionUtils.symbolCharacters);
		if (specials)
			classes.add(ConversionUtils.specialCharacters);
		return classes;
	}

	/** One of each kind in a random place, the rest from all the characters, uniform (no modulo bias: nextInt) */
	static char[] generate(int length, List<char[]> classes) {
		int total = 0;
		for (char[] c : classes)
			total += c.length;
		char[] all = new char[total];
		int at = 0;
		for (char[] c : classes) {
			System.arraycopy(c, 0, all, at, c.length);
			at += c.length;
		}
		char[] password = new char[length];
		for (int i = 0; i < length; i++)
			password[i] = i < classes.size() ? classes.get(i)[RANDOM.nextInt(classes.get(i).length)] : all[RANDOM.nextInt(all.length)];
		for (int i = length - 1; i > 0; i--) {
			int j = RANDOM.nextInt(i + 1);
			char t = password[i];
			password[i] = password[j];
			password[j] = t;
		}
		Arrays.fill(all, '\0');
		return password;
	}

	private static int check(String env, int minBits, PrintStream out, PrintStream err) {
		String password;
		if (env != null) {
			password = System.getenv(env);
			if (password == null)
				return fail(err, "the environment variable " + env + " is not set");
		} else {
			Console console = System.console();
			try {
				if (console != null) {
					char[] typed = console.readPassword("Password: ");
					password = typed == null ? null : new String(typed);
					if (typed != null)
						Arrays.fill(typed, '\0');
				} else {
					password = new BufferedReader(new InputStreamReader(System.in, "UTF-8")).readLine();
				}
			} catch (IOException e) {
				return fail(err, e.getMessage());
			}
		}
		if (password == null || password.isEmpty())
			return fail(err, "no password to check");
		PasswordStrength.Result r = PasswordStrength.analyze(password);
		out.println(r.getBits() + " bits - " + r.getLevel().getTitle());
		for (String tip : r.getTips())
			err.println("- " + tip);
		return minBits >= 0 && r.getBits() < minBits ? 1 : 0;
	}

	private static String next(String[] args, int index, String option) {
		if (index >= args.length)
			throw new IllegalArgumentException(option + " needs a value");
		return args[index];
	}

	private static int fail(PrintStream err, String message) {
		err.println("scpt pass: " + message);
		err.println("Try scpt pass --help");
		return 2;
	}
}
