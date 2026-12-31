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
package gui.commons.handlers;

import java.awt.GraphicsConfiguration;
import java.awt.Point;
import java.awt.Window;
import java.awt.dnd.DnDConstants;
import java.awt.geom.AffineTransform;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.swing.SwingUtilities;

import org.apache.log4j.Logger;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.platform.win32.WinDef.POINT;
import com.sun.jna.platform.win32.WinDef.RECT;
import com.sun.jna.platform.win32.WinNT.HANDLE;
import com.sun.jna.platform.win32.WinNT.HANDLEByReference;
import com.sun.jna.platform.win32.WinUser.MSG;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;

/**
 * Files dropped on ScreepT run as administrator. Windows does not let a program with less rights (the file manager) talk to
 * the drag and drop of one with more, so the Java one never hears about the drag. The old WM_DROPFILES message can instead
 * be let through: while such a drag is over a window of ours, an invisible native window lies on it, takes the files and
 * gives them to the component below ({@link FileDropDispatcher}).
 * The Java windows and their drag and drop are never touched: drags inside ScreepT, or from programs with the same rights,
 * go on as always. On other systems, or without administrator rights, nothing is started.
 */
public final class ElevatedFileDrop {

	private static final Logger logger = Logger.getLogger(ElevatedFileDrop.class);

	private static final int TICK_MS = 40;
	/** After the release the source still has to find the net: it stays a little longer */
	private static final int NET_AFTER_RELEASE_MS = 400;
	/** Many files, or on a slow disk, can come well after the release */
	private static final int WAIT_FILES_MS = 10000;

	private static final int WM_TIMER = 0x0113;
	private static final int WM_DROPFILES = 0x0233;
	private static final int WM_COPYGLOBALDATA = 0x0049;
	private static final int MSGFLT_ALLOW = 1;
	private static final int WS_POPUP = 0x80000000;
	private static final int SS_NOTIFY = 0x0100; // without it a STATIC is transparent to the mouse
	/** WS_EX_ACCEPTFILES, TOOLWINDOW, LAYERED, NOACTIVATE */
	private static final int EX_STYLE = 0x10 | 0x80 | 0x80000 | 0x08000000;
	private static final int LWA_ALPHA = 2;
	private static final int SWP_SHOW = 0x0010 | 0x0040 | 0x0200; // NOACTIVATE, SHOWWINDOW, NOOWNERZORDER
	private static final int SW_HIDE = 0;
	private static final int SWP_NOACTIVATE = 0x0010;
	private static final int GA_ROOT = 2;
	private static final int GW_HWNDPREV = 3;
	private static final int VK_LBUTTON = 1, VK_RBUTTON = 2, VK_SHIFT = 0x10, VK_CONTROL = 0x11;
	private static final int PROCESS_QUERY_LIMITED_INFORMATION = 0x1000;
	private static final int TOKEN_QUERY = 8;
	private static final int TOKEN_ELEVATION = 20;
	private static final int TOKEN_INTEGRITY_LEVEL = 25;

	interface User extends StdCallLibrary {
		HWND CreateWindowEx(int exStyle, String className, String title, int style, int x, int y, int w, int h, HWND parent,
				Pointer menu, Pointer instance, Pointer param);

		boolean DestroyWindow(HWND hwnd);

		boolean SetLayeredWindowAttributes(HWND hwnd, int key, byte alpha, int flags);

		boolean ChangeWindowMessageFilterEx(HWND hwnd, int message, int action, Pointer result);

		Pointer SetTimer(HWND hwnd, Pointer id, int millis, Pointer callback);

		int GetMessage(MSG msg, HWND hwnd, int min, int max);

		Pointer DispatchMessage(MSG msg);

		short GetAsyncKeyState(int key);

		boolean GetCursorPos(POINT point);

		HWND WindowFromPoint(POINT.ByValue point);

		HWND GetAncestor(HWND hwnd, int flags);

		HWND GetWindow(HWND hwnd, int command);

		int GetWindowThreadProcessId(HWND hwnd, IntByReference pid);

		int GetClassName(HWND hwnd, char[] name, int max);

		boolean GetWindowRect(HWND hwnd, RECT rect);

		boolean IsWindowEnabled(HWND hwnd);

		boolean SetWindowPos(HWND hwnd, HWND after, int x, int y, int w, int h, int flags);

		boolean ShowWindow(HWND hwnd, int command);
	}

	interface Shell extends StdCallLibrary {
		int DragQueryFile(Pointer drop, int index, char[] name, int max);

		void DragFinish(Pointer drop);
	}

	interface Security extends StdCallLibrary {
		boolean OpenProcessToken(HANDLE process, int access, HANDLEByReference token);

		boolean GetTokenInformation(HANDLE token, int type, Pointer info, int size, IntByReference needed);

		Pointer GetSidSubAuthorityCount(Pointer sid);

		Pointer GetSidSubAuthority(Pointer sid, int index);
	}

	private static boolean installed;

	private final User user = Native.load("user32", User.class, W32APIOptions.UNICODE_OPTIONS);
	private final Shell shell = Native.load("shell32", Shell.class, W32APIOptions.UNICODE_OPTIONS);
	private final int ownPid = Kernel32.INSTANCE.GetCurrentProcessId();
	private final int ownIntegrity = tokenValue(ownPid, TOKEN_INTEGRITY_LEVEL);

	// Long constants: an int one would be cut to 32 bits, not a valid handle for Windows 64 bit. Not static: JNA is only for Windows
	private final HWND topmost = new HWND(Pointer.createConstant(-1L));
	private final HWND notTopmost = new HWND(Pointer.createConstant(-2L));

	private HWND net;
	private boolean wasDown;
	/** The button went down on a program with less rights than ours */
	private boolean foreignDrag;
	/** Window of ours under the net, null = net hidden */
	private HWND covered;
	final POINT cursor = new POINT();
	private int action = DnDConstants.ACTION_MOVE;
	private long releasedAt;
	/** Where the button was released, until its files come */
	private Target released;

	private static final class Target {
		final HWND window;
		final int x, y, action;

		Target(HWND window, POINT at, int action) {
			this.window = window;
			this.x = at.x;
			this.y = at.y;
			this.action = action;
		}
	}

	ElevatedFileDrop() {
	}

	/** To be called once at start: does nothing if the drag and drop of Java is enough */
	public static synchronized void install() {
		if (installed || !System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")) {
			return;
		}
		try {
			if (isElevated()) {
				start();
			}
		} catch (Throwable e) { // an extra must never stop the start
			logger.warn("Files dropped as administrator not available", e);
		}
	}

	/** Windows only: this process has the rights of an administrator */
	public static boolean isElevated() {
		return tokenValue(Kernel32.INSTANCE.GetCurrentProcessId(), TOKEN_ELEVATION) > 0;
	}

	/** Whatever the rights are: the tests come here */
	static synchronized void start() {
		installed = true;
		Thread thread = new Thread(() -> {
			try {
				new ElevatedFileDrop().run();
			} catch (Throwable e) {
				logger.warn("Files dropped as administrator not available any more", e);
			}
		}, "elevated-file-drop");
		thread.setDaemon(true);
		thread.start();
	}

	/** Everything native happens on this thread: the window belongs to it, and no Java code is called back by Windows */
	private void run() {
		open();
		try {
			if (user.SetTimer(net, new Pointer(1), TICK_MS, null) == null) {
				throw new IllegalStateException("Timer not started, error " + Native.getLastError());
			}
			logger.info("Files dropped by programs without administrator rights are accepted");
			MSG msg = new MSG();
			while (user.GetMessage(msg, null, 0, 0) > 0) {
				if (msg.message == WM_TIMER) {
					follow();
				} else if (msg.message == WM_DROPFILES) {
					receive(msg.wParam.toPointer());
				} else {
					user.DispatchMessage(msg);
				}
			}
		} finally {
			close();
		}
	}

	HWND open() {
		net = user.CreateWindowEx(EX_STYLE, "Static", "ScreepT file drop", WS_POPUP | SS_NOTIFY, 0, 0, 1, 1, null, null, null, null);
		if (net == null) {
			throw new IllegalStateException("Window not created, error " + Native.getLastError());
		}
		user.SetLayeredWindowAttributes(net, 0, (byte) 1, LWA_ALPHA); // not visible, but the mouse finds it
		if (!user.ChangeWindowMessageFilterEx(net, WM_DROPFILES, MSGFLT_ALLOW, null)
				|| !user.ChangeWindowMessageFilterEx(net, WM_COPYGLOBALDATA, MSGFLT_ALLOW, null)) {
			int error = Native.getLastError();
			close();
			throw new IllegalStateException("Messages not allowed, error " + error);
		}
		return net;
	}

	void close() {
		user.DestroyWindow(net);
	}

	private void follow() {
		boolean down = isDown(VK_LBUTTON) || isDown(VK_RBUTTON);
		if (!down) {
			if (wasDown) {
				release();
			}
			wasDown = false;
			if (covered != null && sinceRelease() > NET_AFTER_RELEASE_MS) {
				hide();
			}
			return;
		}
		if (!user.GetCursorPos(cursor)) {
			return; // locked screen
		}
		HWND under = user.WindowFromPoint(new POINT.ByValue(cursor.x, cursor.y));
		if (!wasDown) {
			wasDown = true;
			hide();
			int source = pid(under);
			foreignDrag = source != 0 && source != ownPid && isLower(source);
		}
		if (!foreignDrag) {
			return;
		}
		action = isDown(VK_CONTROL) ? isDown(VK_SHIFT) ? DnDConstants.ACTION_LINK : DnDConstants.ACTION_COPY : DnDConstants.ACTION_MOVE;
		if (net.equals(under)) {
			return;
		}
		HWND window = under == null ? null : user.GetAncestor(under, GA_ROOT);
		if (window != null && pid(window) == ownPid && isJavaWindow(window)) {
			cover(window);
		} else {
			hide();
		}
	}

	void release() {
		releasedAt = System.nanoTime();
		if (covered != null) { // null also when the files have already come
			released = new Target(covered, cursor, action);
		}
	}

	private long sinceRelease() {
		return (System.nanoTime() - releasedAt) / 1000000;
	}

	void cover(HWND window) {
		RECT r = new RECT();
		if (!user.GetWindowRect(window, r)) {
			return;
		}
		HWND after = null;
		if (!window.equals(covered)) { // else it was put just above it, and it was not enough: above everything
			after = user.GetWindow(window, GW_HWNDPREV);
			if (net.equals(after)) {
				after = user.GetWindow(net, GW_HWNDPREV);
			}
		}
		covered = window;
		released = null;
		if (!user.SetWindowPos(net, after == null ? topmost : after, r.left, r.top, r.right - r.left, r.bottom - r.top, SWP_SHOW)) {
			logger.debug("Window for the files not placed, error " + Native.getLastError());
		}
	}

	void hide() {
		if (covered != null) {
			covered = null;
			user.ShowWindow(net, SW_HIDE);
			user.SetWindowPos(net, notTopmost, 0, 0, 1, 1, SWP_NOACTIVATE);
		}
	}

	void receive(Pointer drop) {
		receive(drop, WAIT_FILES_MS);
	}

	void receive(Pointer drop, int waitFiles) {
		Target target = released != null && sinceRelease() < waitFiles ? released
				: released == null && covered != null ? new Target(covered, cursor, action) : null;
		List<File> files = new ArrayList<File>();
		try {
			if (target != null) { // otherwise no drag was here: a message made up by another program
				int count = shell.DragQueryFile(drop, -1, null, 0);
				for (int i = 0; i < count; i++) {
					char[] name = new char[shell.DragQueryFile(drop, i, null, 0) + 1];
					shell.DragQueryFile(drop, i, name, name.length);
					files.add(new File(Native.toString(name)));
				}
			}
		} finally {
			shell.DragFinish(drop);
		}
		released = null;
		hide();
		RECT r = new RECT();
		if (files.isEmpty() || !user.IsWindowEnabled(target.window) || !user.GetWindowRect(target.window, r)) {
			return;
		}
		int x = target.x - r.left;
		int y = target.y - r.top;
		SwingUtilities.invokeLater(() -> deliver(target.window, x, y, files, target.action));
	}

	private static void deliver(HWND hwnd, int x, int y, List<File> files, int action) {
		for (Window window : Window.getWindows()) {
			if (window.isShowing() && hwnd.getPointer().equals(Native.getWindowPointer(window))) {
				GraphicsConfiguration screen = window.getGraphicsConfiguration();
				AffineTransform scale = screen == null ? new AffineTransform() : screen.getDefaultTransform(); // pixels to Java units (Java 9+)
				Point at = new Point((int) (x / scale.getScaleX()), (int) (y / scale.getScaleY()));
				boolean taken = FileDropDispatcher.drop(window, at, files, action);
				logger.debug(files.size() + " files dropped, taken: " + taken);
				return;
			}
		}
	}

	private boolean isDown(int key) {
		return (user.GetAsyncKeyState(key) & 0x8000) != 0;
	}

	private int pid(HWND hwnd) {
		if (hwnd == null) {
			return 0;
		}
		IntByReference pid = new IntByReference();
		user.GetWindowThreadProcessId(hwnd, pid);
		return pid.getValue();
	}

	/** Not the native dialogs: there Java has no component to give the files to */
	private boolean isJavaWindow(HWND hwnd) {
		char[] name = new char[64];
		user.GetClassName(hwnd, name, name.length);
		return Native.toString(name).startsWith("SunAwt");
	}

	private boolean isLower(int pid) {
		int integrity = tokenValue(pid, TOKEN_INTEGRITY_LEVEL);
		return integrity >= 0 && integrity < ownIntegrity;
	}

	/** Elevation (0 or 1) or integrity level of a process, -1 = unknown */
	static int tokenValue(int pid, int type) {
		Security security = SecurityHolder.INSTANCE;
		HANDLE process = Kernel32.INSTANCE.OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, false, pid);
		if (process == null) {
			return -1;
		}
		HANDLEByReference token = new HANDLEByReference();
		try {
			if (!security.OpenProcessToken(process, TOKEN_QUERY, token)) {
				return -1;
			}
			Memory info = new Memory(256);
			int size = type == TOKEN_ELEVATION ? 4 : (int) info.size(); // a number wants its exact size, or it is an error
			if (!security.GetTokenInformation(token.getValue(), type, info, size, new IntByReference())) {
				return -1;
			}
			if (type == TOKEN_ELEVATION) {
				return info.getInt(0);
			}
			Pointer sid = info.getPointer(0);
			int last = (security.GetSidSubAuthorityCount(sid).getByte(0) & 0xFF) - 1;
			return security.GetSidSubAuthority(sid, last).getInt(0);
		} finally {
			if (token.getValue() != null) {
				Kernel32.INSTANCE.CloseHandle(token.getValue());
			}
			Kernel32.INSTANCE.CloseHandle(process);
		}
	}

	private static final class SecurityHolder {
		static final Security INSTANCE = Native.load("advapi32", Security.class, W32APIOptions.UNICODE_OPTIONS);
	}
}
