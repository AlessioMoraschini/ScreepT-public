package gui.commons.handlers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeFalse;
import static org.junit.Assume.assumeTrue;

import java.awt.GraphicsEnvironment;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.BaseTSD.SIZE_T;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.platform.win32.WinDef.RECT;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;

import various.common.light.gui.dnd.FileDrop;

/** The native side without a real drag: the mouse of who is using the computer is never moved */
public class ElevatedFileDropTest {

	interface Global extends StdCallLibrary {
		Pointer GlobalAlloc(int flags, SIZE_T size);

		Pointer GlobalLock(Pointer memory);

		boolean GlobalUnlock(Pointer memory);
	}

	private final List<File> received = new ArrayList<File>();
	private ElevatedFileDrop drop;
	private ElevatedFileDrop.User user;
	private HWND net;
	private JFrame frame;
	private HWND window;

	@Before
	public void open() throws Exception {
		assumeTrue(System.getProperty("os.name").startsWith("Windows"));
		assumeFalse(GraphicsEnvironment.isHeadless());
		SwingUtilities.invokeAndWait(() -> {
			frame = new JFrame("elevated drop");
			JPanel panel = new JPanel();
			new FileDrop(panel, files -> received.addAll(Arrays.asList(files)));
			frame.setContentPane(panel);
			frame.setBounds(60, 60, 300, 200);
			frame.setFocusableWindowState(false);
			frame.setAlwaysOnTop(true);
			frame.setVisible(true);
		});
		window = new HWND(Native.getWindowPointer(frame));
		user = Native.load("user32", ElevatedFileDrop.User.class, W32APIOptions.UNICODE_OPTIONS);
		drop = new ElevatedFileDrop();
		net = drop.open();
	}

	@After
	public void close() throws Exception {
		if (drop != null) {
			drop.close();
		}
		if (frame != null) {
			SwingUtilities.invokeAndWait(frame::dispose);
		}
	}

	/** The order of the windows and not WindowFromPoint: other tests have windows there too */
	private boolean covered() {
		RECT ours = new RECT();
		RECT its = new RECT();
		user.GetWindowRect(net, ours);
		user.GetWindowRect(window, its);
		if (!ours.toRectangle().equals(its.toRectangle())) {
			return false;
		}
		for (HWND h = user.GetWindow(window, 3); h != null; h = user.GetWindow(h, 3)) {
			if (h.equals(net)) {
				return true;
			}
		}
		return false;
	}

	private void cursorInside() {
		RECT r = new RECT();
		assertTrue(user.GetWindowRect(window, r));
		drop.cursor.x = (r.left + r.right) / 2;
		drop.cursor.y = (r.top + r.bottom) / 2;
	}

	/** Memory of a WM_DROPFILES message: DROPFILES header, then the names */
	private static Pointer message(String... names) {
		String all = String.join("\0", names) + "\0\0";
		Global global = Native.load("kernel32", Global.class, W32APIOptions.UNICODE_OPTIONS);
		Pointer memory = global.GlobalAlloc(0x42, new SIZE_T(20 + all.length() * 2));
		Pointer p = global.GlobalLock(memory);
		p.setInt(0, 20);
		p.setInt(16, 1); // unicode
		p.write(20, all.toCharArray(), 0, all.length());
		global.GlobalUnlock(memory);
		return memory;
	}

	@Test
	public void coversTheWindowEveryTimeAndGoesAway() {
		for (int i = 0; i < 4; i++) {
			assertFalse(covered());
			drop.cover(window);
			if (!covered()) { // a window of another test closed meanwhile: the next tick does it
				drop.cover(window);
			}
			assertTrue("time " + i, covered());
			drop.hide();
			assertFalse(covered());
		}
	}

	@Test
	public void goesAboveEverythingWhenItIsStillBelow() throws Exception {
		drop.cover(window);
		SwingUtilities.invokeAndWait(frame::toFront);
		drop.cover(window);
		assertTrue(covered());
	}

	@Test
	public void filesOfTheMessageReachTheComponent() throws Exception {
		String[] names = { "C:\\with space\\\u00e8 \u4e2d.txt", "C:\\b.txt" };
		cursorInside();
		drop.cover(window);
		drop.receive(message(names));
		SwingUtilities.invokeAndWait(() -> { });
		assertEquals(Arrays.asList(new File(names[0]), new File(names[1])), received);
		assertFalse(covered());
	}

	@Test
	public void lateFilesGoWhereTheButtonWasReleased() throws Exception {
		cursorInside();
		drop.cover(window);
		drop.release();
		drop.hide();
		drop.cursor.x = -5000; // the mouse went on
		drop.receive(message("C:\\late.txt"));
		SwingUtilities.invokeAndWait(() -> { });
		assertEquals(Arrays.asList(new File("C:\\late.txt")), received);
		drop.receive(message("C:\\again.txt")); // one drop, one message
		SwingUtilities.invokeAndWait(() -> { });
		assertEquals(1, received.size());
	}

	@Test
	public void filesTooLateAreIgnored() throws Exception {
		cursorInside();
		drop.cover(window);
		drop.release();
		drop.hide();
		Thread.sleep(20);
		drop.receive(message("C:\\late.txt"), 10);
		SwingUtilities.invokeAndWait(() -> { });
		assertTrue(received.isEmpty());
	}

	@Test
	public void messageWithoutADragIsIgnored() throws Exception {
		cursorInside();
		drop.receive(message("C:\\forged.txt"));
		SwingUtilities.invokeAndWait(() -> { });
		assertTrue(received.isEmpty());
	}

	@Test
	public void nothingStartsWithoutAdministratorRights() {
		assumeFalse(ElevatedFileDrop.isElevated());
		ElevatedFileDrop.install();
		for (Thread thread : Thread.getAllStackTraces().keySet()) {
			assertFalse(thread.getName().equals("elevated-file-drop"));
		}
	}

	@Test
	public void rightsOfAProcessAreRead() {
		int own = Kernel32.INSTANCE.GetCurrentProcessId();
		assertTrue(ElevatedFileDrop.tokenValue(own, 25) >= 0x1000);
		int elevation = ElevatedFileDrop.tokenValue(own, 20);
		assertTrue("0 = no, 1 = yes, never unknown: " + elevation, elevation == 0 || elevation == 1);
		assertEquals(ElevatedFileDrop.tokenValue(own, 25) >= 0x3000, ElevatedFileDrop.isElevated());
		assertEquals(-1, ElevatedFileDrop.tokenValue(-4, 25));
	}
}
