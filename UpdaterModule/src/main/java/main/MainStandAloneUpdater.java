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
package main;

import updater.signing.UpdateTrust;
import updater.signing.AppIntegrity;
import updater.signing.DownloadedUpdate;
import updater.signing.SecurityPolicy;
import updater.signing.ReleaseSigner;
import updater.signing.UploadSigner;
import various.common.light.i18n.I18n;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.apache.commons.io.FileUtils;
import org.ini4j.Wini;

import main.om.PropertiesDTO;
import various.common.light.files.CustomFileFilters;
import various.common.light.files.FileVarious;
import various.common.light.files.FileWorker;
import various.common.light.files.ZipWorker;
import various.common.light.gui.UpdateProgressPanel;
import various.common.light.gui.dialogs.msg.JOptionHelper;
import various.common.light.network.ftp.FtpDumper;
import various.common.light.network.progress.UploadAction;
import various.common.light.network.utils.DownloadUtils;
import various.common.light.utility.hash.ChecksumHasher;
import various.common.light.utility.hash.HashingFunction;
import various.common.light.utility.log.SafeLogger;
import various.common.light.utility.properties.PropertiesManager;
import various.common.light.utility.string.StringWorker;
import various.common.light.utility.string.StringWorker.EOL;

public class MainStandAloneUpdater {

	public static SafeLogger logger = new SafeLogger(MainStandAloneUpdater.class);

	public static final String CMD_FLAG_GENERATE_HASHES = "-generateHashes";
	public static final String CMD_FLAG_ZIP_FOLDERS = "-zipFolders";
	public static final String CMD_FLAG_ZIP_FOLDERS_EXCL_PARENT = "-excludeParent";
	public static final String CMD_FLAG_MAIN_RELEASE = "-mainRelease";
	public static final String CMD_FLAG_UPLOAD_FTP = "-uploadFtpUpdates";

	public static final String UPDATER_LOG_FILE_NAME = "updater_history";
	public static final String UPDATER_LOG_FILE = "./" + UPDATER_LOG_FILE_NAME + ".log";

	public static final File CURRENT_DIR = new File(System.getProperty("user.dir"));
	public static final String THIS_JAR_PATH = "updater.jar";

	// Main application update static named files
	public static final String MAIN_LAUNCHER_JAR = "ScreepT_Launcher.jar";
	public static final String MAIN_APP_PROPERTIES_PATH = "resourcesFilePathsMappings.properties";

	// Other functionalities
	public static final String FTP_PROPERTIES_FILE = "FTP.properties";
	public static String UPDATES_PROPERTIES_FILE = "manifest.properties";

	// Properties file keys
	public final static String KEY_DEFAULT_LAUNCHER_INI_PATH = "DEFAULT_LAUNCHER_INI_PATH";
	private static final String KEY_ROOT_FILES_UPDATES_DIR = "ROOT_DIR_APP_FILES";
	private static final String LICENSES_DIR = "Libraries_licenses";
	private static final String KEY_FOLDER_ZIP_TO_ELABORATE = "RELEASE_FOLDER-OR-ZIP_TO_ELABORATE";
	private static final String KEY_FOLDERS_TO_SKIP = "FOLDERS_TO_SKIP";
	private static final String KEY_FOLDERS_TO_KEEP = "FOLDERS_TO_KEEP";


	private static final JOptionHelper dialogHelper = new JOptionHelper(null);
	public static final HashingFunction downloadsHashFunc = HashingFunction.SHA512;
	/**
	 * This is main application updater module, runnable as main class of updater.jar
	 * @param args -> args[0]= mainApplication jar ; args[1]=  updates extracted folder
	 */
	public static void main(String[] args) {

		try {
			logger.setLogFileEol(null);
			logger.setLogFile(new File(UPDATER_LOG_FILE));
			logger.setFlagWriteOnFile(true);
			// every run starts with a header in updater_history.log: date, time and arguments (the log is written in DEBUG)
			logger.debug("===== updater run " + new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new java.util.Date()) + " args=" + java.util.Arrays.toString(args) + " =====");
			FileWorker.logger = new SafeLogger(FileWorker.class, true, logger.getLogFile(), true);
			ZipWorker.logger = new SafeLogger(ZipWorker.class, true, logger.getLogFile(), true);
			DownloadUtils.logger = new SafeLogger(DownloadUtils.class, true, logger.getLogFile(), true);
			FtpDumper.logger = new SafeLogger(FtpDumper.class, true, logger.getLogFile(), true);
			ChecksumHasher.logger = new SafeLogger(ChecksumHasher.class, true, logger.getLogFile(), true);
			PropertiesManager.logger = new SafeLogger(PropertiesManager.class, true, logger.getLogFile(), true);

			logger.info("\n###############################################################" + EOL.defaultEol.eol +
					"# updater.jar - Starting - " + new Date().toString() + EOL.defaultEol.eol +
					"###############################################################" + EOL.defaultEol.eol);

			mainArgsOrhcestrator(args);

		} catch (Exception e) {
			signalErrorAndExit1(e);
		}
	}

	private static void mainArgsOrhcestrator(String[] args) {

		if (args[0].trim().contains(CMD_FLAG_ZIP_FOLDERS)) {
			logger.info("\n\n\n******************************************************"
					+ "\n* ZipFolders detected:   -zipFolders  *"
					+ "\n*  Use -zipFolders" + CMD_FLAG_ZIP_FOLDERS_EXCL_PARENT + " to skip parent folder inside zip *"
					+ "\n******************************************************/\n\n");

			@SuppressWarnings("unused")
			List<File> zippedOutput = zipFolders(args);
		}

		if (args[0].trim().contains(CMD_FLAG_GENERATE_HASHES)) {

			List<File> toUpload = new ArrayList<>();

			if (args[0].trim().contains(CMD_FLAG_UPLOAD_FTP)) {
				signAppOrStop(args);
			}

			if (args[0].trim().contains(CMD_FLAG_MAIN_RELEASE)) {
				logger.info("\n\n\n******************************************************"
						+ "\n* MainRelease detected: -generateHashes-mainRelease  *"
						+ "\n******************************************************/\n\n");
				/** Usage -> generateHashes(mainRelease) function: java -jar updater.jar -generateHashes-mainRelease true manifest.properties**/
				toUpload = mainGenerateReleaseHashed(args);

			} else {
				logger.info("\n\n\n*******************************************"
						+ "\n* Hash updates detected: -generateHashes  *"
						+ "\n*******************************************/\n\n");
				/********************************************************************************************************
				 * 	Usage -> generateHashes function: java -jar updater.jar -generateHashes true manifest.properties
				 ********************************************************************************************************/
				toUpload = mainGenerateUpdatesHashed(args);
			}

			if(args[0].trim().contains(CMD_FLAG_UPLOAD_FTP)) {

				logger.info("\n\n\n*******************************************"
						+ "\n* Upload flag detected: -uploadFtpUpdates *"
						+ "\n*******************************************/\n\n");
				/********************************************************************************************************
				 * Function A.1: "-generateHashes-uploadFtpUpdates" (reads ftp properties from FTP_PROPERTIES file)
				 * 	Usage -> generateHashes function:
				 *
				 * java -jar updater.jar -generateHashes-uploadFtpUpdates true manifest.properties
				 * java -jar updater.jar -generateHashes-uploadFtpUpdates-mainRelease true manifest.properties
				 ********************************************************************************************************/
				mainUploadUpdatesViaFTP(toUpload);
				if (!args[0].trim().contains(CMD_FLAG_MAIN_RELEASE)) {
					try {
						new UploadSigner().rememberPublishedKeys();
					} catch (IOException e) {
						logger.error("Cannot remember the published keys", e);
					}
				}
			}

			signalOKAndExit0();

		} else {

			logger.info("\n\n\n****************************"
					+ "\n* App embedded Update detected   *"
					+ "\n****************************/\n\n");
			/**********************************************************************************************************
			 * Function B: update ScreepT
			 * Usage -> update ScreepT function: java -jar updater.jar updater.jar UPDATES/updates ScreepT_0.9.5.jar
			 **********************************************************************************************************/
			mainUpdateScreepT(args);
		}
	}

	private static void mainUpdateScreepT(String[] args) {

		PropertiesManager resourcesFilePathsMappings = new PropertiesManager(MAIN_APP_PROPERTIES_PATH);

		final File updaterJar = new File(args[0]).getAbsoluteFile();
		final File updatesFolder = new File(args[1]).getAbsoluteFile();
		final File newJar = new File(args[2]).getAbsoluteFile();

		// ScreepTVx.x/application/
		File generalApplicationFolder = new File("").getAbsoluteFile();
		// ScreepTVx.x/
		File mainRootDirectory = generalApplicationFolder.getParentFile();

		UpdateProgressPanel updateProgressMonitor = null;
		try {
			if(!validateUpdatesFolder(updaterJar, updatesFolder, newJar)) {
				launchJar(MAIN_LAUNCHER_JAR);
			}

			File oldJar = getOldJar(resourcesFilePathsMappings);

			if(updaterJar.exists() && updaterJar.isFile() && updatesFolder.exists() && updatesFolder.isDirectory()){

				// Current files backup - ask to user
				boolean proceed = false;
				do {
					Integer choice = dialogHelper.yesNoOrCanc(backupQuestionHtml(), "Backup current Version files?");

					if (JOptionHelper.OK == choice) {
						boolean validDirectory = true;
						do {
							File destBackupDir = FileVarious.directoRead(null, "Select a backup destination, or proceed without backup. A unique \"ScreepT_updater_backup\" folder will be created in the specified destination.", new File(System.getProperty("user.home")));
							if (destBackupDir != null && destBackupDir.exists()) {
								destBackupDir = new File(destBackupDir.getCanonicalPath() + File.separator + "ScreepT_updater_backup");
								destBackupDir = FileWorker.renameJavaObjFile(destBackupDir);
								FileWorker.copyDirectoryContents(mainRootDirectory, destBackupDir);
							} else {
								validDirectory = !dialogHelper.yesOrNo(I18n.fmt("msg.backup_dest_invalid_q", destBackupDir), I18n.t("msg.backup_dest_invalid_title"));
							}
						} while (!validDirectory);
					}

					if (JOptionHelper.CANC == choice) {
						if(dialogHelper.yesOrNo(I18n.t("msg.exit_update_q"), I18n.t("msg.exit_procedure_title"))) {
							launchJar(MAIN_LAUNCHER_JAR);
						}
					} else {
						proceed = true;
					}

				} while(!proceed);

				// Proceed with update
				updateProgressMonitor = new UpdateProgressPanel(true, true);
				updateProgressMonitor.update(30, "Copying new files...");

				PropertiesDTO backupProperties = getPropertiesToKeep(resourcesFilePathsMappings);

				try {
					Thread.sleep(2000);
				} catch (Exception e1) {
					logger.error("", e1);;
				}

				// replace existing files matching with updates (don't touch user personal files)
				String msg = "Copying content of " + updatesFolder + " into " + generalApplicationFolder;
				updateProgressMonitor.update(70, msg, true);
				logger.info(msg);
				java.util.Set<String> previousProgramFiles = AppIntegrity.listed(generalApplicationFolder);
				copyUntilComplete(updatesFolder, generalApplicationFolder); // also the files of the folder above: one version or the other, never half
				// at once: if the PC stops between the two, the launcher looks for a jar that is not of the installed version and refuses to start
				boolean newJarIsStarted = saveNewJarRef(resourcesFilePathsMappings, newJar);
				try {
					if (newJarIsStarted) { // among the leftovers there is the old jar
						AppIntegrity.removeLeftovers(generalApplicationFolder, previousProgramFiles);
					}
				} catch (IOException e) {
					logger.error("Cannot remove program files of the previous version", e);
				}

				removeOldLicenses(new File(new File(updatesFolder, KEY_ROOT_FILES_UPDATES_DIR), LICENSES_DIR), new File(mainRootDirectory, LICENSES_DIR));

				logger.info("Updating configuration...");
				updateProgressMonitor.update(85, 100, "Updating configuration...");
				restorePropertiesToKeep(backupProperties, MAIN_APP_PROPERTIES_PATH);

				// same name (update to the very same version): deleting it would remove the new jar just copied
				if (!newJarIsStarted) {
					logger.error("the launcher still starts the old jar: not deleted");
				} else if (oldJar != null && !oldJar.getName().equals(newJar.getName())) {
					logger.info("deleting old jar...");
					FileUtils.deleteQuietly(oldJar);
				} else {
					logger.info("old jar has the same name of the new one: not deleted");
				}

				logger.info("Completed!");
				updateProgressMonitor.update(100, "Completed! Restarting ScreepT...", true);

			} else {
				String fileData = "UpdaterJar => "+updaterJar+"; updates folder => "+updatesFolder;
				dialogHelper.error(I18n.fmt("msg.updates_not_found", fileData), I18n.t("msg.updates_not_found_title"));
			}

			launchJar(MAIN_LAUNCHER_JAR);

		} catch (Throwable e) {

			dialogHelper.errorScroll(I18n.fmt("msg.cannot_update_error", e.getClass()), e.getClass().getCanonicalName(), e);
			logger.error(e.getClass().getCanonicalName(), e);

			try {
				launchJar(MAIN_LAUNCHER_JAR);
			} catch (IOException e1) {
				logger.error(e.getClass().getCanonicalName(), e);
			}

		} finally {
			if (updateProgressMonitor != null) {
				updateProgressMonitor.forceClose();
			}
			logger.info("Exiting updater. Bie bie ;)");
			System.exit(0);
		}
	}

	/**
	 * The licenses shown are those of the installed version: the files the update does not have belong to libraries no
	 * longer used. An update without licenses changes nothing.
	 */
	static void removeOldLicenses(File updated, File installed) {
		if (!updated.isDirectory() || !installed.isDirectory() || FileUtils.listFiles(updated, null, true).isEmpty()) {
			return;
		}
		for (File license : FileUtils.listFiles(installed, null, true)) {
			String path = installed.toPath().relativize(license.toPath()).toString();
			if (!new File(updated, path).isFile()) {
				logger.info("License no longer used: " + path + ", deleted: " + FileUtils.deleteQuietly(license));
			}
		}
	}

	/** A file in use (another ScreepT open, antivirus) must not leave half of the new version installed: the user frees it and retries */
	private static void copyUntilComplete(File from, File to) throws IOException {
		while (true) {
			try {
				installAllOrNothing(from, to);
				return;
			} catch (IOException e) {
				logger.error("Update not copied completely", e);
				if (!dialogHelper.yesOrNo(I18n.fmt("msg.update_copy_retry_q", e.getMessage()), I18n.t("msg.update_copy_retry_title"))) {
					throw e;
				}
			}
		}
	}

	/**
	 * Every new file is first copied beside (a full disk stops here, nothing is touched yet), then takes its place while the old one is put
	 * aside. If one cannot, the old files go back: who gives up keeps the previous version working, not a mix of two.
	 *
	 * @param to the application folder: what is in {@value #KEY_ROOT_FILES_UPDATES_DIR} goes in the one that contains it
	 */
	static void installAllOrNothing(File from, File to) throws IOException {
		File work = new File(from.getAbsoluteFile().getParentFile(), from.getName() + ".install");
		File staged = new File(work, "new");
		File previous = new File(work, "previous");
		putBack(previous, to, oldFilesNotBack);
		oldFilesNotBack = false;
		FileWorker.deleteDirContentInclRoot(work);
		List<File[]> done = new ArrayList<>();
		try {
			FileWorker.copyDirectoryContents(from, staged);
			Patience patience = new Patience(FREE_FILES_TOTAL_MILLIS); // an antivirus holds one after the other
			List<File> files = FileWorker.getAllContent(staged, various.common.light.files.CustomFileFilters.ALL_FOUND);
			java.util.Set<String> checked = new java.util.HashSet<>(AppIntegrity.listed(staged)); // the names in the signed lists, new and old
			checked.addAll(AppIntegrity.listed(to));
			java.util.function.ToIntFunction<File> turn = file -> turn(staged.toPath().relativize(file.toPath()).toString(), checked);
			files.sort(java.util.Comparator.comparingInt(turn));
			List<File[]> last = new ArrayList<>();
			for (File file : files) {
				String path = staged.toPath().relativize(file.toPath()).toString();
				File target = target(to, path);
				if (target.isFile() && sameContent(file, target)) {
					continue;
				}
				File old = target.exists() ? new File(previous, path) : null;
				boolean needed = turn.applyAsInt(file) > 0 || isProgram(target);
				try {
					target.getParentFile().mkdirs();
					if (old != null) {
						FileWorker.keepPermissions(target, file); // ScreepT.sh must still be executable
						old.getParentFile().mkdirs();
						if (needed) {
							copyAside(target, old, patience);
						} else {
							putAside(target, old, patience);
						}
					}
					if (needed) {
						flush(file);
					}
					if (turn.applyAsInt(file) > 0) {
						last.add(new File[] { file, target, old });
						continue;
					}
					done.add(new File[] { target, old });
					if (needed) {
						replace(file, target, patience);
					} else {
						put(file, target, patience);
					}
				} catch (IOException e) {
					throw notCopied(path, e);
				}
			}
			for (File[] one : last) { // all ready: one after the other, without slow steps between them
				done.add(new File[] { one[1], one[2] });
				try {
					replace(one[0], one[1], patience);
				} catch (IOException e) {
					throw notCopied(staged.toPath().relativize(one[0].toPath()).toString(), e);
				}
			}
		} catch (Throwable e) { // also without memory
			boolean allBack = true;
			for (int i = done.size() - 1; i >= 0; i--) {
				File target = done.get(i)[0], old = done.get(i)[1];
				try {
					if (old != null && target.isFile() && sameContent(old, target)) {
						continue; // it was only copied aside
					}
					if (old != null) {
						put(old, target, new Patience(FREE_FILES_MILLIS));
					} else if (target.exists()) { // deleteIfExists fails on Linux when the parent is a file
						java.nio.file.Files.delete(target.toPath());
					}
				} catch (IOException | RuntimeException lost) {
					allBack = false;
					oldFilesNotBack = true;
					logger.error("The previous file is still in " + old + ", not in " + target, lost);
				}
			}
			FileWorker.deleteDirContentInclRoot(allBack ? work : staged); // on a full disk every byte counts
			throw e;
		}
		FileWorker.deleteDirContentInclRoot(work);
	}

	private static IOException notCopied(String path, IOException e) {
		return new IOException("Not copied: " + path + " (" + e.getMessage() + ")", e);
	}

	/**
	 * If the PC stops in the middle, what starts next must offer the update again: the version is written in the properties, so they
	 * are the last. Just before, and close together, the files the start checks, and the signed list they are checked against.
	 */
	private static int turn(String path, java.util.Set<String> checked) {
		if (path.equals(MAIN_APP_PROPERTIES_PATH)) {
			return 3;
		}
		return path.startsWith(AppIntegrity.FILE_NAME) ? 2 : path.equals(MAIN_LAUNCHER_JAR) || checked.contains(path.replace(File.separatorChar, '/')) ? 1 : 0;
	}

	/** @return false also when it cannot be read: who replaces it waits, or tells which file it is */
	private static boolean sameContent(File a, File b) {
		try {
			return FileUtils.contentEquals(a, b);
		} catch (IOException e) {
			return false;
		}
	}

	private static File target(File to, String path) {
		java.nio.file.Path relative = java.nio.file.Paths.get(path);
		return relative.getNameCount() > 1 && relative.startsWith(KEY_ROOT_FILES_UPDATES_DIR)
				? new File(to.getAbsoluteFile().getParentFile(), relative.subpath(1, relative.getNameCount()).toString())
				: new File(to, path);
	}

	/** The last try could not put all the old files back: until they are, the ones put aside are the only ones */
	private static boolean oldFilesNotBack;

	/**
	 * What a try that was interrupted left put aside can be the only copy of an installed file
	 *
	 * @param all also over the files that are there: not after the PC stopped, because meanwhile they can have changed
	 */
	private static void putBack(File previous, File to, boolean all) throws IOException {
		if (!previous.isDirectory()) {
			return;
		}
		for (File old : FileWorker.getAllContent(previous, various.common.light.files.CustomFileFilters.ALL_FOUND)) {
			File target = target(to, previous.toPath().relativize(old.toPath()).toString());
			if (!target.exists() || all && !sameContent(old, target)) {
				target.getParentFile().mkdirs();
				try {
					whenFree(() -> replaceWithCopy(old, target), new Patience(FREE_FILES_MILLIS));
				} catch (IOException e) {
					throw notCopied(target.getName(), e);
				}
			}
		}
	}

	/** How long to wait for files that the ScreepT just closed, or an antivirus, still keeps in use */
	static long FREE_FILES_MILLIS = 5000;
	/** In all: with many files in use the user is asked, not left waiting */
	static final long FREE_FILES_TOTAL_MILLIS = 60000;

	/** A file open in another program (a log) often cannot be moved, but it can be copied and written in place. Not a program: who runs it would break */
	private static boolean isProgram(File file) {
		return file.getName().toLowerCase(java.util.Locale.ROOT).matches(".*\\.(jar|exe|dll|bat|sh|cmd|command)");
	}

	private static void putAside(File file, File old, Patience patience) throws IOException {
		try {
			move(file, old, patience);
		} catch (IOException e) {
			if (isProgram(file)) {
				throw e;
			}
			FileUtils.copyFile(file, old);
		}
	}

	/**
	 * Without these files nothing starts, and an empty properties file is made where it is missing: if the PC stops between the old and
	 * the new one there must always be one of the two. So the old one stays in its place, and the new one replaces it in one step.
	 */
	private static void copyAside(File file, File old, Patience patience) throws IOException {
		whenFree(() -> FileUtils.copyFile(file, old), patience);
		flush(old);
		FileWorker.keepPermissions(file, old);
		if (!file.canWrite()) {
			file.setWritable(true); // Windows does not replace a read only file
		}
	}

	/** In one step, and never written in place: if it cannot, the old file is still there, whole */
	private static void replace(File file, File target, Patience patience) throws IOException {
		whenFree(() -> {
			try {
				java.nio.file.Files.move(file.toPath(), target.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE);
			} catch (java.nio.file.AtomicMoveNotSupportedException otherDisk) { // the folder is a link
				replaceWithCopy(file, target);
			}
		}, patience);
	}

	/** The copy is made beside, and takes the place of the other in one step */
	private static void replaceWithCopy(File file, File target) throws IOException {
		File beside = new File(target.getPath() + ".new");
		try {
			FileUtils.copyFile(file, beside);
			flush(beside);
			FileWorker.keepPermissions(file, beside);
			java.nio.file.Files.move(beside.toPath(), target.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE);
		} finally {
			beside.delete();
		}
	}

	/** On the disk, not only in its cache: without power a file just renamed can be empty */
	private static void flush(File file) {
		try (java.nio.channels.FileChannel channel = java.nio.channels.FileChannel.open(file.toPath(), java.nio.file.StandardOpenOption.WRITE)) {
			channel.force(true);
		} catch (IOException e) {
			logger.warn("This disk cannot be told to write at once: " + file, e);
		}
	}

	private static void put(File file, File target, Patience patience) throws IOException {
		try {
			move(file, target, patience);
		} catch (IOException e) {
			if (isProgram(target)) {
				throw e;
			}
			FileUtils.copyFile(file, target);
		}
	}

	private static void move(File from, File to, Patience patience) throws IOException {
		whenFree(() -> {
			try {
				java.nio.file.Files.move(from.toPath(), to.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE);
			} catch (java.nio.file.AtomicMoveNotSupportedException otherDisk) {
				java.nio.file.Files.move(from.toPath(), to.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			}
		}, patience);
	}

	private interface FileAction {
		void run() throws IOException;
	}

	/** The time left to wait for files in use: only the waiting counts, not the work of a slow disk */
	private static final class Patience {
		private long left;

		Patience(long millis) {
			left = millis;
		}
	}

	private static void whenFree(FileAction action, Patience patience) throws IOException {
		long deadline = System.currentTimeMillis() + Math.min(FREE_FILES_MILLIS, patience.left);
		while (true) {
			try {
				action.run();
				return;
			} catch (IOException e) {
				if (System.currentTimeMillis() >= deadline) {
					throw e;
				}
				try {
					Thread.sleep(250);
					patience.left -= 250;
				} catch (InterruptedException stop) {
					Thread.currentThread().interrupt();
					throw e;
				}
			}
		}
	}

	/** The question before the update: a narrow, wrapped text (as one line it filled the whole screen) */
	static String backupQuestionHtml() {
		return "<html><body style='width:320px'>"
				+ "<b>ScreepT will be updated.</b><br>"
				+ "Do you want to back up the current installation first?<br><br>"
				+ "The update does not touch your personal files, but you can back up the whole ScreepT folder before updating."
				+ "</body></html>";
	}

	private static ArrayList<File> mainGenerateUpdatesHashed(String[] args) {

		Boolean createUpdatesZip = Boolean.valueOf(args[1]);
		UPDATES_PROPERTIES_FILE = args[2];
		PropertiesManager manifestProps = new PropertiesManager(UPDATES_PROPERTIES_FILE);

		File updatesDir = new File("updates");
		// Only for updates folder -> zip folder into current one
		if(createUpdatesZip && updatesDir.isDirectory() && updatesDir.exists()) {
			try {
				zipOrFail(updatesDir, true);
			} catch (Exception e) {
				signalErrorAndExit1(e);
			}
		}

		ArrayList<File> toUpload = new ArrayList<>();
		toUpload.add(new File(UPDATES_PROPERTIES_FILE));
		for(File curr : CURRENT_DIR.listFiles()) {

			if (curr.isFile() &&
				!curr.getName().endsWith(".bat") &&
				!curr.getName().endsWith(".log") &&
				!curr.getName().equals(UPDATES_PROPERTIES_FILE) &&
				!curr.getName().equals(FTP_PROPERTIES_FILE) &&
				!curr.getName().endsWith(UpdateTrust.SIGNATURE_SUFFIX)) {

				try {
					String hash = publishedHash(curr);
					manifestProps.saveCommentedProperty(curr.getName(), hash);
					manifestProps.readFromFile();
					if(!manifestProps.getProperty(curr.getName(), "").equals(hash)) {
						new JOptionHelper(null).warn("Hash control not passed: check properties for " + curr.getName(), "Hash not matching");
					} else {
						toUpload.add(curr);
					}
				} catch (Throwable e) {
					signalErrorAndExit1(e);
				}
			}

		}

		return toUpload;
	}

	/** The hash that goes in the manifest. A file that cannot be read stops here: with an empty hash everybody would refuse the update */
	static String publishedHash(File file) throws Exception {
		return ChecksumHasher.getReadableFileHash(file, downloadsHashFunc, updater.UpdatesManager.READ_WAIT_MILLIS);
	}

	/** The zip of the folder in the current one; an incomplete zip (null) stops here, before it is hashed and uploaded */
	static File zipOrFail(File folder, boolean excludeParent) throws IOException {
		File zip = ZipWorker.zipFolder(folder.getAbsolutePath(), CURRENT_DIR, true, excludeParent);
		if(zip == null) {
			throw new IOException("Cannot zip the whole folder: " + folder);
		}
		return zip;
	}

	private static List<File> zipFolders(String[] args) {

		boolean excludeParent = args[0].contains(CMD_FLAG_ZIP_FOLDERS + CMD_FLAG_ZIP_FOLDERS_EXCL_PARENT);
		UPDATES_PROPERTIES_FILE = args[2];

		logger.info("Src: " + CURRENT_DIR);

		File[] subFolders = CURRENT_DIR.listFiles(CustomFileFilters.customTypeFilter(CustomFileFilters.DIR_ONLY));
		List<File> zippedFolders = new ArrayList<>();
		List<File> zipErrorFolders = new ArrayList<>();

		List<File> foldersToSkip = new PropertiesManager(UPDATES_PROPERTIES_FILE).getFileList(KEY_FOLDERS_TO_SKIP, ",", true);
		List<File> foldersToKeep = new PropertiesManager(UPDATES_PROPERTIES_FILE).getFileList(KEY_FOLDERS_TO_KEEP, ",", true);

		if(subFolders != null) {
			for (File folder : subFolders) {

				boolean toKeep = FileVarious.containedInList(foldersToKeep, folder);
				boolean toSkip = FileVarious.containedInList(foldersToSkip, folder);
				if(!toKeep && toSkip)
					continue;

				if(!foldersToKeep.isEmpty() && !toKeep)
					continue;


				try {
					// zip the wanted folder and place the zipped file into current directory
					logger.info("Zipping Src folder: " + folder.getAbsolutePath());
					zippedFolders.add(zipOrFail(folder, excludeParent));
					logger.info("Src folder zipped! Result file is: " + folder.getAbsolutePath());

				} catch (Exception e) {
					logger.error("Cannot zip folder: " + folder, e);
					zipErrorFolders.add(folder);
				}
			}

			logger.info("Zip completed. Zipped folders are: \n" + FileVarious.getStringFromFiles(zippedFolders, EOL.getOsBasedEOL().eol));
			logger.info("Zip completed. Zip-failed folders are: \n" + FileVarious.getStringFromFiles(zipErrorFolders, EOL.getOsBasedEOL().eol));

		} else {
			logger.warn("No folder to zip found inside: " + CURRENT_DIR);
		}

		if(!zipErrorFolders.isEmpty() && !dialogHelper.yesOrNo(I18n.t("msg.folders_not_zipped_q"))) {
			signalErrorAndExit1(new Exception(
					FileVarious.getStringFromFiles(zipErrorFolders, EOL.getOsBasedEOL().eol)));
		}

		return zippedFolders;
	}

	private static List<File> mainGenerateReleaseHashed(String[] args) {

		Boolean createUpdatesZip = Boolean.valueOf(args[1]);
		UPDATES_PROPERTIES_FILE = args[2];

		File releaseFolderOrZip = new File(new PropertiesManager(FTP_PROPERTIES_FILE).getProperty(KEY_FOLDER_ZIP_TO_ELABORATE));
		logger.info("Src: " + releaseFolderOrZip.getAbsolutePath());

		// Only for folder to be zipped -> zip folder into current one
		if(createUpdatesZip && releaseFolderOrZip.isDirectory() && releaseFolderOrZip.exists()) {
			try {
				// zip the wanted folder and place the zipped file into current directory
				logger.info("Zipping Src folder: " + releaseFolderOrZip.getAbsolutePath());
				releaseFolderOrZip = zipOrFail(releaseFolderOrZip, true);
				logger.info("Src folder zipped! Result file is: " + releaseFolderOrZip.getAbsolutePath());
			} catch (Exception e) {
				signalErrorAndExit1(e);
			}
		}

		ArrayList<File> toUpload = new ArrayList<>();

		File updaterJarFile = new File(THIS_JAR_PATH);
		if (updaterJarFile.exists()) {
			toUpload.add(updaterJarFile);
		}

		if(releaseFolderOrZip != null && releaseFolderOrZip.isFile() && StringWorker.trimToEmpty(releaseFolderOrZip.getName()).endsWith(".zip")) {

			try {
				PropertiesManager manifestProps = new PropertiesManager(UPDATES_PROPERTIES_FILE);

				if (updaterJarFile.exists()) {
					String updaterHash = publishedHash(updaterJarFile);
					manifestProps.saveCommentedProperty(THIS_JAR_PATH, updaterHash);
				}
				String hash = publishedHash(releaseFolderOrZip);
				manifestProps.saveCommentedProperty(releaseFolderOrZip.getName(), hash);
				manifestProps.saveAllProperties();
				manifestProps.readFromFile();
				if (!manifestProps.getProperty(releaseFolderOrZip.getName(), "").equals(hash)) {
					new JOptionHelper(null).warn(
							"Hash control not passed: check properties for " + releaseFolderOrZip.getName(), "Hash not matching");
				} else {
					toUpload.add(releaseFolderOrZip);
				}
			} catch (Throwable e) {
				signalErrorAndExit1(e);
			}
		}

		toUpload.add(new File(UPDATES_PROPERTIES_FILE));

		return toUpload;
	}


	////////////////////// JAR METHODS //////////////////////////

	private static File getOldJar(PropertiesManager resourcesFilePathsMappings) {
		try {
			String DEFAULT_LAUNCHER_INI_PATH = resourcesFilePathsMappings.getProperty(MainStandAloneUpdater.KEY_DEFAULT_LAUNCHER_INI_PATH, "LAUNCHER/Launcher_Configuration.ini");
			Wini iniLauncherConfig = new Wini(new File(DEFAULT_LAUNCHER_INI_PATH));
			String oldJarName = iniLauncherConfig.get("APPLICATION_OPTIONS", "jarToLaunch");
			return (oldJarName != null) ? new File(oldJarName) : null;
		} catch (Exception e) {
			logger.error("Cannot retrieve old jar", e);
			return null;
		}
	}

	/** @return false if the launcher still starts the old jar */
	private static boolean saveNewJarRef(PropertiesManager resourcesFilePathsMappings, File newJar) {
		try {
			String DEFAULT_LAUNCHER_INI_PATH = resourcesFilePathsMappings.getProperty(MainStandAloneUpdater.KEY_DEFAULT_LAUNCHER_INI_PATH, "LAUNCHER/Launcher_Configuration.ini");
			new File(DEFAULT_LAUNCHER_INI_PATH).setWritable(true);
			Wini iniLauncherConfig = new Wini(new File(DEFAULT_LAUNCHER_INI_PATH));

			iniLauncherConfig.put("APPLICATION_OPTIONS", "jarToLaunch", newJar.getName());
			FileWorker.saveSafely(iniLauncherConfig.getFile(), iniLauncherConfig::store);
			return true;
		} catch (Exception e) {
			logger.error("Cannot save new jar reference", e);
			return false;
		}
	}

	private static void launchJar(String launcherPath) throws IOException {

		logger.info("Launching main jar!");
		various.common.light.utility.OwnJava.start("-jar", launcherPath);

		System.exit(0);
	}

	/**
	 * Updates Hashes vaildation
	 */
	private static boolean validateUpdatesFolder(File updaterJar, File updatesFolder, File newJar) {
		if(!updaterJar.exists() || !updatesFolder.exists()) {
			return true; // nothing to install: reported by the caller
		}
		String version = SecurityPolicy.stricter(MainStandAloneUpdater.class.getPackage().getImplementationVersion(), SecurityPolicy.versionOfJar(newJar.getName()));
		String problem = DownloadedUpdate.problem(updaterJar, updatesFolder, SecurityPolicy.isOfficial(version));
		if(problem == null) {
			return true;
		}

		logger.error("The downloaded update failed the check: " + problem);
		if(SecurityPolicy.mayContinueAnyway(version, new File("").getAbsoluteFile())) {
			boolean proceed = dialogHelper.yesOrNo(I18n.t("updater.it_was_not_possible_to_verify") + " (" + problem + ")");
			logger.info("User has chosen to continue: " + proceed);
			return proceed;
		}
		dialogHelper.error(I18n.fmt("sec.update_refused", problem, SecurityPolicy.DOWNLOAD_PAGE), I18n.t("sec.title"));
		return false;
	}

	// BACKUP-RESTORE PROPERTIES
	public static PropertiesDTO getPropertiesToKeep(PropertiesManager resourcesFilePathsMappings) {
		PropertiesDTO propertiesDTO = new PropertiesDTO();
		propertiesDTO.proxyConfString = resourcesFilePathsMappings.getProperty(PropertiesDTO.DEF_PROXY_CONFIG_KEY);
		return propertiesDTO;
	}
	public static void restorePropertiesToKeep(PropertiesDTO backupProperties, String propertiesFilePath) {
		PropertiesManager resourcesFilePathsMappings = new PropertiesManager(propertiesFilePath);
		resourcesFilePathsMappings.saveCommentedProperty(PropertiesDTO.DEF_PROXY_CONFIG_KEY, backupProperties.proxyConfString);
	}

	/**
	 *  SIGNAL KO BEFORE EXIT
	 */
	private static void signalErrorAndExit1(Throwable e) {
		logger.error("\n\n\n*******************"
				+ "\n* PROCESS FAILED! *"
				+ "\n*******************/\n");
		logger.error("# error detected at: " + new Date().toString());
		logger.error("An error occurred: ",e);
		try {
			Thread.sleep(10000);
			System.exit(1);
		} catch (InterruptedException e1) {
		}
	}

	/**
	 *  SIGNAL OK BEFORE EXIT
	 */
	private static void signalOKAndExit0() {
		logger.info("\n\n\n*********************"
				+ "\n* COMPLETE SUCCESS! *"
				+ "\n*********************/\n");
		logger.info("# Completed at: " + new Date().toString());
		logger.info("Finished! Updater will close after 5 seconds from now...");
		try {
			Thread.sleep(5000);
			System.exit(0);
		} catch (InterruptedException e1) {
		}
	}

	/**
	 * FTP update mode - Developer usage only
	 */
	private static void mainUploadUpdatesViaFTP(List<File> toUploadList) {

		if(toUploadList == null || toUploadList.isEmpty()) {
			logger.info("Nothing to upload!");
			return;
		} else {
			logger.info("Files to upload:" + EOL.defaultEol.eol + StringWorker.concatFilePaths(toUploadList, EOL.defaultEol));
		}

		signManifestOrStop(toUploadList);

		PropertiesManager ftpProperties;
		try {
			ftpProperties = new PropertiesManager(FTP_PROPERTIES_FILE);
		} catch (Exception e) {
			logger.error("Cannot read properties file: " + FTP_PROPERTIES_FILE, e);
			throw e;
		}

		int CONNECTION_TIMEOUT_MS = ftpProperties.getIntVarFromProps("CONNECTION_TIMEOUT_MS", 25000);
		String HOST = ftpProperties.getProperty("HOST", "ftp.am-design-development.com");
		String USER = ftpProperties.getProperty("USER", "");
		String PSW = ftpProperties.getProperty("PSW", "");
		int PORT = ftpProperties.getIntVarFromProps("PORT", 22);
		String FOLDER_ON_SERVER = ftpProperties.getProperty("FOLDER_ON_SERVER", "/www.am-design-development.com/ScreepT/Updates");

		FtpDumper dumper = null;
		FtpDumper.setCONNECTION_TIMEOUT(CONNECTION_TIMEOUT_MS);
		boolean validLogin = false;
		int tries = 0;
		while (!validLogin) {
			if ( tries > 0 || StringWorker.isEmpty(USER)) {
				USER = new JOptionHelper(null).askForString("Enter USERNAME", "Username", USER);
			}

			if (PSW.equals("")) {
				char[] psw = new JOptionHelper(null).askForPasswordNullable("Enter FTPS password for user:" + USER, "Insert FTPS password", 64, "Upload");
				if (psw != null) {
					PSW = new String(psw);
				}
			}
			UpdateProgressPanel panel = new UpdateProgressPanel();
			panel.setUndefinedDuration();
			panel.setClosable(false);
			panel.update(20, "Checking connection to FTPS server...");
			dumper = new FtpDumper(HOST, USER, PSW, PORT);
			validLogin = dumper.ftps != null && dumper.isConnected();
			UpdateProgressPanel.forceDisposeSafe(panel);
			if(!validLogin) {
				String why = dumper.getLastError();
				int choice = javax.swing.JOptionPane.showOptionDialog(null, why == null ? "Login failed" : "Login failed: " + why, I18n.t("updater.login_failed"),
						javax.swing.JOptionPane.DEFAULT_OPTION, javax.swing.JOptionPane.ERROR_MESSAGE, null, new Object[] { "Retry", "Abort" }, "Retry");
				if (choice != 0) {
					logger.error("Uploader aborted by the user (login failed)");
					System.exit(1);
				}
				PSW = "";
			}

			tries++;
		}

		UpdateProgressPanel progPanel = new UpdateProgressPanel(true);
		progPanel.dialog.setTitle("Uploading files");
		// Remove remote manifest before to start upload, and upload separately after other files:
		// -> this will avoid users to start updates during the update process.
		File manifestFound = findManifestAndMoveAtTheEnd(toUploadList);
		if(manifestFound != null) {
			try {
				logger.info("Deleting remote manifest: " + UPDATES_PROPERTIES_FILE);
				boolean deleted = dumper.deleteFile(FOLDER_ON_SERVER, manifestFound.getName());
				logger.info("Remote manifest deleted? -> " + deleted);
			} catch (Exception e) {
				logger.warn("Cannot delete remote " + UPDATES_PROPERTIES_FILE + " before to upload!", e);
			}
		}

		String uploadError = null;
		try {
			int i = 1;
			for (File currentToUpload : toUploadList) {
				logger.info("Uploading: " + currentToUpload + " ...");

				dumper.setUploadAction(getUploadAction(progPanel, currentToUpload.length(), currentToUpload.getName()));
				int generalProgress = i*100 / toUploadList.size();
				generalProgress = generalProgress < 100 ? generalProgress : 99;
				progPanel.update(generalProgress, currentToUpload + " (" + String.valueOf(i) + "/" + toUploadList.size() + ")", true);
				progPanel.adaptWidthToCurrentText();

				if (!dumper.uploadFile(currentToUpload.getAbsolutePath(), currentToUpload.getName(), FOLDER_ON_SERVER)) {
					throw new java.io.IOException("Upload failed for " + currentToUpload.getName() + ": " + dumper.getLastError());
				}
				logger.info(currentToUpload + " -> Uploaded");

				i++;
			}

		} catch (Throwable e) {
			logger.error("FTP upload aborted: ", e);
			uploadError = e.getMessage();

		} finally {
			progPanel.forceClose();
			dumper.disconnect();

			if (uploadError == null) {
				new JOptionHelper(null).info("FTP upload completed!", "Upload completed");
			} else {
				javax.swing.JOptionPane.showOptionDialog(null, "FTP upload FAILED, remaining files NOT uploaded:\n" + uploadError, "Upload failed",
						javax.swing.JOptionPane.DEFAULT_OPTION, javax.swing.JOptionPane.ERROR_MESSAGE, null, new Object[] { "Abort" }, "Abort");
				logger.error("Uploader closed with the Abort button");
				System.exit(1); // non-zero exit code: the publish script stops here
			}
		}
	}

	/** The key asked for while signing the program files, reused for the manifest: one passphrase per run */
	private static java.security.PrivateKey uploadKey;

	/**
	 * Before anything is zipped or sent. A release gets its program files signed, and the same files and signature go
	 * into the updates folder; the updates are only sent if they still match that signature.
	 */
	private static void signAppOrStop(String[] args) {
		boolean mainRelease = args[0].contains(CMD_FLAG_MAIN_RELEASE);
		File updatesDir = new File(CURRENT_DIR, mainRelease ? "LATEST_UPDATES_DATA/updates" : "updates");
		try {
			if (mainRelease) {
				uploadKey = new UploadSigner().requireKey();
				if (uploadKey == null) {
					throw new IOException("No private key matching the last release");
				}
				String release = new PropertiesManager(FTP_PROPERTIES_FILE).getProperty(KEY_FOLDER_ZIP_TO_ELABORATE);
				ReleaseSigner.signRelease(new File(release), updatesDir, uploadKey);
				logger.info("Program files signed, in the release and in the updates folder");
			} else if (updatesDir.isDirectory() || Boolean.parseBoolean(args[1])) {
				ReleaseSigner.requireSigned(updatesDir);
			}
		} catch (IOException | java.security.GeneralSecurityException e) {
			logger.error("Upload aborted, nothing was uploaded: " + e.getMessage(), e);
			System.exit(1);
			throw new IllegalStateException(e);
		}
	}

	/** Adds the signature of the manifest to the files to send. Without a key the users can verify, nothing is sent at all. */
	private static void signManifestOrStop(List<File> toUploadList) {
		File manifest = null;
		for (File file : toUploadList) {
			if (UPDATES_PROPERTIES_FILE.equals(file.getName())) {
				manifest = file;
			}
		}
		if (manifest == null) {
			return;
		}
		UploadSigner signer = new UploadSigner();
		java.security.PrivateKey key = uploadKey != null ? uploadKey : signer.requireKey();
		if (key == null) {
			logger.error("Upload aborted: no private key matching the last release. Nothing was uploaded.");
			System.exit(1);
			throw new IllegalStateException("upload aborted");
		}
		try {
			File signature = signer.sign(manifest, key);
			toUploadList.remove(signature);
			toUploadList.add(signature);
			logger.info("Manifest signed: " + signature.getName());
		} catch (IOException | java.security.GeneralSecurityException e) {
			logger.error("Upload aborted: cannot sign the manifest. Nothing was uploaded.", e);
			System.exit(1);
			throw new IllegalStateException(e);
		}
	}

	private static UploadAction getUploadAction(UpdateProgressPanel progPanel, long fileSize, String fileName) {
		return new UploadAction() {
			@Override
			public void doAfterUploadProgress(int percent, String currentFile) {
				progPanel.update(percent, null, false);
			}
		};
	}

	private static File findManifestAndMoveAtTheEnd(List<File> readyToDownload) {
		for(File current : readyToDownload) {
			if(UPDATES_PROPERTIES_FILE.equals(current.getName())) {
				readyToDownload.remove(current);
				readyToDownload.add(current); // Moves the file at the end of the list

				return current;
			}
		}

		return null;
	}

}
