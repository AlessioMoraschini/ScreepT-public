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
package various.common.light.gui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dialog;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.Painter;
import javax.swing.RootPaneContainer;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UIManager.LookAndFeelInfo;
import javax.swing.UnsupportedLookAndFeelException;
import javax.swing.plaf.ColorUIResource;
import javax.swing.plaf.UIResource;

import various.common.light.utility.log.SafeLogger;

public class GUIStyleSettings{

	static SafeLogger logger = new SafeLogger(GUIStyleSettings.class);
	
	private static String level = "mini";
	
	public static final String NimbusLookAndFeel = "com.sun.java.swing.plaf.nimbus.NimbusLookAndFeel";
	public static final String WindowsLookAndFeel = "com.sun.java.swing.plaf.windows.WindowsLookAndFeel";
	public static final String WindowsClassicLookAndFeel = "com.sun.java.swing.plaf.windows.WindowsClassicLookAndFeel";
	public static final String PlafLookAndFeels = "javax.swing.plaf.metal.MetalLookAndFeel";
	public static final String jtatooLookAndFeel = "com.jtattoo.plaf.smart.SmartLookAndFeel";
	public static final String jtatooNoireLNF = "com.jtattoo.plaf.noire.NoireLookAndFeel";
	public static final String jtatooGraphiteLNF = "com.jtattoo.plaf.graphite.GraphiteLookAndFeel";
	public static final String jtatooMintLNF = "com.jtattoo.plaf.noire.MintLookAndFeel";
	public static final String jtatooLunaLNF = "com.jtattoo.plaf.luna.LunaLookAndFeel";
	
	private static final String SIZE_VARIANT = "JComponent.sizeVariant";
	/** True when the font of the component came from the look and feel, not from the application, before Nimbus resized it */
	private static final String LAF_FONT = "screept.nimbus.lafFont";
	public static final Color nimbusProgBarColor = new Color(84,165,50);

	public static int focusOpacity = 20;
	
	public static Font defaultButtonFont = Fonts.of("Segoe UI", Font.PLAIN, 17);

    public static synchronized boolean setStyle(String style, int nimbusSize) {
    	try {
//    		if(WindowsLookAndFeel.equals(style) || PlafLookAndFeels.equals(style) || WindowsClassicLookAndFeel.equals(style)) {
//    			// Custom only for theese look and feels
//    			UIManager.put("CheckBox.background", Color.GRAY);
//    		}
    		UIManager.put("Button.defaultButtonFollowsFocus", Boolean.TRUE);
    		UIManager.put("CheckBox.disabledText", Color.GRAY);
    		UIManager.put("RadioButton.disabledText", Color.GRAY);
    		UIManager.put("nimbusOrange", nimbusProgBarColor);
			UIManager.put( "MenuBar.foreground", Color.black );
			UIManager.put("ScrollBar.background", new Color(170,170,170));
			UIManager.put("ToolTip.font", Fonts.of("Segoe UI", Font.PLAIN, 18));
			UIManager.put( "nimbusLightBackground", new Color( 240, 240, 240) );
			UIManager.put( "nimbusSelectionBackground", new Color(57,105,138, 50));
			UIManager.put( "nimbusSelectionForeground", new Color(10, 10, 10));
			UIManager.setLookAndFeel(style);
			
			GUIStyleSettings.applySizeToAllWindowsNimbus(nimbusSize, true);
			
    		return true;
		} catch (ClassNotFoundException | InstantiationException | IllegalAccessException
				| UnsupportedLookAndFeelException e3) {
			return false;
		}finally {
		}
    }
    
    /**
	 * Apply to all windows general nimbus LAF size for all components in the parentFrame Container, according to the int value given as param:
	 * 0=mini; 1=small; 2= large.  Other values use small as default.
	 */
	public static void applyNimbusSize(JFrame targetFrame, int size) {
		try {
			String nameLaf = UIManager.getLookAndFeel().getName();
			if (!"Nimbus".equals(nameLaf)) {
				return;
			}
		} catch (Exception e) {
			logger.error("An error occurred!", e);
			return;
		}
		level = "mini";
		switch (size) {
			case 0: {
				level = "mini";
				break;
			}
			case 1: {
				level = "small";
				break;
			}
			case 2: {
				level = "large";
				break;
			}
			default: {
				level = "small";
				break;
			}
		}
		
		if (targetFrame == null) {
			for (Window currWin : Window.getWindows()) {
				// for every component in the given root one apply the new size
				for (Component curr : getAllComponents(currWin)) {
					try {
						if (curr instanceof JComponent && curr != null) {
							setNimbusSize((JComponent) curr, level);
						}
					} catch (Throwable e) {
						logger.error("An error occurred!", e);
					}
				}
			} 
		} else {
			for (Component curr : getAllComponents(targetFrame)) {
				try {
					if (curr instanceof JComponent && curr != null) {
						setNimbusSize((JComponent) curr, level);
					}
				} catch (Throwable e) {
					logger.error("An error occurred!", e);
				}
			}
			SwingUtilities.updateComponentTreeUI(targetFrame);
		}
	}
	
	public static Window[] getWindowsExceptJFileChooser() {
		ArrayList<Window> windows = new ArrayList<>();
		for (Window currWin : Window.getWindows()) {
			if(!(currWin instanceof JDialog)) {
				windows.add(currWin);
			}
		}
		
		Window[] arrayOut = new Window[windows.size()];
		return windows.toArray(arrayOut);
	}
	
	
	/**
	 * Apply to single target general nimbus LAF size for all components in the parentFrame Container, according to the int value given as param:
	 * 0=mini; 1=small; 2= large.  Other values use small as default.
	 */
	public static void applyNimbusSize(Component target, int size) {
		try {
			String nameLaf = UIManager.getLookAndFeel().getName();
			if (!"Nimbus".equals(nameLaf)) {
				return;
			}
		} catch (Throwable e) {
			logger.error("An error occurred!", e);
			return;
		}
		String level = "mini";
		switch (size) {
			case 0: {
				level = "mini";
				break;
			}
			case 1: {
				level = "small";
				break;
			}
			case 2: {
				level = "large";
				break;
			}
			default: {
				level = "large";
				break;
			}
		}
		
		if (target instanceof Dialog) {
			for (Component curr : getAllComponents((Dialog)target)) {
				try {
					if (curr instanceof JComponent && curr != null) {
						setNimbusSize((JComponent) curr, level);
					}
				} catch (Throwable e) {
					logger.error("An error occurred!", e);
				}
			} 
		}else {
			setNimbusSize((JComponent) target, level);
		}
		SwingUtilities.updateComponentTreeUI(target);
	}
	
    
    private static void setNimbusSize(JComponent component, String level) {
    	if (component.getClientProperty(LAF_FONT) == null) {
    		component.putClientProperty(LAF_FONT, !(component instanceof JTextArea) // the editor has its own font and does not accept none
    				&& (!component.isFontSet() || component.getFont() instanceof UIResource));
    	}
    	component.putClientProperty(SIZE_VARIANT, level);
    }

    /** What a look and feel leaves on the components as if the application had chosen it: the next one would keep it */
    static void forgetPreviousLook(Component component) {
    	if (component instanceof JComponent && !"Nimbus".equals(UIManager.getLookAndFeel().getName())) {
    		JComponent c = (JComponent) component;
    		// the sizes of Nimbus: the texts stayed tiny with every other look
    		if (c.getClientProperty(LAF_FONT) != null) {
    			if (Boolean.TRUE.equals(c.getClientProperty(LAF_FONT))) {
    				c.setFont(null);
    			}
    			c.putClientProperty(LAF_FONT, null);
    			c.putClientProperty(SIZE_VARIANT, null);
    		}
    	}
    	if (component instanceof JSpinner && ((JSpinner) component).getEditor() instanceof JSpinner.DefaultEditor) {
    		// FlatLaf colors the number of a spinner: light on light after a switch from the dark theme to Nimbus
    		JTextField number = ((JSpinner.DefaultEditor) ((JSpinner) component).getEditor()).getTextField();
    		number.setForeground(null);
    		number.setBackground(null);
    	}
    	if (component instanceof Container) {
    		for (Component child : ((Container) component).getComponents()) {
    			forgetPreviousLook(child);
    		}
    	}
    }

    public static synchronized void updateAllWindowsLaf() {
    	// update all windows
		for(Window window: Window.getWindows()) {
		    try {
		    	try {
		    		forgetPreviousLook(window);
		    	} catch (RuntimeException e) {
		    		logger.error("Something of the previous look is left", e); // the new one is applied anyway
		    	}
				SwingUtilities.updateComponentTreeUI(window);
				if (!window.isDisplayable() && window instanceof RootPaneContainer) {
					// a closed window: the new look registered its keys again, and Swing would keep it in memory for good
					((RootPaneContainer) window).getRootPane().removeNotify();
				}
			} catch (Exception e) {
				logger.error("", e);
			}
		}
		
    }
    
    public static void setFocusDefaultBtn() {
		UIManager.put("Button.defaultButtonFollowsFocus", Boolean.TRUE);
    }
    
    public static synchronized boolean setDarkNimbus(int nimbusSize) {
    	
    	UIManager.put("Button.defaultButtonFollowsFocus", Boolean.TRUE);
		UIManager.put("CheckBox.disabledText", Color.GRAY);
		UIManager.put("RadioButton.disabledText", Color.GRAY);
		UIManager.put("nimbusOrange", nimbusProgBarColor);
		UIManager.put("nimbusBase", new Color(18, 30, 49));
		UIManager.put("ScrollBar.background", new Color(70, 70, 70));
		UIManager.put("MenuBar.foreground", Color.white);
		UIManager.put("nimbusLightBackground", new Color(250, 250, 250));
		UIManager.put("Button.focus", new ColorUIResource(new Color(focusOpacity, 20,20,20)));
		UIManager.put("nimbusSelectionBackground", new Color(57,105,138, 50));
		UIManager.put("nimbusSelectionForeground", new Color(10, 10, 10));
		try {
			for (javax.swing.UIManager.LookAndFeelInfo info : javax.swing.UIManager.getInstalledLookAndFeels()) {
				if ("Nimbus".equals(info.getName())) {
					javax.swing.UIManager.setLookAndFeel(info.getClassName());
					return true;
				}
			}
			GUIStyleSettings.applySizeToAllWindowsNimbus(nimbusSize, false);
		} catch (ClassNotFoundException e) {
			logger.error("Exception happened!", e);
		} catch (InstantiationException e) {
			logger.error("Exception happened!", e);
		} catch (IllegalAccessException e) {
			logger.error("Exception happened!", e);
		} catch (javax.swing.UnsupportedLookAndFeelException e) {
			logger.error("Exception happened!", e);
		} catch (Exception e) {
			logger.error("Exception happened!", e);
		}

		updateAllWindowsLaf();

		return false;
    }
    
	public static synchronized boolean setLightNimbus(int nimbusSize) {
		
		UIManager.put("Button.defaultButtonFollowsFocus", Boolean.TRUE);
		UIManager.put("CheckBox.disabledText", Color.GRAY);
		UIManager.put("RadioButton.disabledText", Color.GRAY);
		UIManager.put("nimbusOrange", nimbusProgBarColor);
		UIManager.put("ScrollBar.background", new Color(140,140,140));
		UIManager.put("nimbusBase", new Color(51, 98, 140));
		UIManager.put("MenuBar.foreground", Color.black);
		UIManager.put("nimbusLightBackground", new Color(240, 240, 240));
		UIManager.put("MenuItem.textIconGap", 18);
		UIManager.put("nimbusSelectionBackground", new Color(57,105,138, 50));
		UIManager.put("nimbusSelectionForeground", new Color(10, 10, 10));
		UIManager.put("Button.focus", new ColorUIResource(new Color(focusOpacity, 20, 20, 20)));
		try {
			for (javax.swing.UIManager.LookAndFeelInfo info : javax.swing.UIManager.getInstalledLookAndFeels()) {
				if ("Nimbus".equals(info.getName())) {
					javax.swing.UIManager.setLookAndFeel(info.getClassName());
					return true;
				}
			}
			GUIStyleSettings.applySizeToAllWindowsNimbus(nimbusSize, true);
		} catch (ClassNotFoundException e) {
			logger.error("Exception happened!", e);
		} catch (InstantiationException e) {
			logger.error("Exception happened!", e);
		} catch (IllegalAccessException e) {
			logger.error("Exception happened!", e);
		} catch (javax.swing.UnsupportedLookAndFeelException e) {
			logger.error("Exception happened!", e);
		} catch (Exception e) {
			logger.error("Exception happened!", e);
		}

		updateAllWindowsLaf();
		
		return false;
	}
	
	public static LookAndFeelInfo[] getLookAndFeelList() {
		LookAndFeelInfo[] lookNFeelArray = UIManager.getInstalledLookAndFeels();
		LookAndFeelInfo[] jtatooInfo = getJTatooLAF();
		LookAndFeelInfo[] outList = new LookAndFeelInfo[lookNFeelArray.length + jtatooInfo.length]; // modify equals to custom's total
		int i = 0;
		for(LookAndFeelInfo current : lookNFeelArray) {
			outList[i] = current;
			i++;
		}
		
		for(LookAndFeelInfo currentJtatoo : jtatooInfo) {
			outList[i] = currentJtatoo;
			i++;
		}
		
		return outList;
	}
	
	public static LookAndFeelInfo[] getJTatooLAF() {
		LookAndFeelInfo[] lookNFeelJtatoos = {/**new LookAndFeelInfo("jtatooNoireLNF", jtatooNoireLNF),
											new LookAndFeelInfo("jtatooLookAndFeel", jtatooLookAndFeel),
											new LookAndFeelInfo("jtatooGraphiteLNF", jtatooGraphiteLNF),
											new LookAndFeelInfo("jtatooLunaLNF", jtatooLunaLNF),
											new LookAndFeelInfo("jtatooMintLNF", jtatooMintLNF)**/};
		
		return lookNFeelJtatoos;
	}
	
	/**
	 * PUBLIC METHOD THAT USES PRIVATE ONE
	 * 
	 * Apply general nimbus LAF size for all components in the parentFrame Container, according to the int value given as param:
	 * 0=mini; 1=small; 2= large.  Other values use small as default.
	 */
	public static void applySizeToAllWindowsNimbus(int size, boolean updateUI) {
		
//		SwingUtilities.invokeLater(new Runnable() {
//			public void run() {
//				applyNimbusSize(size);
//				if(updateUI) {
//					updateAllWindowsLaf();
//				}
//			}
//		});
		applyNimbusSize(size);
		if(updateUI) {
			updateAllWindowsLaf();
		}
	}
	
	
	/**
	 * Apply to all windows general nimbus LAF size for all components in the parentFrame Container, according to the int value given as param:
	 * 0=mini; 1=small; 2= large.  Other values use small as default.
	 */
	public static void applyNimbusSize(int size) {
		try {
			String nameLaf = UIManager.getLookAndFeel().getName();
			if (!"Nimbus".equals(nameLaf)) {
				return;
			}
		} catch (Exception e) {
			return;
		}
		level = "mini";
		switch (size) {
			case 0: {
				level = "mini";
				break;
			}
			case 1: {
				level = "small";
				break;
			}
			case 2: {
				level = "large";
				break;
			}
			default: {
				level = "small";
				break;
			}
		}
		
		for (Window currWin : Window.getWindows()) {
			// for every component in the given root one apply the new size
			for (Component curr : getAllComponents(currWin)) {
				try {
					if (curr instanceof JComponent && curr != null) {
						setNimbusSize((JComponent) curr, level);
					}
				} catch (Exception e) {
					logger.error("", e);
				}
			}
		}
	}
	
	/**
	 * Apply to single target general nimbus LAF size for all components in the parentFrame Container, according to the int value given as param:
	 * 0=mini; 1=small; 2= large.  Other values use small as default.
	 */
	public static void applyNimbusSize(int size, Component target) {
		try {
			String nameLaf = UIManager.getLookAndFeel().getName();
			if (!"Nimbus".equals(nameLaf)) {
				return;
			}
		} catch (Exception e) {
			return;
		}
		String level = "mini";
		switch (size) {
			case 0: {
				level = "mini";
				break;
			}
			case 1: {
				level = "small";
				break;
			}
			case 2: {
				level = "large";
				break;
			}
			default: {
				level = "large";
				break;
			}
		}
		setNimbusSize((JComponent) target, level);
		
	}

	/**
	 * Get all components that are sons of the given container
	 * @param c
	 * @return
	 */
	public static List<Component> getAllComponents(final Container c) {
		Component[] comps = c.getComponents();
		List<Component> compList = new ArrayList<Component>();
		for (Component comp : comps) {
			compList.add(comp);
			if (comp instanceof Container)
				compList.addAll(getAllComponents((Container) comp));
		}
		return compList;
	}

	/**
	 * Get all components that are sons of the given container
	 * @param c
	 * @return
	 */
	public static List<Component> getAllComponents(final Window window) {
		Component[] comps = window.getComponents();
		List<Component> compList = new ArrayList<Component>();
		for (Component comp : comps) {
			compList.add(comp);
			if (comp instanceof Component)
				compList.addAll(getAllComponents((Container) comp));
		}
		return compList;
	}
	
	public static class ComboPainter implements Painter<Component>{

		Color foreground;
		
		public ComboPainter(Color foreground) {
			this.foreground = foreground;
		}
		
        @Override
        public void paint(Graphics2D g, Component object, int width, int height){
            g.setColor(foreground);
            g.fillRect(0, 0, width, height);
        }
    }

	public static boolean isNimbus(String preferredStyle) {
		
		if(preferredStyle != null && !"".equals(preferredStyle)) {
			return preferredStyle.toLowerCase().contains("nimbus");
		}
		
		return false;
	}

	public static Painter<JComponent> getPainter(Color color){
	    return new Painter<JComponent>() 
	    {
	        @Override
	        public void paint(Graphics2D g, JComponent c, int w, int h) 
	        {
	            g.setColor(color);
	            g.fillRect(0, 0, w, h);
	        }
	    };
	}

}
