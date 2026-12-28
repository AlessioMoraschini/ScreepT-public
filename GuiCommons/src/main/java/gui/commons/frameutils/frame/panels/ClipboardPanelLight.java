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
package gui.commons.frameutils.frame.panels;

import java.awt.Dimension;
import java.awt.Font;
import java.awt.Rectangle;
import java.io.IOException;

import javax.swing.JTextArea;
import javax.swing.Scrollable;

import gui.commons.frameutils.frame.arch.ToolStyle;
import gui.commons.frameutils.frame.panels.arch.IParentPanel;
import gui.commons.frameutils.frame.panels.arch.ParentPanel;
import gui.commons.panel.clipboard.ClipboardView;
import initializer.configs.impl.om.TextEditorOption;
import net.miginfocom.swing.MigLayout;

/**
 * Clipboard of the Clipboard frame: the shared {@link ClipboardView} with a plain text area
 */
public class ClipboardPanelLight extends ParentPanel implements IParentPanel, Scrollable {
	private static final long serialVersionUID = 1L;

	public static ClipboardPanelLight singletonInstance;

	public JTextArea txtAreaClipboard;
	private ClipboardView view;
	private TextEditorOption options;

	public ClipboardPanelLight() {
		this(new TextEditorOption());
	}

	public ClipboardPanelLight(TextEditorOption options) {
		this.options = options != null ? options : new TextEditorOption();
		super.init();
		singletonInstance = this;
	}

	@Override
	protected void initGui() {
		txtAreaClipboard = new JTextArea();
		txtAreaClipboard.setLineWrap(true);
		txtAreaClipboard.setWrapStyleWord(true);
		view = new ClipboardView(txtAreaClipboard, new Runnable() {
			@Override
			public void run() {
				styleArea();
			}
		}, options, null);
		styleArea();
		setLayout(new MigLayout("fill, insets 0", "[grow,fill]", "[grow,fill]"));
		add(view, "grow");
	}

	private void styleArea() {
		txtAreaClipboard.setFont(ToolStyle.font(0f, Font.PLAIN)); // same font as the rest of the panel
	}

	@Override
	protected void addHandlers() {
	}

	@Override
	protected void addKeyListeners() {
	}

	/** Writes the unsaved text (window closing) */
	public void flush() {
		view.flush();
	}

	@Override
	public void sync() {
		view.restyle();
		view.refreshFromDisk();
	}

	@Override
	public void reload(String target) throws Exception {
		view.select(target);
	}

	@Override
	public void doAction(String target) throws IOException {
		view.save();
	}

	public static ClipboardPanelLight getSingletonLazy() {
		singletonInstance = (singletonInstance == null) ? new ClipboardPanelLight() : singletonInstance;
		return singletonInstance;
	}

	@Override
	public Dimension getPreferredScrollableViewportSize() {
		return getPreferredSize();
	}

	@Override
	public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
		return 16;
	}

	@Override
	public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
		return 64;
	}

	@Override
	public boolean getScrollableTracksViewportWidth() {
		return true;
	}

	@Override
	public boolean getScrollableTracksViewportHeight() {
		return true;
	}
}
