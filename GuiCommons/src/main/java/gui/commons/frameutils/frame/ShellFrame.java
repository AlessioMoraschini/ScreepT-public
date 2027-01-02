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
package gui.commons.frameutils.frame;

import java.awt.Color;
import java.awt.Dimension;
import java.io.File;

import javax.swing.JFrame;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import gui.commons.dialogutils.GenericFileChooserDialog;
import gui.commons.dialogutils.JOptionHelperExtended;
import gui.commons.frameutils.frame.arch.ParentFrame;
import gui.commons.frameutils.frame.panels.ShellReadPanel;
import gui.commons.frameutils.frame.panels.ShellReadWritePanel;
import gui.commons.frameutils.frame.panels.arch.ParentPanel;
import gui.commons.frameutils.utils.GuiUtilsExtended;
import net.miginfocom.swing.MigLayout;
import resources.GeneralConfig;
import resources.IconsPathConfigurator;
import various.common.light.utility.primitive.DynaBoolean;

public class ShellFrame extends ParentFrame {
	private static final long serialVersionUID = 7066597918430250412L;

	public static ShellFrame singletonInstance = null;

	JFrame thisFrame;
	public ParentPanel payloadPanel;
	public boolean writeMode = false;

	public ShellFrame(JFrame parentFrame) {
		this(parentFrame, false);
	}

	public ShellFrame(JFrame parentFrame, boolean writeMode) {
		this(parentFrame, writeMode, null);
	}

	public ShellFrame(JFrame parentFrame, boolean writeMode, File preloadFile) {
		this(null, parentFrame, writeMode, preloadFile);
	}

	public ShellFrame(JTextArea cmdAreaToEnrich, JFrame parentFrame, boolean writeMode, File preloadFile) {
		super(parentFrame, null);
		this.writeMode = writeMode;

		logger.info(this.getClass().getName() + " - Starting...");

		setTitle("Shell Frame - " + GeneralConfig.APPLICATION_NAME);

		super.resizeToDefault(true, true, false);

		GuiUtilsExtended.centerComponent(this);
		setVisible(true);
		setAlwaysOnTop(false);

		isActive.set(true);
		thisFrame = this;

		this.fileChooser = new GenericFileChooserDialog(null);

		// SW window icon
		GuiUtilsExtended.setFrameIcon(IconsPathConfigurator.ICON_CONSOLE, this);

		setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);

		getContentPane().setBackground(Color.DARK_GRAY);
		getContentPane().setLayout(new MigLayout("fill, insets 2", "[100%, grow]", "[100%, grow]"));

		if(writeMode) {
			ShellReadWritePanel panel = new ShellReadWritePanel(80000, this, cmdAreaToEnrich);
			if(preloadFile != null && preloadFile.isFile() && preloadFile.exists())
				panel.loadAction(preloadFile).run();

			payloadPanel = panel;

		} else {
			payloadPanel = new ShellReadPanel(20000);
		}
		getContentPane().add(payloadPanel, "cell 0 0 1 1, grow");

		addHandlers();
		logger.info(this.getClass().getName() + " - Started and ready!");

		if (payloadPanel instanceof ShellReadWritePanel) {
			SwingUtilities.invokeLater(() -> {
				((ShellReadWritePanel)payloadPanel).commandTextArea.requestFocusInWindow();
			});
		}
	}

	public File getLoadedFile() {
		if(payloadPanel instanceof ShellReadWritePanel) {
			return ((ShellReadWritePanel)payloadPanel).loadedFile;
		}

		return null;
	}

	private void addHandlers() {
		// DEFAULT CLOSE ACTIONS
		this.addWindowListener(new java.awt.event.WindowAdapter() {

			@Override
		    public void windowClosing(java.awt.event.WindowEvent windowEvent) {

				if(payloadPanel instanceof ShellReadWritePanel) {
					setVisible(true);
					if(((ShellReadWritePanel)payloadPanel).askSaveIfUnsaved() == null) {
						// CANC pressed
						setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
						return;
					}
					((ShellReadWritePanel)payloadPanel).shutdownTerminal();
					setVisible(false);
				}
				setDefaultCloseOperation(DISPOSE_ON_CLOSE);
				logger.debug("Closing "+getClass().getName());
				closeAction.isTrue();
				isActive.set(false);
				singletonInstance = null;
		    }
		});
	}

	/** Like closing it by hand, but the window stays: another one can still stop the exit */
	@Override
	protected boolean confirmExit() {
		if (payloadPanel instanceof ShellReadWritePanel) {
			ShellReadWritePanel panel = (ShellReadWritePanel) payloadPanel;
			Boolean save = panel.askSaveIfUnsaved();
			if (save == null || save && panel.fileUnsaved) {
				return false; // cancelled, here or in the choice of the file
			}
		}
		return super.confirmExit();
	}

	@Override
	public DynaBoolean getCloseAction() {
		return closeAction;
	}

	@Override
	public void setCloseAction(DynaBoolean closeAction) {
		this.closeAction = closeAction == null ? () -> {return true;} : closeAction;
	}

	@Override
	public Dimension getDefaultDimension() {
		return new Dimension(1100, 600);
	}

	@Override
	public Dimension getMinimumDimension() {
		return new Dimension(1000, 400);
	}

	public static ShellFrame getInstance(JFrame parentFrame) {
		if(singletonInstance == null)
			singletonInstance = new ShellFrame(parentFrame);

		return singletonInstance;
	}

	public static ShellFrame getInstance(JFrame parentFrame, boolean writeMode) {
		if(singletonInstance == null || singletonInstance.writeMode != writeMode)
			singletonInstance = new ShellFrame(parentFrame, writeMode);

		return  singletonInstance;
	}
	public static ShellFrame getInstance(JFrame parentFrame, boolean writeMode, File preloadFile) {
		if(singletonInstance == null || singletonInstance.writeMode != writeMode)
			singletonInstance = new ShellFrame(parentFrame, writeMode, preloadFile);

		return  singletonInstance;
	}
	public static ShellFrame getInstance(JTextArea cmdTxtAreaToEnrich, JFrame parentFrame, boolean writeMode, File preloadFile) {
		if(singletonInstance == null || singletonInstance.writeMode != writeMode)
			singletonInstance = new ShellFrame(cmdTxtAreaToEnrich, parentFrame, writeMode, preloadFile);

		return  singletonInstance;
	}
}
