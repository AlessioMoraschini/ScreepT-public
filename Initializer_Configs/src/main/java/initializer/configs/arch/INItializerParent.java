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
package initializer.configs.arch;

import java.awt.Color;
import java.awt.Font;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.StringReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringTokenizer;
import java.util.Vector;

import org.ini4j.Ini;
import org.ini4j.InvalidFileFormatException;
import org.ini4j.Wini;

import various.common.light.files.FileWorker;
import various.common.light.files.om.FileNamed;
import various.common.light.utility.log.SafeLogger;
import various.common.light.utility.manipulation.ConversionUtils;
import various.common.light.utility.reflection.ReflectionUtils;
import various.common.light.om.QuotedList;
import various.common.light.utility.string.StringWorker;

public abstract class INItializerParent implements INItializerInterface{

	protected static SafeLogger logger = new SafeLogger(INItializerParent.class);
	public static final String SEPARATOR_DEFAULT = ";";
	public static final String SEPARATOR_INNER_DEFAULT = "::";
	public static final String SEPARATOR_INNER_DEFAULT_LONG = ":;:;";

	public static final String USER_PERSONAL_DIR = System.getProperty("user.home")+"/";

	// FIELDS
	protected Ini iniReadFile;
	protected Wini iniFile;
	/** Date and size of the file when it was last read or written here: different = someone else (another ScreepT) wrote it */
	private String known = "";
	private boolean stored = true;

	/**
	 * Opens a file of settings. A missing one gives no settings (every option has a default) and is created at the first save. Of a damaged
	 * one the readable lines are kept, and a copy stays beside it: neither must stop ScreepT from starting.
	 */
	public static Wini open(File file) throws IOException {
		try {
			return new Wini(file);
		} catch (FileNotFoundException e) {
			if (file.exists()) {
				throw e; // there, but not readable
			}
			return bound(file, "");
		} catch (InvalidFileFormatException e) {
			logger.error("Damaged settings, only the readable lines are used: " + file, e);
			if (!isPutAside(file)) {
				FileWorker.copyFile(file, FileWorker.renameJavaObjFile(new File(file.getPath() + ".damaged")), false);
			}
			StringBuilder readable = new StringBuilder();
			boolean inSection = false;
			for (String line : new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).split("\\r?\\n|\\r")) {
				boolean section = line.trim().matches("\\[[^\\]\\x00]+\\]");
				inSection |= section;
				if (section || (inSection && line.indexOf('\0') < 0 && line.trim().matches("[^=:;#\\[\\s][^=:]*[=:].*"))) {
					readable.append(line).append('\n');
				}
			}
			return bound(file, readable.toString());
		}
	}

	/** The file is opened more than once before it is saved: one copy is enough */
	private static boolean isPutAside(File file) throws IOException {
		File[] copies = file.getAbsoluteFile().getParentFile().listFiles((dir, name) -> name.contains("damaged") && !name.equals(file.getName()));
		for (File copy : copies == null ? new File[0] : copies) {
			if (copy.length() == file.length() && java.util.Arrays.equals(Files.readAllBytes(copy.toPath()), Files.readAllBytes(file.toPath()))) {
				return true;
			}
		}
		return false;
	}

	private static Wini bound(File file, String text) throws IOException {
		Wini ini = new Wini();
		if (!text.isEmpty()) {
			ini.load(new StringReader(text));
		}
		ini.setFile(file);
		return ini;
	}

	/** Writes the file without ever leaving it cut: see {@link FileWorker#saveSafely} */
	public static void save(Ini ini) throws IOException {
		FileWorker.saveSafely(ini.getFile(), ini::store);
	}

	private String stamp() {
		File file = iniFile == null ? null : iniFile.getFile();
		return file == null ? "" : file.getPath() + "|" + file.lastModified() + "|" + file.length();
	}

	private void saveIniFile() throws IOException {
		stored = false;
		save(iniFile);
		stored = true;
		known = stamp();
	}

	/** @return false when the last {@link #store()} or {@link #writeCurrentConfigIniFile()} could not write the file */
	public boolean isStored() {
		return stored;
	}

	public INItializerParent(String iniPath) {
		try {
			iniReadFile = open(new File(iniPath));
			iniFile = open(new File(iniPath));
			known = stamp();
		} catch (Exception e) {
			logger.error("INItializer() -> Exception happened initializing configuration!", e);
		}
	}

	public INItializerParent(Wini configFile, String defaultIniPath) {
		// initialize both read and write ini variable, to keep them synchronyzed
		if(configFile!=null) {
			iniReadFile = configFile;
			iniFile = configFile;
			known = stamp();
		} else try {
			iniReadFile = open(new File(defaultIniPath));
			iniFile = open(new File(defaultIniPath));
			known = stamp();
		} catch (IOException e) {
			logger.error("INItializer(Wini configFile) -> Exception happened initializing configuration!", e);
		}
	}

	@Override
	public abstract void readConfigIniFile();

	@Override
	public abstract void writeCurrentConfigIniFile();


	/**
	 * Use this to store all pending changes to file (options must have been pre-written with <b>writeXxxOptions()</b>)
	 */
	public void store() {
		// WRITE ALL VALUES TO FILE
		try {
			saveIniFile();
		} catch (IOException e) {
			logger.error("Exception happened!", e);
		}
	}

	/**
	 * Read a value from a given INI file in String format : nullSafe
	 * @param iniToReadPath
	 * @param OPT_SECTION
	 * @param OPT_VAR
	 * @return
	 * @throws InvalidFileFormatException
	 * @throws IOException
	 */
	public static String readFromFile(String iniToReadPath, String OPT_SECTION, String OPT_VAR) throws InvalidFileFormatException, IOException {
		String valueRead = "";
		if (iniToReadPath != null && new File(iniToReadPath).exists()) {
			Ini tempIniFile = new Wini(new File(iniToReadPath));
			valueRead = StringWorker.trimToEmpty(tempIniFile.get(OPT_SECTION, OPT_VAR));
		}

		return valueRead;
	}

	/**
	 * Read a value from loaded INI file in String format : nullSafe
	 * @param OPT_SECTION
	 * @param OPT_VAR
	 * @return
	 * @throws InvalidFileFormatException
	 * @throws IOException
	 */
	public String readFromFile(String OPT_SECTION, String OPT_VAR) throws InvalidFileFormatException, IOException {
		return readFromFile(iniReadFile.getFile().getCanonicalPath(), OPT_SECTION, OPT_VAR);
	}

	/**
	 * Writes a value inside a given file, returning true if value is effectively written
	 * @param iniToReadPath
	 * @param OPT_SECTION
	 * @param OPT_VAR
	 * @param OPT_VALUE
	 * @return
	 * @throws InvalidFileFormatException
	 * @throws IOException
	 */
	public static boolean writeToFile(String iniToReadPath, String OPT_SECTION, String OPT_VAR, String OPT_VALUE) throws InvalidFileFormatException, IOException {
		boolean valueWritten = false;
		if (iniToReadPath != null && new File(iniToReadPath).exists()) {
			Wini iniTempFile = new Wini(new File(iniToReadPath));
			iniTempFile.load();

			iniTempFile.put(OPT_SECTION, OPT_VAR, OPT_VALUE);
			save(iniTempFile);
			String result = readFromFile(iniToReadPath, OPT_SECTION, OPT_VAR);
			if(result != null && result.equals(OPT_VALUE)) {
				valueWritten = true;
			}
		}

		return valueWritten;
	}

	/**
	 * This method is used to write on file single opt values in a precise section
	 * @return true if no exception is throwed
	 */
	public synchronized boolean writeSingleValue(String OPT_SECTION, String OPT_VAR, String OPT_VALUE ) {
		return writeSingle(OPT_SECTION, OPT_VAR, OPT_VALUE);
	}

	/**
	 * This method is used to write on file single opt values in a precise section
	 * @return true if no exception is throwed
	 */
	public synchronized boolean writeSingleValue(String OPT_SECTION, String OPT_VAR, float OPT_VALUE ) {
		return writeSingle(OPT_SECTION, OPT_VAR, OPT_VALUE);
	}

	/**
	 * This method is used to write on file single opt values in a precise section (INT value)
	 * @return true if no exception is throwed
	 */
	public synchronized boolean writeSingleValue(String OPT_SECTION, String OPT_VAR, int OPT_VALUE ) {
		return writeSingle(OPT_SECTION, OPT_VAR, OPT_VALUE);
	}

	/**
	 * This method is used to write on file single opt values in a precise section (INT value)
	 * @return true if no exception is throwed
	 */
	public synchronized boolean writeSingleValue(String OPT_SECTION, String OPT_VAR, boolean OPT_VALUE ) {
		return writeSingle(OPT_SECTION, OPT_VAR, OPT_VALUE);
	}

	/** Puts the value and stores the file at once; false (logged) if the file cannot be written */
	private synchronized boolean writeSingle(String section, String variable, Object value) {
		synchronized (iniFile) {
			try {
				if (stored && isOnDisk(section, variable, value)) {
					iniFile.put(section, variable, value);
					return true;
				}
				reloadChanges();
				iniFile.put(section, variable, value);
				saveIniFile();
				logger.info(iniFile.getFile().getCanonicalPath() + " - single option saved -> " + section + " - " + variable + " : " + value);
				return true;
			} catch (IOException e) {
				logger.error("Exception happened!", e);
				return false;
			}
		}
	}

	/** Reading is much cheaper than writing. The file, not the memory: another ScreepT can have changed it */
	private boolean isOnDisk(String section, String variable, Object value) {
		try {
			return value != null && String.valueOf(value).equals(new Wini(iniFile.getFile()).get(section, variable));
		} catch (IOException | RuntimeException e) { // missing or damaged: it is written
			return false;
		}
	}

	/** Another ScreepT changed its settings meanwhile: writing some values must not bring back the old version of all the others */
	private void reloadChanges() {
		String now = stamp();
		if (known.equals(now)) {
			return;
		}
		known = now;
		try {
			if (iniFile.getFile().length() > 0) {
				iniFile.load();
			}
		} catch (IOException e) {
			logger.warn("The settings on disk cannot be read: written again from memory", e);
		}
	}

	/** Of a value that is not an option in memory: the one on the disk is the right one, another ScreepT can have written it */
	protected final void takeFromDisk(String section, String variable) {
		try {
			String value = new Wini(iniFile.getFile()).get(section, variable);
			if (value != null) {
				iniFile.put(section, variable, value);
			}
		} catch (IOException | RuntimeException e) { // missing or damaged: the one in memory is written
			logger.warn("Cannot read " + section + "." + variable + " from the disk", e);
		}
	}

	public String getSafeStringConf(String section, String variable, String defIfBlank) {
		String result = iniReadFile.get(section, variable);
		result = (StringWorker.isEmpty(result))? defIfBlank : result;

		return result;
	}

	public File getSafeFileConf(String section, String variable, String defPathIfBlank) {
		File result = new File(getSafeStringConf(section, variable, defPathIfBlank));
		return result.isFile() ? result : new File(defPathIfBlank);
	}

	public boolean getBooleanFromString(String value, boolean defIfBlank) {
		boolean result = false;
		if(value == null || "".equals(value)) {
			result = defIfBlank;
		}else {
			result = Boolean.valueOf(value);
		}

		return result;
	}

	public static int getIntVarFromString(String val, int defaultVal) {
		try {
			return Integer.valueOf(val);
		}catch(Exception e){
			logger.warn("Catched exception, default value [" + defaultVal + "] will be used", e);
			return defaultVal;
		}
	}

	public static Float getFloatVarFromString(String val, Float defaultVal) {
		try {
			return Float.valueOf(val);
		}catch(Exception e){
			logger.warn("Catched exception, default value [" + defaultVal + "] will be used", e);
			return defaultVal;
		}
	}

	public static Double getDoubleVarFromString(String val, Double defaultVal) {
		try {
			return Double.valueOf(val);
		}catch(Exception e){
			logger.warn("Catched exception, default value [" + defaultVal + "] will be used", e);
			return defaultVal;
		}
	}

	public static File getFileFromString(String val, File defaultVal) {
		return val != null ? new File(val) : defaultVal;
	}

	public static Vector<FileNamed> getFileNamedListFromString(String val, String separator, Vector<FileNamed> defaultList) {
		val = StringWorker.trimToEmpty(val);
		separator = StringWorker.isEmptyNoTrim(separator) ? ";" : separator;

		Vector<FileNamed> list = new Vector<>();
		try {
			String[] parts = val.split(separator);
			for(int i = 0; i < parts.length; i++) {
				list.add(new FileNamed(parts[i]));
			}

		} catch (Exception e1) {
			logger.warn("Catched exception, default value [" + defaultList + "] will be used", e1);
			return defaultList;
		}

		return list;
	}
	public static Vector<String> getStringListFromString(String val, String separator, Vector<String> defaultList) {
		Vector<String> list = new Vector<>();
		try {
			String[] parts = val.split(separator);
			for(int i = 0; i < parts.length; i++) {
				list.add(parts[i]);
			}

		} catch (Exception e1) {
			logger.warn("Catched exception, default value [" + defaultList + "] will be used", e1);
			return defaultList;
		}

		return list;
	}

	public static Vector<String[]> getMatrixOfStringsFromString(String val, String separator, String innerSeparator, Vector<String[]> defaultList) {
		Vector<String> lastFiltersRows = getStringListFromString(val, separator, new Vector<String>());
		Vector<String[]> lastFilters = new Vector<>();
		for(String row : lastFiltersRows) {
			Vector<String> currRowFilters = getStringListFromString(StringWorker.trimToEmpty(row), innerSeparator, new Vector<String>());
			if(!currRowFilters.isEmpty()) {
				lastFilters.add(currRowFilters.toArray(new String[currRowFilters.size()]));
			}
		}
		return lastFilters;
	}



	public static <T> Map<String, T> getMapFromKeyList(List<String> keys, List<T> values, T defaultNullVal) {
		Map<String, T> map = new HashMap<>();

		int i = 0;
		for(String key : keys) {
			T value = i < values.size() ? values.get(i) : null;
			map.put(key, value != null ? value : defaultNullVal);
			i++;
		}

		return map;
	}

	public static Map<String, String> getStringMapFromString(String val, String separator, String innerSeparator, Map<String, String> defaultMap) {
		Map<String, String> map = new HashMap<>();
		if (val == null) {
			return map; // not in the file yet
		}
		try {
			for(String token : QuotedList.split(val, separator)) {
				String[] splittedKeyVal = StringWorker.isEmpty(token) ? new String[0] : token.split(StringWorker.trimToEmpty(innerSeparator));

				if(splittedKeyVal.length == 1) {
					map.put(StringWorker.trimToEmpty(splittedKeyVal[0]), "");

				} else if(splittedKeyVal.length == 2) {
					map.put(StringWorker.trimToEmpty(splittedKeyVal[0]), StringWorker.trimToEmpty(splittedKeyVal[1]));
				}
			}

		} catch (Exception e1) {
			logger.error(e1);
			return map;
		}

		return map;
	}

	public static ArrayList<String> getStringListFromString(String val, String separator, ArrayList<String> defaultList) {
		if (val == null) {
			return defaultList; // not in the file yet
		}
		ArrayList<String> list = new ArrayList<>();
		try {
			StringTokenizer tokenizerOpenedFiles = new StringTokenizer(val, separator);
			while(tokenizerOpenedFiles.hasMoreTokens()) {
				list.add(tokenizerOpenedFiles.nextToken());
			}

		} catch (Exception e1) {
			logger.error(e1);
			return defaultList;
		}

		return list;
	}

	public String listToString(List<String> loadedFiles) {
		return QuotedList.join(loadedFiles, ",");
	}

	public static String mapToString(Map<String, String> map) {
		String stringMap = "";

		if(map == null || map.isEmpty())
			return stringMap;

		List<String> entries = new ArrayList<>();
		for(Map.Entry<String, String> entry : map.entrySet()) {
			entries.add(entry.getKey() + SEPARATOR_INNER_DEFAULT + entry.getValue());
		}

		return QuotedList.join(entries, SEPARATOR_DEFAULT);
	}

	@Override
	public String toStringa() {
		List<Field> list = ReflectionUtils.retrieveAllFields(getClass());
		StringBuilder builder = new StringBuilder();
		for (Field i : list) {
			builder.append(i.toGenericString());
		}

		return builder.toString();
	};

	public Wini getIniFile() {
		return iniFile;
	}

	public Ini getIniReadFile() {
		return iniReadFile;
	}

	public void setIniReadFile(Ini iniReadFile) {
		this.iniReadFile = iniReadFile;
	}

	public void setIniFile(Wini iniFile) {
		this.iniFile = iniFile;
		known = stamp();
	}

	// Utility methods //

	 /**
     * parse font from a representing string
     */
    public static Font getFontFromString(String stringFont) {
    	return ConversionUtils.getFontFromString(stringFont);
    }

    /**
     * parse font from a representing string
     */
    public static Font getFontFromString(String stringFont, Font defaultFont) {
    	return ConversionUtils.getFontFromString(stringFont, defaultFont);
    }

    /**
     * return font in string format
     * @return
     */
    public static String getFontString(Font srcFont) {
    	return ConversionUtils.getFontString(srcFont);
    }

    /**
     * create color from String RGB separed with "-" representation (red-green-blue)
     */
    public static Color getRgbColorFromString(String color) {
    	return ConversionUtils.getColorFromRgbString(color);
    }

    /**
     * Convert color to string RGB
     */
    public static String getRgbString(Color sourceColor) {
    	return ConversionUtils.getRgbString(sourceColor, "-");
    }
}
