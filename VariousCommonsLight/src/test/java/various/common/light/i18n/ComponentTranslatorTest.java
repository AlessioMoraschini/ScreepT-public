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
package various.common.light.i18n;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import java.awt.Component;

import javax.swing.BorderFactory;
import javax.swing.CellRendererPane;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.TitledBorder;

import org.junit.After;
import org.junit.Test;

/** Plain English Swing texts translated into Italian and back, through the real packs (no window is opened) */
public class ComponentTranslatorTest {

	@After
	public void english() throws Exception {
		onEdt(() -> I18n.setLanguage("en"));
	}

	private static void onEdt(Runnable r) throws Exception {
		SwingUtilities.invokeAndWait(r);
	}

	@Test
	public void contentOfTheUserIsLeftAsItIs() throws Exception {
		JLabel key = new JLabel("Save");
		key.putClientProperty("i18n.content", Boolean.TRUE);
		onEdt(() -> {
			I18n.setLanguage("it");
			ComponentTranslator.translateTree(key);
		});
		assertEquals("Save", key.getText());
	}

	@Test
	public void theCellsOfTheUserAreLeftAsTheyAreAndTheHeaderIsTranslated() throws Exception {
		String[][] cells = {{"Yes", "Notes"}, {"Save", "Close"}};
		JTable content = I18n.userContent(new JTable(cells, new String[] {"Save", "Close"}));
		JTable ofTheApp = new JTable(cells, new String[] {"Save", "Close"});
		onEdt(() -> {
			I18n.setLanguage("it");
			for (JTable table : new JTable[] {content, ofTheApp}) {
				for (int row = 0; row < 2; row++) {
					// as when it is painted: the renderer enters the table after its text is set, and leaves it before the next one
					Component cell = table.prepareRenderer(table.getCellRenderer(row, 0), row, 0);
					CellRendererPane pane = new CellRendererPane();
					table.add(pane);
					pane.add(cell);
					ComponentTranslator.translate(cell);
					pane.removeAll();
				}
			}
			assertEquals("Yes", ((JLabel) content.prepareRenderer(content.getCellRenderer(0, 0), 0, 0)).getText());
			assertEquals("Close", ((JLabel) content.prepareRenderer(content.getCellRenderer(1, 1), 1, 1)).getText());
			assertEquals("Chiudi", ((JLabel) ofTheApp.prepareRenderer(ofTheApp.getCellRenderer(1, 1), 1, 1)).getText());
		});
	}

	@Test
	public void theTooltipOfAContentIsTranslatedUnlessItIsTheContent() throws Exception {
		JLabel file = I18n.userContent(new JLabel("Notes"));
		file.setToolTipText("Close");
		JLabel same = I18n.userContent(new JLabel("Notes"));
		same.setToolTipText("Notes");
		onEdt(() -> {
			I18n.setLanguage("it");
			ComponentTranslator.translateTree(file);
			ComponentTranslator.translateTree(same);
			file.setText("Save"); // another file in the same label
		});
		assertEquals("Save", file.getText());
		assertEquals("Chiudi", file.getToolTipText());
		assertEquals("Notes", same.getToolTipText());
	}

	@Test
	public void componentsAreTranslatedAndComeBackToEnglish() throws Exception {
		JPanel panel = new JPanel();
		JLabel label = new JLabel("Save");
		label.setToolTipText("Close");
		JButton button = new JButton("Cancel");
		JTextField field = new JTextField();
		field.putClientProperty("JTextField.placeholderText", "Save");
		JPanel bordered = new JPanel();
		bordered.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(), BorderFactory.createTitledBorder("Close")));
		JTabbedPane tabs = new JTabbedPane();
		tabs.addTab("Save", new JPanel());
		tabs.addTab("Custom", new JPanel());
		tabs.setTabComponentAt(1, new JLabel("Close"));
		JMenu menu = new JMenu("Close");
		menu.add(new JMenuItem("Cancel"));
		JPopupMenu popup = new JPopupMenu();
		popup.add(new JMenuItem("Save"));
		panel.setComponentPopupMenu(popup);
		panel.add(label);
		panel.add(button);
		panel.add(field);
		panel.add(bordered);
		panel.add(tabs);
		panel.add(menu);
		TitledBorder titled = ComponentTranslator.findTitled(bordered.getBorder());

		onEdt(() -> {
			I18n.setLanguage("it");
			ComponentTranslator.translateTree(panel);
		});
		assertEquals("Salva", label.getText());
		assertEquals("Chiudi", label.getToolTipText());
		assertEquals("Annulla", button.getText());
		assertEquals("Salva", field.getClientProperty("JTextField.placeholderText"));
		assertEquals("Chiudi", titled.getTitle());
		assertEquals("Salva", tabs.getTitleAt(0));
		assertEquals("Custom", tabs.getTitleAt(1));
		assertEquals("Chiudi", menu.getText());
		assertEquals("Annulla", ((JMenuItem) menu.getMenuComponent(0)).getText());
		assertEquals("Salva", ((JMenuItem) popup.getComponent(0)).getText());
		assertEquals("Annulla", UIManager.get("OptionPane.cancelButtonText"));

		// a text set by the code after the first translation is a new source, and is translated too
		onEdt(() -> label.setText("Close"));
		assertEquals("Chiudi", label.getText());
		onEdt(() -> label.setToolTipText(null));
		assertNull(label.getToolTipText());

		onEdt(() -> {
			I18n.setLanguage("en");
			ComponentTranslator.translateTree(panel);
		});
		assertEquals("Close", label.getText());
		assertEquals("Cancel", button.getText());
		assertEquals("Close", titled.getTitle());
		assertEquals("Save", tabs.getTitleAt(0));
		assertEquals("Save", field.getClientProperty("JTextField.placeholderText"));
		assertEquals("Cancel", UIManager.get("OptionPane.cancelButtonText"));
	}

	@Test
	public void textAskedByIdGoesBackToItsSourceWhenTheLanguageChanges() throws Exception {
		JLabel label = new JLabel();
		onEdt(() -> {
			I18n.setLanguage("it");
			label.setText(I18n.t("common.save"));
			ComponentTranslator.translateTree(label);
			I18n.setLanguage("de");
			ComponentTranslator.translateTree(label);
		});
		assertEquals(I18n.t("common.save"), label.getText());
	}

	@Test
	public void componentAddedLaterIsTranslatedByTheGlobalListener() throws Exception {
		JPanel panel = new JPanel();
		JLabel late = new JLabel("Cancel");
		onEdt(() -> {
			I18n.setLanguage("it");
			panel.add(late);
		});
		assertEquals("Annulla", late.getText());
	}

	@Test
	public void windowTitleIsTranslatedAndFollowsTheCode() throws Exception {
		org.junit.Assume.assumeFalse(java.awt.GraphicsEnvironment.isHeadless());
		javax.swing.JFrame frame = new javax.swing.JFrame("Save");
		javax.swing.JDialog dialog = new javax.swing.JDialog(frame, "Close");
		try {
			onEdt(() -> {
				I18n.setLanguage("it");
				ComponentTranslator.translate(frame);
				ComponentTranslator.translate(dialog);
			});
			assertEquals("Salva", frame.getTitle());
			assertEquals("Chiudi", dialog.getTitle());
			onEdt(() -> {
				frame.setTitle("Cancel");
				ComponentTranslator.translate(frame);
				I18n.setLanguage("en");
				ComponentTranslator.translate(frame);
			});
			assertEquals("Cancel", frame.getTitle());
		} finally {
			dialog.dispose();
			frame.dispose();
		}
	}

	@Test
	public void nonStringPlaceholderAndNullComponentAreIgnored() throws Exception {
		JTextField field = new JTextField();
		Object marker = new Object();
		field.putClientProperty("JTextField.placeholderText", marker);
		onEdt(() -> {
			I18n.setLanguage("it");
			ComponentTranslator.translate(null);
			ComponentTranslator.translate(field);
		});
		assertSame(marker, field.getClientProperty("JTextField.placeholderText"));
	}
}
