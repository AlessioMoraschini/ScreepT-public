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
package various.common.light.utility.log;

import static java.lang.System.out;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import various.common.light.files.FileWorker;
import various.common.light.om.ConsoleColours;
import various.common.light.utility.string.StringWorker.EOL;

/**
 * Logs through log4j when it is on the class path (found by reflection, so modules and plugins do not depend on it),
 * otherwise on the console and, if enabled, on a log file (a new file is started when it reaches its maximum size).
 * Logging is enabled by default.
 *
 * @author Alessio Moraschini
 */
public class SafeLogger {

	private static final String LOGGER_CLASS_NAME = "org.apache.log4j.Logger";

	private static final String ERROR = "ERROR: ";
	private static final String WARN = "WARNING: ";
	private static final String INFO = "INFO: ";
	private static final String DEBUG = "DEBUG: ";

	public static final int N_MEGABYTES_MAX_LOG_SIZE = 100;
	public static final long DEFAULT_MAX_LOG_SIZE_BYTES = 1024 * 1024 * N_MEGABYTES_MAX_LOG_SIZE;

	/** log4j methods, looked up once: "info/1" -> info(Object), "error/2" -> error(Object, Throwable) */
	private static final Map<String, Method> METHODS = new ConcurrentHashMap<String, Method>();
	private static volatile boolean missingLoggerReported = false;

	private final Object fileLock = new Object();
	private Object logger = null;
	private boolean loggerAvailable = false;
	private boolean flagWriteOnFile = false;
	private EOL logFileEol = null;
	private File logFile = null;
	private Class<?> instancerClass;
	private long maxLogSizeBytes = DEFAULT_MAX_LOG_SIZE_BYTES;
	private boolean loggerEnabled;

	public SafeLogger(Class<?> claSS) {
		this(claSS, true, null, false);
	}

	public SafeLogger(Class<?> claSS, boolean enabled) {
		this(claSS, enabled, null, false);
	}

	public SafeLogger(Class<?> claSS, boolean enabled, File logFile, boolean flagWriteOnFile) {
		reset(claSS);
		this.instancerClass = claSS;
		this.loggerEnabled = enabled;
		this.logFile = logFile;
		this.flagWriteOnFile = flagWriteOnFile;
		checkAndInitLogFile();
	}

	/** Takes the log4j logger of the class; without log4j the messages go to the console (reported once) */
	public void reset(Class<?> claSS) {
		try {
			Method getLogger = Class.forName(LOGGER_CLASS_NAME).getMethod("getLogger", Class.class);
			logger = getLogger.invoke(null, claSS);
			loggerAvailable = logger != null;
		} catch (Throwable throwable) {
			if (!missingLoggerReported) {
				missingLoggerReported = true;
				out.println("Cannot initialize logger! Logging on the console");
			}
			loggerAvailable = false;
		}
	}

	/** Calls method(msg) of log4j; false (and log4j no longer used) if it fails */
	public boolean invokeLoggerMethod(String method, String msg) {
		return invoke(method, msg, null, false);
	}

	/** Calls method(msg, throwable) of log4j; false (and log4j no longer used) if it fails */
	public boolean invokeLoggerMethod(String method, String msg, Throwable throwable) {
		return invoke(method, msg, throwable, true);
	}

	private boolean invoke(String method, String msg, Throwable throwable, boolean withThrowable) {
		try {
			String key = logger.getClass().getName() + '.' + method + (withThrowable ? "/2" : "/1");
			Method target = METHODS.get(key);
			if (target == null) {
				target = withThrowable ? logger.getClass().getMethod(method, Object.class, Throwable.class) : logger.getClass().getMethod(method, Object.class);
				METHODS.put(key, target);
			}
			if (withThrowable) {
				target.invoke(logger, msg, throwable);
			} else {
				target.invoke(logger, msg);
			}
			return true;
		} catch (Exception e) {
			e.printStackTrace();
			loggerAvailable = false;
			return false;
		}
	}

	public void info(String message) {
		log("info", INFO, message, null, false);
	}

	public void warn(String message) {
		log("warn", WARN, message, null, false);
	}

	public void warn(String message, Throwable throwable) {
		log("warn", WARN, message, throwable, true);
	}

	public void debug(Object obj) {
		debug(String.valueOf(obj));
	}

	public void debug(String message) {
		log("debug", DEBUG, message, null, false);
	}

	public void error(String message, Throwable throwable) {
		log("error", ERROR, message, throwable, true);
	}

	public void error(String message) {
		log("error", ERROR, message, null, false);
	}

	public void error(Throwable throwable) {
		log("error", ERROR, throwable == null ? "null" : throwable.getClass().getCanonicalName(), throwable, true);
	}

	/** To log4j if available; else (or if log4j fails) to the console, coloured, and to the log file, plain */
	private void log(String method, String level, String message, Throwable throwable, boolean withThrowable) {
		if (!loggerEnabled) {
			return;
		}
		if (loggerAvailable && logger != null && (withThrowable ? invokeLoggerMethod(method, message, throwable) : invokeLoggerMethod(method, message))) {
			return;
		}
		String preamble = " [" + getInstancerClassName() + "] ";
		if (throwable == null) {
			out.println(preamble + level + message);
			writeOnLogFile(preamble + level + message);
			return;
		}
		String head = level + message + ": " + throwable.getClass().getName();
		out.println(preamble + ConsoleColours.ANSI_RED + head + ConsoleColours.ANSI_YELLOW + getLinedThrowable(throwable) + ConsoleColours.ANSI_RESET);
		writeOnLogFile(preamble + head + getLinedThrowable(throwable));
	}

	public boolean isLoggerEnabled() {
		return loggerEnabled;
	}

	public void setLoggerEnabled(boolean loggerEnabled) {
		this.loggerEnabled = loggerEnabled;
	}

	public Object getLogger() {
		return logger;
	}

	public boolean isLoggerAvailable() {
		return loggerAvailable;
	}

	/** false: console (and file) even if log4j is there, for example before log4j is configured */
	public void setLoggerAvailable(boolean loggerAvailable) {
		this.loggerAvailable = loggerAvailable;
	}

	/** Message and stack trace, one frame per line */
	static String getLinedThrowable(Throwable e) {
		StringBuilder builder = new StringBuilder();
		builder.append("\n:").append(e.getMessage()).append('\n');
		for (StackTraceElement element : e.getStackTrace()) {
			builder.append("\n   ").append(element.getClassName())
					.append(" : ").append(element.getMethodName())
					.append(" : Line N\u00b0").append(element.getLineNumber())
					.append(" : File=").append(element.getFileName());
		}
		return builder.toString();
	}

	public void setFlagWriteOnFile(boolean flagWriteOnFile) {
		this.flagWriteOnFile = flagWriteOnFile;
	}

	/** @param considerFlag true: also the flag that enables writing on file must be on */
	public boolean canWriteOnFile(boolean considerFlag) {
		File file = logFile;
		boolean writable = file != null && file.isFile() && file.canWrite();
		return considerFlag ? flagWriteOnFile && writable : writable;
	}

	private void writeOnLogFile(String string) {
		if (!canWriteOnFile(true)) {
			return;
		}
		synchronized (fileLock) {
			if (logFile.length() >= maxLogSizeBytes) {
				createAndUseNewLogFile();
			}
			FileWorker.appendStringToFile((logFileEol != null ? logFileEol.eol : EOL.LF.eol) + string, logFile, true, logFileEol);
		}
	}

	private String getInstancerClassName() {
		return instancerClass != null ? instancerClass.getCanonicalName() : "";
	}

	private void checkAndInitLogFile() {
		if (logFile != null && !logFile.exists()) {
			FileWorker.appendStringToFile("", logFile, true, logFileEol);
		}
	}

	/** The full log file is kept; the next messages go to a new one, name(1).ext, name(2).ext... */
	private boolean createAndUseNewLogFile() {
		File newFile = FileWorker.renameJavaObjFile(logFile);
		try {
			newFile.createNewFile();
		} catch (IOException e) {
			e.printStackTrace();
			return false;
		}
		logFile = newFile;
		return true;
	}

	/** Maximum size of a log file (fallback logging) before a new one is started */
	void setMaxLogSizeBytes(long maxLogSizeBytes) {
		this.maxLogSizeBytes = maxLogSizeBytes;
	}

	public File getLogFile() {
		return logFile != null ? new File(logFile.getAbsolutePath()) : null;
	}

	public void setLogFile(File logFile) {
		synchronized (fileLock) {
			this.logFile = logFile;
			checkAndInitLogFile();
		}
	}

	public void setLogFileEol(EOL logFileEol) {
		this.logFileEol = logFileEol;
	}
}
