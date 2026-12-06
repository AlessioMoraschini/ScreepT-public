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
package hw.commons.main;

import java.awt.Color;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import gui.commons.frameutils.frame.arch.ToolStyle;
import various.common.light.i18n.I18n;

/**
 * Text logic of the hardware window, without Swing: parsing of the system tools output (PowerShell, lspci, system_profiler,
 * nvidia-smi) and formatting of the values shown.
 */
final class HwText {

	private static final List<String> PSEUDO_FILE_SYSTEMS = Arrays.asList("tmpfs", "devtmpfs", "squashfs", "overlay", "proc", "sysfs",
			"cgroup", "cgroup2", "efivarfs", "devfs", "autofs", "ramfs", "fuse.gvfsd-fuse", "fusectl", "debugfs", "tracefs");

	private HwText() {
	}

	static String notAvailable() {
		return I18n.t("hw.not_available");
	}

	/** Text of a label id without the trailing colon and spaces some older ids carry */
	static String plain(String text) {
		return text == null ? "" : text.trim().replaceAll("[:\\s]+$", "");
	}

	/** Trimmed text, "n/a" when null or blank */
	static String safe(String text) {
		return text == null || text.trim().isEmpty() ? notAvailable() : text.trim();
	}

	/** Pseudo and system volumes (tmpfs, snaps, containers, APFS helper volumes...) are not worth a row */
	static boolean hiddenVolume(String type, String mount) {
		String t = type == null ? "" : type.toLowerCase(Locale.ROOT);
		String m = mount == null ? "" : mount;
		if (PSEUDO_FILE_SYSTEMS.contains(t)) {
			return true;
		}
		if (m.startsWith("/snap/") || m.startsWith("/var/lib/docker") || m.startsWith("/private/var/vm")) {
			return true;
		}
		if (m.startsWith("/run/") && !m.startsWith("/run/media/")) {
			return true;
		}
		return m.startsWith("/System/Volumes/") && !m.equals("/System/Volumes/Data");
	}

	/** "a   -   b", or just the one that is not empty */
	static String join(String first, String second) {
		if (first.isEmpty() || second.isEmpty()) {
			return first + second;
		}
		return first + "   -   " + second;
	}

	/** 0 for null or non numeric text */
	static long parseLong(String text) {
		try {
			return Long.parseLong(text.trim());
		} catch (RuntimeException e) {
			return 0;
		}
	}

	static boolean isNumber(String text) {
		return text != null && text.trim().matches("[0-9]+(\\.[0-9]+)?");
	}

	private static String detail(String driver, long bytes) {
		return join(driver.isEmpty() ? "" : I18n.t("hw.gpu_driver") + " " + driver, bytes > 0 ? I18n.t("hw.gpu_memory") + " " + ToolStyle.size(bytes) : "");
	}

	/**
	 * Adapters from the PowerShell output: "V|name|driver|AdapterRAM" lines (WMI) and "M|name|bytes" lines (registry, the real
	 * memory: the WMI value stops at 4 GB). @return {name, detail} for each V line
	 */
	static List<String[]> parseWindowsAdapters(List<String> lines) {
		List<String[]> found = new ArrayList<String[]>();
		Map<String, Long> memory = new LinkedHashMap<String, Long>();
		for (String line : lines) {
			String[] parts = line.trim().split("\\|");
			if (parts.length >= 4 && parts[0].equals("V")) {
				found.add(new String[] {parts[1], parts[2], parts[3]});
			} else if (parts.length >= 3 && parts[0].equals("M") && isNumber(parts[2])) {
				memory.put(parts[1].toLowerCase(Locale.ROOT), parseLong(parts[2]));
			}
		}
		List<String[]> adapters = new ArrayList<String[]>();
		for (String[] adapter : found) {
			Long real = memory.get(adapter[0].toLowerCase(Locale.ROOT));
			long bytes = real != null ? real.longValue() : parseLong(adapter[2]);
			adapters.add(new String[] {adapter[0], detail(adapter[1].trim(), bytes)});
		}
		return adapters;
	}

	/**
	 * Display adapters from "lspci -vmm -k" (blocks separated by blank lines); the memory of AMD cards comes from sysfs
	 * (sysfsRoot/sys/bus/pci/devices/SLOT/mem_info_vram_total). @return {name, detail}
	 */
	static List<String[]> parseLspci(List<String> output, File sysfsRoot) {
		List<String> lines = new ArrayList<String>(output);
		lines.add("");
		List<String[]> adapters = new ArrayList<String[]>();
		Map<String, String> block = new LinkedHashMap<String, String>();
		for (String line : lines) {
			if (line.trim().isEmpty()) {
				String type = value(block, "Class");
				if (type.contains("VGA") || type.contains("3D controller") || type.contains("Display controller")) {
					String name = cleanVendor(value(block, "Vendor")) + " " + friendlyDevice(value(block, "Device"));
					adapters.add(new String[] {name.trim(), detail(value(block, "Driver"), vram(sysfsRoot, value(block, "Slot")))});
				}
				block.clear();
				continue;
			}
			int colon = line.indexOf(':');
			if (colon >= 0) {
				block.put(line.substring(0, colon).trim(), line.substring(colon + 1).trim());
			}
		}
		return adapters;
	}

	private static String value(Map<String, String> block, String key) {
		String value = block.get(key);
		return value == null ? "" : value;
	}

	/** Video memory of the PCI device in sysfs (AMD cards), 0 when unknown */
	static long vram(File sysfsRoot, String slot) {
		return readNumber(new File(sysfsRoot, "sys/bus/pci/devices/" + pciId(slot) + "/mem_info_vram_total"));
	}

	/** lspci may omit the PCI domain: "01:00.0" is "0000:01:00.0" in sysfs */
	static String pciId(String slot) {
		return slot.indexOf(':') == slot.lastIndexOf(':') ? "0000:" + slot : slot;
	}

	/** Number on the first line of the file, 0 when missing, empty or unreadable */
	static long readNumber(File file) {
		if (!file.isFile()) {
			return 0;
		}
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
			String line = reader.readLine();
			return line == null ? 0 : parseLong(line);
		} catch (IOException e) {
			return 0;
		}
	}

	static String cleanVendor(String vendor) {
		return vendor.replace("Corporation", "").replace("Inc.", "").replace("[AMD/ATI]", "AMD").replace("Advanced Micro Devices,", "").trim();
	}

	/** lspci writes "GA106M [GeForce RTX 3060 Mobile]": the marketing name is the one in the brackets */
	static String friendlyDevice(String device) {
		int open = device.indexOf('[');
		int close = device.lastIndexOf(']');
		return open >= 0 && close > open ? device.substring(open + 1, close) : device;
	}

	/** "system_profiler SPDisplaysDataType": chipset, number of cores (Apple silicon) and video memory (Intel / AMD) */
	static List<String[]> parseSystemProfiler(List<String> output) {
		List<String> lines = new ArrayList<String>(output);
		lines.add("Chipset Model: ");
		List<String[]> adapters = new ArrayList<String[]>();
		String name = null;
		String cores = "";
		String vram = "";
		for (String line : lines) {
			String t = line.trim();
			if (t.startsWith("Chipset Model:")) {
				if (name != null && !name.isEmpty()) {
					adapters.add(new String[] {name, join(cores.isEmpty() ? "" : I18n.t("hw.gpu_cores") + " " + cores,
							vram.isEmpty() ? "" : I18n.t("hw.gpu_memory") + " " + vram)});
				}
				name = t.substring("Chipset Model:".length()).trim();
				cores = "";
				vram = "";
			} else if (t.startsWith("Total Number of Cores:")) {
				cores = t.substring(t.indexOf(':') + 1).trim();
			} else if (t.startsWith("VRAM")) {
				vram = t.substring(t.indexOf(':') + 1).trim();
			}
		}
		return adapters;
	}

	/**
	 * A complete nvidia-smi line (temperature, load, used MB, total MB, power, graphics clock, memory clock) as the texts of
	 * {temperature, load, video memory, power, clocks}; a field that is not a number gives "n/a"
	 */
	static String[] gpuTexts(String[] f) {
		String na = notAvailable();
		return new String[] {
				isNumber(f[0]) ? new DecimalFormat("0.#").format(Double.parseDouble(f[0].trim())) + " °C" : na,
				isNumber(f[1]) ? f[1].trim() + "%" : na,
				isNumber(f[2]) && isNumber(f[3]) ? ToolStyle.size(mb(f[2])) + " / " + ToolStyle.size(mb(f[3])) : na,
				isNumber(f[4]) ? f[4].trim() + " W" : na,
				isNumber(f[5]) ? f[5].trim() + (isNumber(f[6]) ? " / " + f[6].trim() : "") + " MHz" : na};
	}

	private static long mb(String text) {
		return (long) (Double.parseDouble(text.trim()) * 1048576L);
	}

	static String firstGroup(String text, String regex) {
		Matcher m = Pattern.compile(regex).matcher(text);
		return m.find() ? m.group(1) : notAvailable();
	}

	static String firstGroupSuffix(String text, String regex, String separator) {
		Matcher m = Pattern.compile(regex).matcher(text);
		return m.find() ? separator + m.group(1) : "";
	}

	static boolean anyPositive(int[] values) {
		for (int v : values) {
			if (v > 0) {
				return true;
			}
		}
		return false;
	}

	/** "1200 rpm | 900 rpm": the fans that turn */
	static String fansText(int[] fans) {
		StringBuilder out = new StringBuilder();
		for (int fan : fans) {
			if (fan > 0) {
				out.append(out.length() > 0 ? " | " : "").append(fan).append(" rpm");
			}
		}
		return out.toString();
	}

	/** Fraction 0..1 (clamped) as a percentage with at most one decimal */
	static String pct(double fraction) {
		return new DecimalFormat("0.#").format(Math.max(0, Math.min(1, fraction)) * 100) + "%";
	}

	/** "2 d 3 h 4 min", "3 h 4 min" or "4 min 5 s" */
	static String duration(long seconds) {
		long days = seconds / 86400;
		long hours = (seconds % 86400) / 3600;
		long minutes = (seconds % 3600) / 60;
		if (days > 0) {
			return days + " d " + hours + " h " + minutes + " min";
		}
		if (hours > 0) {
			return hours + " h " + minutes + " min";
		}
		return minutes + " min " + (seconds % 60) + " s";
	}

	/** Green under 60%, orange under 85%, red above */
	static Color loadColor(double fraction) {
		if (fraction >= 0.85) {
			return ToolStyle.RED;
		}
		if (fraction >= 0.6) {
			return ToolStyle.ORANGE;
		}
		return ToolStyle.GREEN;
	}
}
