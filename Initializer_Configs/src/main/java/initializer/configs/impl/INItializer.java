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
package initializer.configs.impl;

import various.common.light.files.om.FileTreeSort;
import java.awt.Color;
import java.awt.Font;
import java.io.File;
import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Vector;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.ini4j.Wini;

import initializer.configs.arch.INItializerParent;
import initializer.configs.impl.om.AesOption;
import initializer.configs.impl.om.FileOptions;
import initializer.configs.impl.om.GenericOption;
import initializer.configs.impl.om.GuiOption;
import initializer.configs.impl.om.ImgConverterOption;
import initializer.configs.impl.om.SpeechOption;
import initializer.configs.impl.om.SteganOption;
import initializer.configs.impl.om.TextEditorOption;
import initializer.configs.impl.om.UiSizePreset;
import resources.GeneralConfig;
import various.common.light.files.FileVarious;
import various.common.light.files.om.FileNamed;
import various.common.light.om.LimitedConcurrentList;
import various.common.light.om.QuotedList;
import various.common.light.om.ScalingAlgorithm;
import various.common.light.om.SecurityLevel;
import various.common.light.utility.log.SafeLogger;
import various.common.light.utility.string.StringWorker;
import various.common.light.utility.string.StringWorker.EOL;

/**
 * ScreepT main configuration: maps the sections of CONFIG.ini to the option beans.
 * <p>
 * Every ini key is declared once, in {@link #declareKeys()}, as an {@link IniKey}: how its raw text
 * becomes a bean value (with the default used when the value is missing or broken) and what is
 * stored back. Reading, writing and the {@link #toStringa()} dump all walk the same table, so a new
 * option is a single line and the three can never drift apart.
 * <p>
 * A broken value never stops the loading of the others: it falls back to its default.
 */
public class INItializer extends INItializerParent {

	static SafeLogger logger = new SafeLogger(INItializer.class);

	public final static String DEFAULT_INI_PATH = GeneralConfig.RESOURCES_DIR + "CONFIG.ini";

	public final static String AES_OPT = "AES_OPTIONS";
	public final static String STEGA_OPT = "STEGANO_OPTIONS";
	public final static String FILE_OPT = "FILE_OPTIONS";
	public final static String GEN_OPT = "GENERIC_OPTIONS";
	public final static String GUI_OPT = "GUI_OPTIONS";
	public final static String TEXT_EDITOR_OPT = "TEXT_EDITOR";
	public final static String IMAGE_CONVERTER_OPT = "IMAGE_CONVERTER";
	public final static String SPEECH_OPT = "SPEECH";

	/** Order of the sections in the file and in the dump */
	private static final String[] SECTIONS = { AES_OPT, FILE_OPT, GEN_OPT, GUI_OPT, STEGA_OPT, TEXT_EDITOR_OPT, IMAGE_CONVERTER_OPT, SPEECH_OPT };

	/** Reader of the keys loaded together with another one (see {@link #readUiSize(String)}) */
	private static final Consumer<String> READ_WITH_OTHER_KEY = raw -> { };

	private final AesOption aesOpt = new AesOption();
	private final FileOptions fileOpt = new FileOptions();
	private final GenericOption genOpt = new GenericOption();
	private final GuiOption guiOpt = new GuiOption();
	private final SteganOption steganOpt = new SteganOption();
	private final ImgConverterOption imageConvertOption = new ImgConverterOption();
	private final SpeechOption speechOpt = new SpeechOption();
	private final TextEditorOption textEditorOpt;

	private final List<IniKey> keys = new ArrayList<IniKey>();

	/** Configuration of the default ini file ({@link #DEFAULT_INI_PATH}) */
	public INItializer() {
		super(DEFAULT_INI_PATH);
		textEditorOpt = new TextEditorOption(this);
		declareKeys();
	}

	/** Configuration read from and written to the given ini (the default ini when null) */
	public INItializer(Wini configFile) {
		super(configFile, DEFAULT_INI_PATH);
		// this same configuration: a second one, read now, would later write its old values over the file
		textEditorOpt = new TextEditorOption(this);
		declareKeys();
	}

	// ------------------------------------------------------------------ read & write

	/** Fills every option bean from the ini; missing or broken values get their defaults */
	@Override
	public void readConfigIniFile() {
		for (String section : SECTIONS) {
			loadSection(section);
		}
		logger.info("Loaded ini file: " + iniReadFile.getFile());
	}

	/** Stores every option bean in the ini file; blank texts are written (and set back) as their defaults */
	@Override
	public synchronized void writeCurrentConfigIniFile() {
		synchronized (iniFile) {
			for (String section : SECTIONS) {
				writeSection(section);
			}
			logger.info("Configuration written to: " + iniFile.getFile().getAbsolutePath() + toStringa());
			store();
		}
	}

	/** Only the list of the texts never saved is taken from the disk: for everything else the last ScreepT that saves wins */
	@Override
	public void store() {
		takeFromDisk(TEXT_EDITOR_OPT, "loadedTempFilesAtStart");
		super.store();
	}

	public void loadFileOptions() { loadSection(FILE_OPT); }
	public void loadGuiOptions() { loadSection(GUI_OPT); }
	public void loadSteganoOptions() { loadSection(STEGA_OPT); }
	public void loadGeneralOptions() { loadSection(GEN_OPT); }
	public void loadTxtEditorOptions() { loadSection(TEXT_EDITOR_OPT); }
	public void loadImageConverterOptions() { loadSection(IMAGE_CONVERTER_OPT); }

	/** The write methods only fill the ini in memory: {@link #store()} saves it */
	public void writeFileOptions() { writeSection(FILE_OPT); }
	public void writeGuiOptions() { writeSection(GUI_OPT); }
	public void writeSteganoOptions() { writeSection(STEGA_OPT); }
	public void writeGeneralOptions() { writeSection(GEN_OPT); }
	public void writeImgConverterOptions() { writeSection(IMAGE_CONVERTER_OPT); }
	public void writeTxtEditOptions() { writeSection(TEXT_EDITOR_OPT); }
	public void writeSpeechOptions() { writeSection(SPEECH_OPT); }

	private void loadSection(String section) {
		for (IniKey key : keys) {
			if (!key.section.equals(section)) {
				continue;
			}
			try {
				key.reader.accept(iniReadFile.get(section, key.name));
			} catch (RuntimeException e) {
				// one broken value must not stop the others: the bean keeps its value
				logger.warn("Unreadable option " + section + "." + key.name + ", current value kept", e);
			}
		}
	}

	private void writeSection(String section) {
		for (IniKey key : keys) {
			if (key.section.equals(section) && key.persisted) {
				Object value = key.writer.get();
				if (key.syncBeanOnWrite) {
					key.reader.accept(String.valueOf(value));
				}
				iniFile.put(section, key.name, value);
			}
		}
	}

	/**
	 * What {@link #writeCurrentConfigIniFile()} stores, in ini format. It has no side effects and no
	 * timestamps, so it is also the snapshot used to detect unsaved changes.
	 */
	@Override
	public String toStringa() {
		StringBuilder dump = new StringBuilder("\n\n### Config file: ").append(getIniFile().getFile().getAbsolutePath()).append('\n');
		for (String section : SECTIONS) {
			dump.append("\n[").append(section).append("]\n");
			for (IniKey key : keys) {
				if (key.section.equals(section) && key.persisted) {
					dump.append(key.name).append(" = ").append(key.writer.get()).append('\n');
				}
			}
		}
		return dump.toString();
	}

	// ------------------------------------------------------------------ the keys

	private void declareKeys() {
		declareAesKeys();
		declareFileKeys();
		declareGeneralKeys();
		declareGuiKeys();
		declareSteganoKeys();
		declareTextEditorKeys();
		declareImageConverterKeys();
		declareSpeechKeys();
	}

	private void declareAesKeys() {
		// the AES flag defaults to off: a missing value never enables the key
		flag(AES_OPT, "flagCodificaAes", false, aesOpt::isFlagAes, aesOpt::setFlagAes);
		flag(AES_OPT, "hashKey", false, aesOpt::isHashKey, aesOpt::setHashKey);
		key(AES_OPT, "securityLevel",
				raw -> aesOpt.setSecurityLevel(parseEnum(SecurityLevel.class, raw, AesOption.DEF_securityLevel)),
				() -> aesOpt.getSecurityLevel().name());
	}

	private void declareFileKeys() {
		flag(FILE_OPT, "fNameSearchUseManual", false, fileOpt::isfNameSearchUseManual, fileOpt::setfNameSearchUseManual);
		key(FILE_OPT, "fNameSearchManualDir",
				raw -> fileOpt.setfNameSearchManualDir(isBlank(raw) ? FileOptions.DEF_fNameSearchManualDir : new File(raw)),
				() -> FileVarious.getCanonicalPathSafe(fileOpt.getfNameSearchManualDir()));

		flag(FILE_OPT, "fSearchBinaries", false, fileOpt::isfSearchBinaries, fileOpt::setfSearchBinaries);
		text(FILE_OPT, "fSearchPerformance", FileOptions.DEF_fSearchPerformance, fileOpt::getfSearchPerformance, fileOpt::setfSearchPerformance);
		flag(FILE_OPT, "fSearchMatchCase", false, fileOpt::isfSearchMatchCase, fileOpt::setfSearchMatchCase);
		flag(FILE_OPT, "fSearchRegex", false, fileOpt::isfSearchRegex, fileOpt::setfSearchRegex);
		flag(FILE_OPT, "fSearchWholeWord", false, fileOpt::isfSearchWholeWord, fileOpt::setfSearchWholeWord);
		key(FILE_OPT, "fSearchLastFileFilters",
				raw -> fileOpt.getfSearchLastFileFilters().setList(
						getMatrixOfStringsFromString(raw, SEPARATOR_INNER_DEFAULT, SEPARATOR_INNER_DEFAULT_LONG, new Vector<String[]>())),
				() -> fileOpt.getfSearchLastFileFilters().toCharSeparatedStringMatrix(SEPARATOR_INNER_DEFAULT, SEPARATOR_INNER_DEFAULT_LONG));
		fileList(FILE_OPT, "fSearchLastLoadedFiles", SEPARATOR_DEFAULT, fileOpt::getfSearchLastLoadedFiles);
		stringList(FILE_OPT, "fSearchLastSearchStrings", SEPARATOR_INNER_DEFAULT_LONG, fileOpt::getfSearchLastSearchStrings);

		flag(FILE_OPT, "flagAutosave", false, fileOpt::isFlagAutosave, fileOpt::setFlagAutosave);
		flag(FILE_OPT, "flagOverwrite", false, fileOpt::isFlagOverwrite, fileOpt::setFlagOverwrite);
		text(FILE_OPT, "lastDstFolder", FileOptions.DEFAULT_LAST_DEST_FOLDER_PATH, fileOpt::getLastDstFolderPath, fileOpt::setLastDstFolderPath);
		text(FILE_OPT, "lastSrcFolder", FileOptions.DEFAULT_LAST_SRC_FOLDER_PATH, fileOpt::getLastSrcFolderPath, fileOpt::setLastSrcFolderPath);
		key(FILE_OPT, "autosaveInterval",
				raw -> fileOpt.setAutosaveInterval(Math.max(FileOptions.DEFAULT_MIN_AUTOSAVE_INTERVAL, parseInt(raw, FileOptions.DEFAULT_AUTOSAVE_INTERVAL))),
				fileOpt::getAutosaveInterval);
	}

	private void declareGeneralKeys() {
		text(GEN_OPT, "userName", GenericOption.DEFAULT_USERNAME, genOpt::getUserName, genOpt::setUserName);
		text(GEN_OPT, "charset", GenericOption.DEFAULT_CHARSET, genOpt::getCharset, name -> genOpt.setCharset(knownCharset(name)));
		key(GEN_OPT, "lastKnownPositionX",
				raw -> genOpt.setLastKnownPositionX(restoredWindowPosition(raw, GenericOption.DEFAULT_POS_X)), genOpt::getLastKnownPositionX);
		key(GEN_OPT, "lastKnownPositionY",
				raw -> genOpt.setLastKnownPositionY(restoredWindowPosition(raw, GenericOption.DEFAULT_POS_Y)), genOpt::getLastKnownPositionY);
		key(GEN_OPT, "generalVolume", raw -> genOpt.setGeneralVolume(parseFloat(raw, GenericOption.DEFAULT_VOLUME)), genOpt::getGeneralVolume);
		key(GEN_OPT, "lastPanelOpened",
				raw -> genOpt.setLastPanelOpened(parseClass(raw, GenericOption.DEFAULT_PANEL_CLASS_AT_START)),
				() -> genOpt.getLastPanelOpened().getName());
		flag(GEN_OPT, "txtEditorFileMonitorActive", GenericOption.DEF_TxtEditorFileMonitorActive, genOpt::isTxtEditorFileMonitorActive, genOpt::setTxtEditorFileMonitorActive);
		flag(GEN_OPT, "firstAccess", GenericOption.DEF_firstAccess, genOpt::isFirstAccess, genOpt::setFirstAccess);
		flag(GEN_OPT, "exceptionAdvicesEnabled", GenericOption.DEF_exceptionAdvicesEnabled, genOpt::isExceptionAdvicesEnabled, genOpt::setExceptionAdvicesEnabled);
		flag(GEN_OPT, "startupSound", GenericOption.DEF_startupSound, genOpt::isStartupSound, genOpt::setStartupSound);
		flag(GEN_OPT, "hintsEnabled", true, () -> genOpt.hintsEnabled, value -> genOpt.hintsEnabled = value);
		freeText(GEN_OPT, "featureUses", () -> genOpt.featureUses, value -> genOpt.featureUses = value);
		freeText(GEN_OPT, "hintsSeen", () -> genOpt.hintsSeen, value -> genOpt.hintsSeen = value);
		integer(GEN_OPT, "chatAutosaveEvery", GenericOption.DEF_chatAutosaveEvery, genOpt::getChatAutosaveEvery, genOpt::setChatAutosaveEvery);
		flag(GEN_OPT, "automaticUpdateOn", GenericOption.DEF_automaticUpdateOn, genOpt::isAutomaticUpdateOn, genOpt::setAutomaticUpdateOn);
		flag(GEN_OPT, "automaticPluginUpdateOn", GenericOption.DEF_automaticPluginUpdateOn, genOpt::isAutomaticPluginUpdateOn, genOpt::setAutomaticPluginUpdateOn);
		key(GEN_OPT, "locale", raw -> genOpt.setLocale(parseLocale(raw, GenericOption.DEF_locale)), genOpt::getLocale);
		// the language of the interface: a separate key, the system "locale" above must not change it
		key(GEN_OPT, "language", raw -> genOpt.setLanguage(raw != null ? raw : GenericOption.DEF_language), genOpt::getLanguage);
	}

	private void declareGuiKeys() {
		text(GUI_OPT, "preferredStyle", GuiOption.DEFAULT_GUI_STYLE, guiOpt::getPreferredStyle, guiOpt::setPreferredStyle);
		text(GUI_OPT, "preferredThemeName", GuiOption.DEFAULT_GUI_PREF_THEME, guiOpt::getPreferredThemeName, guiOpt::setPreferredThemeName);
		integer(GUI_OPT, "menuFontSize", GuiOption.DEFAULT_MENU_FONT_SIZE, guiOpt::getMenuFontSize, guiOpt::setMenuFontSize);
		integer(GUI_OPT, "logFontSize", GuiOption.DEFAULT_LOG_FONT_SIZE, guiOpt::getLogFontSize, guiOpt::setLogFontSize);
		flag(GUI_OPT, "darkGuiNimbus", false, guiOpt::isDarkGuiNimbus, guiOpt::setDarkGuiNimbus);
		integer(GUI_OPT, "nimbusSize", GuiOption.DEFAULT_NIMBUS_SIZE, guiOpt::getNimbusSize, guiOpt::setNimbusSize);

		key(GUI_OPT, "uiSizePreset", this::readUiSize, () -> guiOpt.getUiSizePreset().name());
		key(GUI_OPT, "uiFontFamily", READ_WITH_OTHER_KEY, guiOpt::getUiFontFamily);
		key(GUI_OPT, "uiGeneralFontScale", READ_WITH_OTHER_KEY, guiOpt::getUiGeneralFontScale);
		key(GUI_OPT, "uiMenuFontScale", READ_WITH_OTHER_KEY, guiOpt::getUiMenuFontScale);
		key(GUI_OPT, "uiToolbarFontScale", READ_WITH_OTHER_KEY, guiOpt::getUiToolbarFontScale);
		key(GUI_OPT, "uiComponentScale", READ_WITH_OTHER_KEY, guiOpt::getUiComponentScale);
	}

	/**
	 * Interface size: the single scales are stored for every preset, but only the CUSTOM preset reads
	 * them back. A broken custom scale brings back the default preset.
	 */
	private void readUiSize(String presetName) {
		guiOpt.applyUiSizePreset(UiSizePreset.fromName(orDefault(presetName, GuiOption.DEFAULT_UI_SIZE_PRESET.name())));
		if (guiOpt.getUiSizePreset() != UiSizePreset.CUSTOM) {
			return;
		}
		try {
			guiOpt.setUiFontFamily(orDefault(iniReadFile.get(GUI_OPT, "uiFontFamily"), GuiOption.DEFAULT_UI_FONT_FAMILY));
			guiOpt.setUiGeneralFontScale(Integer.valueOf(iniReadFile.get(GUI_OPT, "uiGeneralFontScale")));
			guiOpt.setUiMenuFontScale(Integer.valueOf(iniReadFile.get(GUI_OPT, "uiMenuFontScale")));
			guiOpt.setUiToolbarFontScale(Integer.valueOf(iniReadFile.get(GUI_OPT, "uiToolbarFontScale")));
			guiOpt.setUiComponentScale(Integer.valueOf(iniReadFile.get(GUI_OPT, "uiComponentScale")));
		} catch (NumberFormatException e) {
			guiOpt.applyUiSizePreset(GuiOption.DEFAULT_UI_SIZE_PRESET);
		}
	}

	private void declareSteganoKeys() {
		flag(STEGA_OPT, "flagCodificaSteg", false, steganOpt::isFlagSteg, steganOpt::setFlagSteg);
		flag(STEGA_OPT, "flagUltraSecure", false, steganOpt::isUltraSecure, steganOpt::setUltraSecure);
		integer(STEGA_OPT, "defaultWidth", SteganOption.DEFAULT_WIDTH, steganOpt::getDefaultWidth, steganOpt::setDefaultWidth);
		integer(STEGA_OPT, "defaultHeight", SteganOption.DEFAULT_HEIGHT, steganOpt::getDefaultHeight, steganOpt::setDefaultHeight);
		key(STEGA_OPT, "imgKeyRecentPath", this::readRecentKeyImagePaths, this::recentKeyImagePathsText);
	}

	private void readRecentKeyImagePaths(String raw) {
		Vector<String> paths = steganOpt.getImgRecentPath();
		paths.clear();
		for (String path : QuotedList.split(orDefault(raw, SteganOption.DEFAULT_IMG_RECENT_PATH), ",")) {
			if (!path.isEmpty()) {
				paths.add(path);
			}
		}
	}

	private String recentKeyImagePathsText() {
		String joined = QuotedList.join(steganOpt.getImgRecentPath(), ",");
		return joined.isEmpty() ? SteganOption.DEFAULT_IMG_RECENT_PATH : joined;
	}

	private void declareTextEditorKeys() {
		final TextEditorOption te = textEditorOpt;

		key(TEXT_EDITOR_OPT, "EOL", raw -> te.setEol(parseEnum(EOL.class, raw, EOL.defaultEol)), () -> te.getEol().name());
		flag(TEXT_EDITOR_OPT, "firstTimeOpened", TextEditorOption.DEF_firstTimeOpened, te::isFirstTimeOpened, te::setFirstTimeOpened);
		flag(TEXT_EDITOR_OPT, "prefix_hash", false, te::isPrefix_hash, te::setPrefix_hash);
		flag(TEXT_EDITOR_OPT, "autosaveTempFiles", true, te::isAutosaveTempFiles, te::setAutosaveTempFiles);
		flag(TEXT_EDITOR_OPT, "uppercase_hash", false, te::isUppercase_hash, te::setUppercase_hash);
		flag(TEXT_EDITOR_OPT, "inlineTabs", false, te::isInlinedTabs, te::setInlinedTabs);

		// look
		key(TEXT_EDITOR_OPT, "font", raw -> te.setFont(isBlank(raw) ? TextEditorOption.DEFAULT_FONT : readable(getFontFromString(raw))), () -> getFontString(te.font));
		color(TEXT_EDITOR_OPT, "filePanelBackgroundCol", TextEditorOption.DEFAULT_FILE_PANEL_BACKGROUND_COL, () -> te.filePanelBackCol, te::setFilePanelBackCol);
		color(TEXT_EDITOR_OPT, "backgroundCol", TextEditorOption.DEFAULT_BACKGROUND_COL, () -> te.backCol, te::setBackCol);
		color(TEXT_EDITOR_OPT, "foregroundCol", TextEditorOption.DEFAULT_FOREGROUND_COL, () -> te.foreCol, te::setForeCol);
		text(TEXT_EDITOR_OPT, "preferredTheme", TextEditorOption.DEFAULT_SELECTED_THEME, () -> te.selectedTheme, te::setSelectedTheme);
		integer(TEXT_EDITOR_OPT, "margin", TextEditorOption.DEFAULT_MARGIN, 0, 100, () -> te.margin, te::setMargin);
		integer(TEXT_EDITOR_OPT, "tabSize", TextEditorOption.DEFAULT_TAB_SIZE, 1, 9, () -> te.tabSize, te::setTabSize);
		integer(TEXT_EDITOR_OPT, "interline", TextEditorOption.DEF_interline, 0, 20, () -> te.interline, te::setInterline);
		integer(TEXT_EDITOR_OPT, "maxFileSizeMb", TextEditorOption.DEF_maxFileSizeMb, 1, 100000, () -> te.maxFileSizeMb, te::setMaxFileSizeMb);

		// texts
		text(TEXT_EDITOR_OPT, "selectedFileAtStart", TextEditorOption.DEFAULT_SELECTED_FILE_AT_START, () -> te.selectedAtStart, te::setSelectedAtStart);
		text(TEXT_EDITOR_OPT, "lastEscapeLanguage", TextEditorOption.DEF_LastEscapeLanguage, () -> te.lastEscapeLanguage, te::setLastEscapeLanguage);
		text(TEXT_EDITOR_OPT, "defaultWorspaceLocation", USER_PERSONAL_DIR, () -> te.defaultWorkspacePath, te::setDefaultWorkspacePath);
		text(TEXT_EDITOR_OPT, "lastFileOpenedClipboard", TextEditorOption.DEF_lastFileOpenedClipboard, () -> te.lastFileOpenedClipboard, te::setLastFileOpenedClipboard);
		text(TEXT_EDITOR_OPT, "lastSelectedTemplate", "", () -> te.lastSelectedTemplate, te::setLastSelectedTemplate);
		text(TEXT_EDITOR_OPT, "preferredSyntaxIfNotSync", TextEditorOption.DEF_preferredSyntaxIfNotSync, () -> te.preferredSyntaxIfNotSync, te::setPreferredSyntaxIfNotSync);
		text(TEXT_EDITOR_OPT, "prefDictspellChecker", TextEditorOption.DEF_prefDictspellChecker, () -> te.prefDictspellChecker, te::setPrefDictspellChecker);
		freeText(TEXT_EDITOR_OPT, "viewerAssociations", () -> te.viewerAssociations, value -> te.viewerAssociations = value);
		freeText(TEXT_EDITOR_OPT, "customShortcuts", () -> te.customShortcuts, value -> te.customShortcuts = value);
		key(TEXT_EDITOR_OPT, "fileTreeSort", raw -> te.fileTreeSort = parseEnum(FileTreeSort.class, raw, FileTreeSort.MODIFIED),
				() -> te.fileTreeSort.name());
		freeText(TEXT_EDITOR_OPT, "treeFilterRules", () -> te.treeFilterRules, value -> te.treeFilterRules = value);
		freeText(TEXT_EDITOR_OPT, "pluginViewersSeen", () -> te.pluginViewersSeen, value -> te.pluginViewersSeen = value);

		// layout and visible parts
		flag(TEXT_EDITOR_OPT, "fileTreeActive", TextEditorOption.DEFAULT_FTREE_ACTIVE, () -> te.fileTreeActive, te::setFileTreeActive);
		flag(TEXT_EDITOR_OPT, "isTreeLocked", TextEditorOption.DEFAULT_TREE_LOCKED, () -> te.treeLocked, te::setTreeLocked);
		flag(TEXT_EDITOR_OPT, "clipboardViewActive", TextEditorOption.DEF_clipboardViewActive, () -> te.clipboardViewActive, te::setClipboardViewActive);
		flag(TEXT_EDITOR_OPT, "structureViewActive", TextEditorOption.DEF_structureViewActive, () -> te.structureViewActive, value -> te.structureViewActive = value);
		integer(TEXT_EDITOR_OPT, "structureWidth", 0, () -> te.structureWidth, value -> te.structureWidth = value);
		flag(TEXT_EDITOR_OPT, "checkDataFiles", TextEditorOption.DEF_checkDataFiles, () -> te.checkDataFiles, value -> te.checkDataFiles = value);
		flag(TEXT_EDITOR_OPT, "mapViewActive", TextEditorOption.DEF_mapViewActive, () -> te.mapViewActive, te::setMapViewActive);
		flag(TEXT_EDITOR_OPT, "bottomViewActive", TextEditorOption.DEF_bottomViewActive, () -> te.bottomViewActive, te::setBottomViewActive);
		flag(TEXT_EDITOR_OPT, "workspaceViewSelected", false, () -> te.workspaceViewSelected, te::setWorkspaceViewSelected);
		flag(TEXT_EDITOR_OPT, "footerVisible", TextEditorOption.DEF_footerVisible, () -> te.footerVisible, te::setFooterVisible);
		flag(TEXT_EDITOR_OPT, "headerVisible", TextEditorOption.DEF_headerVisible, () -> te.headerVisible, te::setHeaderVisible);
		flag(TEXT_EDITOR_OPT, "subHeaderVisible", TextEditorOption.DEF_subHeaderVisible, () -> te.subHeaderVisible, te::setSubHeaderVisible);
		flag(TEXT_EDITOR_OPT, "clipboardSyncStyle", false, () -> te.clipboardSyncStyle, te::setClipboardSyncStyle);
		key(TEXT_EDITOR_OPT, "dividerBottomPosRatio",
				raw -> te.setDividerBottomPosRatio(ratio(parseDouble(raw, TextEditorOption.DEF_dividerBottomPosRatio), TextEditorOption.DEF_dividerBottomPosRatio)), () -> te.dividerBottomPosRatio);
		integer(TEXT_EDITOR_OPT, "dividerFileTreePosX", TextEditorOption.DEFAULT_DIVIDER_POS_X, () -> te.dividerFileTreePosX, te::setDividerFileTreePosX);
		integer(TEXT_EDITOR_OPT, "dividerRightPanePosX", TextEditorOption.DEF_dividerRightPanePosX, () -> te.dividerRightPanePosX, te::setDividerRightPanePosX);
		integer(TEXT_EDITOR_OPT, "dividerRightPanePosXClipboard", TextEditorOption.DEF_dividerRightPanePosXClipboard,
				() -> te.dividerRightPanePosXClipboard, te::setDividerRightPanePosXClipboard);

		// files and tabs
		flag(TEXT_EDITOR_OPT, "lazyTabLoading", TextEditorOption.DEF_lazyTabLoading, () -> te.lazyTabLoading, value -> te.lazyTabLoading = value);
		flag(TEXT_EDITOR_OPT, "autoDetectEncoding", TextEditorOption.DEF_autoDetectEncoding, () -> te.autoDetectEncoding, value -> te.autoDetectEncoding = value);
		flag(TEXT_EDITOR_OPT, "keepOriginalEol", TextEditorOption.DEF_keepOriginalEol, () -> te.keepOriginalEol, value -> te.keepOriginalEol = value);
		flag(TEXT_EDITOR_OPT, "defaultAutoSyntaxSync", false, () -> te.defaultAutoSyntaxSync, te::setDefaultAutoSyntaxSync);
		flag(TEXT_EDITOR_OPT, "shellInteractive", TextEditorOption.DEF_shellInteractive, () -> te.shellInteractive, te::setShellInteractive);

		// text area behaviour
		flag(TEXT_EDITOR_OPT, "antialiasedTxtArea", TextEditorOption.DEF_antialiasedTxtArea, () -> te.antialiasedTxtArea, te::setAntialiasedTxtArea);
		flag(TEXT_EDITOR_OPT, "breakLineActive", TextEditorOption.DEFAULT_BREAK_LINE, () -> te.breaklineActive, te::setBreaklineActive);
		flag(TEXT_EDITOR_OPT, "tabLineVisibleFlag", TextEditorOption.DEFAULT_TAB_LINE_VISIBLE, () -> te.tabLineVisible, te::setTabLineVisible);
		flag(TEXT_EDITOR_OPT, "codeFoldingEnabled", TextEditorOption.DEF_codeFoldingEnabled, () -> te.codeFoldingEnabled, te::setCodeFoldingEnabled);
		flag(TEXT_EDITOR_OPT, "autoIndentEnabled", TextEditorOption.DEF_autoIndentEnabled, () -> te.autoIndentEnabled, te::setAutoIndentEnabled);
		flag(TEXT_EDITOR_OPT, "markOccurrences", TextEditorOption.DEF_markOccurrences, () -> te.markOccurrences, te::setMarkOccurrences);
		flag(TEXT_EDITOR_OPT, "closeMarkupTags", TextEditorOption.DEF_closeMarkupTags, () -> te.closeMarkupTags, te::setCloseMarkupTags);
		flag(TEXT_EDITOR_OPT, "closeCurlyBraces", TextEditorOption.DEF_closeCurlyBraces, () -> te.closeCurlyBraces, te::setCloseCurlyBraces);
		flag(TEXT_EDITOR_OPT, "bracketMatchingEnabled", TextEditorOption.DEF_bracketMatchingEnabled, () -> te.bracketMatchingEnabled, te::setBracketMatchingEnabled);
		flag(TEXT_EDITOR_OPT, "animateBracketMatching", TextEditorOption.DEF_animateBracketMatching, () -> te.animateBracketMatching, te::setAnimateBracketMatching);
		flag(TEXT_EDITOR_OPT, "paintMatchedBracketPair", TextEditorOption.DEF_paintMatchedBracketPair, () -> te.paintMatchedBracketPair, te::setPaintMatchedBracketPair);
		flag(TEXT_EDITOR_OPT, "showBracketsPopup", TextEditorOption.DEF_showBracketsPopup, () -> te.showBracketsPopup, te::setShowBracketsPopup);
		flag(TEXT_EDITOR_OPT, "whiteSpaceVisible", TextEditorOption.DEF_whiteSpaceVisible, () -> te.whiteSpaceVisible, te::setWhiteSpaceVisible);
		flag(TEXT_EDITOR_OPT, "clearWhitespaceLinesEnabled", TextEditorOption.DEF_clearWhitespaceLinesEnabled, () -> te.clearWhitespaceLinesEnabled, te::setClearWhitespaceLinesEnabled);
		flag(TEXT_EDITOR_OPT, "markEndOfLine", TextEditorOption.DEF_markEndOfLine, () -> te.markEndOfLine, te::setMarkEndOfLine);
		flag(TEXT_EDITOR_OPT, "tabSpacesEmulated", TextEditorOption.DEF_tabsSpacesEmulated, () -> te.tabSpacesEmulated, te::setTabSpacesEmulated);
		flag(TEXT_EDITOR_OPT, "fadeCurrentLineHighlight", TextEditorOption.DEF_fadeCurrentLineHighlight, () -> te.fadeCurrentLineHighlight, te::setFadeCurrentLineHighlight);
		flag(TEXT_EDITOR_OPT, "useFocusableTips", TextEditorOption.DEF_useFocusableTips, () -> te.useFocusableTips, te::setUseFocusableTips);
		flag(TEXT_EDITOR_OPT, "roundedSelectionEdges", TextEditorOption.DEF_roundedSelectionEdges, () -> te.roundedSelectionEdges, te::setRoundedSelectionEdges);
		flag(TEXT_EDITOR_OPT, "paintMarkOccurrencesBorder", TextEditorOption.DEF_paintMarkOccurrencesBorder, () -> te.paintMarkOccurrencesBorder, te::setPaintMarkOccurrencesBorder);
		flag(TEXT_EDITOR_OPT, "highlightSecondaryLanguages", TextEditorOption.DEF_highlightSecondaryLanguages, () -> te.highlightSecondaryLanguages, te::setHighlightSecondaryLanguages);
		flag(TEXT_EDITOR_OPT, "fractionalFontMetricsEnabled", TextEditorOption.DEF_fractionalFontMetricsEnabled, () -> te.fractionalFontMetricsEnabled, te::setFractionalFontMetricsEnabled);
		flag(TEXT_EDITOR_OPT, "hyperLinksEnabled", TextEditorOption.DEF_hyperLinksEnabled, () -> te.hyperLinksEnabled, te::setHyperLinksEnabled);
		flag(TEXT_EDITOR_OPT, "spellChecker", TextEditorOption.DEF_spellChecker, () -> te.spellChecker, te::setSpellChecker);

		// recent lists
		fileList(TEXT_EDITOR_OPT, "lastOpenedFiles", ",", te::getLastOpenedFiles);
		fileList(TEXT_EDITOR_OPT, "lastOpenedShellFiles", ";", te::getLastOpenedShellFrameFiles);
		fileList(TEXT_EDITOR_OPT, "lastSelectedWorkspaces", ",", () -> te.lastSelectedWorkspaces);
		fileList(TEXT_EDITOR_OPT, "favouriteWorkspaces", ">", () -> te.favouriteWorkspaces); // no Windows name can hold it, a comma can be there
		stringList(TEXT_EDITOR_OPT, "lastReplaceTerms", ",", te::getLastReplaceTerms);
		stringList(TEXT_EDITOR_OPT, "lastSearchTerms", ",", te::getLastSearchTerms);
		stringList(TEXT_EDITOR_OPT, "lastTagsUsed", ";", () -> te.lastTagsUsed);

		// open tabs: written by the editor when the application closes, only read here
		readOnly(TEXT_EDITOR_OPT, "openedFileListCaretPosition", raw -> te.setOpenedFileListCaretPosition(
				getStringMapFromString(raw, SEPARATOR_DEFAULT, SEPARATOR_INNER_DEFAULT, new HashMap<String, String>())));
		readOnly(TEXT_EDITOR_OPT, "loadedFilesAtStart", raw -> te.setOpenedFileList(pathList(raw)));
		readOnly(TEXT_EDITOR_OPT, "pinnedFilesAtStart", raw -> te.setPinnedFileList(pathList(raw)));
		readOnly(TEXT_EDITOR_OPT, "secondPanelFilesAtStart", raw -> te.setSecondPanelFileList(pathList(raw)));
		readOnly(TEXT_EDITOR_OPT, "viewerTabsAtStart", raw -> te.setViewerTabList(pathList(raw)));
		readOnly(TEXT_EDITOR_OPT, "loadedTempFilesAtStart", raw -> te.setOpenedTempFileList(pathList(raw)));
	}

	private void declareImageConverterKeys() {
		flag(IMAGE_CONVERTER_OPT, "sameSize", false, () -> imageConvertOption.sameSize, imageConvertOption::setSameSize);
		flag(IMAGE_CONVERTER_OPT, "sameExtension", false, () -> imageConvertOption.sameExtension, imageConvertOption::setSameExtension);
		integer(IMAGE_CONVERTER_OPT, "quality", ImgConverterOption.DEFAULT_QUALITY, () -> imageConvertOption.quality, imageConvertOption::setQuality);
		key(IMAGE_CONVERTER_OPT, "algorithm",
				raw -> imageConvertOption.setAlgorithm(ScalingAlgorithm.isValidString(raw) ? ScalingAlgorithm.valueOf(raw) : ImgConverterOption.DEFAULT_ALGORITHM),
				() -> imageConvertOption.algorithm);
	}

	private void declareSpeechKeys() {
		SpeechOption sp = speechOpt;
		SpeechOption def = new SpeechOption();
		freeText(SPEECH_OPT, "language", () -> sp.language, value -> sp.language = value);
		freeText(SPEECH_OPT, "voices", () -> sp.voices, value -> sp.voices = value);
		integer(SPEECH_OPT, "speed", def.speed, () -> sp.speed, value -> sp.speed = SpeechOption.limit(value, SpeechOption.MIN_SPEED, SpeechOption.MAX_SPEED));
		integer(SPEECH_OPT, "volume", def.volume, () -> sp.volume, value -> sp.volume = SpeechOption.limit(value, 0, SpeechOption.MAX_LEVEL));
		integer(SPEECH_OPT, "expression", def.expression, () -> sp.expression, value -> sp.expression = SpeechOption.limit(value, 0, SpeechOption.MAX_LEVEL));
		integer(SPEECH_OPT, "pause", def.pause, () -> sp.pause, value -> sp.pause = SpeechOption.limit(value, 0, SpeechOption.MAX_PAUSE));
		flag(SPEECH_OPT, "write", def.write, () -> sp.write, value -> sp.write = value);
		flag(SPEECH_OPT, "noises", def.noises, () -> sp.noises, value -> sp.noises = value);
		freeText(SPEECH_OPT, "newLines", () -> sp.newLines, value -> sp.newLines = value);
		flag(SPEECH_OPT, "follow", def.follow, () -> sp.follow, value -> sp.follow = value);
		freeText(SPEECH_OPT, "output", () -> sp.output, value -> sp.output = value);
		freeText(SPEECH_OPT, "input", () -> sp.input, value -> sp.input = value);
		integer(SPEECH_OPT, "gain", def.gain, () -> sp.gain, value -> sp.gain = SpeechOption.limit(value, 0, SpeechOption.MAX_GAIN));
		text(SPEECH_OPT, "model", def.model, () -> sp.model, value -> sp.model = value);
		integer(SPEECH_OPT, "autoStop", def.autoStop, () -> sp.autoStop, value -> sp.autoStop = SpeechOption.limit(value, 0, SpeechOption.MAX_AUTO_STOP));
		integer(SPEECH_OPT, "idleMinutes", def.idleMinutes, () -> sp.idleMinutes, value -> sp.idleMinutes = SpeechOption.limit(value, 1, SpeechOption.MAX_IDLE_MINUTES));
	}

	// ------------------------------------------------------------------ key declaration helpers

	/** One option of the ini file: how it is read into the beans and what is stored back */
	private static final class IniKey {
		final String section;
		final String name;
		/** raw text of the ini (null when missing) into the bean */
		final Consumer<String> reader;
		/** bean value to store */
		final Supplier<?> writer;
		/** false: saved elsewhere (e.g. open tabs, at closing), only read here */
		final boolean persisted;
		/** the bean takes the stored value back (texts: a blank one becomes the default) */
		final boolean syncBeanOnWrite;

		IniKey(String section, String name, Consumer<String> reader, Supplier<?> writer, boolean persisted, boolean syncBeanOnWrite) {
			this.section = section;
			this.name = name;
			this.reader = reader;
			this.writer = writer;
			this.persisted = persisted;
			this.syncBeanOnWrite = syncBeanOnWrite;
		}
	}

	private void key(String section, String name, Consumer<String> reader, Supplier<?> writer) {
		keys.add(new IniKey(section, name, reader, writer, true, false));
	}

	private void readOnly(String section, String name, Consumer<String> reader) {
		keys.add(new IniKey(section, name, reader, null, false, false));
	}

	private void flag(String section, String name, boolean def, Supplier<Boolean> get, Consumer<Boolean> set) {
		key(section, name, raw -> set.accept(parseFlag(raw, def)), get);
	}

	private void integer(String section, String name, int def, Supplier<Integer> get, Consumer<Integer> set) {
		key(section, name, raw -> set.accept(parseInt(raw, def)), get);
	}

	/** A number out of the limits of its option (the ones of the preferences) is taken to the nearest one: some of them stop the editor */
	private void integer(String section, String name, int def, int min, int max, Supplier<Integer> get, Consumer<Integer> set) {
		key(section, name, raw -> set.accept(Math.max(min, Math.min(max, parseInt(raw, def)))), get);
	}

	/** With a name that this Java does not know no file could be read */
	private static String knownCharset(String name) {
		try {
			return Charset.isSupported(name.trim()) ? name.trim() : GenericOption.DEFAULT_CHARSET;
		} catch (IllegalCharsetNameException e) {
			return GenericOption.DEFAULT_CHARSET;
		}
	}

	private static double ratio(double value, double def) {
		return value >= 0 && value <= 1 ? value : def;
	}

	/** The sizes that the editor lets choose */
	private static Font readable(Font font) {
		int size = Math.max(4, Math.min(100, font.getSize()));
		return size == font.getSize() ? font : font.deriveFont((float) size);
	}

	/** Text where blank means the default, both when read and when written */
	private void text(String section, String name, String def, Supplier<String> get, Consumer<String> set) {
		keys.add(new IniKey(section, name, raw -> set.accept(orDefault(raw, def)), () -> orDefault(get.get(), def), true, true));
	}

	/** Text kept as it is (trimmed), empty when missing */
	private void freeText(String section, String name, Supplier<String> get, Consumer<String> set) {
		key(section, name, raw -> set.accept(StringWorker.trimToEmpty(raw)), () -> StringWorker.trimToEmpty(get.get()));
	}

	private void color(String section, String name, Color def, Supplier<Color> get, Consumer<Color> set) {
		key(section, name, raw -> set.accept(isBlank(raw) ? def : getRgbColorFromString(raw)), () -> getRgbString(get.get()));
	}

	private void stringList(String section, String name, String separator, Supplier<LimitedConcurrentList<String>> list) {
		key(section, name,
				raw -> list.get().setList(savedList(raw, separator)),
				() -> list.get().toQuotedString(separator));
	}

	private void fileList(String section, String name, String separator, Supplier<LimitedConcurrentList<FileNamed>> list) {
		key(section, name,
				raw -> {
					Vector<FileNamed> files = new Vector<>();
					for (String path : savedList(StringWorker.trimToEmpty(raw), separator)) {
						if (!path.isEmpty()) { // saved as an absolute path it would become the folder of ScreepT
							files.add(new FileNamed(path));
						}
					}
					list.get().setList(files);
				},
				() -> list.get().toQuotedString(separator));
	}

	private static ArrayList<String> pathList(String raw) {
		ArrayList<String> paths = new ArrayList<>(QuotedList.split(raw == null ? "" : raw, ","));
		paths.removeIf(String::isEmpty);
		return paths;
	}

	/** The empty values at the end do not count; a key that is not in the file is an empty list, an empty one has one empty value */
	private static Vector<String> savedList(String raw, String separator) {
		if (raw == null) {
			return new Vector<>();
		}
		Vector<String> values = new Vector<>(QuotedList.split(raw, separator));
		while (values.size() > (raw.isEmpty() ? 1 : 0) && values.lastElement().isEmpty()) {
			values.remove(values.size() - 1);
		}
		return values;
	}

	// ------------------------------------------------------------------ parsing

	private static boolean isBlank(String raw) {
		return raw == null || raw.trim().isEmpty();
	}

	private static String orDefault(String raw, String def) {
		return isBlank(raw) ? def : raw;
	}

	private static boolean parseFlag(String raw, boolean def) {
		return isBlank(raw) ? def : Boolean.parseBoolean(raw.trim());
	}

	private static int parseInt(String raw, int def) {
		if (isBlank(raw)) {
			return def;
		}
		try {
			return Integer.parseInt(raw.trim());
		} catch (NumberFormatException e) {
			logger.warn("Invalid number '" + raw + "', default " + def + " used");
			return def;
		}
	}

	private static float parseFloat(String raw, float def) {
		try {
			return isBlank(raw) ? def : Float.parseFloat(raw.trim());
		} catch (NumberFormatException e) {
			logger.warn("Invalid number '" + raw + "', default " + def + " used");
			return def;
		}
	}

	private static double parseDouble(String raw, double def) {
		try {
			return isBlank(raw) ? def : Double.parseDouble(raw.trim());
		} catch (NumberFormatException e) {
			logger.warn("Invalid number '" + raw + "', default " + def + " used");
			return def;
		}
	}

	private static <E extends Enum<E>> E parseEnum(Class<E> type, String raw, E def) {
		try {
			return isBlank(raw) ? def : Enum.valueOf(type, raw.trim());
		} catch (IllegalArgumentException e) {
			logger.warn("Unknown " + type.getSimpleName() + " '" + raw + "', default " + def + " used");
			return def;
		}
	}

	private static Class<?> parseClass(String raw, Class<?> def) {
		try {
			return isBlank(raw) ? def : Class.forName(raw.trim());
		} catch (ClassNotFoundException | LinkageError e) {
			logger.warn("Unknown class '" + raw + "', default " + def.getName() + " used");
			return def;
		}
	}

	/** Accepts both "it_IT" (Locale.toString, as stored) and "it-IT" */
	private static Locale parseLocale(String raw, Locale def) {
		if (isBlank(raw)) {
			return def;
		}
		Locale locale = Locale.forLanguageTag(raw.trim().replace('_', '-'));
		return locale.getLanguage().isEmpty() ? def : locale;
	}

	/** A stored position is restored 10 px further (historical offset, kept); none or not positive: the default */
	private static Integer restoredWindowPosition(String raw, Integer def) {
		int position = parseInt(raw, 0);
		return position > 0 ? position + 10 : def;
	}

	// ------------------------------------------------------------------ beans

	public AesOption getAesOpt() {
		return aesOpt;
	}

	public FileOptions getFileOpt() {
		return fileOpt;
	}

	public GenericOption getGenOpt() {
		return genOpt;
	}

	public GuiOption getGuiOpt() {
		return guiOpt;
	}

	public SteganOption getSteganOpt() {
		return steganOpt;
	}

	public TextEditorOption getTextEditorOpt() {
		return textEditorOpt;
	}

	public ImgConverterOption getImageConvertionOpt() {
		return imageConvertOption;
	}

	public SpeechOption getSpeechOpt() {
		return speechOpt;
	}
}
