/**
 *
 * =========================================================================================
 *  Copyright (C) 2019-2020
 *
 *  AM-Design-Development - (Alessio Moraschini)
 * =========================================================================================
 *
 * Ultimate Calculator - Copyright (c) 2016 Minhas Kamal (original project)
 * Modifications Copyright (C) 2019-2026 AM-Design-Development - (Alessio Moraschini)
 *
 * Licensed under the MIT License: see the file license/LICENSE.txt of this module.
 */
/************************************************************************************************************
* Developer: Minhas Kamal(BSSE-0509, IIT, DU)																*
* Date: 03-Jun-2014																							*
*************************************************************************************************************/

package com.minhasKamal.ultimateCalculator.notifications.message;

import static com.minhasKamal.ultimateCalculator.utils.CalculatorText.tr;

import java.awt.Component;
import java.awt.KeyboardFocusManager;
import java.awt.Window;

import javax.swing.ImageIcon;
import javax.swing.JDialog;
import javax.swing.JOptionPane;

import com.minhasKamal.ultimateCalculator.CalculatorMainApp;


/**
 * Shows different types of messages. Colors, font and size come from the current theme.
 *
 * @author Minhas Kamal
 */
public class Message {
	public static final int NORMAL_MESSAGE = 0;
	public static final int CONFIRMATION_MESSAGE = 1;
	public static final int WARNING_MESSAGE = 210;
	public static final int ERROR_MESSAGE = 420;

	/**
	 * Shows message to the user to guide or give information of the operation status.
	 * @param message main part of message to be shown
	 * @param messageType type of message, like- plain message(0), confirmation message(1), warning message(210) and
	 * 	error message(420)
	 */
	public Message(String message, int messageType) {
		Window active = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
		Component owner = active != null ? active : CalculatorMainApp.parentCallerFrame;
		JDialog dialog = createPane(tr(message), messageType).createDialog(owner, tr("Calculator"));
		dialog.setVisible(true);
		dialog.dispose();
	}

	static JOptionPane createPane(String message, int messageType) {
		return new JOptionPane(message, JOptionPane.PLAIN_MESSAGE, JOptionPane.DEFAULT_OPTION,
				new ImageIcon(Message.class.getResource("/res/imgs/" + iconName(messageType))));
	}

	private static String iconName(int messageType) {
		switch (messageType) {
			case CONFIRMATION_MESSAGE: return "MessageConfirmation.png";
			case WARNING_MESSAGE: return "MessageWarning.png";
			case ERROR_MESSAGE: return "MessageError.png";
			default: return "MessageNormal.png";
		}
	}
}
