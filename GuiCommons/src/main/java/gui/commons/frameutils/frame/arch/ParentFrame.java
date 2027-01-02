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
package gui.commons.frameutils.frame.arch;

import various.common.light.i18n.I18n;
import java.awt.Dimension;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.JFrame;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import gui.commons.dialogutils.ExtensionFileFilter;
import gui.commons.dialogutils.GenericFileChooserDialog;
import gui.commons.dialogutils.JOptionHelperExtended;
import initializer.configs.impl.INItializer;
import various.common.light.files.FileVarious;
import various.common.light.files.FileWorker;
import various.common.light.gui.GuiUtils;
import various.common.light.utility.log.SafeLogger;
import various.common.light.utility.primitive.DynaBoolean;
import various.common.light.utility.string.StringWorker;
import various.common.light.utility.string.StringWorker.EOL;

public class ParentFrame extends JFrame{
	private static final long serialVersionUID = 7079644907872152737L;

	public static final char DEFAULT_PSW_CHAR = '\u25CF';

	public static SafeLogger logger = new SafeLogger(ParentFrame.class);

	public AtomicBoolean isActive = new AtomicBoolean(true);

	public JOptionHelperExtended dialogHelper;
	public GenericFileChooserDialog fileChooser;

	public int defaultCloseOperation = JFrame.DISPOSE_ON_CLOSE;

	public DynaBoolean closeAction;

	public JFrame parentFrame;
	public JFrame thisFrame;
	public INItializer configuration;

	protected boolean alreadySaving;

	public ParentFrame() {
		this(null, null);
	}

	public ParentFrame(JFrame parentFrame, INItializer configuration) {
		this(parentFrame, configuration, true);
	}

	public ParentFrame(JFrame parentFrame, INItializer configuration, boolean addEscAutoClose) {

		setCloseAction(null);

		isActive.set(true);

		thisFrame = this;

		this.configuration = configuration == null ? new INItializer() : configuration;
		this.parentFrame = parentFrame;

		this.dialogHelper = new JOptionHelperExtended(this);
		this.fileChooser = new GenericFileChooserDialog(this.configuration);

		setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

		setCloseAction();

//		if(addEscAutoClose)
//			GuiUtils.addEscAdapter(this);
		
		this.addComponentListener(new ComponentAdapter() {
			@Override
			public void componentMoved(ComponentEvent e) {
				SwingUtilities.invokeLater(() -> {
					dialogHelper.setLastKnownLocation(thisFrame.getLocation());
				});
			}
		});
	}

	public DynaBoolean getCloseAction() {
		return closeAction;
	}

	public void setCloseAction(DynaBoolean closeAction) {
		this.closeAction = closeAction == null ? ()->{return true;} : closeAction;
	}

	/** The application is about to close: false = stay. For a window that asks only when it is closed by hand, this is the place to ask */
	protected boolean confirmExit() {
		return getCloseAction().isTrue();
	}

	/** Before the application closes: the close action of every open window, which can ask about unsaved work (plugins too); false = stay */
	public static boolean confirmOpenFrames() {
		for (java.awt.Window window : java.awt.Window.getWindows()) {
			try {
				if (window instanceof ParentFrame && window.isShowing() && !((ParentFrame) window).confirmExit()) {
					return false;
				}
			} catch (RuntimeException e) { // a window with a fault must not keep the application open
				logger.error("Close action failed: " + window.getClass().getName(), e);
			}
		}
		return true;
	}

	public void resizeToDefault(boolean minimum, boolean preferred, boolean maximum) {
		if(minimum) {
			setMinimumSize(getDefaultDimension());
		}
		if(preferred) {
			setPreferredSize(getDefaultDimension());
		}
		if(maximum) {
			setMaximumSize(getMaximumDimension());
		}
	}

	protected void setCloseAction() {
		addWindowListener(new java.awt.event.WindowAdapter() {
		    @Override
		    public void windowClosing(java.awt.event.WindowEvent windowEvent) {

	        	logger.debug("Closing Frame: " + getClass().getName());
	        	isActive.set(false);

	        	if(!closeAction.isTrue()) {
	        		setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
	        		return;
	        	} else {
	        		setDefaultCloseOperation(defaultCloseOperation);
	        	}

	        	dispose();
		    }
		});
	}

	public Dimension getDefaultDimension() {
		return GuiUtils.getScreenSizePerc(80, this);
	}

	public Dimension getMinimumDimension() {
		return getDefaultDimension();
	}

	public Dimension getMaximumDimension() {
		return getDefaultDimension();
	}


	public File saveCurrentFileAs(File current, JTextArea source, EOL lineSeparator, String extension) {

		File selectedFile = null;

		if (!alreadySaving) {

			alreadySaving = true;

			// update signal value
			boolean done = false;
			String exportNamePreset = (current != null && !current.getName().equals(""))?
					current.getName() : "NewFile" + extension;
			exportNamePreset = FileVarious.ensureValidExtension(exportNamePreset, extension);

			try {
				File currentParent = FileVarious.getParent(current);
				selectedFile = (current == null || !current.exists() || !current.isFile())
						? fileChooser.fileWrite(this, exportNamePreset, currentParent, new ExtensionFileFilter[] {new ExtensionFileFilter(new String[] {extension}, extension)})
						: current;

				if (selectedFile != null) {

					String outString = StringWorker.normalizeStringToEol(source.getText(), lineSeparator == null ? EOL.defaultEol : lineSeparator);

					if (selectedFile.exists()) {
						if (dialogHelper.yesOrNo(I18n.fmt("msg.file_exists_overwrite_q", selectedFile.getName())
								, I18n.t("common.overwrite"))) {
							done = FileWorker.writeStringToFile(outString, selectedFile, true);
						}
					} else {
						done = selectedFile.createNewFile();
						PrintWriter out = new PrintWriter(selectedFile.getAbsolutePath());
						out.write(outString);
						out.close();
					}
					if (done) {
						String msgOk = "File " + selectedFile.getName() + " succesfully saved!";
						dialogHelper.info(msgOk, "File Saved!");

						if (current == null) {
							current = selectedFile;
						}
						fileChooser.currentConf.getFileOpt().setLastDstFolderPath(FileVarious.getParentPath(current));
					} else {

					}
				}

			} catch (IOException e1) {
				dialogHelper.error(I18n.t("common.error_saving_the_selected_file"));
				logger.error("Exception happened!", e1);

			} finally {
				alreadySaving = false;
			}
		}

		return selectedFile;
	}
}
