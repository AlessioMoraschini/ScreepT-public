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
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the
 * License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language governing permissions
 * and limitations under the License.
 */
package plugin.external.root.media;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import javax.swing.ImageIcon;
import javax.swing.SwingUtilities;

import multimedia.conversion.media.IPluginMediaEngine;
import multimedia.conversion.media.MediaEngine;
import multimedia.conversion.media.MediaEngines;
import multimedia.conversion.media.ui.MediaConverterFrame;
import multimedia.conversion.media.ui.MediaPlayerPanel;
import plugin.external.arch.IPluginTextEditor;
import plugin.external.arch.PluginAbstractParent;

/** Adds ffmpeg to the media player and converter of ScreepT */
public class MediaFfmpegPlugin extends PluginAbstractParent implements IPluginTextEditor, IPluginMediaEngine {

	@Override
	public MediaEngine createMediaEngine() {
		return new FfmpegEngine();
	}

	@Override
	public void initialize() {
		MediaEngines.register(createMediaEngine());
	}

	@Override
	public String getVersion() {
		return "1.0.0";
	}

	@Override
	public boolean isTestPlugin() {
		return false;
	}

	@Override
	public String getPluginZipName() {
		return "MEDIA_FFMPEG.zip";
	}

	@Override
	public String getPluginName() {
		return "Media formats Plugin (FFmpeg)";
	}

	@Override
	public String getDescription() {
		return "Adds MP4, MKV, WebM, AVI, MOV, MP3, FLAC and many more formats to the media player and converter of ScreepT, through FFmpeg (used if installed, else downloaded on request)";
	}

	@Override
	public List<String> getWarnings() {
		List<String> warnings = new ArrayList<String>();
		warnings.add("This plugin is only compatible from ScreepT version 0.9.111");
		warnings.add("FFmpeg is a separate program with its own license (GPL/LGPL, ffmpeg.org)");
		return warnings;
	}

	@Override
	public boolean launchMain(String[] args) {
		initialize();
		SwingUtilities.invokeLater(() -> MediaPlayerPanel.openWindow(null, null));
		return true;
	}

	@Override
	public boolean openFrame(List<File> files) {
		initialize();
		SwingUtilities.invokeLater(() -> {
			if (files != null && files.size() > 1) {
				MediaConverterFrame.open(null, null).addFiles(files);
			} else {
				MediaPlayerPanel.openWindow(null, files == null || files.isEmpty() ? null : files.get(0));
			}
		});
		return true;
	}

	@Override
	public ImageIcon getMenuIcon() {
		return null;
	}
}
