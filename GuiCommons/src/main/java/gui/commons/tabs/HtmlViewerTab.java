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
package gui.commons.tabs;

import various.common.light.i18n.I18n;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Font;
import java.awt.Component;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.event.HyperlinkEvent;
import javax.swing.text.BadLocationException;
import javax.swing.text.html.HTMLDocument;
import javax.swing.text.html.HTMLEditorKit;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import gui.commons.frameutils.frame.arch.ToolStyle;
import various.common.light.gui.LinkOpener;
import net.miginfocom.swing.MigLayout;

/**
 * Simple HTML viewer for an editor tab, based on the HTML engine of Swing (HTML 3.2 and basic CSS: pages with modern
 * scripts or layouts look better in the browser, one click away). Links open in the default browser.
 */
public class HtmlViewerTab extends JPanel implements TabContent {
	private static final long serialVersionUID = 1L;

	/** The implementor that registers this viewer */
	public static class Implementor implements TabImplementor {
		public static final String ID = "html";

		@Override
		public String getId() {
			return ID;
		}

		@Override
		public String getDisplayName() {
			return "HTML viewer";
		}

		@Override
		public Set<String> getDefaultExtensions() {
			return Collections.unmodifiableSet(new LinkedHashSet<String>(Arrays.asList("html", "htm")));
		}

		@Override
		public boolean canOpen(File file) {
			return TabImplementors.isTextFile(file);
		}

		@Override
		public TabContent open(File file) {
			return new HtmlViewerTab(file);
		}
	}

	private final File file;
	private final JEditorPane pane = new JEditorPane();
	private final JLabel status = ToolStyle.mutedLabel(" ");
	/** Source of the page, shown instead of the rendered page on request */
	private final JTextArea source = new JTextArea();
	private final CardLayout cards = new CardLayout();
	private final JPanel cardPanel = new JPanel(cards);
	private JButton toggleSource;
	private boolean showingSource;

	public HtmlViewerTab(File file) {
		super(new BorderLayout(0, 6));
		this.file = file;
		pane.setEditable(false);
		pane.addHyperlinkListener(e -> {
			if (e.getEventType() == HyperlinkEvent.EventType.ACTIVATED && e.getURL() != null) {
				browse(e.getURL().toString());
			} else if (e.getEventType() == HyperlinkEvent.EventType.ENTERED && e.getURL() != null) {
				status.setText(e.getURL().toString());
			} else if (e.getEventType() == HyperlinkEvent.EventType.EXITED) {
				status.setText(" ");
			}
		});

		source.setEditable(false);
		source.setFont(new Font(Font.MONOSPACED, Font.PLAIN, source.getFont().getSize()));
		cardPanel.add(new JScrollPane(pane), "page");
		cardPanel.add(new JScrollPane(source), "source");

		JPanel bar = new JPanel(new MigLayout("insets 6 8 0 8, gapx 6", "[][][][grow,fill]", "[]"));
		bar.setOpaque(false);
		JButton reload = ToolStyle.button(I18n.t("common.reload"), null, "Read the file again");
		reload.addActionListener(e -> load());
		JButton browser = ToolStyle.button("Open in browser", null, "Show the page with the default browser");
		browser.addActionListener(e -> browse(file.toURI().toString()));
		toggleSource = ToolStyle.button("View source", null, "Switch between the rendered page and its HTML source");
		toggleSource.addActionListener(e -> showSource(!showingSource));
		bar.add(toggleSource);
		bar.add(reload);
		bar.add(browser);
		bar.add(status);
		add(bar, BorderLayout.NORTH);
		add(cardPanel, BorderLayout.CENTER);
		load();
	}

	private void showSource(boolean show) {
		showingSource = show;
		cards.show(cardPanel, show ? "source" : "page");
		toggleSource.setText(show ? "View page" : "View source");
		if (show) {
			source.setCaretPosition(0);
		}
	}

	private void load() {
		try {
			source.setText(new String(java.nio.file.Files.readAllBytes(file.toPath()), Jsoup.parse(file, null, "").charset()));
			source.setCaretPosition(0);
		} catch (IOException e) {
			source.setText("Cannot read " + file + ": " + e.getMessage());
		}
		try {
			HTMLEditorKit kit = new HTMLEditorKit();
			HTMLDocument page = (HTMLDocument) kit.createDefaultDocument();
			page.setBase(file.toURI().toURL());
			page.putProperty("IgnoreCharsetDirective", Boolean.TRUE); // already decoded
			kit.read(new StringReader(readable(file)), page, 0);
			pane.setEditorKit(kit);
			pane.setDocument(page);
			pane.setCaretPosition(0);
		} catch (IOException | BadLocationException | RuntimeException e) {
			pane.setContentType("text/plain");
			pane.setText("Cannot read " + file + ": " + e.getMessage());
		}
	}

	/**
	 * The page without what the HTML engine of Swing would do by itself: create Java objects ({@code <object>}), open other pages, and
	 * call other computers through {@code file:} addresses (Windows sends them the credentials of the user).
	 */
	static String readable(File file) throws IOException {
		Document page = Jsoup.parse(file, null, "");
		page.select("object, applet, embed, script, iframe, frame, base, meta[http-equiv]").remove();
		limitSpans(page);
		for (Element e : page.getAllElements()) {
			for (String name : new String[] { "src", "background", "lowsrc", "dynsrc" }) {
				if (e.hasAttr(name) && isOtherComputer(e.attr(name))) {
					e.removeAttr(name);
				}
			}
			if ("link".equals(e.normalName()) && isOtherComputer(e.attr("href"))) {
				e.remove();
			}
			if (e.hasAttr("style") && OTHER_IN_STYLE.matcher(e.attr("style")).find()) {
				e.removeAttr("style");
			}
		}
		for (Element style : page.select("style")) {
			if (OTHER_IN_STYLE.matcher(style.data()).find()) {
				style.remove();
			}
		}
		return page.outerHtml();
	}

	/** The table layout of Swing walks every covered cell: with the absurd spans that browsers ignore it blocks the window for minutes */
	private static void limitSpans(Document page) {
		for (Element cell : page.select("[rowspan], [colspan]")) {
			Element table = cell.closest("table");
			limit(cell, "rowspan", table == null ? 1 : table.select("tr").size());
			limit(cell, "colspan", 100);
		}
	}

	private static void limit(Element cell, String name, int max) {
		if (cell.hasAttr(name) && !cell.attr(name).trim().matches("\\d{1,9}")) {
			cell.removeAttr(name);
		} else if (cell.hasAttr(name) && Integer.parseInt(cell.attr(name).trim()) > max) {
			cell.attr(name, String.valueOf(max));
		}
	}

	private static final Pattern OTHER_IN_STYLE = Pattern.compile("(url\\s*\\(|@import)[\\s'\"]*(//|\\\\|file:|jar:|ftp:|netdoc:)", Pattern.CASE_INSENSITIVE);

	private static boolean isOtherComputer(String address) {
		String a = address.trim().replace('\\', '/').toLowerCase(Locale.ROOT);
		return a.startsWith("//") || a.matches("(?s)(file|jar|ftp|netdoc):.*") && !a.matches("(?s)file:(/|///)[^/].*");
	}

	private void browse(String uri) {
		try {
			if (!LinkOpener.open(uri)) {
				status.setText(I18n.fmt("editor.link_refused", uri));
			}
		} catch (Exception e) {
			status.setText("Cannot open the browser: " + e.getMessage());
		}
	}

	@Override
	public JComponent getComponent() {
		return this;
	}

	@Override
	public String getTitle() {
		return file.getName();
	}

	@Override
	public File getFile() {
		return file;
	}

	@Override
	public boolean isModified() {
		return false;
	}

	@Override
	public boolean save() {
		return true;
	}

	@Override
	public boolean confirmClose(Component parent) {
		return true;
	}

	@Override
	public void onSelected() {
		pane.requestFocusInWindow();
	}

	@Override
	public void dispose() {
		pane.setText("");
		source.setText("");
	}

	@Override
	public void setChangeListener(Runnable listener) {
		// nothing changes in this viewer
	}
}
