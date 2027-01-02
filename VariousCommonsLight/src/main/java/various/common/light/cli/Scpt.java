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

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The command line of ScreepT: {@code scpt <tool> [options]}. The tools are registered by class name (each lives in the module
 * of its engine); only the ones found on the class path exist. {@code scpt --help} lists them, {@code scpt <tool> --help} explains one.
 */
public final class Scpt {

	public static final String COMMAND = "scpt";

	/** name, class: the order is the one of the help */
	private static final String[][] TOOLS = {
			{ "search", "gui.texteditor.commons.filesearch.cli.SearchCliTool" },
			{ "log", "gui.texteditor.commons.logsearch.LogCliTool" },
			{ "crypt", "screept.crypter.cli.CryptCliTool" },
			{ "image", "gui.commons.imagestudio.cli.ImageCliTool" },
			{ "pass", "gui.commons.cli.PassCliTool" },
			{ "hash", "various.common.light.cli.HashCliTool" },
			{ "text", "various.common.light.cli.TextCliTool" },
			{ "path", "os.commons.cli.PathCliTool" } };

	private Scpt() {
	}

	public static void main(String[] args) {
		System.exit(run(args, new FileOutputStream(FileDescriptor.out), System.err));
	}

	/** The tools that exist on this class path, in help order */
	public static List<CliTool> tools() {
		List<CliTool> found = new ArrayList<CliTool>();
		for (String[] entry : TOOLS) {
			try {
				found.add((CliTool) Class.forName(entry[1]).newInstance());
			} catch (ClassNotFoundException | LinkageError e) {
				// module or tool not present: not listed
			} catch (ReflectiveOperationException e) {
				// a tool that cannot be created is not listed
			}
		}
		return found;
	}

	public static int run(String[] args, OutputStream out, PrintStream err) {
		if (args.length == 0) {
			err.print(usage());
			err.flush();
			return 2;
		}
		String first = args[0];
		if ("-h".equals(first) || "--help".equals(first) || "help".equals(first)) {
			if (args.length > 1 && "help".equals(first))
				return runTool(args[1], new String[] { "--help" }, out, err);
			return print(out, usage());
		}
		if ("-v".equals(first) || "--version".equals(first) || "version".equals(first))
			return print(out, COMMAND + " " + version() + System.lineSeparator());
		String[] rest = new String[args.length - 1];
		System.arraycopy(args, 1, rest, 0, rest.length);
		return runTool(first, rest, out, err);
	}

	private static int runTool(String name, String[] args, OutputStream out, PrintStream err) {
		for (CliTool tool : tools()) {
			if (tool.name().equalsIgnoreCase(name)) {
				CheckedOutput checked = new CheckedOutput(out);
				int code = tool.run(args, checked, err);
				try {
					checked.flush();
				} catch (IOException e) {
					// remembered by checked
				}
				if (checked.failure == null || code != 0)
					return code;
				String reason = String.valueOf(checked.failure.getMessage());
				if (!reason.toLowerCase(java.util.Locale.ROOT).contains("pipe")) // scpt ... | head: who reads has enough, nothing to say
					err.println(COMMAND + " " + tool.name() + ": the output is not complete: " + reason);
				err.flush();
				return 2;
			}
		}
		err.println(COMMAND + ": unknown tool \"" + name + "\". Try " + COMMAND + " --help");
		err.flush();
		return 2;
	}

	/** The tools print through a PrintStream, that hides the errors: a full disk would leave a cut file and exit code 0 */
	private static final class CheckedOutput extends java.io.FilterOutputStream {
		private IOException failure;

		CheckedOutput(OutputStream out) {
			super(out);
		}

		@Override
		public void write(int b) throws IOException {
			write(new byte[] { (byte) b }, 0, 1);
		}

		@Override
		public void write(byte[] b, int off, int len) throws IOException {
			try {
				out.write(b, off, len);
			} catch (IOException e) {
				failure = failure == null ? e : failure;
				throw e;
			}
		}

		@Override
		public void flush() throws IOException {
			try {
				out.flush();
			} catch (IOException e) {
				failure = failure == null ? e : failure;
				throw e;
			}
		}
	}

	/** The text of {@code scpt --help}: the tools that are available */
	public static String usage() {
		String nl = System.lineSeparator();
		StringBuilder sb = new StringBuilder();
		sb.append("scpt - the command line of ScreepT").append(nl).append(nl);
		sb.append("USAGE").append(nl);
		sb.append("  scpt <tool> [options]        run a tool").append(nl);
		sb.append("  scpt <tool> --help           every option of a tool (also: scpt help <tool>)").append(nl);
		sb.append("  scpt --version").append(nl).append(nl);
		sb.append("TOOLS").append(nl);
		for (CliTool tool : tools())
			sb.append(String.format("  %-8s %s", tool.name(), tool.summary())).append(nl);
		sb.append(nl).append("EXIT CODE").append(nl);
		sb.append("  0 done, 1 nothing found / negative answer, 2 error").append(nl);
		sb.append(nl).append("Add scpt to the PATH from the Shell window of ScreepT (console button), or with: scpt path add").append(nl);
		return sb.toString();
	}

	/** Version of ScreepT: from the manifest, else from the name of the jar (ScreepT_0.9.105.jar), else "dev" when run from classes */
	public static String version() {
		Package p = Scpt.class.getPackage();
		String v = p == null ? null : p.getImplementationVersion();
		if (v != null && !v.isEmpty())
			return v;
		try {
			String path = Scpt.class.getProtectionDomain().getCodeSource().getLocation().getPath();
			java.util.regex.Matcher m = java.util.regex.Pattern.compile("ScreepT_(\\d+(?:\\.\\d+)+)\\.jar$").matcher(path);
			if (m.find())
				return m.group(1);
		} catch (RuntimeException e) {
			// no code source: unknown
		}
		return "dev";
	}

	private static int print(OutputStream out, String text) {
		try {
			out.write(text.getBytes(StandardCharsets.UTF_8));
			out.flush();
			return 0;
		} catch (IOException e) {
			return 2;
		}
	}
}
