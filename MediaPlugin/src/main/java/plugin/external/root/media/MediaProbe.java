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

import java.awt.Dimension;

/** What ffprobe says about a file, from its "compact" output */
final class MediaProbe {

	private static final int MAX_WIDTH = 1920;
	private static final int MAX_HEIGHT = 1080;

	long duration = -1;
	/** Size to play at: square pixels, rotated as shown, never above full HD; null without video */
	Dimension video;
	double fps = 25;
	boolean audio;

	static MediaProbe parse(String output) {
		MediaProbe probe = new MediaProbe();
		for (String line : output.split("\r?\n")) {
			String[] fields = line.split("\\|");
			if ("format".equals(fields[0])) {
				double seconds = number(value(fields, "duration"), -1);
				probe.duration = seconds > 0 ? Math.round(seconds * 1000) : -1;
			} else if ("stream".equals(fields[0])) {
				String type = value(fields, "codec_type");
				if ("audio".equals(type)) {
					probe.audio = true;
				} else if ("video".equals(type) && probe.video == null && !"1".equals(value(fields, "disposition:attached_pic"))) {
					probe.readVideo(fields);
				}
			}
		}
		return probe;
	}

	private void readVideo(String[] fields) {
		double width = number(value(fields, "width"), 0);
		double height = number(value(fields, "height"), 0);
		if (width <= 0 || height <= 0) {
			return;
		}
		double aspect = ratio(value(fields, "sample_aspect_ratio"), ':', 1);
		width *= aspect > 0 ? aspect : 1;
		double rotation = 0;
		for (String field : fields) {
			int equals = field.indexOf('=');
			if (equals > 0 && (field.substring(0, equals).endsWith("rotate") || field.substring(0, equals).endsWith("rotation"))) {
				rotation = number(field.substring(equals + 1), 0);
			}
		}
		if (Math.abs(Math.round(rotation)) % 180 == 90) {
			double swap = width;
			width = height;
			height = swap;
		}
		double scale = Math.min(1, Math.min(MAX_WIDTH / width, MAX_HEIGHT / height));
		video = new Dimension(Math.max(2, (int) Math.round(width * scale)), Math.max(2, (int) Math.round(height * scale)));
		double rate = ratio(value(fields, "avg_frame_rate"), '/', 25);
		fps = rate > 0 && rate <= 120 ? rate : 25;
	}

	private static String value(String[] fields, String key) {
		for (String field : fields) {
			if (field.startsWith(key + "=")) {
				return field.substring(key.length() + 1);
			}
		}
		return null;
	}

	private static double number(String text, double fallback) {
		try {
			return text == null ? fallback : Double.parseDouble(text);
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	private static double ratio(String text, char separator, double fallback) {
		if (text == null) {
			return fallback;
		}
		int at = text.indexOf(separator);
		double below = at < 0 ? 1 : number(text.substring(at + 1), 0);
		double above = number(at < 0 ? text : text.substring(0, at), 0);
		return below > 0 && above > 0 ? above / below : fallback;
	}
}
