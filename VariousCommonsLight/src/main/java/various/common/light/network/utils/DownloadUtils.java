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
package various.common.light.network.utils;

import java.awt.Dimension;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.net.URL;
import java.util.Arrays;

import various.common.light.files.FileVarious;
import various.common.light.files.FileWorker;
import various.common.light.gui.UpdateProgressPanel;
import various.common.light.network.http.HttpHelper;
import various.common.light.om.exception.ProgressBarInterruptedException;
import various.common.light.utility.log.SafeLogger;
import various.common.light.utility.manipulation.ConversionUtils;
import various.common.light.utility.string.StringWorker;

public class DownloadUtils {

	public static String tempFolderPath = System.getProperty("user.home")+"/ScreepT_temp_files/COMMON_DATA/Downloads/";

	static {
		File file = new File(tempFolderPath);
		if(!file.exists()) {
			file.mkdirs();
		}
	}

	public static SafeLogger logger = new SafeLogger(DownloadUtils.class);

	public static int CONNECTION_TIMEOUT_MS = 30000;

	public static String downloadFileContent(boolean silent, URL url, UpdateProgressPanel progressUpdater) throws Exception {
		File tempFile = FileVarious.uniqueJavaObjFile(new File(tempFolderPath + "/temp"));
		File downloaded = downloadFile(silent, url, tempFile.getAbsolutePath(), progressUpdater);
		String output = FileWorker.readFileAsString(downloaded);

		downloaded.delete();

		return output;
	}

	/**
	 * Downloads the url into localPath. The bar of the progress window follows the bytes really received and never shows the end
	 * before the file is complete.
	 * @throws Exception when the download fails (a partial file is deleted) or ProgressBarInterruptedException when the user stops it
	 */
	public static File downloadFile(boolean silent, URL url, String localPath, UpdateProgressPanel progressUpdater) throws Exception, ProgressBarInterruptedException{
		BufferedInputStream in = null;
		FileOutputStream fileOutputStream = null;
		boolean completed = false;
		// a window received from the caller stays open between one file and the next (the caller closes it when everything is done)
		final boolean ownWindow = progressUpdater == null && !silent;

		try {
			if(!silent) {
				String title = "Downloading update file: " + new File(url.getFile()).getName();
				progressUpdater = UpdateProgressPanel.fastCheckedInstance(progressUpdater, title, new Dimension(650, 120));
			}
			if(progressUpdater != null) {
				// the server has not answered yet (slow on a VPN): animated bar and text of the download, not the end of the previous file
				progressUpdater.getPb().setIndeterminate(true);
				progressUpdater.updateText("Downloading " + new File(url.getFile()).getName() + " (waiting for the server...)");
			}

			int fileSize = HttpHelper.getFileSize(url);
			logger.info("Opening url stream...");
			in = new BufferedInputStream(HttpHelper.urlProxyStream(url));
			fileOutputStream = new FileOutputStream(localPath);
			ifStoppedByUserThrowException(progressUpdater);
			if(progressUpdater != null && fileSize > 0) {
				progressUpdater.getPb().setIndeterminate(false);
			}

			String fileName = new File(url.getFile()).getName();
			byte dataBuffer[] = new byte[1024];
			int bytesRead;
			long totalRead = 0;
			long lastUpdate = 0;

			while ((bytesRead = in.read(dataBuffer, 0, dataBuffer.length)) != -1) {
				fileOutputStream.write(dataBuffer, 0, bytesRead);
				totalRead += bytesRead;
				ifStoppedByUserThrowException(progressUpdater);

				long now = System.nanoTime();
				if(now - lastUpdate < 50_000_000L) {
					continue;
				}
				lastUpdate = now;
				if(fileSize > 0) {
					int percDownloaded = Math.min(99, getPerc(totalRead, fileSize));
					UpdateProgressPanel.updateProgress("Downloading " + fileName + " ("+getPercSizesString(totalRead, fileSize)+")", percDownloaded, progressUpdater, false);
				} else {
					// size unknown: no percentage
					UpdateProgressPanel.updateProgress("Downloading " + fileName + " ("+ConversionUtils.coolFileSize(totalRead)+")", 0, progressUpdater, false);
				}
			}
			if(fileSize > 0 && totalRead != fileSize) {
				// connection dropped in the middle (VPN, proxy): a half file must not look like a good one
				throw new java.io.IOException("Incomplete download of " + fileName + ": " + totalRead + " bytes of " + fileSize);
			}
			completed = true;

		} finally {
			// first of all: whatever goes wrong below, the window opened here never stays on the screen
			if (progressUpdater != null && ownWindow) {
				progressUpdater.forceClose();
			}
			logger.info("Closing url stream...");
			closeQuietly(in);
			closeQuietly(fileOutputStream);

			if(completed && !ownWindow) {
				try {
					UpdateProgressPanel.updateProgress("Download Completed!", 100, progressUpdater, false);
				} catch (Exception e) {
					logger.error("An error occurred while closing streams after download" + Arrays.deepToString(e.getStackTrace()));
				}
			} else if(!completed) {
				// never leave half a file around: it would look like a good one
				new File(localPath).delete();
			}
		}

		return new File(localPath);
	}

	private static void closeQuietly(java.io.Closeable closeable) {
		try {
			if(closeable != null) {
				closeable.close();
			}
		} catch (Exception e) {
			logger.error("An error occurred while closing streams after download" + Arrays.deepToString(e.getStackTrace()));
		}
	}

	/**
	 * check if a given version (which can contain letters or underscores) respect
	 * min and max values : if less than max and more(or equal) to min then is OK.
	 * @param version in format n.x.y.z. eccc....
	 * @return
	 */
	public static boolean checkVersionBetweenRange(String version, String max, String min) {

		// remove non dots chars and transform undescores to dots
		String noLettersDotsOnly = StringWorker.keepOnlyDotsAndDigits(version);

		boolean lessThanMax;
		boolean moreThanMin;
		try {
			lessThanMax = StringWorker.compareVersions(noLettersDotsOnly, max) < 0;
			moreThanMin = StringWorker.compareVersions(noLettersDotsOnly, min) >= 0;
		} catch (IllegalArgumentException e) {
			logger.error("Error comparing version: illegal format of ["+version+"]" + Arrays.deepToString(e.getStackTrace()));
			return false;
		}

		return (lessThanMax && moreThanMin);
	}

	public static boolean compareNewVersion(String newVersion, String currentVersion) {

		// remove non dots chars and transform undescores to dots
		String noLettersDotsOnlyNew = StringWorker.keepOnlyDotsAndDigits(newVersion);
		String noLettersDotsOnlyCurr = StringWorker.keepOnlyDotsAndDigits(currentVersion);

		boolean newAvailable = false;
		try {
			newAvailable = StringWorker.compareVersions(noLettersDotsOnlyCurr, noLettersDotsOnlyNew) < 0;
		} catch (IllegalArgumentException e) {
			logger.error("Error comparing version: illegal format of A["+noLettersDotsOnlyCurr+"]"
					+ " or B["+noLettersDotsOnlyNew+"]" + Arrays.deepToString(e.getStackTrace()));
			return false;
		}

		return (newAvailable);
	}

	public static int getPerc(int val, long tot) {
		double perc = ((double)val / (double)tot) * 100;
		return (int)perc;
	}

	public static int getPerc(long val, long tot) {
		float perc = ((float)val / (float)tot) * 100;
		return (int)perc;
	}

	public static String getPercSizesString(long val, long tot) {
		float perc = ((float)val / (float)tot) * 100;

		String totalStr = ConversionUtils.coolFileSize(tot);
		String downloadedStr = ConversionUtils.coolFileSize((long)(tot * perc) / 100);

		return downloadedStr + "/" + totalStr;
	}

	public static void ifStoppedByUserThrowException(UpdateProgressPanel progressMonitor) throws ProgressBarInterruptedException {
		if(progressMonitor != null && progressMonitor.closable.get() && progressMonitor.stopProcess.get()) {
			progressMonitor.forceCloseNExceptionSignal();
		}
	}

}
