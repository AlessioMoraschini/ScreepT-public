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
package plugin.external.root.media;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** A running ffmpeg or ffprobe: arguments without a shell, errors always drained, killed when closed */
final class FfmpegProcess implements Closeable {

	private static final int KEPT_ERRORS = 2000;

	private final Process process;
	private final StringBuilder errors = new StringBuilder();
	private final Thread drain;
	/** Where the output arrives instead of the pipe, or null */
	private Socket socket;

	private FfmpegProcess(List<String> command) throws IOException {
		process = new ProcessBuilder(command).start();
		process.getOutputStream().close();
		drain = new Thread(this::drainErrors, "ffmpeg-errors");
		drain.setDaemon(true);
		drain.start();
	}

	static FfmpegProcess start(String program, String... arguments) throws IOException {
		File file = FfmpegTools.find(program);
		if (file == null) {
			throw new IOException(program + " not found");
		}
		List<String> command = new ArrayList<String>();
		command.add(file.getAbsolutePath());
		command.addAll(Arrays.asList(arguments));
		return new FfmpegProcess(command);
	}

	/**
	 * Like {@link #start}, for a big output: the arguments end before the target, which is added here. It is a loopback
	 * socket, because the pipes of Windows are too slow for raw video; the pipe is the fallback.
	 */
	static FfmpegProcess streaming(String program, String... arguments) throws IOException {
		try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
			server.setSoTimeout(50);
			FfmpegProcess process = start(program, withTarget(arguments, "tcp://127.0.0.1:" + server.getLocalPort()));
			boolean alive = true;
			long giveUp = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
			while (alive && System.nanoTime() < giveUp) {
				// asked before waiting: a process that has just ended may still have its connection queued
				alive = process.process.isAlive();
				try {
					process.socket = server.accept();
					return process;
				} catch (SocketTimeoutException notYet) {
					// still opening the input
				}
			}
			process.close();
		}
		return start(program, withTarget(arguments, "pipe:1"));
	}

	private static String[] withTarget(String[] arguments, String target) {
		String[] all = Arrays.copyOf(arguments, arguments.length + 1);
		all[arguments.length] = target;
		return all;
	}

	/** The whole standard output of a short command */
	static String output(String program, String... arguments) throws IOException {
		try (FfmpegProcess process = start(program, arguments);
				BufferedReader reader = process.reader()) {
			StringBuilder result = new StringBuilder();
			String line;
			while ((line = reader.readLine()) != null) {
				result.append(line).append('\n');
			}
			process.check();
			return result.toString();
		}
	}

	InputStream stream() throws IOException {
		return socket != null ? socket.getInputStream() : process.getInputStream();
	}

	BufferedReader reader() {
		return new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
	}

	/** Waits for the end and throws the last errors if the command failed */
	void check() throws IOException {
		try {
			int code = process.waitFor();
			drain.join(2000);
			if (code != 0) {
				synchronized (errors) {
					throw new IOException(errors.length() > 0 ? errors.toString().trim() : "exit code " + code);
				}
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException(e);
		}
	}

	private void drainErrors() {
		char[] buffer = new char[1024];
		try (InputStreamReader in = new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8)) {
			int read;
			while ((read = in.read(buffer)) >= 0) {
				synchronized (errors) {
					errors.append(new String(buffer, 0, read));
					if (errors.length() > KEPT_ERRORS) {
						errors.delete(0, errors.length() - KEPT_ERRORS);
					}
				}
			}
		} catch (IOException ignored) {
			// the process has been closed
		}
	}

	@Override
	public void close() {
		if (socket != null) {
			try {
				socket.close();
			} catch (IOException ignored) {
				// closing anyway
			}
		}
		process.destroyForcibly();
		try {
			process.waitFor(3, TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
