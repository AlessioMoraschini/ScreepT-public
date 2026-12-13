package gui.commons.imagestudio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.event.MouseEvent;
import java.io.File;

import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import gui.commons.dialogutils.SaveTarget;

/** The side panel of the studio (drag, fold, open again) and the names proposed when saving on an existing file */
public class SidebarSplitTest {

	@Rule
	public final TemporaryFolder tmp = new TemporaryFolder();

	private static JComponent named(Container root, String name) {
		for (Component child : root.getComponents()) {
			if (name.equals(child.getName())) {
				return (JComponent) child;
			}
			if (child instanceof Container) {
				JComponent found = named((Container) child, name);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}

	private static void drag(Component handle, int by) {
		handle.dispatchEvent(new MouseEvent(handle, MouseEvent.MOUSE_PRESSED, 0, 0, 3, 10, 1, false));
		handle.dispatchEvent(new MouseEvent(handle, MouseEvent.MOUSE_DRAGGED, 0, 0, 3 + by, 10, 1, false));
	}

	@Test
	public void thePanelDragsFoldsAndKeepsItsWidth() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			JPanel picture = new JPanel();
			picture.setPreferredSize(new Dimension(900, 500)); // wider than the window: it must not squeeze the panel
			picture.setMinimumSize(new Dimension(300, 0));
			SidebarSplit split = new SidebarSplit(picture, new JPanel(), 320);
			JFrame frame = new JFrame(); // displayable for the layout, never shown
			frame.add(split);
			frame.pack();
			frame.setSize(900, 600);
			frame.validate();
			Component right = picture.getParent().getComponent(2);
			assertEquals(320, right.getWidth());

			JComponent handle = named(split, "sidebarHandle");
			drag(handle, -100);
			assertEquals(420, right.getWidth());
			drag(handle, 1000);
			assertEquals(SidebarSplit.MIN_SIDE, right.getWidth());
			drag(handle, -2000);
			assertEquals(300, picture.getWidth());
			drag(handle, 100);
			int chosen = right.getWidth();

			((AbstractButton) named(split, "foldSidebar")).doClick();
			assertTrue(split.isFolded());
			assertTrue("strip " + right.getWidth(), right.getWidth() < 60);

			((AbstractButton) named(split, "unfoldSidebar")).doClick();
			assertEquals(chosen, right.getWidth());

			frame.setSize(1200, 600);
			frame.validate();
			assertEquals(chosen, right.getWidth());
			frame.dispose();
		});
	}

	@Test
	public void anExistingFileGetsTheNextFreeNumber() throws Exception {
		File target = new File(tmp.getRoot(), "photo_anim.gif");
		assertEquals(target, SaveTarget.unique(target));
		assertTrue(target.createNewFile());
		File first = SaveTarget.unique(target);
		assertEquals("photo_anim (1).gif", first.getName());
		assertTrue(first.createNewFile());
		assertEquals("photo_anim (2).gif", SaveTarget.unique(target).getName());
		// starting from a numbered one the number goes on
		assertEquals("photo_anim (2).gif", SaveTarget.unique(first).getName());
		File bare = tmp.newFile("notes");
		assertEquals("notes (1)", SaveTarget.unique(bare).getName());
	}
}
