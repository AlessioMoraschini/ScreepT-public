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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;

import various.common.light.utility.string.CaseConverter;

/**
 * {@code scpt text}: the text transformations of the editor (upper, lower, sentence, invert, camel, pascal, snake, kebab,
 * constant) and base64, on the text of the arguments or on the standard input.
 */
public class TextCliTool implements CliTool {

	static final String USAGE = String.join(System.lineSeparator(),
			"scpt text - the text transformations of ScreepT's editor",
			"",
			"USAGE",
			"  scpt text OPERATION [TEXT...]      TEXT = the words after the operation (no TEXT: the standard input)",
			"",
			"OPERATIONS",
			"  upper, lower, sentence, invert     case of the letters",
			"  camel, pascal, snake, kebab        identifiers: \"hello big world\" -> helloBigWorld, HelloBigWorld, hello_big_world, hello-big-world",
			"  constant                           HELLO_BIG_WORLD",
			"  base64, unbase64                   encode / decode in UTF-8 (the standard input can be any file)",
			"",
			"EXAMPLES",
			"  scpt text snake \"Payment Gateway Timeout\"",
			"  type names.txt | scpt text pascal > Names.txt",
			"",
			"EXIT CODE",
			"  0 done, 2 error (unknown operation, text that is not base64, standard input that is not UTF-8)",
			"");

	@Override
	public String name() {
		return "text";
	}

	@Override
	public String summary() {
		return "case and identifier conversions, base64, on arguments or standard input";
	}

	@Override
	public int run(String[] args, OutputStream out, PrintStream err) {
		if (args.length == 0 || "-h".equals(args[0]) || "--help".equals(args[0])) {
			try {
				out.write(USAGE.getBytes(StandardCharsets.UTF_8));
			} catch (IOException e) {
				return 2;
			}
			return args.length == 0 ? 2 : 0;
		}
		String op = args[0].toLowerCase(Locale.ROOT);
		try {
			if (apply(op, "") == null) {
				err.println("scpt text: unknown operation \"" + args[0] + "\". Try scpt text --help");
				return 2;
			}
			byte[] input;
			if (args.length > 1) {
				StringBuilder sb = new StringBuilder();
				for (int i = 1; i < args.length; i++)
					sb.append(i > 1 ? " " : "").append(args[i]);
				input = sb.toString().getBytes(StandardCharsets.UTF_8);
			} else {
				input = readAll(System.in);
			}
			if ("base64".equals(op)) {
				out.write(Base64.getEncoder().encode(input));
			} else if ("unbase64".equals(op)) {
				out.write(unbase64(new String(input, StandardCharsets.UTF_8)));
			} else {
				out.write(apply(op, StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(input)).toString()).getBytes(StandardCharsets.UTF_8));
			}
			if (args.length > 1)
				out.write(System.lineSeparator().getBytes(StandardCharsets.UTF_8));
			return 0;
		} catch (IllegalArgumentException e) {
			err.println("scpt text: the text is not valid base64");
			return 2;
		} catch (CharacterCodingException e) {
			err.println("scpt text: the standard input is not UTF-8 text");
			return 2;
		} catch (IOException e) {
			err.println("scpt text: " + e.getMessage());
			return 2;
		}
	}

	/** Lines and spaces are allowed, and the variant for the web addresses; anything else is an error, never skipped */
	private static byte[] unbase64(String text) {
		String code = text.replaceAll("[\\s\uFEFF]", "");
		return (code.indexOf('-') >= 0 || code.indexOf('_') >= 0 ? Base64.getUrlDecoder() : Base64.getDecoder()).decode(code);
	}

	/** The transformed text, or null when the operation does not exist */
	static String apply(String op, String text) {
		switch (op) {
		case "upper":
			return text.toUpperCase(Locale.ROOT);
		case "lower":
			return text.toLowerCase(Locale.ROOT);
		case "sentence":
			return CaseConverter.sentence(text);
		case "invert":
			return CaseConverter.invert(text);
		case "camel":
			return CaseConverter.camel(text);
		case "pascal":
			return CaseConverter.pascal(text);
		case "snake":
			return CaseConverter.snake(text);
		case "kebab":
			return CaseConverter.kebab(text);
		case "constant":
			return CaseConverter.constant(text);
		case "base64":
			return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
		case "unbase64":
			return new String(unbase64(text), StandardCharsets.UTF_8);
		default:
			return null;
		}
	}

	private static byte[] readAll(InputStream in) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		byte[] buffer = new byte[1 << 14];
		int n;
		while ((n = in.read(buffer)) > 0)
			bytes.write(buffer, 0, n);
		return bytes.toByteArray();
	}
}
