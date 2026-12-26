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


import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

import javax.swing.JPanel;

import various.common.light.utility.manipulation.ImageWorker;

public class BackgroundFrame extends JPanel{
	private static final long serialVersionUID = -2332359202457198415L;
	
	private Image backgroundImage;
	private boolean scaleIMG;
	/** The image at the size of the panel, always obtained from the original: scaling the previous copy lost quality at each resize */
	private Image fitted;
	private Dimension fittedFor;
	
	public BackgroundFrame() {
		scaleIMG = true;
	}
	
	public BackgroundFrame(Image background) {
		
		backgroundImage = background;
		scaleIMG = true;
	}
	
	public BackgroundFrame(Image background, boolean scaleImage) {
		backgroundImage = background;
		scaleIMG = scaleImage;
	}
	
	@Override
	  protected void paintComponent(Graphics g) {
		
	    super.paintComponent(g);
	    if (backgroundImage != null) {
			if (!scaleIMG) {
				g.drawImage(backgroundImage, 0, 0, null);
			}else {
				int Y=0;
				int X=0;
				
				int W = this.getWidth();
				int H = this.getHeight();
				
				if(W <= 0 || H <= 0 || backgroundImage.getWidth(this) <= 0 || backgroundImage.getHeight(this) <= 0) {
					return;
				}
				if (fitted == null || !fittedFor.equals(getSize())) {
					fitted = fit(backgroundImage, ImageWorker.getDimensionSameRatio(backgroundImage, W, H));
					fittedFor = getSize();
				}
				X = (W - fitted.getWidth(null)) / 2;
				Y = (H - fitted.getHeight(null)) / 2;
				g.drawImage(fitted, X, Y, null);
			}
		}
	}

	/** Halved until it is close to the wanted size: as smooth as the averaging of getScaledInstance, many times faster */
	private static Image fit(Image source, Dimension size) {
		int width = source.getWidth(null), height = source.getHeight(null);
		int targetWidth = Math.max(1, size.width), targetHeight = Math.max(1, size.height);
		Image current = source;
		do {
			width = Math.max(targetWidth, width / 2);
			height = Math.max(targetHeight, height / 2);
			BufferedImage step = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
			Graphics2D g = step.createGraphics();
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.drawImage(current, 0, 0, width, height, null);
			g.dispose();
			current = step;
		} while (width > targetWidth || height > targetHeight);
		return current;
	}
	
}
