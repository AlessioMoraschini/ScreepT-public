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
package gui.commons.guistyle.laf;

import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

import com.formdev.flatlaf.FlatLightLaf;

import gui.commons.guistyle.LookAndFeelInfoCustom;

/**
 * Light twin of {@link ScreepTDarkLaf}: same shapes, accent and native window frames, colors in ScreepTLightLaf.properties.
 */
public class ScreepTLightLaf extends FlatLightLaf {

	private static final long serialVersionUID = 2714409358829037715L;

	public static final String NAME = "ScreepT Light";
	public static final String CLASS_NAME = ScreepTLightLaf.class.getName();

	@Override
	public String getName() {
		return NAME;
	}

	@Override
	public String getDescription() {
		return "ScreepT light theme, IntelliJ IDEA style";
	}

	public static boolean isScreepTLight(String lafClassName) {
		return CLASS_NAME.equals(lafClassName);
	}

	public static LookAndFeelInfoCustom getInfo() {
		return new LookAndFeelInfoCustom(NAME, CLASS_NAME);
	}

	/**
	 * Sets this LAF as current one. Caller is in charge of refreshing already opened windows.
	 */
	public static void apply() throws UnsupportedLookAndFeelException {
		ScreepTDarkLaf.prepareFlatLaf();
		UIManager.setLookAndFeel(new ScreepTLightLaf());
	}
}
