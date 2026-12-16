package gui.commons.office;

import static org.junit.Assert.assertTrue;

import java.util.Collections;

import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

import org.junit.Test;

public class OfficeWrapTest {

	@Test
	public void aLongLineWrapsOrScrolls() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			String text = String.join(" ", Collections.nCopies(400, "parola"));
			OfficePanel.Desk desk = new OfficePanel.Desk("<html><body><p>" + text + "</p></body></html>");
			JScrollPane scroll = new JScrollPane(desk);
			scroll.getViewport().setSize(600, 400);
			desk.setWrap(true);
			assertTrue("wrapped: fits the window", desk.getPreferredSize().width <= 600);
			desk.setWrap(false);
			assertTrue("not wrapped: wider than the window", desk.getPreferredSize().width > 2000);
		});
	}
}
