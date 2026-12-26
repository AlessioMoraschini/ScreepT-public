/**
 *
 * =========================================================================================
 *  Copyright (C) 2019-2026
 *
 *  AM-Design-Development - (Alessio Moraschini)
 * =========================================================================================
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file
 * except in compliance with the License. You may obtain a copy of the License at
 *
 *	 http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the
 * License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language governing permissions
 * and limitations under the License.
 */
package gui.commons.frameutils.html;

import java.awt.Container;
import java.awt.Dimension;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.swing.ImageIcon;
import javax.swing.JLabel;

import org.apache.log4j.Logger;
import org.w3c.dom.Element;
import org.xhtmlrenderer.extend.ReplacedElement;
import org.xhtmlrenderer.extend.UserAgentCallback;
import org.xhtmlrenderer.layout.LayoutContext;
import org.xhtmlrenderer.swing.SwingReplacedElement;
import org.xhtmlrenderer.swing.SwingReplacedElementFactory;

/**
 * Flying Saucer draws only the first frame of a GIF: the images of the guide marked <code>class="anim"</code> are shown by a
 * Swing label instead, whose icon animates by itself. Every other image is left to the renderer.
 */
final class AnimatedImageFactory extends SwingReplacedElementFactory {

	private static final Logger logger = Logger.getLogger(AnimatedImageFactory.class);

	private final Map<Element, ReplacedElement> animated = new HashMap<>();
	private final List<JLabel> labels = new ArrayList<>();

	@Override
	protected ReplacedElement replaceImage(UserAgentCallback uac, LayoutContext context, Element elem, int cssWidth, int cssHeight) {
		if (!"anim".equals(elem.getAttribute("class"))) {
			return super.replaceImage(uac, context, elem, cssWidth, cssHeight);
		}
		ReplacedElement known = animated.get(elem);
		if (known != null) {
			return known;
		}
		try {
			ImageIcon icon = new ImageIcon(new URL(context.getNamespaceHandler().getImageSourceURI(elem)));
			if (icon.getIconWidth() > 0) {
				JLabel label = new JLabel(icon);
				Dimension size = new Dimension(icon.getIconWidth(), icon.getIconHeight());
				label.setSize(size);
				label.setPreferredSize(size);
				if (!(context.getCanvas() instanceof Container)) {
					return super.replaceImage(uac, context, elem, cssWidth, cssHeight);
				}
				((Container) context.getCanvas()).add(label);
				SwingReplacedElement replaced = new SwingReplacedElement(label);
				replaced.setIntrinsicSize(size);
				animated.put(elem, replaced);
				labels.add(label);
				return replaced;
			}
		} catch (java.io.IOException | RuntimeException e) {
			logger.warn("Animated image not shown, using the still one", e);
		}
		return super.replaceImage(uac, context, elem, cssWidth, cssHeight);
	}

	@Override
	public void reset() {
		for (JLabel label : labels) {
			Container parent = label.getParent();
			if (parent != null) {
				parent.remove(label);
			}
		}
		labels.clear();
		animated.clear();
		super.reset();
	}

	@Override
	public void remove(Element e) {
		ReplacedElement replaced = animated.remove(e);
		if (replaced instanceof SwingReplacedElement) {
			Container parent = ((SwingReplacedElement) replaced).getJComponent().getParent();
			if (parent != null) {
				parent.remove(((SwingReplacedElement) replaced).getJComponent());
			}
		}
		super.remove(e);
	}
}
