package various;

import static org.junit.Assert.assertEquals;

import java.awt.Dimension;

import javax.swing.JPanel;

import org.junit.Test;

import gui.commons.panel.WrapRowLayout;

public class WrapRowLayoutTest {

	private final JPanel bar = new JPanel(new WrapRowLayout(0, 0));

	private JPanel item(String property, Object value) {
		JPanel item = new JPanel();
		item.setPreferredSize(new Dimension(40, 10));
		if (property != null) {
			item.putClientProperty(property, value);
		}
		bar.add(item);
		return item;
	}

	private void layout(int width) {
		bar.setSize(width, 100);
		bar.doLayout();
	}

	@Test
	public void groupsStayTogetherAndSeparatorsDoNotStartARow() {
		item(null, null);
		item(null, null);
		JPanel separator = item(WrapRowLayout.SEPARATOR, true);
		JPanel third = item(null, null);
		JPanel fourth = item(null, null);

		layout(500);
		assertEquals(0, fourth.getY());
		assertEquals(10, bar.getPreferredSize().height);

		layout(130);
		assertEquals(0, separator.getWidth());
		assertEquals(0, third.getX());
		assertEquals(10, third.getY());
		assertEquals(10, fourth.getY());
		assertEquals(20, bar.getPreferredSize().height);
	}

	@Test
	public void growTakesTheFreeWidthAndAWideGroupIsSplit() {
		JPanel grow = item(WrapRowLayout.GROW, 20);
		JPanel last = item(null, null);

		layout(200);
		assertEquals(160, grow.getWidth());
		assertEquals(160, last.getX());

		layout(30);
		assertEquals(10, last.getY());
		assertEquals(30, last.getWidth());
	}
}
