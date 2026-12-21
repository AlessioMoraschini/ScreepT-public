package gui.commons.frameutils.html;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.rules.Timeout;

/** The images marked class="anim" are shown by a label that animates; the others stay with the renderer */
public class AnimatedImageViewerTest {

	@Rule
	public final TemporaryFolder temp = new TemporaryFolder();
	@Rule
	public final Timeout timeout = Timeout.seconds(30);

	private static void labels(Container root, List<JLabel> found) {
		for (Component child : root.getComponents()) {
			if (child instanceof JLabel && ((JLabel) child).getIcon() instanceof ImageIcon) {
				found.add((JLabel) child);
			}
			if (child instanceof Container) {
				labels((Container) child, found);
			}
		}
	}

	@Test
	public void onlyTheMarkedImageBecomesALabel() throws Exception {
		BufferedImage image = new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB);
		ImageIO.write(image, "gif", new File(temp.getRoot(), "a.gif"));
		ImageIO.write(image, "gif", new File(temp.getRoot(), "b.gif"));
		File page = temp.newFile("page.html");
		Files.write(page.toPath(), ("<html><body><h2 id=\"s\">Title</h2><p>text</p><p><img class=\"anim\" src=\"a.gif\" width=\"40\" height=\"20\"></p>"
				+ "<p><img src=\"b.gif\" width=\"40\" height=\"20\"></p></body></html>").getBytes(StandardCharsets.UTF_8));
		final HtmlViewerPanel[] viewer = new HtmlViewerPanel[1];
		final javax.swing.JFrame[] frame = new javax.swing.JFrame[1];
		SwingUtilities.invokeAndWait(() -> {
			viewer[0] = new HtmlViewerPanel(true);
			frame[0] = new javax.swing.JFrame();
			frame[0].setUndecorated(true);
			frame[0].add(viewer[0]);
			frame[0].setBounds(-3000, 0, 700, 500);
			frame[0].setVisible(true);
			viewer[0].load(page.toURI().toString());
		});
		List<JLabel> found = new ArrayList<>();
		for (int attempt = 0; attempt < 100 && found.isEmpty(); attempt++) {
			Thread.sleep(100);
			SwingUtilities.invokeAndWait(() -> {
				BufferedImage canvas = new BufferedImage(700, 500, BufferedImage.TYPE_INT_RGB);
				viewer[0].paint(canvas.getGraphics());
			});
			SwingUtilities.invokeAndWait(() -> labels(viewer[0], found));
		}
		SwingUtilities.invokeAndWait(() -> frame[0].dispose());
		assertNotNull(viewer[0]);
		assertEquals(1, found.size());
		assertEquals(40, found.get(0).getIcon().getIconWidth());
	}
}
