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
package gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeFalse;

import java.awt.Dialog.ModalityType;
import java.awt.GraphicsEnvironment;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.swing.SwingUtilities;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.sun.net.httpserver.HttpServer;

import various.common.light.gui.UpdateProgressPanel;
import various.common.light.network.utils.DownloadUtils;

/** What a download tells (bar, text) and does when the network misbehaves: never a full bar before the end, never a half file taken for good. */
public class DownloadUtilsProgressTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private HttpServer web;
	private final CountDownLatch release = new CountDownLatch(1);
	private final byte[] content = new byte[40_000];
	private UpdateProgressPanel panel;
	private ServerSocket dropping;

	@Before
	public void startServer() throws Exception {
		Arrays.fill(content, (byte) 7);
		web = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		web.createContext("/good", ex -> send(ex, content.length, content));
		web.createContext("/error", ex -> {
			ex.sendResponseHeaders(500, -1);
			ex.close();
		});
		web.createContext("/slow", ex -> {
			try {
				release.await(20, TimeUnit.SECONDS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			send(ex, content.length, content);
		});
		web.start();
		startDroppingServer();
	}

	/** Declares 40000 bytes and closes the connection after 10000: what a dropped VPN looks like (the JDK server cannot do it) */
	private void startDroppingServer() throws Exception {
		dropping = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"));
		Thread acceptor = new Thread(() -> {
			while (!dropping.isClosed()) {
				try (Socket client = dropping.accept()) {
					BufferedReader request = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.ISO_8859_1));
					String line;
					while ((line = request.readLine()) != null && !line.isEmpty()) {
						// request headers, not needed
					}
					OutputStream out = client.getOutputStream();
					out.write(("HTTP/1.1 200 OK\r\nContent-Length: " + content.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
					out.write(content, 0, 10_000);
					out.flush();
				} catch (Exception closed) {
					// server closed at the end of the test
				}
			}
		}, "dropping-server");
		acceptor.setDaemon(true);
		acceptor.start();
	}

	@After
	public void stop() throws Exception {
		release.countDown();
		web.stop(0);
		dropping.close();
		if (panel != null) {
			panel.closeWithoutWaiting(); // a dispose() alone is undone: the panel shows its window again until its work ends
			SwingUtilities.invokeAndWait(() -> {
			});
		}
	}

	private static void send(com.sun.net.httpserver.HttpExchange ex, long declared, byte[] body) throws java.io.IOException {
		ex.sendResponseHeaders(200, declared);
		try (OutputStream out = ex.getResponseBody()) {
			out.write(body);
		} catch (java.io.IOException cut) {
			// the client may leave: fine
		}
	}

	private URL url(String path) throws Exception {
		return new URL("http://127.0.0.1:" + web.getAddress().getPort() + path);
	}

	@Test(timeout = 30000)
	public void aCompleteFileIsKept() throws Exception {
		File out = new File(tmp.getRoot(), "good.bin");
		DownloadUtils.downloadFile(true, url("/good"), out.getPath(), null);
		assertTrue(Arrays.equals(content, Files.readAllBytes(out.toPath())));
	}

	@Test(timeout = 30000)
	public void aServerErrorIsReportedAndLeavesNoFile() throws Exception {
		File out = new File(tmp.getRoot(), "error.bin");
		try {
			DownloadUtils.downloadFile(true, url("/error"), out.getPath(), null);
			org.junit.Assert.fail("a failed download looked like a good one");
		} catch (java.io.IOException expected) {
			// reported to the caller
		}
		assertFalse(out.exists());
	}

	@Test(timeout = 30000)
	public void aConnectionDroppedInTheMiddleIsAnErrorNotAHalfFile() throws Exception {
		File out = new File(tmp.getRoot(), "cut.bin");
		try {
			DownloadUtils.downloadFile(true, new URL("http://127.0.0.1:" + dropping.getLocalPort() + "/cut"), out.getPath(), null);
			org.junit.Assert.fail("a half file looked like a good one");
		} catch (java.io.IOException expected) {
			// reported to the caller
		}
		assertFalse(out.exists());
	}

	/** A window that came back after the download was closed again and again, until the interface thread had no stack left */
	@Test(timeout = 60000)
	public void theWindowOpenedForOneFileAlwaysGoesAway() throws Exception {
		assumeFalse(GraphicsEnvironment.isHeadless());
		File out = new File(tmp.getRoot(), "own.bin");
		for (int i = 0; i < 15; i++) {
			DownloadUtils.downloadFile(false, url("/good"), out.getPath(), null);
			try {
				DownloadUtils.downloadFile(false, url("/error"), out.getPath(), null);
				org.junit.Assert.fail("error 500 taken for a file");
			} catch (java.io.IOException expected) {
				// told to the caller
			}
		}
		for (int i = 0; i < 4; i++) {
			Thread.sleep(300);
			java.util.List<String> open = new java.util.ArrayList<>();
			SwingUtilities.invokeAndWait(() -> {
				for (java.awt.Window w : java.awt.Window.getWindows()) {
					if (w.isVisible() && w instanceof java.awt.Dialog && String.valueOf(((java.awt.Dialog) w).getTitle()).startsWith("Downloading update file")) {
						open.add(((java.awt.Dialog) w).getTitle());
					}
				}
			});
			assertEquals("windows left open", new java.util.ArrayList<String>(), open);
		}
	}

	@Test(timeout = 40000)
	public void whileTheServerIsSilentTheWindowSaysDownloadingNotCompletedAt100() throws Exception {
		assumeFalse(GraphicsEnvironment.isHeadless());
		panel = new UpdateProgressPanel(true);
		panel.setModalType(ModalityType.MODELESS);
		Thread.sleep(700);
		// what the previous file of a multiple download leaves behind: its own bar full, the general one at the half
		panel.update(100, "Download Completed!", false);
		panel.update(50, "Downloading the next file", true);

		File out = new File(tmp.getRoot(), "slow.bin");
		Thread worker = new Thread(() -> {
			try {
				DownloadUtils.downloadFile(false, url("/slow"), out.getPath(), panel);
			} catch (Exception e) {
				e.printStackTrace();
			}
		}, "download");
		worker.setDaemon(true);
		worker.start();
		Thread.sleep(1000);

		String[] seen = new String[1];
		int[] bar = new int[1];
		SwingUtilities.invokeAndWait(() -> {
			seen[0] = panel.getLabel().getText();
			bar[0] = panel.getPb().getValue();
		});
		assertTrue("text while waiting: " + seen[0], seen[0].startsWith("Downloading slow"));
		assertTrue("the bar of the file is full while nothing is downloaded yet", bar[0] < 100 && panel.getPb().isIndeterminate());

		release.countDown();
		worker.join(15000);
		assertFalse("download not finished", worker.isAlive());
		assertEquals(content.length, out.length());
		// the window belongs to the caller (more files can follow): it is not closed with the first file
		assertTrue("the shared window was closed by the first file", panel.dialog.isVisible());
		assertFalse("text says the whole job is over", panel.getLabel().getText().startsWith("Completed! Closing"));
	}
}
