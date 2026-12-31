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
/****************************************************************************************************************
* Developer: Minhas Kamal(BSSE-0509, IIT, DU)																	*
* Date: 09-Jan-2014																								*
* Modification: 01-Jan-2015																						*
****************************************************************************************************************/

package com.minhasKamal.ultimateCalculator.calculators.primeNumberHunter;

import static com.minhasKamal.ultimateCalculator.utils.CalculatorText.tr;
import java.awt.Color;
import java.awt.Font;

import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JTextPane;
import javax.swing.UIManager;
import javax.swing.border.BevelBorder;
import javax.swing.border.SoftBevelBorder;

import com.minhasKamal.ultimateCalculator.CalculatorMainApp;


/**
 * A Prime Number Hunter Gui
 * 
 * @author Minhas Kamal
 */
@SuppressWarnings("serial")
public class PrimeNumberHunterGui extends JLabel{
	//**
	// Variable Declaration 																	#*******D*******#
	//**
	JLabel jLabelFT;
	private JLabel jLabelTo;
	JTextField[] jTFieldFT;
	JButton jButtonFind;

	JLabel jLabelOutput;
	JTextField jTFieldOutput;
	JScrollPane jSPaneOutput;
	JTextPane jTPaneOutput; 
	// End of Variable Declaration 																#_______D_______#

	/***##Constructor##***/
	public PrimeNumberHunterGui() {

		initialComponent();
	}

	
	/**
	 * Method for Initializing all the GUI variables and placing them all to specific space on 
	 * the frame. It also specifies criteria of the main frame.
	 */
	private void initialComponent() {
		//**
		// Initialization 																		#*******I*******#
		//**
    	jLabelFT=new JLabel();
    	jLabelTo=new JLabel();
    	jTFieldFT=new JTextField[2];
    	jButtonFind=new JButton();
    	
    	jLabelOutput=new JLabel();
    	jTFieldOutput=new JTextField();
    	jSPaneOutput=new JScrollPane();
    	jTPaneOutput=new JTextPane();
		// End of Initialization																#_______I_______#

		//**
		// Setting Bounds and Attributes of the Elements 										#*******S*******#
		//**
    	jLabelFT.setText(" " + tr("Find prime numbers from"));
    	jLabelFT.setFont(new Font("Arial", 0, 13));
    	jLabelFT.setBorder(new SoftBevelBorder(BevelBorder.LOWERED));
    	jLabelFT.setForeground(com.minhasKamal.ultimateCalculator.utils.CalculatorTheme.ink(new Color(24, 23, 25)));
    	jLabelFT.setBounds(9, 8, 488, 35);
    	jLabelTo.setText(tr("up to"));
    	jLabelTo.setFont(jLabelFT.getFont());
    	jLabelTo.setForeground(jLabelFT.getForeground());
    	int first=jLabelFT.getX()+jLabelFT.getPreferredSize().width+8, to=jLabelTo.getPreferredSize().width+16;
    	int width=(jLabelFT.getX()+jLabelFT.getWidth()-4-first-to)/2;	//the texts change with the language, the fields share what is left
    	jLabelTo.setBounds(first+width+8, 8, to, 35);
    	
    	for(int i=0; i<2; i++){
    		jTFieldFT[i]=new JTextField();
    		jTFieldFT[i].setBounds(first+i*(width+to), 11, width, 30);
    		jTFieldFT[i].setBackground(new Color(234, 233, 225));
    	}
    	jTFieldFT[0].setText("0");
    	
    	jButtonFind.setText("Find");
    	jButtonFind.setBounds(427, 52, 70, 30);
		jButtonFind.setBackground(new Color(214, 203, 195));
    	
    	jLabelOutput.setText(" Total Prime Numbers Found ");
    	jLabelOutput.setFont(new Font("Arial", 0, 13));
    	jLabelOutput.setBorder(new SoftBevelBorder(BevelBorder.LOWERED));
    	jLabelOutput.setForeground(com.minhasKamal.ultimateCalculator.utils.CalculatorTheme.ink(new Color(24, 23, 25)));
		jLabelOutput.setBounds(9, 50, 410, 35);
    	
    	jTFieldOutput.setEditable(false);
    	jTFieldOutput.setBounds(180, 53, 236, 30);
    	jTFieldOutput.setForeground(com.minhasKamal.ultimateCalculator.utils.CalculatorTheme.ink(new Color(24, 23, 25)));
    	jTFieldOutput.setBackground(new Color(234, 233, 225));
    	
    	jTPaneOutput.setEditable(false);
    	jTPaneOutput.setForeground(com.minhasKamal.ultimateCalculator.utils.CalculatorTheme.ink(new Color(24, 23, 25)));
    	jTPaneOutput.setFont(new Font("Lucida Console", 0, 13));
    	
    	jSPaneOutput.setViewportView(jTPaneOutput);
    	jSPaneOutput.setBounds(7, 90, 492, 350);
		// End of Setting Bounds and Attributes 												#_______S_______#

		//**
		// Adding Components 																	#*******A*******#
		//**
    	add(jLabelFT);
    	add(jLabelTo);
    	add(jTFieldFT[0]); add(jTFieldFT[1]);
    	add(jButtonFind);
    	add(jLabelOutput);
    	add(jTFieldOutput);
    	add(jSPaneOutput);
    	
		// End of Adding Components 															#_______A_______#

		//**Setting Criterion of the Frame**//
    	setBounds(0, 0, 515, 495);
    	setIcon(com.minhasKamal.ultimateCalculator.utils.CalculatorTheme.background(getClass().getResource("/res/imgs/" +	"PrimeNumberHunterBackground.png")));
	}

	/********* Main Method *********/
	public static void main(String args[]) {
		/*// Set the NIMBUS look and feel //*/
		try {
			UIManager.setLookAndFeel("javax.swing.plaf.nimbus.NimbusLookAndFeel");
		} catch (Exception ex) {
			// do nothing if operation is unsuccessful
		}

		/* Create and display the form */
		PrimeNumberHunterGui gui = new PrimeNumberHunterGui();
		
		JFrame jFrame = new JFrame();
		jFrame.setBounds(200, 115, 520, 495);
		jFrame.setVisible(true);
		jFrame.setLayout(null);
		jFrame.add(gui);
		jFrame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
		jFrame.setLocationRelativeTo(CalculatorMainApp.parentCallerFrame);
	}
}
