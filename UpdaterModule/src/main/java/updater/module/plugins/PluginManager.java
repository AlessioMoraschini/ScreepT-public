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
package updater.module.plugins;

import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeoutException;

import org.apache.commons.io.FileUtils;
import org.apache.commons.io.FilenameUtils;

import main.MainStandAloneUpdater;
import updater.module.gui.PluginManagerGUI;
import various.common.light.files.FileVarious;
import various.common.light.files.FileWorker;
import various.common.light.files.ZipWorker;
import various.common.light.gui.UpdateProgressPanel;
import various.common.light.network.http.HttpHelper;
import various.common.light.network.http.HttpHelper.HttpRequestMetod;
import various.common.light.network.utils.DownloadUtils;
import various.common.light.om.LimitedConcurrentList;
import various.common.light.om.exception.ProgressBarInterruptedException;
import various.common.light.utility.hash.ChecksumHasher;
import various.common.light.utility.hash.HashingFunction;
import various.common.light.utility.log.SafeLogger;
import various.common.light.utility.manipulation.ArrayHelper;
import various.common.light.utility.manipulation.ConversionUtils;
import various.common.light.utility.properties.PropertiesManager;
import various.common.light.utility.string.StringWorker;
import various.common.light.i18n.I18n;

/**
 * This class contains the methods to manage plugins download, verification, and installation.
 * It also provides a local caching functionality to store temporaneus valid downloaded plugins.
 * @author Alessio Moraschini
 */
public class PluginManager {

	private static SafeLogger logger = new SafeLogger(PluginManager.class);

	public static final String DESCRIPTION_PROP_PREFIX = "DESCREEPTION_";
	public static final String WARNING_MESSAGES_PROP_PREFIX = "WARNING_MESSAGES_";
	/** Manifest key of the oldest ScreepT version a plugin works with: MIN_SCREEPT_VERSION_&lt;plugin zip&gt;=0.9.87 */
	public static final String MIN_APP_VERSION_PROP_PREFIX = "MIN_SCREEPT_VERSION_";
	/** Version of the running ScreepT, set when the application starts: empty = unknown, then nothing is checked */
	public static volatile String currentAppVersion = "";
	public static final String WARNING_MESSAGES_ITEM_SEPARATOR = "#_#";
	public static final String PLUGIN_VERSION_PROP = "PLUGIN_VERSION_";
	public static final String PLUGIN_INSTALLED_VERSION_PROP = "PLUGIN_VERSION_INSTALLED_";

	public static final String installedPluginPropsFileName = "Installed_plugins.properties";
	public static final String installedPluginPropsListKey = "INSTALLED_LIST";
	public static final String installedPluginPropsListSeparator = ",";
	public static final String installedPluginPendingDeleteListKey = "PLUGINS_PENDING_DELETE_AT_START";
	public static final String installedPluginPendingUpdateListKey = "PLUGINS_PENDING_UPDATE_AT_START";

	public static final HashingFunction DEFAULT_HASHING_F_PLUGINS = HashingFunction.SHA512;

	public static PropertiesManager resourcesFilePathsMappings = new PropertiesManager(MainStandAloneUpdater.MAIN_APP_PROPERTIES_PATH);
	public static PropertiesManager installedPluginProperties = new PropertiesManager(installedPluginPropsFileName);

	public static final String LOCAL_PLUGINS_DIR = resourcesFilePathsMappings.getProperty("PLUGINS_DIR", "PLUGINS/");
	public static final String WEB_PLUGINS_BASE_URL = resourcesFilePathsMappings.getProperty("WEB_PLUGINS_BASE_URL", "https://www.am-design-development.com/ScreepT/Plugins/");
	public static final String WEB_PLUGINS_MANIFEST_URL = resourcesFilePathsMappings.getProperty("WEB_PLUGINS_MANIFEST_URL", "https://www.am-design-development.com/ScreepT/Plugins/manifest.properties");
	public static final String LOCAL_PLUGINS_MANIFEST = LOCAL_PLUGINS_DIR + "manifest.properties";
	public static final String PLUGIN_LIST_MANIFEST_KEY = "AvailablePluginsList";

	public static final File APPLICATION_ROOT_DIR = new File(System.getProperty("user.dir"));

	// This is the plugin informations cache, updated at each download. NB there is not data here, only informations about it
	private HashMap<String, PluginDTO> pluginLocalMap;

	public static LimitedConcurrentList<String> pluginsFreshlyInstalled = new LimitedConcurrentList<>(200);

	public ArrayList<String> installedPluginNames;

	public PluginManager() {
		pluginLocalMap = new HashMap<>();
		installedPluginNames = getInstalledPluginsList();

		try {
			File pluginsDir = new File(LOCAL_PLUGINS_DIR);
			if(!pluginsDir.exists()) {
				pluginsDir.mkdirs();
				pluginsDir.mkdir();
			}
		} catch (Exception e) {
			logger.warn("Cannot create plugins dir: " + LOCAL_PLUGINS_DIR, e);
		}
	}

	///// PLUGINS /////////////

	/**
	 * Copies a downloaded plugin from current zipped folder into the correct folder of screept
	 * (by design plugins zipped folders are supposed to be relative to main /application directory)
	 * @param askUserIfCannotVerifyChecksum if this is true and hash cannot be verified, then user will be asked what to do.
	 * 	if this is false installation will be automatically stopped if files are not (or cannot be) validated.
	 * @throws Throwable if a generic error occur
	 * @throws ProgressBarInterruptedException if user stopped the process
	 */
	public PluginDTO installPlugin(PluginDTO plugin, boolean askUserIfUnverifiedChecksum) throws Throwable, ProgressBarInterruptedException {

		// Input validation
		if(plugin == null || plugin.localFile == null || !plugin.localFile.exists()) {
			return plugin;
		}

		plugin.setInstallationCompleted(false);

		// Verify checksum asking user what to do in case of problems
		boolean hashOk = checkPluginHash(plugin);
		if(!hashOk) {
			String unverified = "Hash [" + plugin.getCheckSum() + "] not verified for file: " + plugin.localFile;
			String askMessage = plugin.getName() + " -> File integrity cannot be verified, install anyway?";
			if(!askUserIfUnverifiedChecksum || !PluginManagerGUI.dialogHelper.yesOrNo(askMessage, I18n.t("msg.file_verification_failed"))) {
				String message = "Plugin installation stopped. " + unverified;
				logger.warn(message);
				throw new ProgressBarInterruptedException(message);
			}
			logger.warn("Installing anyway as chosen by the user. " + unverified);
		}

		// Clear destination plugin folder if extraction dir is already present
		String folderName = FilenameUtils.removeExtension(plugin.getName());
		File destinationNamedDir = new File(LOCAL_PLUGINS_DIR + File.separator + folderName);
		if(destinationNamedDir.exists() && destinationNamedDir.isDirectory() && destinationNamedDir.list().length > 0) {
			logger.info("Deleting destinationNamedDir: " + destinationNamedDir);
			FileWorker.deleteDirContentRecursive(destinationNamedDir);
		}

		// Unzip file
		logger.info("Unzipping plugin: " + plugin.getLocalFile().getAbsolutePath());
		File unzippedPlugin = ZipWorker.unzipFile(plugin.getLocalFile().getAbsolutePath(), destinationNamedDir.getAbsolutePath(), true);
		plugin.setLocalExtractedDir(unzippedPlugin);

		// Copy content into current application root, and update mainAppRoot-relative file installed into properties file
		logger.info("Copying content of " + plugin.getLocalExtractedDir().getAbsolutePath() + " into " + APPLICATION_ROOT_DIR);
		FileWorker.copyDirectoryContents(plugin.getLocalExtractedDir(), APPLICATION_ROOT_DIR);
		ArrayList<String> relativeNewCopied = FileVarious.getPathsRelativeToOtherFile(FileVarious.listFiles(unzippedPlugin, new ArrayList<>()), unzippedPlugin);
		plugin.setInstallationCompleted(true);
		addToInstalledList(plugin);
		// an update installs over the files left "to delete at next start" by the removal of the old version: they are the new ones now
		removeInstalledFilesFromPendingDelete(relativeNewCopied);

		String installedList = PropertiesManager.listToString(relativeNewCopied, installedPluginPropsListSeparator);
		installedPluginProperties.commentedProperties.setProperty(plugin.getName(), installedList);
		installedPluginProperties.savePropertyChecked(plugin.getName(), installedList);
		installedPluginProperties.savePropertyChecked(PLUGIN_INSTALLED_VERSION_PROP+plugin.getName(), plugin.getLastVersion());
		logger.info(installedPluginPropsFileName + " -> Installed files list saved for current plugin (" + plugin.getName() + ") :" + installedList);
		installedPluginProperties.readFromFile();

		updateCache(plugin);
		removeFromPendingPluginUpdate(plugin.getName());

		pluginsFreshlyInstalled.addUniqueToTop(plugin.getName());

		return plugin;
	}

	public boolean removePlugin(PluginDTO pluginToRemove, boolean updateAfterDelete) {

		logger.info("Starting plugin removal...");

		boolean uninstallOK = true;
		ArrayList<String> pendingUndeleted = new ArrayList<>();

		if(pluginToRemove == null || pluginToRemove.getName() == null) {
			logger.error("Invalid input data: pluginToRemove or name is null. Exiting removePlugin method");
			return false;
		}

		ArrayList<String> strPluginFilesList = installedPluginProperties.getStringList(pluginToRemove.getName(), installedPluginPropsListSeparator);
		logger.info("List of installed files to remove before to filter shared ones: " + strPluginFilesList.toString());
		strPluginFilesList = filterSharedFiles(strPluginFilesList, pluginToRemove);
		logger.info("List of installed files to remove after shared ones filtering: " + strPluginFilesList.toString());

		for(String toDelete : strPluginFilesList) {
			logger.debug("Starting delete phase for file: " + toDelete);
			File filePending = new File(toDelete);
			boolean currentUninstalled = false;
			try {
				// Delete only if contained in current application DIR (Avoid accidental deletes of other files unrelated to ScreepT)
				if (FileVarious.checkIfContainedInDir(filePending, APPLICATION_ROOT_DIR)) {
					if (toDelete != null && !"".equals(toDelete.trim()) && filePending.exists()) {
						currentUninstalled = FileUtils.deleteQuietly(filePending);
						uninstallOK = uninstallOK && currentUninstalled;
						logger.info(filePending + " uninstall result (deleted = true): " + uninstallOK);
					}
				} else {
					logger.warn("Directory " + APPLICATION_ROOT_DIR + " does not contain the given file path: " + filePending + " => it's not possible to delete files that reside outside ScreepT's folder!");
				}
			} catch (Throwable e) {
				uninstallOK = false;
				logger.warn("An error occurred while tryin' to uninstall " + pluginToRemove + " => file will be deleted at restart.", e);
				pendingUndeleted.add(toDelete);
				logger.warn("Delete will be tried when JVM will exit (or during next restart by launcher)");
			}

			if(!currentUninstalled) {
				logger.warn("An error occurred while tryin' to remove " + filePending + " => file will be deleted at restart.");
				pendingUndeleted.add(toDelete);
				logger.warn("Delete will be tried when JVM will exit (or during next restart by launcher)");
			}
		}

		removeFromInstalledList(pluginToRemove);
		pluginToRemove.setInstallationCompleted(!uninstallOK);
		updateCache(pluginToRemove);
		logger.info("Cache updated: " + pluginLocalMap);

		pluginsFreshlyInstalled.removeAllOccurrencesByEquals(pluginToRemove.getName());

		if(!uninstallOK) {
			// if something went wrong with delete, mark files that weren't deleted to be deleted by launcher at start
			updatePendingDelete(pendingUndeleted);
			logger.info("Pending delete list updated: " + pendingUndeleted);
		}

		if(updateAfterDelete) {
			updatePendingPluginUpdate(pluginToRemove.getName());
		} else {
			removeFromPendingPluginUpdate(pluginToRemove.getName());
		}

		logger.info("Remove plugin procedure completed, exiting.");

		return uninstallOK;
	}


	/**
	 * Automatically download a single plugin into plugins folder.
	 * @param pluginToDownload
	 * @throws ProgressBarInterruptedException if user clicked on close during download process
	 */
	public PluginDTO downloadPlugin(PluginDTO targetPlugin) throws Throwable, ProgressBarInterruptedException {

		if(targetPlugin == null || targetPlugin.getCompleteURL() == null || "".equals(targetPlugin.getCompleteURL().trim())) {
			return null;
		}

		ArrayList<PluginDTO> fakeList = new ArrayList<>();
		fakeList.add(targetPlugin);

		ArrayList<PluginDTO> downloaded = downloadPlugins(fakeList);

		if(downloaded != null && !downloaded.isEmpty()) {
			return downloaded.get(0);
		} else {
			return null;
		}
	}

	/**
	 * Automatically download given list into plugins folder.
	 * @param pluginsToDownload
	 * @throws ProgressBarInterruptedException if user clicked on close during download process
	 */
	public ArrayList<PluginDTO> downloadPlugins(ArrayList<PluginDTO> pluginsToDownload) throws Throwable, TimeoutException, ProgressBarInterruptedException{

		ArrayList<PluginDTO> downloadedList = new ArrayList<>();

		if(pluginsToDownload == null || pluginsToDownload.isEmpty()) {
			logger.warn("Invalid input data: null or empty list -> Exiting download procedure.");
			return downloadedList;
		}

		int downloadFilesNumber = pluginsToDownload.size();

		UpdateProgressPanel pluginManagerProgbar = null;

		try {
			pluginManagerProgbar = new UpdateProgressPanel(true);
			final UpdateProgressPanel finalProg = pluginManagerProgbar;
			pluginManagerProgbar.dialog.addFocusListener(new FocusAdapter() {
				@Override
				public void focusLost(FocusEvent e) {
					finalProg.toFront();
					finalProg.dialog.toFront();
				}
			});
			pluginManagerProgbar.getPb().setIndeterminate(true);
			pluginManagerProgbar.getGeneralBar().setIndeterminate(true);

			int i = 1;

			for(PluginDTO currentRemote : pluginsToDownload) {

				logger.info("Downloading plugin: " + currentRemote);

				try {
					int perc = overallPercentBefore(i, downloadFilesNumber);
					pluginManagerProgbar.update(perc, "Downloading "+currentRemote.completeURL, true);
					String localOut = LOCAL_PLUGINS_DIR + currentRemote.name;
					currentRemote.setLocalFile(DownloadUtils.downloadFile(false, new URL(currentRemote.completeURL), localOut, pluginManagerProgbar));

					downloadedList.add(currentRemote);

					// Use file name with intent to overwrite previously downloaded plugins with same name (each plugin has different name by design).
					// * permit an easy retrieve by key
					pluginLocalMap.put(currentRemote.name, currentRemote);

				} catch (Exception e) {
					removeFromCache(currentRemote);
					logger.error("Error downloading plugin, removed from cache.", e);
					throw e;
				}

				i++;
			}
		} catch (Throwable e) {
			e.printStackTrace();
			throw e;
		} finally {
			pluginManagerProgbar.forceClose();
		}

		logger.info("Plugin download completed!");
		return downloadedList;
	}

	/**
	 * Percentage of the general bar while the plugin number {@code position} (from 1) is downloading: the plugins already completed,
	 * never the whole job (a full bar while still downloading is misleading, and the window closes itself at 100).
	 */
	static int overallPercentBefore(int position, int total) {
		return Math.max(0, (position - 1) * 100 / total);
	}

	/**
	 * Retrieve from web Last available plugins and return them as list of objects of type PluginDTO
	 * @throws Throwable
	 */
	public ArrayList<PluginDTO> discoverLatestPlugins() throws Throwable, TimeoutException{
		return discoverLatestPlugins(true);
	}

	/**
	 * Downloads the manifest of the server and reads the available plugins.
	 * @param showProgress false: no progress window (check done in background at start)
	 */
	public ArrayList<PluginDTO> discoverLatestPlugins(boolean showProgress) throws Throwable, TimeoutException{

		ArrayList<PluginDTO> plugins = new ArrayList<>();
		UpdateProgressPanel pluginManagerProgbar = null;

		try {
			if(!HttpHelper.is404(new URL(WEB_PLUGINS_MANIFEST_URL), HttpRequestMetod.GET)) {
				if (showProgress) {
					pluginManagerProgbar = new UpdateProgressPanel(true);
					pluginManagerProgbar.getPb().setIndeterminate(true);
				}

				logger.info(FileVarious.getHeaderString("#", 40, "DOWNLOAD AND PARSE MANIFEST .properties"));
				File downloadedManifest = DownloadUtils.downloadFile(!showProgress, new URL(WEB_PLUGINS_MANIFEST_URL), LOCAL_PLUGINS_MANIFEST, pluginManagerProgbar);
				logger.info("Manifest Downloaded!! Size of " + WEB_PLUGINS_MANIFEST_URL + " is: " + ConversionUtils.coolFileSize(downloadedManifest.length()));

				// names, versions and hashes of the plugins are believed only if the manifest is signed by the author
				updater.signing.UpdateTrust.readVerified(downloadedManifest, new URL(WEB_PLUGINS_MANIFEST_URL));
				PropertiesManager propsManager = new PropertiesManager(downloadedManifest);

				ArrayList<String> pluginNames = propsManager.getStringList(PLUGIN_LIST_MANIFEST_KEY, installedPluginPropsListSeparator);
				for(String pluginName : pluginNames) {
					String checkSum = propsManager.getProperty(pluginName);
					String completeUrl = WEB_PLUGINS_BASE_URL + pluginName;
					String descrKey = DESCRIPTION_PROP_PREFIX + pluginName;
					String version = propsManager.getProperty(PLUGIN_VERSION_PROP + pluginName, PluginDTO.DEFAULT_VERSION);
					List<String> warnings = propsManager.getStringList(WARNING_MESSAGES_PROP_PREFIX + pluginName, WARNING_MESSAGES_ITEM_SEPARATOR);
					String description = propsManager.getProperty(descrKey, "Description not available.");
					PluginDTO toAdd = new PluginDTO(version, completeUrl, pluginName, checkSum);
					toAdd.setMinAppVersion(propsManager.getProperty(MIN_APP_VERSION_PROP_PREFIX + pluginName, ""));
					warnings = new ArrayList<>(warnings);
					String incompatible = compatibilityProblem(toAdd);
					if (incompatible != null) {
						warnings.add(0, incompatible);
					}
					toAdd.setWarnings(warnings);
					toAdd.setDescription(description);
					toAdd.enrichWithInstalledVersion(installedPluginPropsFileName);

					plugins.add(toAdd);
					updateCache(toAdd);
				}
			} else {
				logger.error("Plugin information list unavailable");
			}
		} catch (Throwable e){
			logger.error("Download procedure interrupted by an exception", e);
			throw e;
		} finally {
			if (pluginManagerProgbar != null) {
				pluginManagerProgbar.forceClose();
			}
		}

		updateAlreadyInstalledIntoList(plugins);

		return plugins;
	}

	/**
	 * The sentence that tells the plugin asks for a newer ScreepT than the running one (and where to get it), null when it is
	 * fine, when it declares no minimum, or when a version cannot be read: an unclear case never blocks anything.
	 */
	public static String compatibilityProblem(PluginDTO plugin) {
		String min = plugin == null ? "" : plugin.getMinAppVersion();
		if (StringWorker.isEmpty(min) || StringWorker.isEmpty(currentAppVersion)) {
			return null;
		}
		try {
			if (StringWorker.compareVersions(currentAppVersion, min) >= 0) {
				return null;
			}
		} catch (IllegalArgumentException e) {
			return null;
		}
		return I18n.fmt("plug.needs_newer_screept", displayName(plugin), plugin.getLastVersion(), min, currentAppVersion,
				I18n.t("app.help"), updateMenuName());
	}

	/**
	 * The warnings of the plugin as HTML, to be read before downloading it; empty when there is none besides the excluded one
	 * (which the caller tells on its own).
	 */
	public static String warningsHtml(PluginDTO plugin, String excluded) {
		StringBuilder items = new StringBuilder();
		if (plugin.getWarnings() != null) {
			for (String warning : plugin.getWarnings()) {
				if (!warning.trim().isEmpty() && !warning.equals(excluded)) {
					items.append("<li>").append(warning).append("</li>");
				}
			}
		}
		return items.length() == 0 ? "" : I18n.t("plug.warnings_found").replace("<br>", "") + "<ul>" + items + "</ul>";
	}

	/** "Check for software updates" as the menu shows it, without the dots */
	public static String updateMenuName() {
		return I18n.t("app.check_for_software_updates").replace("...", "").replace("\u2026", "").trim();
	}

	/** Name of the plugin as the user knows it: the zip name without the extension */
	public static String displayName(PluginDTO plugin) {
		return plugin.getName() == null ? "" : plugin.getName().replaceFirst("\\.[^.]+$", "");
	}

	/**
	 * Installed plugins that have a newer version on the server.
	 * @param showProgress false: no progress window
	 */
	public ArrayList<PluginDTO> findUpdatablePlugins(boolean showProgress) throws Throwable {
		ArrayList<PluginDTO> updatable = new ArrayList<>();
		for (PluginDTO plugin : discoverLatestPlugins(showProgress)) {
			if (plugin.installationCompleted && !plugin.isUpToDate()) {
				updatable.add(plugin);
			}
		}
		return updatable;
	}

	/**
	 * Prepares the update of every given plugin, like the Update choice of the Plugin Manager does for one:
	 * the old files are removed and the new version is installed at the next start of the application.
	 * @return how many plugins were prepared
	 */
	public int updateAll(List<PluginDTO> plugins) {
		int prepared = 0;
		for (PluginDTO plugin : plugins) {
			try {
				PluginDTO cached = retrieveFromCache(plugin.getName());
				removePlugin(cached != null ? cached : plugin, true);
				prepared++;
			} catch (Throwable e) {
				logger.error("Cannot prepare the update of plugin " + plugin.getName(), e);
			}
		}
		return prepared;
	}

	public void updateAlreadyInstalledIntoList(ArrayList<PluginDTO> plugins) {

		if(plugins == null || plugins.isEmpty()) {
			return;
		}

		ArrayList<String> installedList = getInstalledPluginsList();

		for(PluginDTO current : plugins) {
			current.installedVersion = installedPluginProperties.getProperty(PLUGIN_INSTALLED_VERSION_PROP+current.getName(), PluginDTO.DEFAULT_VERSION);
			if(installedList.contains(current.getName())) {
				current.installationCompleted = true;
			}
		}
	}

	/**
	 * Deletes all downloaded files and folders into PLUGINS directory, deleting also the cache.
	 * @return
	 */
	public boolean clearPluginsLocalDir() {
		boolean result = false;

		logger.info("Deleting local plugin directory's content: " + LOCAL_PLUGINS_DIR);

		try {
			File pluginsFolder = new File(LOCAL_PLUGINS_DIR);
			if(pluginsFolder.exists()) {
				result = FileWorker.deleteDirContentRecursive(pluginsFolder);
				clearCache();
				logger.info("Folder deleted and cache cleared");
			}
		} catch (Exception e) {
			result = false;
			logger.error("Cannot clear plugin directory: ", e);
		}

		logger.info("Cleanup completed, exiting delete procedure");
		return result;
	}

	public static ArrayList<String> getInstalledPluginsList() {
		installedPluginProperties.readFromFile();
		return installedPluginProperties.getStringList(installedPluginPropsListKey, installedPluginPropsListSeparator);
	}

	private void addToInstalledList(PluginDTO plugin) {
		if(!installedPluginNames.contains(plugin.getName())) {
			installedPluginNames.add(plugin.getName());
		}

		String stringList = PropertiesManager.listToString(installedPluginNames, installedPluginPropsListSeparator);
		installedPluginProperties.saveCommentedProperty(installedPluginPropsListKey, stringList);

		plugin.installationCompleted = true;
	}

	private void removeFromInstalledList(PluginDTO plugin) {
		if(installedPluginNames.contains(plugin.getName())) {
			installedPluginNames.remove(plugin.getName());
		}

		String stringList = PropertiesManager.listToString(installedPluginNames, installedPluginPropsListSeparator);
		installedPluginProperties.saveCommentedProperty(installedPluginPropsListKey, stringList);
		installedPluginProperties.removeProperty(plugin.getName(), false);
		installedPluginProperties.removeProperty(PLUGIN_INSTALLED_VERSION_PROP+plugin.getName(), true);


		plugin.installationCompleted = false;
	}

	public List<File> filterFilesSharedWithOthers(List<File> files, PluginDTO dto){
		logger.debug("Filtering files to exclude the ones used by " + dto.getName() + " - from list:\n" + files);
		List<File> filtered = getAllInstalledFilesExceptPlugin(dto);
		logger.debug("Filtered files to exclude the ones used by " + dto.getName() + ": " + filtered);
		List<File> output = new ArrayList<>();

		for(File file : files) {
			if(!FileVarious.containedInList(filtered, file)) {
				logger.debug("File added because not present in filtered list:" + file);
				output.add(file);
			} else {
				logger.debug("File skipped because present in filtered list:" + file);
			}
		}

		return output;
	}

	public Map<String, List<File>> getAllInstalledFilesMapExceptPlugin(PluginDTO plugin){
		Map<String, List<File>> allFiles = getAllInstalledFiles();
		if(allFiles.containsKey(plugin.getName()))
			allFiles.remove(plugin.getName());

		return allFiles;
	}

	public List<File> getAllInstalledFilesExceptPlugin(PluginDTO plugin){
		logger.debug("loading installed plugin files map...");
		Map<String, List<File>> allFiles = getAllInstalledFiles();
		logger.debug("Loaded installed plugin files map:" + StringWorker.getMapToString(allFiles));
		Iterator<String> it = allFiles.keySet().iterator();
		Set<File> filesFiltered = new HashSet<>();

		while(it.hasNext()) {
			String pluginName = it.next();
			logger.debug("Checking plugin from installed list: " + pluginName);
			if(!pluginName.trim().equals(plugin.getName().trim())) {
				logger.debug(plugin.getName() + " Not contained in installed list for: " + pluginName);
				filesFiltered.addAll(allFiles.get(pluginName));
			} else {
				logger.debug(pluginName + " filtered. Not matching plugin exception: " + plugin.getName());
			}
		}

		return ArrayHelper.setToList(filesFiltered);
	}

	public Map<String, List<File>> getAllInstalledFiles(){

		List<String> installed = getInstalledPluginsList();
		Map<String, List<File>> installedMap = new HashMap<>();

		for(String pluginName : installed) {
			List<File> installedFiles = installedPluginProperties.getFileList(pluginName, installedPluginPropsListSeparator, true);
			installedMap.put(pluginName, installedFiles);
		}

		return installedMap;
	}

	/**
	 * Updates and save string list of relative paths of files to delete at next start by launcher.
	 * Existing pending deletes will be kept, if already present pending delete won't be written to list in installed_plugins.properties
	 *
	 * @param pendingRelativePaths
	 */
	public ArrayList<String> filterSharedFiles(ArrayList<String> pendingRelativePaths, PluginDTO toRemove) {

		List<File> toRemoveList = FileVarious.pathsToFileList(pendingRelativePaths, true);
		List<File> filtered = filterFilesSharedWithOthers(toRemoveList, toRemove);

		ArrayList<String> filteredStr = new ArrayList<>();
		for(String s : pendingRelativePaths) {
			if(FileVarious.containedInList(filtered, FileVarious.getCanonicalFileSafe(s))) {
				filteredStr.add(s);
			}
		}

		return filteredStr;
	}

	/**
	 * Updates and save string list of relative paths of files to delete at next start by launcher.
	 * Existing pending deletes will be kept, if already present pending delete won't be written to list in installed_plugins.properties
	 *
	 * @param pendingRelativePaths
	 */
	public void updatePendingDelete(ArrayList<String> pendingRelativePaths) {
		ArrayList<String> currentlyPending = installedPluginProperties.getStringList(installedPluginPendingDeleteListKey, ";");

		if (pendingRelativePaths != null && !pendingRelativePaths.isEmpty()) {
			for (String currentPending : pendingRelativePaths) {
				if (!currentlyPending.contains(currentPending)) {
					currentlyPending.add(currentPending);
				}
			}
		} else {
			return;
		}

		installedPluginProperties.savePropertyChecked(
				installedPluginPendingDeleteListKey,
				PropertiesManager.listToString(currentlyPending, ";"));
	}

	/**
	 * Removes from the "delete at next start" list the files that have just been installed. Without this an updated
	 * plugin was deleted by the launcher at the next start (or, when the file was in use, the list stayed full and the
	 * application restarted the launcher at every exit).
	 */
	public void removeInstalledFilesFromPendingDelete(ArrayList<String> relativeInstalledPaths) {
		ArrayList<String> pending = installedPluginProperties.getStringList(installedPluginPendingDeleteListKey, ";");
		if (pending.isEmpty() || relativeInstalledPaths == null || relativeInstalledPaths.isEmpty()) {
			return;
		}

		ArrayList<String> kept = new ArrayList<>();
		for (String pendingPath : pending) {
			boolean installedNow = false;
			for (String relative : relativeInstalledPaths) {
				if (isSamePath(pendingPath, new File(APPLICATION_ROOT_DIR, relative))) {
					installedNow = true;
					break;
				}
			}
			if (!installedNow) {
				kept.add(pendingPath);
			}
		}

		if (kept.size() != pending.size()) {
			if (kept.isEmpty()) {
				installedPluginProperties.removeProperty(installedPluginPendingDeleteListKey);
			} else {
				installedPluginProperties.savePropertyChecked(installedPluginPendingDeleteListKey, PropertiesManager.listToString(kept, ";"));
			}
			logger.info("Pending deletes of files just installed removed from the list");
		}
	}

	private static boolean isSamePath(String path, File other) {
		try {
			return new File(path).getCanonicalFile().equals(other.getCanonicalFile());
		} catch (IOException e) {
			return new File(path).getAbsoluteFile().equals(other.getAbsoluteFile());
		}
	}

	public void updatePendingPluginUpdate(String pendingPluginName) {
		ArrayList<String> currentlyPending = installedPluginProperties.getStringList(installedPluginPendingUpdateListKey, ";");

		if (!StringWorker.isEmpty(pendingPluginName) && !currentlyPending.contains(pendingPluginName)) {
			currentlyPending.add(pendingPluginName);
		} else {
			return;
		}

		installedPluginProperties.savePropertyChecked(
				installedPluginPendingUpdateListKey,
				PropertiesManager.listToString(currentlyPending, ";"));
	}

	public ArrayList<String> getPendingPluginUpdates() {
		ArrayList<String> currentlyPending = installedPluginProperties.getStringList(installedPluginPendingUpdateListKey, ";");
		if(currentlyPending == null)
			return new ArrayList<>();
		else
			return currentlyPending;
	}

	public void removeFromPendingPluginUpdate(List<String> pendingPluginName) {
		for(String name : pendingPluginName) {
			removeFromPendingPluginUpdate(name);
		}
	}
	public void removeAllFromPendingPluginUpdate() {
		for(String name : getPendingPluginUpdates()) {
			removeFromPendingPluginUpdate(name);
		}
	}

	public void removeFromPendingPluginUpdate(String pendingPluginName) {
		ArrayList<String> currentlyPending = installedPluginProperties.getStringList(installedPluginPendingUpdateListKey, ";");

		if (!StringWorker.isEmpty(pendingPluginName) && currentlyPending.contains(pendingPluginName)) {
			currentlyPending.remove(pendingPluginName);
		} else {
			return;
		}

		installedPluginProperties.savePropertyChecked(
				installedPluginPendingUpdateListKey,
				PropertiesManager.listToString(currentlyPending, ";"));
	}

	public boolean isInstalled(PluginDTO plugin) {
		if(plugin == null || plugin.getName() == null) {
			return false;
		}

		ArrayList<String> installed = getInstalledPluginsList();
		return installed.contains(plugin.getName());
	}

	public boolean checkPluginHash(PluginDTO pluginToCheck) throws Throwable {
		if(pluginToCheck != null) {
			String checkSum = pluginToCheck.getCheckSum();
			File localZipFile = pluginToCheck.getLocalFile();

			if(checkSum != null && !"".equals(checkSum.trim()) && localZipFile != null && localZipFile.exists() && localZipFile.isFile()) {
				Boolean hashOk = ChecksumHasher.checkFileHash(localZipFile, checkSum, DEFAULT_HASHING_F_PLUGINS);
				return hashOk;
			}
		}

		return false;
	}

	// PLUGINS - LOCAL STATIC CACHE IN MEMORY //

	public void clearCache() {
		pluginLocalMap.clear();
	}

	public ArrayList<PluginDTO> getAllFromCache(boolean getValidOnly) throws Throwable{
		ArrayList<PluginDTO> returnList = new ArrayList<>();
		PluginDTO currentCached;
		PluginDTO cachedValid;

		for(String currentKey : pluginLocalMap.keySet()) {
			currentCached = pluginLocalMap.get(currentKey);
			if(currentCached != null) {
				if(!getValidOnly) {
					returnList.add(currentCached);

				} else {

					cachedValid = getValidFromCache(currentKey);
					if(cachedValid != null) {
						returnList.add(cachedValid);
					}
				}
			}
		}

		return returnList;
	}

	/**
	 * Check if there is a valid plugin into local cache, checking if Url, local file, and correct hash are present into localCache
	 *
	 * If found one, it will be returned. if not found a valid one, then method will return null.
	 * @throws Throwable
	 */
	public PluginDTO getValidFromCache(String pluginName) throws Throwable {

		if(pluginName == null || "".equals(pluginName.trim())) {
			return null;
		}

		boolean alreadyInCache = pluginLocalMap.containsKey(pluginName);
		PluginDTO pluginCacheVal = pluginLocalMap.get(pluginName);
		boolean usablePlugin =
				alreadyInCache
				&& pluginCacheVal != null
				&& pluginCacheVal.completeURL != null
				&& !"".equals(pluginCacheVal.completeURL);

		Boolean hashOk = ChecksumHasher.checkFileHash(pluginCacheVal.localFile, pluginCacheVal.checkSum, DEFAULT_HASHING_F_PLUGINS);

		if(usablePlugin && hashOk) {
			return pluginCacheVal;
		} else {
			return null;
		}
	}

	public ArrayList<PluginDTO> retrieveAllFromCache(){
		ArrayList<PluginDTO> cachedPluginsList = new ArrayList<>();

		cachedPluginsList.addAll(pluginLocalMap.values());

		return cachedPluginsList;
	}

	public PluginDTO retrieveFromCache(String pluginFileName) {
		return pluginLocalMap.get(pluginFileName);
	}

	public PluginDTO retrieveFromCacheByNameNoExtension(String nameWithoutExtension) {
		for(String key : pluginLocalMap.keySet()) {
			if(key.contains(nameWithoutExtension)) {
				return pluginLocalMap.get(key);
			}
		}

		return null;
	}

	public void refreshCache() {
		refreshCache((String[])null);
	}

	public void refreshCache(String... pluginNamesNoExt) {
		try {
			List<PluginDTO> updatedFromWeb = discoverLatestPlugins();
			for(PluginDTO dto : updatedFromWeb) {
				boolean match = pluginNamesNoExt == null || pluginNamesNoExt.length == 0 || Arrays.asList(pluginNamesNoExt).contains(FilenameUtils.removeExtension(dto.getName()));
				if(match)
					updateCache(dto);
			}
		} catch (Throwable e) {
			logger.error("Can't refresh plugin cache!", e);
		}
	}

	public PluginDTO updateCache(PluginDTO pluginToUpdate) {
		if(pluginToUpdate == null) {
			return null;
		}

		return pluginLocalMap.put(pluginToUpdate.getName(), pluginToUpdate);
	}

	public ArrayList<PluginDTO> updateCache(ArrayList<PluginDTO> pluginsToUpdate) {
		if(pluginsToUpdate == null || pluginsToUpdate.isEmpty()) {
			return pluginsToUpdate;
		}

		ArrayList<PluginDTO> addedList = new ArrayList<>();

		for(PluginDTO currentToAdd : pluginsToUpdate) {
			addedList.add(pluginLocalMap.put(currentToAdd.getName(), currentToAdd));
		}

		return addedList;
	}

	public PluginDTO removeFromCache(PluginDTO pluginToUpdate) {
		if(pluginToUpdate == null) {
			return null;
		}

		return pluginLocalMap.remove(pluginToUpdate.getName());
	}

	public ArrayList<PluginDTO> removeFromCache(ArrayList<PluginDTO> pluginsToUpdate) {
		if(pluginsToUpdate == null || pluginsToUpdate.isEmpty()) {
			return pluginsToUpdate;
		}

		ArrayList<PluginDTO> removedList = new ArrayList<>();

		for(PluginDTO currentToRemove : pluginsToUpdate) {
			if(pluginLocalMap.remove(currentToRemove.getName(), currentToRemove)) {
				removedList.add(currentToRemove);
			}
		}

		return removedList;
	}
}
