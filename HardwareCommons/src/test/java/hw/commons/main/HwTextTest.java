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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import gui.commons.frameutils.frame.arch.ToolStyle;
import various.common.light.i18n.I18n;

public class HwTextTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private static final String NA = I18n.t("hw.not_available");
	private static final String DRIVER = I18n.t("hw.gpu_driver") + " ";
	private static final String MEMORY = I18n.t("hw.gpu_memory") + " ";
	private static final String CORES = I18n.t("hw.gpu_cores") + " ";

	@Test
	public void plainDropsTrailingColonsAndSpaces() {
		assertEquals("", HwText.plain(null));
		assertEquals("CPU", HwText.plain("  CPU :  "));
		assertEquals("CPU", HwText.plain("CPU::"));
		assertEquals("a: b", HwText.plain("a: b"));
		assertEquals("", HwText.plain(" : "));
	}

	@Test
	public void safeGivesNotAvailableForBlankText() {
		assertEquals(NA, HwText.safe(null));
		assertEquals(NA, HwText.safe("  "));
		assertEquals("x", HwText.safe(" x "));
		assertEquals(NA, HwText.notAvailable());
	}

	@Test
	public void pseudoAndSystemVolumesAreHidden() {
		for (String type : new String[] {"tmpfs", "TMPFS", "squashfs", "overlay", "cgroup2", "efivarfs", "fuse.gvfsd-fuse", "tracefs"}) {
			assertTrue(type, HwText.hiddenVolume(type, "/x"));
		}
		assertTrue(HwText.hiddenVolume("ext4", "/snap/core/1"));
		assertTrue(HwText.hiddenVolume("ext4", "/var/lib/docker/overlay"));
		assertTrue(HwText.hiddenVolume("apfs", "/private/var/vm"));
		assertTrue(HwText.hiddenVolume("ext4", "/run/user/1000"));
		assertFalse("removable media", HwText.hiddenVolume("vfat", "/run/media/usb"));
		assertTrue(HwText.hiddenVolume("apfs", "/System/Volumes/Preboot"));
		assertFalse("the user data volume", HwText.hiddenVolume("apfs", "/System/Volumes/Data"));
		assertFalse(HwText.hiddenVolume("NTFS", "C:\\"));
		assertFalse(HwText.hiddenVolume(null, null));
		assertFalse(HwText.hiddenVolume("ext4", "/"));
	}

	@Test
	public void joinSkipsTheEmptyPart() {
		assertEquals("a   -   b", HwText.join("a", "b"));
		assertEquals("a", HwText.join("a", ""));
		assertEquals("b", HwText.join("", "b"));
		assertEquals("", HwText.join("", ""));
	}

	@Test
	public void numbers() {
		assertEquals(42, HwText.parseLong(" 42 "));
		assertEquals(0, HwText.parseLong("4.2"));
		assertEquals(0, HwText.parseLong("x"));
		assertEquals(0, HwText.parseLong(null));
		assertEquals(0, HwText.parseLong("99999999999999999999"));
		assertTrue(HwText.isNumber("12"));
		assertTrue(HwText.isNumber(" 12.5 "));
		assertFalse(HwText.isNumber("12."));
		assertFalse(HwText.isNumber("-1"));
		assertFalse(HwText.isNumber("[N/A]"));
		assertFalse(HwText.isNumber(""));
		assertFalse(HwText.isNumber(null));
	}

	@Test
	public void windowsAdaptersTakeTheRealMemoryFromTheRegistry() {
		List<String[]> adapters = HwText.parseWindowsAdapters(Arrays.asList(
				"V|NVIDIA GeForce RTX 3060|31.0.15.3623|4293918720",
				"V|Intel(R) UHD Graphics| |1073741824",
				"V|Basic Display|1.0|garbage",
				"M|nvidia geforce rtx 3060|12884901888",
				"M|Other|not-a-number",
				"M|short",
				"noise", ""));
		assertEquals(3, adapters.size());
		assertArrayEquals(new String[] {"NVIDIA GeForce RTX 3060", DRIVER + "31.0.15.3623   -   " + MEMORY + ToolStyle.size(12884901888L)}, adapters.get(0));
		assertArrayEquals("no driver, WMI memory", new String[] {"Intel(R) UHD Graphics", MEMORY + ToolStyle.size(1073741824L)}, adapters.get(1));
		assertArrayEquals("no memory", new String[] {"Basic Display", DRIVER + "1.0"}, adapters.get(2));
		assertTrue(HwText.parseWindowsAdapters(Collections.<String> emptyList()).isEmpty());
	}

	@Test
	public void lspciBlocksOfDisplayDevicesBecomeAdapters() throws IOException {
		File sys = tmp.newFolder("root");
		List<String[]> adapters = HwText.parseLspci(Arrays.asList(
				"Slot:	00:02.0", "Class:	VGA compatible controller", "Vendor:	Intel Corporation", "Device:	Alder Lake-P [Iris Xe Graphics]", "Driver:	i915", "",
				"Slot:	00:1f.3", "Class:	Audio device", "Vendor:	Intel Corporation", "Device:	HD Audio", "",
				"no colon line",
				"Slot:	03:00.0", "Class:	Display controller", "Vendor:	Advanced Micro Devices, Inc. [AMD/ATI]", "Device:	Navi 23",
				"",
				"Slot:	0000:01:00.0", "Class:	3D controller", "Vendor:	NVIDIA Corporation", "Device:	GA106M [GeForce RTX 3060 Mobile]"), sys);
		assertEquals(3, adapters.size());
		assertArrayEquals(new String[] {"Intel Iris Xe Graphics", DRIVER + "i915"}, adapters.get(0));
		assertArrayEquals("memory unknown", new String[] {"AMD Navi 23", ""}, adapters.get(1));
		assertArrayEquals("the last block has no blank line after it", new String[] {"NVIDIA GeForce RTX 3060 Mobile", ""}, adapters.get(2));
		assertTrue(HwText.parseLspci(Collections.<String> emptyList(), sys).isEmpty());
	}

	@Test
	public void amdVideoMemoryComesFromSysfs() throws IOException {
		Assume.assumeTrue("sysfs names contain ':', not allowed on Windows", File.separatorChar == '/');
		File sys = tmp.newFolder("sysfs");
		File vram = new File(sys, "sys/bus/pci/devices/0000:03:00.0/mem_info_vram_total");
		vram.getParentFile().mkdirs();
		Files.write(vram.toPath(), "8589934592\n".getBytes(StandardCharsets.UTF_8));
		assertEquals(8589934592L, HwText.vram(sys, "03:00.0"));
		assertArrayEquals(new String[] {"AMD Navi 23", MEMORY + ToolStyle.size(8589934592L)}, HwText.parseLspci(Arrays.asList(
				"Slot: 03:00.0", "Class: Display controller", "Vendor: Advanced Micro Devices, Inc. [AMD/ATI]", "Device: Navi 23"), sys).get(0));
	}

	@Test
	public void pciIdsGetTheDomainWhenMissing() {
		assertEquals("0000:01:00.0", HwText.pciId("01:00.0"));
		assertEquals("0001:01:00.0", HwText.pciId("0001:01:00.0"));
		assertEquals("0000:", HwText.pciId(""));
		assertEquals(0, HwText.vram(tmp.getRoot(), "01:00.0"));
	}

	@Test
	public void numberFilesMissingEmptyOrFoldersCountAsZero() throws IOException {
		File f = new File(tmp.getRoot(), "n.txt");
		assertEquals(0, HwText.readNumber(f));
		assertTrue(f.createNewFile());
		assertEquals(0, HwText.readNumber(f));
		Files.write(f.toPath(), "1024\nignored".getBytes(StandardCharsets.UTF_8));
		assertEquals(1024, HwText.readNumber(f));
		assertEquals(0, HwText.readNumber(tmp.newFolder("dir")));
	}

	@Test
	public void vendorAndDeviceNamesAreShortened() {
		assertEquals("NVIDIA", HwText.cleanVendor("NVIDIA Corporation"));
		assertEquals("AMD", HwText.cleanVendor("Advanced Micro Devices, Inc. [AMD/ATI]"));
		assertEquals("Apple", HwText.cleanVendor("Apple Inc."));
		assertEquals("GeForce RTX 3060", HwText.friendlyDevice("GA106 [GeForce RTX 3060]"));
		assertEquals("Navi 23", HwText.friendlyDevice("Navi 23"));
		assertEquals("odd ] [", HwText.friendlyDevice("odd ] ["));
		assertEquals("", HwText.friendlyDevice("[]"));
	}

	@Test
	public void systemProfilerGivesOneAdapterPerChipset() {
		List<String[]> adapters = HwText.parseSystemProfiler(Arrays.asList(
				"Graphics/Displays:", "    Apple M2:", "      Chipset Model: Apple M2", "      Type: GPU", "      Total Number of Cores: 10",
				"    Radeon:", "      Chipset Model: AMD Radeon Pro 5500M", "      VRAM (Total): 8 GB",
				"      Chipset Model: ", "      Chipset Model: Intel UHD Graphics 630"));
		assertEquals(3, adapters.size());
		assertArrayEquals(new String[] {"Apple M2", CORES + "10"}, adapters.get(0));
		assertArrayEquals(new String[] {"AMD Radeon Pro 5500M", MEMORY + "8 GB"}, adapters.get(1));
		assertArrayEquals("nameless chipsets are skipped", new String[] {"Intel UHD Graphics 630", ""}, adapters.get(2));
		assertTrue(HwText.parseSystemProfiler(Arrays.asList("VRAM: 1 GB", "Total Number of Cores: 4")).isEmpty());
	}

	@Test
	public void nvidiaLineFieldsBecomeTexts() {
		assertArrayEquals(new String[] {"45 \u00B0C", "12%", ToolStyle.size(1024L * 1048576L) + " / " + ToolStyle.size(6144L * 1048576L), "35.5 W", "1500 / 7000 MHz"},
				HwText.gpuTexts(new String[] {"45", " 12", "1024", "6144", "35.5", "1500", "7000"}));
		assertArrayEquals(new String[] {new java.text.DecimalFormat("0.#").format(45.5) + " \u00B0C", NA, NA, NA, "1500 MHz"},
				HwText.gpuTexts(new String[] {"45.5", "[N/A]", "1024", "x", "[N/A]", "1500", "[N/A]"}));
		assertArrayEquals(new String[] {NA, NA, NA, NA, NA}, HwText.gpuTexts(new String[] {"", "", "", "", "", "", ""}));
		assertEquals("decimal megabytes do not break it", ToolStyle.size(1572864L) + " / " + ToolStyle.size(1048576L),
				HwText.gpuTexts(new String[] {"1", "1", "1.5", "1", "1", "1", "1"})[2]);
	}

	@Test
	public void regexGroups() {
		assertEquals("3.2", HwText.firstGroup("speed 3.2 GHz", "speed ([0-9.]+)"));
		assertEquals(NA, HwText.firstGroup("nothing", "speed ([0-9.]+)"));
		assertEquals(" @ 60", HwText.firstGroupSuffix("refresh 60 Hz", "refresh (\\d+)", " @ "));
		assertEquals("", HwText.firstGroupSuffix("x", "refresh (\\d+)", " @ "));
	}

	@Test
	public void fans() {
		assertFalse(HwText.anyPositive(new int[0]));
		assertFalse(HwText.anyPositive(new int[] {0, -1}));
		assertTrue(HwText.anyPositive(new int[] {0, 900}));
		assertEquals("", HwText.fansText(new int[] {0, 0}));
		assertEquals("900 rpm", HwText.fansText(new int[] {0, 900}));
		assertEquals("1200 rpm | 900 rpm", HwText.fansText(new int[] {1200, 0, 900}));
	}

	@Test
	public void percentagesAreClamped() {
		assertEquals("0%", HwText.pct(-0.5));
		assertEquals("100%", HwText.pct(1.7));
		assertTrue(HwText.pct(0.123).matches("12[.,]3%"));
		assertEquals("50%", HwText.pct(0.5));
	}

	@Test
	public void durationsPickTheLargestUnits() {
		assertEquals("0 min 0 s", HwText.duration(0));
		assertEquals("1 min 5 s", HwText.duration(65));
		assertEquals("1 h 0 min", HwText.duration(3600));
		assertEquals("2 h 3 min", HwText.duration(2 * 3600 + 3 * 60 + 59));
		assertEquals("1 d 0 h 0 min", HwText.duration(86400));
		assertEquals("3 d 4 h 5 min", HwText.duration(3 * 86400 + 4 * 3600 + 5 * 60 + 6));
	}

	@Test
	public void loadColorsFollowTheThresholds() {
		assertEquals(ToolStyle.GREEN, HwText.loadColor(0));
		assertEquals(ToolStyle.GREEN, HwText.loadColor(0.59));
		assertEquals(ToolStyle.ORANGE, HwText.loadColor(0.6));
		assertEquals(ToolStyle.ORANGE, HwText.loadColor(0.84));
		assertEquals(ToolStyle.RED, HwText.loadColor(0.85));
		assertEquals(ToolStyle.RED, HwText.loadColor(1));
	}
}
