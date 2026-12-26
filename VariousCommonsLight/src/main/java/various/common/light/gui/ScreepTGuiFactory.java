package various.common.light.gui;

import various.common.light.i18n.I18n;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Insets;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.io.File;
import java.util.List;

import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.UIManager;
import javax.swing.BorderFactory;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;

import various.common.light.gui.dialogs.msg.JOptionHelper;
import various.common.light.gui.dnd.FileDrop;
import various.common.light.gui.dnd.FileDropListener;
import various.common.light.utility.log.SafeLogger;

public class ScreepTGuiFactory {

	public static SafeLogger logger = new SafeLogger(ScreepTGuiFactory.class);

	public static final Font DEFAULT_TEXT_AREA_FONT = new Font("Segoe UI", Font.PLAIN, 17);
	public static final Font DEFAULT_BTN_FONT = new Font("Segoe UI", Font.PLAIN, 18);

	public static JRadioButton getRadioButton(String text, String tooltip, boolean opaque) {
		JRadioButton checkBox = new JRadioButton();
		checkBox.setText(text);
		checkBox.setOpaque(opaque);
		checkBox.setCursor(GuiUtils.CURSOR_HAND);
		checkBox.setToolTipText(tooltip);
		checkBox.setFont(DEFAULT_TEXT_AREA_FONT.deriveFont(13f));

		return checkBox;
	}

	public static JCheckBox getCheckBox(String text, String tooltip, boolean opaque) {
		JCheckBox checkBox = new JCheckBox();
		checkBox.setText(text);
		checkBox.setOpaque(opaque);
		checkBox.setCursor(GuiUtils.CURSOR_HAND);
		checkBox.setToolTipText(tooltip);
		checkBox.setFont(DEFAULT_TEXT_AREA_FONT.deriveFont(13f));

		return checkBox;
	}

	public static JTextArea getFileTextArea(FileDropListener listener) {
		JTextArea txtFieldSelectedFiles = new JTextArea("\n Nothing selected (drop your files here to add them)") {
			private static final long serialVersionUID = 1L;

			// look and feel switch: restyle for the new light/dark theme
			@Override
			public void updateUI() {
				super.updateUI();
				Object empty = getClientProperty(FILES_EMPTY_PROPERTY);
				if (empty instanceof Boolean) {
					styleSelectedFilesArea(this, (Boolean) empty);
				}
			}
		};
		txtFieldSelectedFiles.setMargin(new Insets(8, 8, 8, 8));
		txtFieldSelectedFiles.setMinimumSize(new Dimension(320, 70));
		txtFieldSelectedFiles.setPreferredSize(new Dimension(320, 70));
		txtFieldSelectedFiles.setFont(ScreepTGuiFactory.DEFAULT_TEXT_AREA_FONT.deriveFont(14f));
		txtFieldSelectedFiles.setEditable(false);
		txtFieldSelectedFiles.setAutoscrolls(true);
		txtFieldSelectedFiles.setBorder(new LineBorder(Color.DARK_GRAY));
		new FileDrop(txtFieldSelectedFiles, listener);

		return txtFieldSelectedFiles;
	}

	public static void setSelectedFileLbl(List<File> selected, JTextArea txtFieldSelectedFiles) {
		if (selected == null || selected.isEmpty() || !selected.get(0).exists()) {
			txtFieldSelectedFiles.setText(I18n.t("ui.nothing_selected_drag_your_files_here"));
			styleSelectedFilesArea(txtFieldSelectedFiles, true);
		} else {
			String fileConcatNames = "";
			for(File iterator : selected) {
				String identifier = iterator.isDirectory() ? "<b>Directory: </b>" : "<b>File: </b>";
				fileConcatNames += identifier + iterator + "<br>";
			}

			styleSelectedFilesArea(txtFieldSelectedFiles, false);
			txtFieldSelectedFiles.setText(getStringSourcesSummary(selected));
			txtFieldSelectedFiles.setToolTipText(GuiUtils.encapsulateInHtml(fileConcatNames));
		}
	}

	// selected files box: a dashed drop area while nothing is selected, green = selection; muted variants on dark themes
	private static final Color FILES_EMPTY_LIGHT = new Color(250, 250, 250);
	private static final Color FILES_SELECTED_LIGHT = new Color(208, 252, 146);
	private static final Color FILES_EMPTY_DARK = new Color(30, 31, 34);
	private static final Color FILES_SELECTED_DARK = new Color(47, 71, 36);
	private static final Color FILES_BORDER = new Color(110, 116, 126);
	private static final Color FILES_TEXT_DARK = new Color(223, 225, 229);

	private static final String FILES_EMPTY_PROPERTY = "screept.selectedFiles.empty";

	private static void styleSelectedFilesArea(JTextArea area, boolean empty) {
		area.putClientProperty(FILES_EMPTY_PROPERTY, empty);
		boolean dark = isDarkTheme();
		area.setBorder(BorderFactory.createCompoundBorder(
				empty ? BorderFactory.createDashedBorder(FILES_BORDER, 1.2f, 5, 4, true) : BorderFactory.createLineBorder(FILES_BORDER, 1, true),
				BorderFactory.createEmptyBorder(8, 10, 8, 10)));
		if (dark) {
			area.setBackground(empty ? FILES_EMPTY_DARK : FILES_SELECTED_DARK);
			area.setForeground(FILES_TEXT_DARK);
		} else {
			area.setBackground(empty ? FILES_EMPTY_LIGHT : FILES_SELECTED_LIGHT);
			area.setForeground(Color.BLACK);
		}
	}

	/** Current LAF has a dark panel background */
	private static boolean isDarkTheme() {
		Color panel = UIManager.getColor("Panel.background");
		return panel != null && (0.299 * panel.getRed() + 0.587 * panel.getGreen() + 0.114 * panel.getBlue()) < 128;
	}

	protected static String getStringSourcesSummary(List<File> selected) {
		String outcome = I18n.t("ui.nothing_selected_drag_your_files_here");
		int directories = 0;
		int files = 0;
		if(selected != null) {
			for(File f : selected) {
				if(f != null && f.isDirectory())
					directories ++;
				else if(f != null)
					files++;
			}
		}

		outcome = " Files selected: " + files + "\n";
		outcome += " Directories selected: " + directories + "\n";
		outcome += " (Hover this textArea to see details)";

		return outcome;
	}

	public static String nCellsLayoutStr(String layoutStr, int nTimes) {
		StringBuilder builder = new StringBuilder();
		for(int i = 0; i < nTimes; i++) {
			builder.append(layoutStr);
		}

		return builder.toString();
	}

	public static JScrollPane getScrollPane(boolean verticalScroll, boolean horizontalScroll) {
		JScrollPane scrollPane = new JScrollPane();
		scrollPane.setBorder(new EmptyBorder(0, 0, 0, 0));
		scrollPane.setBackground(Color.black);
		scrollPane.setBackground(Color.DARK_GRAY);
		scrollPane.setForeground(Color.LIGHT_GRAY);

		if (verticalScroll)
			scrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
		else
			scrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_NEVER);

		if (horizontalScroll)
			scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
		else
			scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);

		return scrollPane;
	}

	// ######### COMMON JComponent factory methods ########### //
	public static JButton getButton(String text, Color background, Color foreground, String iconPath, boolean makeTransparent) {
		JButton button = new JButton(text);
		button.setCursor(GuiUtils.CURSOR_HAND);
		button.setFont(DEFAULT_BTN_FONT);
		button.setIcon(new ImageIcon(iconPath));

		if (background != null)
			button.setBackground(background);

		if (foreground != null)
			button.setForeground(foreground);

		if (makeTransparent)
			GuiUtils.makeTransparentJButton(button);

		return button;
	}

	public static JLabel getLabel(String text, Color background, Color foreground, String iconPath, boolean opaque) {
		JLabel label = new JLabel(text);

		label.setFont(DEFAULT_TEXT_AREA_FONT.deriveFont(14f));

		if (iconPath != null)
			label.setIcon(new ImageIcon(iconPath));

		if (background != null)
			label.setBackground(background);

		if (foreground != null)
			label.setForeground(foreground);

		label.setOpaque(opaque);

		return label;
	}

	public static JTextArea getTextArea(JTextArea toEnrich, Color background, Color foreground, Color caretColor, Font font) {
		JTextArea textArea = toEnrich != null ? toEnrich : new JTextArea();
		textArea.setMargin(new Insets(4, 4, 4, 4));

		if (font != null)
			textArea.setFont(font);

		if (foreground != null)
			textArea.setForeground(foreground);

		if (background != null)
			textArea.setBackground(background);

		if (caretColor != null)
			textArea.setCaretColor(caretColor);

		return textArea;
	}

	public static JTextArea getTextArea(Color background, Color foreground, Color caretColor, Font font) {
		return getTextArea(null, background, foreground, caretColor, font);
	}

	public static JTextField getTextField(Color background, Color foreground, Color caretColor, Font font, boolean addAutoSelectMouseListener) {

		JTextField textField = new JTextField();
		textField.setMargin(new Insets(4, 4, 4, 4));

		if (font != null)
			textField.setFont(font);

		if (foreground != null)
			textField.setForeground(foreground);

		if (background != null)
			textField.setBackground(background);

		if (caretColor != null)
			textField.setCaretColor(caretColor);

		if (addAutoSelectMouseListener) {
			textField.addMouseListener(new MouseListener() {
				@Override
				public void mouseReleased(MouseEvent e) {
					if (textField.getSelectedText() == null || "".equals(textField.getSelectedText())) {
						textField.selectAll();
					}
				}

				@Override
				public void mousePressed(MouseEvent e) {
				}

				@Override
				public void mouseExited(MouseEvent e) {
				}

				@Override
				public void mouseEntered(MouseEvent e) {
				}

				@Override
				public void mouseClicked(MouseEvent e) {
				}
			});
		}

		return textField;
	}

	public static JButton getPinToTopButton(JFrame targetFrame, String iconFilePath) {
		JButton pinToTopButton = getButton("", null, null, iconFilePath, true);
		pinToTopButton.setToolTipText(I18n.t("common.enable_always_on_top_over_other"));

		pinToTopButton.addActionListener((e) -> {
			if (!targetFrame.isAlwaysOnTop()) {

				if (!targetFrame.isAlwaysOnTopSupported()) {
					logger.warn("User tried to set Always on top, but it seems it's not supported in this device!");
					new JOptionHelper(targetFrame).warn(I18n.t("msg.always_on_top_unsupported"), I18n.t("msg.always_on_top_unsupported_title"));
				}

				targetFrame.setAlwaysOnTop(true);
				pinToTopButton.setIcon(new ImageIcon(iconFilePath));
				pinToTopButton.setToolTipText(I18n.t("common.disable_always_on_top_over_other"));

			} else {
				targetFrame.setAlwaysOnTop(false);
				pinToTopButton.setIcon(new ImageIcon(iconFilePath));
				pinToTopButton.setToolTipText(I18n.t("common.enable_always_on_top_over_other"));
			}
		});

		return pinToTopButton;
	}

}
