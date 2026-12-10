/**
 *  Copyright (C) 2019-2026 AM-Design-Development - (Alessio Moraschini)
 *  Licensed under the Apache License, Version 2.0
 */
package gui.commons.frameutils.html;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.Test;

public class GuideSectionTest {

	private final Document page = Jsoup.parse("<div><h2 id='a'>A</h2><p>one</p><h2>inner</h2><h3 id='a1'>A1</h3><p>two</p>"
			+ "<h3 id='a2'>A2</h3><p>three</p><h2 id='b'>B</h2><p>four</p></div><h1>next</h1>");

	private String text(String id) {
		return GuideSection.extract(page, id).body().text();
	}

	@Test
	public void sectionEndsAtTheNextHeadingWithIdOfSameOrHigherLevel() {
		assertEquals("A one inner A1 two A2 three", text("a"));
		assertEquals("A1 two", text("a1"));
		assertEquals("A2 three", text("a2"));
		assertEquals("B four", text("b"));
	}

	@Test
	public void anEntryOfAListEndsAtTheNextEntry() {
		Document list = Jsoup.parse("<ul><li id='x'>X</li><p>about</p><ul><li>inside</li></ul><li>other</li></ul>");
		assertEquals("X about inside", GuideSection.extract(list, "x").body().text());
	}

	@Test
	public void unknownIdOrNotAHeadingGivesNull() {
		assertNull(GuideSection.extract(page, "zzz"));
		assertNull(GuideSection.extract(page, null));
		assertNull(GuideSection.extract(Jsoup.parse("<div id='d'>x</div>"), "d"));
	}
}
