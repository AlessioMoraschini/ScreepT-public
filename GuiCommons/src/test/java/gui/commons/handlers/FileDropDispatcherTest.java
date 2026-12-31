package gui.commons.handlers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeFalse;

import java.awt.BorderLayout;
import java.awt.Dialog;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.datatransfer.DataFlavor;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDragEvent;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.dnd.DropTargetEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import javax.swing.border.Border;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import various.common.light.gui.dnd.FileDrop;

/** The ways ScreepT components listen to dropped files, all reached without the native drag and drop */
public class FileDropDispatcherTest {

	private static final List<File> FILES = Arrays.asList(new File("a.txt"), new File("b.txt"));

	private JFrame frame;
	private JPanel panel;
	private final List<File> received = new ArrayList<File>();

	@Before
	public void open() throws Exception {
		assumeFalse(GraphicsEnvironment.isHeadless());
		SwingUtilities.invokeAndWait(() -> {
			frame = new JFrame("drop");
			panel = new JPanel(new BorderLayout());
			frame.setContentPane(panel);
			frame.setSize(300, 200);
			frame.setFocusableWindowState(false);
			frame.setVisible(true);
		});
	}

	@After
	public void close() throws Exception {
		if (frame != null) {
			SwingUtilities.invokeAndWait(frame::dispose);
		}
	}

	private boolean drop() throws Exception {
		return drop(DnDConstants.ACTION_MOVE);
	}

	private boolean drop(int action) throws Exception {
		boolean[] taken = new boolean[1];
		SwingUtilities.invokeAndWait(() -> {
			frame.validate();
			taken[0] = FileDropDispatcher.drop(frame, new Point(150, 100), FILES, action);
		});
		return taken[0];
	}

	@Test
	public void fileDropGetsTheFilesAndItsBorderBack() throws Exception {
		Border border = panel.getBorder();
		new FileDrop(panel, files -> received.addAll(Arrays.asList(files)));
		assertTrue(drop());
		assertEquals(FILES, received);
		assertSame(border, panel.getBorder());
	}

	@Test
	public void transferHandlerGetsTheFilesWhereTheyFell() throws Exception {
		Point[] where = new Point[1];
		JTextArea text = new JTextArea();
		text.setTransferHandler(new TransferHandler() {
			private static final long serialVersionUID = 1L;

			@Override
			public boolean canImport(TransferSupport support) {
				return support.isDrop() && support.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
			}

			@Override
			@SuppressWarnings("unchecked")
			public boolean importData(TransferSupport support) {
				try {
					where[0] = support.getDropLocation().getDropPoint();
					return received.addAll((List<File>) support.getTransferable().getTransferData(DataFlavor.javaFileListFlavor));
				} catch (Exception e) {
					throw new IllegalStateException(e);
				}
			}
		});
		panel.add(text);
		assertTrue(drop());
		assertEquals(FILES, received);
		assertEquals(SwingUtilities.convertPoint(frame, 150, 100, text), where[0]);
	}

	@Test
	public void transferHandlerThatDoesNotWantFilesIsLeftAlone() throws Exception {
		JTextArea text = new JTextArea("same"); // its own handler takes only text
		text.setDragEnabled(true);
		panel.add(text);
		assertFalse(drop());
		assertEquals("same", text.getText());
	}

	@Test
	public void overriddenDropTargetSeesTheWholeDrag() throws Exception {
		List<String> events = new ArrayList<String>();
		panel.setDropTarget(new DropTarget(panel, DnDConstants.ACTION_COPY, null, true) {
			private static final long serialVersionUID = 1L;

			@Override
			public synchronized void dragEnter(DropTargetDragEvent e) {
				events.add("enter");
				e.acceptDrag(DnDConstants.ACTION_COPY);
			}

			@Override
			public synchronized void dragOver(DropTargetDragEvent e) {
				events.add("over");
			}

			@Override
			public synchronized void drop(DropTargetDropEvent e) {
				events.add("drop " + e.getDropAction());
				e.acceptDrop(DnDConstants.ACTION_COPY);
				e.dropComplete(true);
			}
		});
		assertTrue(drop(DnDConstants.ACTION_COPY));
		assertEquals(Arrays.asList("enter", "over", "drop " + DnDConstants.ACTION_COPY), events);
	}

	@Test
	public void refusedDragEndsWithoutDrop() throws Exception {
		List<String> events = new ArrayList<String>();
		new DropTarget(panel, new DropTargetAdapter() {
			@Override
			public void dragEnter(DropTargetDragEvent e) {
				e.rejectDrag();
			}

			@Override
			public void dragExit(DropTargetEvent e) {
				events.add("exit");
			}

			@Override
			public void drop(DropTargetDropEvent e) {
				events.add("drop");
			}
		});
		assertFalse(drop());
		assertEquals(Arrays.asList("exit"), events);
	}

	@Test
	public void childAndGlassPaneWithoutTargetDoNotHideTheOneBehind() throws Exception {
		new FileDrop(panel, false, files -> received.addAll(Arrays.asList(files)));
		SwingUtilities.invokeAndWait(() -> {
			panel.add(new JLabel("child"));
			frame.getGlassPane().setVisible(true);
		});
		assertTrue(drop());
		assertEquals(FILES, received);
	}

	@Test
	public void nothingUnderThePoint() throws Exception {
		assertFalse(drop());
		SwingUtilities.invokeAndWait(() -> {
			new DropTarget(panel, new DropTargetAdapter() {
				@Override
				public void drop(DropTargetDropEvent e) {
				}
			}).setActive(false);
			assertNull(FileDropDispatcher.targetAt(frame, 150, 100));
		});
	}

	@Test
	public void modalDialogBlocksOnlyTheWindowsBehindIt() throws Exception {
		new FileDrop(panel, files -> received.addAll(Arrays.asList(files)));
		JDialog[] dialogs = new JDialog[2];
		SwingUtilities.invokeAndWait(() -> {
			dialogs[0] = new JDialog(frame, "modal", Dialog.ModalityType.APPLICATION_MODAL);
			dialogs[1] = new JDialog(dialogs[0], "child", Dialog.ModalityType.MODELESS);
			dialogs[0].setSize(50, 50);
		});
		SwingUtilities.invokeLater(() -> dialogs[0].setVisible(true));
		try {
			for (int i = 0; i < 100 && !dialogs[0].isShowing(); i++) {
				Thread.sleep(20);
			}
			assertFalse(drop());
			assertTrue(received.isEmpty());
			assertFalse(FileDropDispatcher.isBlocked(dialogs[0]));
			assertFalse(FileDropDispatcher.isBlocked(dialogs[1]));
		} finally {
			SwingUtilities.invokeAndWait(dialogs[0]::dispose);
		}
		assertTrue(drop());
	}
}
