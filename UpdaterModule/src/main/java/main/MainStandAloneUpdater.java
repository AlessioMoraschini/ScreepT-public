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

				// Check if there is Root files update to copy one level up
				File rootDirUpdates = new File(updatesFolder.getAbsolutePath() + File.separator + KEY_ROOT_FILES_UPDATES_DIR);
				if(rootDirUpdates.exists()) {
					try {
						updateProgressMonitor.update(50, "Updating licenses and launcher...", true);
						FileWorker.copyDirectoryContents(rootDirUpdates, mainRootDirectory);
						removeOldLicenses(new File(rootDirUpdates, LICENSES_DIR), new File(mainRootDirectory, LICENSES_DIR));
						boolean deleted = FileWorker.deleteDirContentInclRoot(rootDirUpdates);
						if(deleted)
							logger.info(rootDirUpdates.getAbsolutePath() + " copied and deleted.");
						else
							logger.warn("Something may be not copied and/or deleted.");
					} catch (Exception e) {
						logger.error("", e);
					}
				}

				try {
					Thread.sleep(2000);
				} catch (Exception e1) {
					logger.error("", e1);
				}
				// replace existing files matching with updates (don't touch user personal files)
				String msg = "Copying content of " + updatesFolder + " into " + generalApplicationFolder;
				updateProgressMonitor.update(70, msg, true);
				logger.info(msg);
				java.util.Set<String> previousProgramFiles = AppIntegrity.listed(generalApplicationFolder);
				copyUntilComplete(updatesFolder, generalApplicationFolder);
				try {
					AppIntegrity.removeLeftovers(generalApplicationFolder, previousProgramFiles);
				} catch (IOException e) {
					logger.error("Cannot remove program files of the previous version", e);
				}

				logger.info("Updating configuration...");
				updateProgressMonitor.update(85, 100, "Updating configuration...");
				restorePropertiesToKeep(backupProperties, MAIN_APP_PROPERTIES_PATH);
				saveNewJarRef(resourcesFilePathsMappings, newJar);

				// same name (update to the very same version): deleting it would remove the new jar just copied
				if (oldJar != null && !oldJar.getName().equals(newJar.getName())) {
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
				FileWorker.copyDirectoryContents(from, to);
				return;
			} catch (IOException e) {
				logger.error("Update not copied completely", e);
				if (!dialogHelper.yesOrNo(I18n.fmt("msg.update_copy_retry_q", e.getMessage()), I18n.t("msg.update_copy_retry_title"))) {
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
					String hash = ChecksumHasher.getFileHashBuffered(curr.getName(), downloadsHashFunc, true);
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
					String updaterHash = ChecksumHasher.getFileHashBuffered(THIS_JAR_PATH, downloadsHashFunc, true);
					manifestProps.saveCommentedProperty(THIS_JAR_PATH, updaterHash);
				}
				String hash = ChecksumHasher.getFileHashBuffered(releaseFolderOrZip, downloadsHashFunc, true);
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

	private static void saveNewJarRef(PropertiesManager resourcesFilePathsMappings, File newJar) {
		try {
			String DEFAULT_LAUNCHER_INI_PATH = resourcesFilePathsMappings.getProperty(MainStandAloneUpdater.KEY_DEFAULT_LAUNCHER_INI_PATH, "LAUNCHER/Launcher_Configuration.ini");
			Wini iniLauncherConfig = new Wini(new File(DEFAULT_LAUNCHER_INI_PATH));

			iniLauncherConfig.put("APPLICATION_OPTIONS", "jarToLaunch", newJar.getName());
			iniLauncherConfig.store();
		} catch (Exception e) {
			logger.error("Cannot save new jar reference", e);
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
