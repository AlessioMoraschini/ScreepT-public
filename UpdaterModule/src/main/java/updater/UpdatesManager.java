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
package updater;

import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import updater.signing.UpdateSignatureException;
import updater.signing.UpdateTrust;
import static java.lang.System.out;

import java.awt.Dialog.ModalityType;
import java.awt.EventQueue;
import java.io.File;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.Arrays;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

import main.MainStandAloneUpdater;
import updater.module.exception.UpdatesUnavailableException;
import various.common.light.files.FileVarious;
import various.common.light.files.FileWorker;
import various.common.light.files.ZipWorker;
import various.common.light.gui.UpdateProgressPanel;
import various.common.light.network.http.HttpHelper;
import various.common.light.network.http.HttpHelper.HttpRequestMetod;
import various.common.light.network.utils.DownloadUtils;
import various.common.light.om.exception.ProgressBarInterruptedException;
import various.common.light.utility.hash.ChecksumHasher;
import various.common.light.utility.hash.HashingFunction;
import various.common.light.utility.hash.UnreadableFileException;
import various.common.light.utility.log.SafeLogger;
import various.common.light.utility.manipulation.ConversionUtils;
import various.common.light.utility.properties.PropertiesManager;

public class UpdatesManager {

	public URL manifestRemoteUrl;
	
	public static SafeLogger logger = new SafeLogger(UpdatesManager.class);
	
	public static PropertiesManager resourcesFilePathsMappings = new PropertiesManager(MainStandAloneUpdater.MAIN_APP_PROPERTIES_PATH);
	public static String RESOURCES_DIR = resourcesFilePathsMappings.getProperty("RESOURCES_DIR", "Resources_ScreepT/");  
	public static String DEFAULT_LAUNCHER_INI_PATH = resourcesFilePathsMappings.getProperty("DEFAULT_LAUNCHER_INI_PATH", "LAUNCHER/Launcher_Configuration.ini");
	public static String UPDATES_DIR = resourcesFilePathsMappings.getProperty("UPDATES_DIR", "UPDATES/");
	public static String TEMP_DIR = resourcesFilePathsMappings.getProperty("TEMP_DIR", "UPDATES/");
	public static String WEB_UPDATER_VERSION_PROP = resourcesFilePathsMappings.getProperty("WEB_UPDATER_VERSION_PROP", "version");                                                                                                               
	public static String WEB_UPDATES_PACK_NAME = resourcesFilePathsMappings.getProperty("WEB_UPDATES_PACK_NAME", "updates.zip");                                                                                                               
	public static String WEB_UPDATES_PACK_PROP = resourcesFilePathsMappings.getProperty("WEB_UPDATES_PACK_PROP", "updatesZippedUrl");                                                                                                               
	public static String WEB_UPDATER_JAR_NAME = resourcesFilePathsMappings.getProperty("WEB_UPDATER_JAR_NAME", "updater.jar");                                                                                                               
	public static String WEB_UPDATER_JAR_PROP = resourcesFilePathsMappings.getProperty("WEB_UPDATER_JAR_PROP", "updaterJarUrl");                                                                                                               
	
	public static  final String localTempManifestName = "tempManifest.properties";
	public final String localTempManifestPath = UPDATES_DIR + localTempManifestName;
	public final String localTempZippedUpdates = UPDATES_DIR + WEB_UPDATES_PACK_NAME;

	public String currentVersion = "";
	public AtomicBoolean updatesReadyToInstall = new AtomicBoolean();
	
	public File[] lastUpdatesDownloaded;
	
	public UpdatesManager(URL manifestRemote, String currentVersion) {
		this.manifestRemoteUrl = manifestRemote;
		this.currentVersion = currentVersion;
		
		try {
			File updatesDir = new File(UPDATES_DIR);
			if(!updatesDir.exists()) {
				updatesDir.mkdirs();
				updatesDir.mkdir();
			}
		} catch (Exception e) {
			out.println("Cannot create updates dir (Resources_ScreepT/UPDATES) : " + Arrays.deepToString(e.getStackTrace()));
		}
	}
	
	/**
	 * @return null if current is updated, else it return the newest version downloadable
	 * @throws Exception 
	 */
	public String lookForUpdates(boolean silent) throws Exception, TimeoutException {
		String newVersionAvailable = null;
		
		UpdateProgressPanel updateManagerProgbar = null;
		try {
			
			if(HttpHelper.is404(manifestRemoteUrl, HttpRequestMetod.GET)) {
				throw new UpdatesUnavailableException(getUpdatesUnavailableMessage());
			}
			
			if (!silent) {
				updateManagerProgbar = new UpdateProgressPanel(true);
				updateManagerProgbar.setModalType(ModalityType.MODELESS);
				updateManagerProgbar.dialog.setTitle("Looking for updates...");
				updateManagerProgbar.getPb().setIndeterminate(true);
			}
			
			logger.info(FileVarious.getHeaderString("#", 40, "DOWNLOAD AND PARSE MANIFEST .properties"));
			File downloadedManifest = DownloadUtils.downloadFile(silent, manifestRemoteUrl, localTempManifestPath, updateManagerProgbar);
			logger.info("Manifest Downloaded!! Size of " + manifestRemoteUrl + " is: " + ConversionUtils.coolFileSize(downloadedManifest.length()));
			
			// even "there is a new version" is believed only if the author signed it
			verifiedManifest = UpdateTrust.readVerified(downloadedManifest, manifestRemoteUrl);
			
			String version = verifiedManifest.getProperty(WEB_UPDATER_VERSION_PROP);
			logger.info("Version: " + version);
			
			newVersionAvailable = (DownloadUtils.compareNewVersion(version, currentVersion)) ? version : null;
		} catch (Exception e) {
			logger.error("An error occurred:", e);
			updatesReadyToInstall.set(false);
			if(e instanceof ProgressBarInterruptedException ) {
				logger.warn("User stopped process:", e);
				emptyUpdatesDir();
				throw e;
			} else {
				logger.error("", e);
				throw e;
			}
		} finally {
			if(updateManagerProgbar != null) {
				// dispose() from this worker thread waits for the screen thread: when that is busy the check never came back
				// (no answer dialog, menu item disabled for ever)
				updateManagerProgbar.closeWithoutWaiting();
				waitScreenThread();
			}
		}
		
		return newVersionAvailable;
	}
	
	/**
	 * The progress window is closed by the screen thread: the next dialog (the answer of the check) must be created only after
	 * that, otherwise it can get the closing window as its owner and disappear with it.
	 */
	private static void waitScreenThread() {
		if(javax.swing.SwingUtilities.isEventDispatchThread())
			return;
		final java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
		javax.swing.SwingUtilities.invokeLater(done::countDown);
		try {
			// bounded: the answer must not depend on a busy screen thread
			done.await(2, java.util.concurrent.TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	public boolean udpdatesReachable() throws MalformedURLException, IOException {
		return !HttpHelper.is404(manifestRemoteUrl, HttpRequestMetod.GET);
	}
	
	public boolean emptyUpdatesDir() {
		File updatesDir = new File(UPDATES_DIR);
		return FileWorker.deleteDirContentRecursive(updatesDir);
	}
	
	/**
	 * Returns an array of two elements: first is jar updater, second is updates extracted folder reference
	 */
	public File[] downloadAndExtractUpdates() throws Exception, TimeoutException {
		
		emptyUpdatesDir();
		
		lastUpdatesDownloaded = new File[3];
		
		if(HttpHelper.is404(manifestRemoteUrl, HttpRequestMetod.GET)) {
			throw new UpdatesUnavailableException(getUpdatesUnavailableMessage());
		}
		
		UpdateProgressPanel updateProgressBar = null;
		try {
			if(UPDATES_DIR == null || !new File(UPDATES_DIR).isDirectory()) {
				return null;
			}
			
			updateProgressBar = new UpdateProgressPanel(true);
			updateProgressBar.setModalType(ModalityType.MODELESS);
			updateProgressBar.dialog.setTitle("Downloading files...");
			updateProgressBar.update(20, "Downloading "+manifestRemoteUrl, true);
			logger.info(FileVarious.getHeaderString("#", 40, "DOWNLOAD AND PARSE MANIFEST .properties"));
			
			// Download manifest.properties into UPDATES -> /UPDATES/manifest.properties
			File downloadedManifest = DownloadUtils.downloadFile(false, manifestRemoteUrl, localTempManifestPath, updateProgressBar);
			logger.info("Manifest Downloaded!! Size of " + manifestRemoteUrl + " is: " + ConversionUtils.coolFileSize(downloadedManifest.length()));
			
			// nothing of what follows is believed unless the manifest is signed by the author
			Properties propsManager = UpdateTrust.readVerified(downloadedManifest, manifestRemoteUrl);
			
			String version = propsManager.getProperty(WEB_UPDATER_VERSION_PROP);
			logger.info("Version: " + version);
			if (version == null || DownloadUtils.compareNewVersion(currentVersion, version)) {
				throw new UpdateSignatureException("<html><b>Download refused:</b> the server offers version " + version
						+ ", older than the installed " + currentVersion + ".</html>");
			}
			
			// Calculate jar main application reference after extract -> /UPDATES/ScreepT_X.Y.Z.jar
			lastUpdatesDownloaded[2] = new File("ScreepT_"+version+".jar");
			
			// READ FROM DOWNLOADED PROPS
			URL updaterJarUrl = new URL(propsManager.getProperty(WEB_UPDATER_JAR_PROP));
			logger.info("updaterJarUrl: " + updaterJarUrl);
			
			URL updatesZippedUrl = new URL(propsManager.getProperty(WEB_UPDATES_PACK_PROP));
			logger.info("updatesZippedUrl: " + updatesZippedUrl);
			
			// Download jar updater into root -> /application/updater.jar
			updateProgressBar.update(40, "Downloading "+updaterJarUrl, true);
			logger.info(FileVarious.getHeaderString("#", 40, "PARSE AND DOWNLOAD PACKETS"));
			
			// downloaded aside: it replaces the updater of the application only once its hash is the signed one
			File unverifiedUpdater = DownloadUtils.downloadFile(false, updaterJarUrl, UPDATES_DIR + new File(WEB_UPDATER_JAR_NAME).getName() + ".download", updateProgressBar);
			requireSignedHash(unverifiedUpdater, propsManager, new File(WEB_UPDATER_JAR_NAME).getName());
			logger.info("Updater jar Downloaded!! Size of " + updaterJarUrl + " is: " + ConversionUtils.coolFileSize(unverifiedUpdater.length()));

			// Download zipped updates -> /UPDATES/updates.zip
			updateProgressBar.update(70, "Downloading "+updatesZippedUrl, true);
			File downloadedUpdatesZip = DownloadUtils.downloadFile(false, updatesZippedUrl, localTempZippedUpdates, updateProgressBar);
			logger.info("Updates ZIP Downloaded!! Size of " + updatesZippedUrl + " is: " + ConversionUtils.coolFileSize(downloadedUpdatesZip.length()));
			
			requireSignedHash(downloadedUpdatesZip, propsManager, WEB_UPDATES_PACK_NAME);
			
			// Final check for remote changes
			finalReCheckManifest(downloadedManifest);
			
			File downloadedUpdater = new File(WEB_UPDATER_JAR_NAME);
			Files.move(unverifiedUpdater.toPath(), downloadedUpdater.toPath(), StandardCopyOption.REPLACE_EXISTING);
			lastUpdatesDownloaded[0] = downloadedUpdater;
			
			updateProgressBar.forceClose();
			
			// Extract zipped updates -> /UPDATES/updates/
			File unzippedUpdates = ZipWorker.unzipFile(downloadedUpdatesZip.getAbsolutePath(), UPDATES_DIR, true);
			logger.info("Unzipped updates: " + unzippedUpdates);
			lastUpdatesDownloaded[1] = unzippedUpdates;
			
			// what the updater checks again before installing. Under its own name: later checks for updates overwrite the temporary manifest
			for (String suffix : new String[] { "", UpdateTrust.SIGNATURE_SUFFIX }) {
				Files.copy(new File(localTempManifestPath + suffix).toPath(), new File(UPDATES_DIR + "manifest.properties" + suffix).toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
			
		} catch (Exception e) {
			logger.error("An error occurred!", e);
			
			if (e instanceof ProgressBarInterruptedException) {
				logger.warn("User stopped process:", e);
			}

			updatesReadyToInstall.set(false);
			emptyUpdatesDir();
			
			throw e;
			
		} finally {
			if(updateProgressBar != null) {
				updateProgressBar.forceClose();
			}
		}
		
		// Return the reference of updater application jar file
		return lastUpdatesDownloaded;
	}
	
	/** How long a downloaded file can be held by another program, as an antivirus, before giving up */
	public static final long READ_WAIT_MILLIS = 5000;

	/** Manifest of the last check for updates, verified */
	private volatile Properties verifiedManifest;

	/**
	 * The license shown before an update comes from the server: it may be displayed only if it is the one listed in the
	 * signed manifest. A file that is not is deleted.
	 *
	 * @throws UpdateSignatureException if it is not, or no manifest was verified
	 */
	public void requireSignedLicense(File license) throws Exception {
		Properties manifest = verifiedManifest;
		requireSignedHash(license, manifest == null ? new Properties() : manifest, "License_ScreepT.html");
	}
	
	/** @throws UnreadableFileException if the file cannot be read: it is not installed, but nobody can say that it is a wrong one */
	private static void requireSignedHash(File file, Properties signedManifest, String name) throws Exception {
		if (!ChecksumHasher.isExpectedHash(hashOf(file), signedManifest.getProperty(name, ""))) {
			try {
				Files.deleteIfExists(file.toPath());
			} catch (IOException e) {
				logger.error("Cannot delete the refused file " + file, e);
			}
			throw new UpdateSignatureException("<html><b>Download refused:</b> " + name + " is not the file signed by the author of ScreepT.<br>Nothing was installed.</html>");
		}
	}
	
	private static String hashOf(File file) throws Exception {
		return ChecksumHasher.getReadableFileHash(file, HashingFunction.SHA512, EventQueue.isDispatchThread() ? 0 : READ_WAIT_MILLIS);
	}
	
	/**
	 * This method is meant to test if the initial manifest is not changed during the upload process: 
	 * if so it means that something has changed during the download, possibily leading to inconsistent data.
	 * 
	 * To avoid this, in this case an exception of type UpdatesUnavailableException will be thrown.
	 * 
	 * @throws UpdatesUnavailableException 
	 * 
	 * @throws Exception 
	 */
	private void finalReCheckManifest(File originalManifest) throws UpdatesUnavailableException, Exception {
		if(HttpHelper.is404(manifestRemoteUrl, HttpRequestMetod.GET)) {
			throw new UpdatesUnavailableException(getUpdatesUnavailableMessage());
		}
		
		File newTempManifest = DownloadUtils.downloadFile(true, manifestRemoteUrl, TEMP_DIR + localTempManifestName, null);
		
		if(!hashOf(newTempManifest).equals(hashOf(originalManifest))) {
			Exception exc = new UpdatesUnavailableException(getUpdatesUnavailableMessage());
			logger.error("New manifest does not match the original one: launching exception!", exc);
			throw exc;
		} else {
			logger.info("New manifest matched correctly :)");
		}
	}
	
	public File[] getLatestUpdates() {
		try {
			if (lastUpdatesDownloaded == null || lastUpdatesDownloaded.length < 2 || !lastUpdatesDownloaded[0].exists() || !lastUpdatesDownloaded[1].exists()) {
				return null;
			} else {
				return lastUpdatesDownloaded;
			} 
		} catch (Exception e) {
			updatesReadyToInstall.set(false);
			return null;
		}
	}
	
	private String getUpdatesUnavailableMessage() {
		return "<html><b> Could not retrieve updates! </b>"
				+ "<br><br>This could mean that there are updates to new version in progress, or that some files are no longer available."
				+ "<br>Retry later, if the problem persists contact administrator [" + manifestRemoteUrl + "]</html>";
	}
}
