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
package gui.commons.dialogutils;

import java.awt.Component;
import java.awt.Image;

import javax.swing.Icon;
import javax.swing.ImageIcon;

import resources.GeneralConfig;
import resources.IconsPathConfigurator;
import various.common.light.gui.dialogs.msg.JOptionHelper;

/**
 * {@link JOptionHelper} with the ScreepT icons and dialog font: big icons inside the dialogs, small ones on the
 * window. The dialogs themselves (monitor, Esc, focus) are the ones of the parent class.
 */
public class JOptionHelperExtended extends JOptionHelper {

	public static void init() {
		ICON_ERR_REF = new ImageIcon(IconsPathConfigurator.ICON_BIG_GEN_ERROR);
		ICON_WARN_REF = new ImageIcon(IconsPathConfigurator.ICON_BIG_GEN_WARNING);
		ICON_INFO_REF = new ImageIcon(IconsPathConfigurator.ICON_GEN_INFO);
		ICON_QUESTION_REF = new ImageIcon(IconsPathConfigurator.ICON_GEN_QUESTION);
		DEFAULT_FONT = GeneralConfig.DEFAULT_DIALOGS_FONT;
	}

	public JOptionHelperExtended(Component parentComponent) {
		super(parentComponent);
	}

	public JOptionHelperExtended(Component parentComponent, boolean enableAdvices) {
		super(parentComponent, enableAdvices);
	}

	@Override
	protected Icon messageIcon(int msgType) {
		switch (msgType) {
			case WARN: return new ImageIcon(IconsPathConfigurator.ICON_BIG_GEN_WARNING);
			case ERR: return new ImageIcon(IconsPathConfigurator.ICON_BIG_GEN_ERROR);
			case QUESTION: return new ImageIcon(IconsPathConfigurator.ICON_BIG_GEN_QUESTION);
			default: return new ImageIcon(IconsPathConfigurator.ICON_BIG_GEN_INFO);
		}
	}

	@Override
	protected Image windowIcon(int msgType) {
		switch (msgType) {
			case WARN: return new ImageIcon(IconsPathConfigurator.ICON_GEN_WARNING).getImage();
			case ERR: return new ImageIcon(IconsPathConfigurator.ICON_GEN_ERROR).getImage();
			case QUESTION: return new ImageIcon(IconsPathConfigurator.ICON_GEN_QUESTION).getImage();
			default: return new ImageIcon(IconsPathConfigurator.ICON_GEN_INFO).getImage();
		}
	}
}
