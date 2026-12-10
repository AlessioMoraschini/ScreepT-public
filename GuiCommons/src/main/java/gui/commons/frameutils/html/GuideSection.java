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
package gui.commons.frameutils.html;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;

/**
 * One section of a guide: the heading with a given id and what follows it. The section ends at the next {@code h1}, or at the
 * next heading of the same or a higher level that has an id of its own: headings without id are only titles inside a section.
 * An entry of a list ({@code li}) with an id is a section too: it ends at the next entry of the same list.
 */
public final class GuideSection {

	private GuideSection() {
	}

	/** A new page with the head of the given one and only the section in its body; null when no heading has that id */
	public static Document extract(Document page, String id) {
		Element start = id == null ? null : page.getElementById(id);
		int level = start == null ? 0 : level(start);
		boolean entry = start != null && "li".equals(start.tagName());
		if (level == 0 && !entry) {
			return null;
		}
		Document section = Document.createShell(page.baseUri());
		for (Node child : page.head().childNodes()) {
			section.head().appendChild(child.clone());
		}
		Element target = entry ? section.body().appendElement("ul") : section.body();
		target.appendChild(start.clone());
		for (Node node = start.nextSibling(); node != null; node = node.nextSibling()) {
			if (node instanceof Element && (entry ? "li".equals(((Element) node).tagName()) : endsSection((Element) node, level))) {
				break;
			}
			target.appendChild(node.clone());
		}
		return section;
	}

	private static boolean endsSection(Element element, int level) {
		int other = level(element);
		return other == 1 || other > 1 && other <= level && !element.id().isEmpty();
	}

	/** 1-6 for h1-h6, 0 for anything else */
	private static int level(Element element) {
		String tag = element.tagName();
		return tag.length() == 2 && tag.charAt(0) == 'h' && tag.charAt(1) >= '1' && tag.charAt(1) <= '6' ? tag.charAt(1) - '0' : 0;
	}
}
