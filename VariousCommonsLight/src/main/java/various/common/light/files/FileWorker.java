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
package various.common.light.files;

import various.common.light.i18n.I18n;

import static java.lang.System.out;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JLabel;
import javax.swing.JTextArea;

import org.apache.commons.io.FileUtils;
import org.apache.commons.io.FilenameUtils;

import various.common.light.files.om.DeleteFilesByExtensionDTO;
import various.common.light.gui.dialogs.msg.JOptionHelper;
import various.common.light.utility.log.SafeLogger;
import various.common.light.utility.manipulation.ConversionUtils;
import various.common.light.utility.string.StringWorker;
import various.common.light.utility.string.StringWorker.EOL;

public class FileWorker {

	public static SafeLogger logger = new SafeLogger(FileWorker.class);

	private static JOptionHelper dialogHelper = new JOptionHelper(null);

	public static File copyFile(File source, File dest, boolean overwrite) {

		long startTime = System.currentTimeMillis();

		File esit = null;

		if (!source.isFile()) {
			logger.error("Nothing to copy, missing file: " + source);
			return null; // the destination is left as it is
		}
		if (overwrite && isSameFile(source, dest)) {
			return dest; // a file over itself: deleting the destination would delete the source
		}

		// if dir not existing or dest file not existing
		if(!dest.exists()) {
			dest.getParentFile().mkdirs();
			try {
				dest.createNewFile();
			} catch (IOException e) {
				logger.error("Exception happened!", e);
				esit = null;
			}
		}else {
			if(overwrite) {
				logger.debug("File existing: user allowed to overwrite.");
				dest.delete();
				try {
					dest.createNewFile();
				} catch (IOException e) {
					logger.error("Exception happened!", e);
					esit = dest;
				}
			}else {
				// else give it unique name
				dest = FileWorker.renameJavaObjFile(dest);
			}
		}
		try {
		    FileUtils.copyFile(source, dest);
		    logger.debug("File written: "+dest.getAbsolutePath()+"\nSize: " + ConversionUtils.coolFileSize(dest));
		    esit = dest;
		} catch (IOException e) {
			logger.error("Exception happened!", e);
		   esit = null;
		}

		logger.info("copyFile -> Finished in " + String.valueOf(System.currentTimeMillis()-startTime) + " ms");
		return esit;
	}

	private static boolean isSameFile(File a, File b) {
		try {
			return a.exists() && b.exists() && Files.isSameFile(a.toPath(), b.toPath());
		} catch (IOException e) {
			return a.getAbsoluteFile().equals(b.getAbsoluteFile());
		}
	}

	/** A symbolic link or a Windows junction to a folder: a recursive delete must remove the link, never what it points to */
	public static boolean isFolderLink(File folder) {
		Path path = folder.toPath().toAbsolutePath().normalize();
		try {
			if (Files.isSymbolicLink(path)) {
				return true;
			}
			// junctions are "other"; the folders of a cloud drive can be too, but their real path is their own
			return path.getParent() != null
					&& Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS).isOther()
					&& !path.toRealPath().toFile().equals(new File(path.getParent().toRealPath().toFile(), path.getFileName().toString()));
		} catch (IOException e) {
			return false;
		}
	}

	/**
	 * Renames a file. Changing only upper/lower case works too (on Windows the new name "exists": it is the file itself).
	 * @param overwrite an existing file with the new name is replaced; a folder never is
	 */
	public static void renameFile(File from, File to, boolean overwrite) throws IOException {
		if (isCaseOnlyRename(from, to)) {
			if (!from.renameTo(to)) {
				throw new IOException("Cannot rename " + from + " to " + to.getName());
			}
			return;
		}
		if (to.isDirectory()) {
			throw new IOException("A folder has this name: " + to);
		}
		if (overwrite) {
			Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
		} else {
			Files.move(from.toPath(), to.toPath());
		}
	}

	/** Same file, name different only in upper/lower case */
	public static boolean isCaseOnlyRename(File from, File to) {
		return !from.getName().equals(to.getName()) && from.getName().equalsIgnoreCase(to.getName()) && isSameFile(from, to);
	}

	public static boolean appendFileTxtArea(
			File txtFile,
			JTextArea textArea_1,
			boolean goToStart){
		return appendFileTxtArea(txtFile, textArea_1, goToStart, EOL.defaultEol);
	}

	/**
	 * this method append the content of a txt file (as a string) in the given text area
	 * @param txtFile the source .txt file
	 * @param textArea_1 the text area to be filled with file content
	 * @return
	 */
	public static boolean appendFileTxtArea(
			File txtFile,
			JTextArea textArea_1,
			boolean goToStart,
			EOL eol) {
		return appendFileTxtArea(txtFile, textArea_1, goToStart, eol, null);
	}

	/** Same, reading the file with the given encoding (null: the default one of the application) */
	public static boolean appendFileTxtArea(
			File txtFile,
			JTextArea textArea_1,
			boolean goToStart,
			EOL eol,
			String encoding) {

		long startTime = System.currentTimeMillis();

		int originalPosition = textArea_1.getCaretPosition();

		if(txtFile == null) {
			return false;
		}else {
			logger.info("appendFileTxtArea -> Start...");
			StringBuilder builder = new StringBuilder(100000);
			try {
				FileInputStream readerStream = new FileInputStream(txtFile);
				BufferedReader reader;
				reader = new BufferedReader(new InputStreamReader(readerStream, encoding != null ? encoding : System.getProperty("file.encoding")));
				try {
					// not line by line: a file that does not end with a line break must not get one
					char[] buffer = new char[8192];
					boolean afterCr = false;
					int read;
					while ((read = reader.read(buffer)) > 0) {
						for (int i = 0; i < read; i++) {
							char c = buffer[i];
							if (c == '\r' || (c == '\n' && !afterCr)) {
								builder.append(eol.eol);
							} else if (c != '\n') {
								builder.append(c);
							}
							afterCr = c == '\r';
						}
					}
					reader.close();
					readerStream.close();
				} catch (IOException e) {
					logger.error("", e);
					try {reader.close(); readerStream.close();}
					catch (IOException e1) {}
				}
			} catch (UnsupportedEncodingException | FileNotFoundException e2) {
				logger.error("", e2);
			}finally {
				textArea_1.append(builder.toString());
				logger.info("appendFileTxtArea -> Finished in " + String.valueOf(System.currentTimeMillis()-startTime) + " ms");
			}
			textArea_1.requestFocus();
			if (goToStart) {
				textArea_1.setCaretPosition(0);
			}else try{
				if(originalPosition > textArea_1.getText().length()) {
					textArea_1.setCaretPosition(textArea_1.getDocument().getLength()-1);
				}else {
					textArea_1.setCaretPosition(originalPosition);
				}
			}catch (Exception e) {
				// avoided outOfBounds
			}
		}
		return true;
	}

	public static boolean appendStringToFile(String source, File outFile, boolean createIfNotExisting, EOL eol) {

		if(outFile == null || (!outFile.exists() && !createIfNotExisting))
			return false;

		try {
			if(!outFile.exists())
				outFile.createNewFile();

			String outString = eol != null
					? StringWorker.normalizeStringToEol(source, eol)
					: source;

		    Files.write(outFile.toPath(), outString.getBytes(java.nio.charset.StandardCharsets.UTF_8), StandardOpenOption.APPEND);

		}catch (IOException e) {
		    logger.error("Error appending String to file to file", e);
		    return false;
		}

		return true;
	}


	/**
	 * This method writes a string to a file with given EOL (if null default will be used)
	 * @param source the source string to write on file
	 * @param outFile the ouput file to write in
	 * @param overwrite if true overwrite existing file
	 * @return
	 * @throws IOException
	 */
	public static boolean writeStringToFile(String source, File outFile, boolean overwrite, EOL eol) throws IOException {
		String outString = eol != null
				? StringWorker.normalizeStringToEol(source, eol)
				: source;

		return writeStringToFile(outString, outFile, overwrite);
	}

	/**
	 * This method writes a string to a file
	 * @param source the source string to write on file
	 * @param outFile the ouput file to write in
	 * @param overwrite if true overwrite existing file
	 * @return
	 * @throws IOException
	 */
	public static boolean writeStringToFile(String source, File outFile, boolean overwrite) throws IOException {
		return writeStringToFileEncoded(source, outFile, overwrite, null);
	}

	/**
	 * Same, writing with the given encoding (null: the default one of the application).
	 * An existing file is never deleted: the new content is first written in full beside it (encoding, space on disk), then over it,
	 * so permissions, attributes and links stay. If the last step fails the copy beside is kept.
	 */
	public static boolean writeStringToFileEncoded(String source, File outFile, boolean overwrite, String encoding) throws IOException {

		long startTime = System.currentTimeMillis();
		logger.info("writeStringToFile -> Start (outFile : " + outFile + ")");

		byte[] content = source.getBytes(encoding != null ? encoding : System.getProperty("file.encoding"));

		if (outFile.exists() && overwrite) {
			overwriteSafely(content, outFile);
		} else {
			if (outFile.exists()) {
				outFile = FileWorker.renameJavaObjFile(outFile);
			}
			if (!outFile.createNewFile()) {
				return false;
			}
			Files.write(outFile.toPath(), content);
		}

		logger.info("writeStringToFile -> Finished in " + String.valueOf(System.currentTimeMillis()-startTime) + " ms");
		return true;
	}

	/** Tests replace it to fail in the middle of a write */
	interface Opener {
		OutputStream open(File target) throws IOException;
	}

	static Opener overwriteOpener = target -> Files.newOutputStream(target.toPath(), StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);

	private static OutputStream openForOverwrite(File target) throws IOException {
		return overwriteOpener.open(target);
	}

	private static void overwriteSafely(byte[] content, File target) throws IOException {
		if (!target.isFile()) {
			throw new IOException("Not a file: " + target);
		}
		File copy = new File(target.getAbsoluteFile().getParentFile(), target.getName() + "~.tmp"); // OneDrive does not sync .tmp files
		boolean copied = false;
		if (!copy.exists()) {
			boolean created = false;
			try {
				created = copy.createNewFile();
			} catch (IOException e) {
				logger.debug("No safety copy in this folder, writing directly: " + target);
			}
			if (created) {
				try {
					Files.write(copy.toPath(), content);
					copied = true;
				} finally {
					if (!copied) {
						copy.delete(); // disk full: the file is still the old one
					}
				}
			}
		}
		// a read-only file has always been saved: it stays read-only
		boolean readOnly = !target.canWrite() && target.setWritable(true);
		boolean touched = false;
		try (OutputStream out = openForOverwrite(target)) {
			touched = true;
			out.write(content);
		} catch (IOException e) {
			if (copied && !touched) {
				copy.delete(); // refused before touching the file (in use, no permission): the old content is still there
			}
			throw e; // touched: the file can be cut, the copy beside it is the only complete one and stays
		} finally {
			if (readOnly) {
				target.setWritable(false);
			}
		}
		if (copied) {
			copy.delete();
		}
	}

	public static String readFileAsString(
			File toRead,
			String encoding) throws IOException {
		return readFileAsString(toRead, encoding, EOL.defaultEol);
	}

	// returns true if given file contains more than N lines
	public static boolean checkIfHasMoreThanNLines(
			File toRead,
			int limit) {

		if(toRead == null || !toRead.exists()) {
			return false;
		}

		String defaultEncoding = System.getProperty("file.encoding");

		logger.info("readFileAsString -> Start...");

		BufferedReader reader = null;
		try {
			FileInputStream readerStream = new FileInputStream(toRead);
			reader = new BufferedReader(new InputStreamReader(readerStream, defaultEncoding));
		} catch (Exception e1) {
			logger.debug("Cannot read with default encoding: " + defaultEncoding);
			try {
				reader.close();
			} catch(Exception e) {
			}

			return false;
		}

		try {
			String line = reader.readLine();

			int i = 0;
			while ( line != null) {
				if(i >= limit)
					return true;

				line = reader.readLine();
				i++;
			}
		} catch (IOException e) {
			return false;
		}finally {
			try {
				reader.close();
			} catch (IOException e) {
				e.printStackTrace();
			}
		}

		return false;
	}

	public static String readFileAsString(
			File toRead,
			String encoding,
			EOL eol) throws IOException {

		if(toRead == null || !toRead.exists()) {
			throw new IOException();
		}

		String defaultEncoding = System.getProperty("file.encoding");
		encoding = encoding != null ? encoding : defaultEncoding;

		logger.info("readFileAsString -> Start...");
		long startTime = System.currentTimeMillis();

		StringBuilder builder = new StringBuilder(100000);
		FileInputStream readerStream = new FileInputStream(toRead);
		BufferedReader reader;
		try {
			reader = new BufferedReader(new InputStreamReader(readerStream, encoding));
		} catch (Exception e1) {
			logger.debug("Cannot read with given encoding: " + encoding + " - Using default: " + defaultEncoding);
			reader = new BufferedReader(new InputStreamReader(readerStream, defaultEncoding));
		}
		try {
			String line = reader.readLine();

			while ( line != null) {
				builder.append(line);
				line = reader.readLine();
				builder.append(eol.eol);
			}
		} catch (IOException e) {
			throw e;
		}finally {
			reader.close();
		}

		logger.info("readFileAsString -> Finished in " + String.valueOf(System.currentTimeMillis()-startTime) + " ms");
		return builder.toString();
	}

	/**
	 * This method read from a file and give a String representation of content
	 * @param toRead the source file to read
	 * @return
	 * @throws IOException
	 */
	public static String readFileAsString(File toRead) throws IOException {
		return readFileAsString(toRead, null);
	}

	public static boolean loadFileTxtArea(
			File txtFile,
			JTextArea textArea_1,
			JLabel lblCurrentFile,
			String extensionFilter) {
		return loadFileTxtArea(txtFile, textArea_1, lblCurrentFile, extensionFilter, EOL.defaultEol);
	}


	/**
	 * this method writes the content of a given extension file (as a string) in the given text area, updating also the given label with description
	 * @param txtFile the source .txt file
	 * @param textArea_1 the text area to be filled with file content
	 * @param lblCurrentFile the label that will contain the info about operation, this can be null
	 * @param extension filter can be null, or specified if you want to filter only a type of file admitted
	 * @return
	 */
	public static boolean loadFileTxtArea(
			File txtFile,
			JTextArea textArea_1,
			JLabel lblCurrentFile,
			String extensionFilter,
			EOL eol) {

		if(txtFile == null) {
			return false;
		}

		long startTime = System.currentTimeMillis();
		logger.info("loadFileTxtArea -> Start...");

		if(extensionFilter != null && !FilenameUtils.getExtension(txtFile.getAbsolutePath()).equals(extensionFilter)) {
			dialogHelper.warn(I18n.fmt("msg.select_valid_ext_file", extensionFilter), null);

		} else {
			BufferedReader reader;
			StringBuilder builder = new StringBuilder();
			textArea_1.setText("");

			try {
				reader = new BufferedReader(new FileReader(txtFile.getAbsolutePath()));

				String line;

				while ((line = reader.readLine()) != null) {
					builder.append(line).append(eol.eol);
				}

				textArea_1.append(builder.toString());
				reader.close();
				if (lblCurrentFile != null) {
					lblCurrentFile.setText(txtFile.getParentFile().getName() + "\\" + txtFile.getName());
				}

			} catch (Exception e1) {
				dialogHelper.error(I18n.t("msg.error_loading_file"), (String)null);
				logger.error("Exception happened!", e1);
				return false;
			}

		}

	    logger.info("loadFileTxtArea -> Finished in " + String.valueOf(System.currentTimeMillis()-startTime) + " ms");
		return true;
	}

	/**
	 * this method change name of java File variable until the result is a non existent file
	 * It do that adding (i) numbers at the end of the file name, just before the start of the
	 * extension . THIS DOES NOT ACTUALLY CHANGE PHYSIC FILE'S NAME! (it changes only java object
	 * until it represents a non-existing file in the same parent directory as the given one.
	 *
	 * @param file
	 * @return the new variable representing non existing file, useful to call before create a new file
	 * 	to ensure that it is a not existing one.
	 */
	public static File renameJavaObjFile(File file) {
		if (!file.exists()) {
			return file;
		}
		// only the name: a dot in a parent folder is not an extension
		String fileName = file.getName();
		int dot = fileName.lastIndexOf('.');
		String base = dot > 0 ? fileName.substring(0, dot) : fileName;
		String extension = dot > 0 ? fileName.substring(dot) : "";
		java.util.regex.Matcher numbered = NUMBERED_NAME.matcher(base);
		if (numbered.matches()) {
			base = numbered.group(1); // "name(2)" counts again from "name"
		}
		for (int counter = 1;; counter++) {
			File candidate = new File(file.getParentFile(), base + "(" + counter + ")" + extension);
			if (!candidate.exists()) {
				return candidate;
			}
		}
	}

	private static final java.util.regex.Pattern NUMBERED_NAME = java.util.regex.Pattern.compile("(.+)\\(\\d+\\)");

	/**
	 * This method is meant to delete all folder content, deleting recursively also the folders inside it.
	 * the given folder won't be deleted, only it's content will be.
	 *
	 * @param folder the source folder to be emptied
	 * @return deleted: false if at least one deletion have incurred in some errors
	 */
	public static boolean deleteDirContentRecursive(File folder) {
		boolean deleted = true;
		long startTime = System.currentTimeMillis();
		out.println("deleteDirContentRecursive -> Start...");

		File[] files = folder.listFiles();
	    if(files!=null) { //some JVMs return null for empty dirs
	        for(File f: files) {
	            if(f.isDirectory()) {
	                boolean del = FileWorker.deleteDirContentInclRoot(f);
	                if(del==false) {
	                	deleted = false;
	                }
	            } else {
	                boolean del = f.delete();
	                if(del==false) {
	                	deleted = false;
	                }
	            }
	        }
	    }

	    out.println("deleteDirContentRecursive -> Finished in " + String.valueOf(System.currentTimeMillis()-startTime) + " ms");
	    return deleted;
	}

	/**
	 * This method is meant to delete all folder content, excluding sub-directories and their content.
	 * the given folder won't be deleted, only it's content files will be.
	 *
	 * @param folder the source folder, which content files have to be deleted
	 * @return deleted: false if at least one deletion have incurred in some errors
	 */
	public static boolean deleteDirContent(File folder) {
		boolean deleted = true;
		long startTime = System.currentTimeMillis();
		logger.info("deleteDirContent -> Start...");

		File[] files = folder.listFiles();
	    if(files!=null) { //some JVMs return null for empty dirs
	        for(File f: files) {
	            if(f.isFile()) {
	            	deleted = f.delete() && deleted;
	            }
	        }
	    }

	    logger.info("deleteDirContent -> Finished in " + String.valueOf(System.currentTimeMillis()-startTime) + " ms");
	    return deleted;
	}

	/**
	 * same as deleteDirContentRecursive but this one deletes also the root folder
	 * @param folder
	 * @return
	 */
	public static boolean deleteDirContentInclRoot(File folder) {
		boolean deleted = true;
		long startTime = System.currentTimeMillis();
		out.println("deleteDirContentInclRoot -> Start...");

		File[] files = isFolderLink(folder) ? null : folder.listFiles();
	    if(files!=null) { //some JVMs return null for empty dirs
	    	for(File f: files) {
		        try {
					    if(f.isDirectory()) {
					        boolean del = deleteDirContentInclRoot(f);
					        if(del==false) {
					        	deleted = false;
					        }
					    } else {
					        boolean del = f.delete();
					        if(del==false) {
					        	deleted = false;
					        }
					    }
				} catch (Exception e) {
					logger.error("Cannot delete file: " + f, e);
					deleted = false;
				}
	    	}
	    }

	    // at the end delete given container folder too
	    if (!folder.delete() && folder.exists()) {
	    	deleted = false;
	    }

	    logger.info("deleteDirContentInclRoot -> Finished in " + String.valueOf(System.currentTimeMillis()-startTime) + " ms");
	    return deleted;
	}

	public static void moveDirectory(File directoryToMove, File destination, StandardCopyOption copyOption) throws IOException {
		Files.move(directoryToMove.toPath(), destination.toPath(), copyOption);
	}

	/**
	 * this method is used to physically copy the content of a folder inside a destination folder
	 * (works also for a source file instead of a source folder).
	 * @param source Directory or file
	 * @param destination Directory container / target file, to replace if exists
	 * @throws IOException after trying everything, if something was not copied (its message names what)
	 */
	public static void copyDirectoryContents(File source, File destination) throws IOException{

		List<String> failed = new ArrayList<>();

		long startTime = System.currentTimeMillis();
		logger.info("copyDirectoryContents -> Start...");

		for(File file : FileWorker.getAllContent(destination, CustomFileFilters.ALL_FOUND)) {
			try {
				file.setWritable(true);
			} catch(Exception e) {
				logger.warn("Cannot set writable file: " + file, e);
			}
		}

		if(source.isDirectory()) {
			for (File curr : source.listFiles()) {
				logger.info("Copying "+curr+" \n  => into "+destination);
				try {
					FileUtils.copyToDirectory(curr, destination);
				} catch (Exception e) {
					logger.error("An error occurred while copying \"" + curr + "\" into " + destination, e);
					failed.add(curr.getName() + " (" + e.getMessage() + ")");
				}
			}
		}
		if(!failed.isEmpty()) {
			throw new IOException("Not copied: " + String.join(", ", failed));
		}

		out.println("copyDirectoryContents -> Finished in " + String.valueOf(System.currentTimeMillis()-startTime) + " ms");
	}

	public static boolean isTextAreaEqualToFileContent(JTextArea textArea, File fileToCheck) throws IOException {
		if(textArea == null || fileToCheck == null || !fileToCheck.exists()) {
			return false;
		}

		String fileRead = readFileAsString(fileToCheck);
		// the document of a text area holds only \n: the EOL of the file is not a change of content
		if(fileRead != null && StringWorker.normalizeStringToLF(fileRead).equals(StringWorker.normalizeStringToLF(textArea.getText()))) {
			return true;
		}

		return false;
	}

	/**
	 * this method is used to physically copy the content of a folder inside a distination folder
	 * (works also for a source file instead of a source folder).
	 * @param source Directory or file
	 * @param destination Directory container / target file, to replace if exists
	 * @param extFilter is the extension to filter and mantain // ex: "png", "txt"
	 * if it's "" then every extension will be kept
	 * @throws IOException
	 */
	public static void copyDirectoryContents(File source, File destination, boolean overwrite, String extFilter) throws IOException{

		long startTime = System.currentTimeMillis();
		logger.info("copyDirectoryContents -> Start...");

		if(source.isDirectory()) {
			File[] srcFiles = source.listFiles();
			if (srcFiles!=null) {
				for (File file : srcFiles) {

					if (extFilter.equals("") || FilenameUtils.getExtension(file.getName()).equalsIgnoreCase(extFilter)) {
						File newFile = new File(destination, file.getName());
						if (newFile.exists() && !overwrite) {
							// if file i exists and overwrite specified as false, then use the function to
							// correct the name until it's not unique
							newFile = new File(destination, FileVarious.uniqueJavaObjFile(newFile).getName());
						}
						Files.copy(file.toPath(), newFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
					}
				}
			}
		}

		logger.info("copyDirectoryContents -> Finished in " + String.valueOf(System.currentTimeMillis()-startTime) + " ms");
	}

	/**
	 * This method copy the structure of the source dir, copying any found folder inside it (comprising source dir),
	 * and creates the same structure in the given destination dir. If inside dest dir there is a folder with same name
	 * as source dir, it creates a unique name.
	 * @param sourceDir
	 * @param destinationRootDir
	 * @return true if every folder is created, false in the other case (some folder may be missing)
	 * @throws IOException
	 */
	public static boolean copyDirStructure(File sourceDir, File destinationRootDir, boolean recreateRoot) throws IOException {

		if(!sourceDir.exists() || FileVarious.checkIfContainedInDir(destinationRootDir, sourceDir)) {
			throw new IOException();
		}

		long startTime = System.currentTimeMillis();
		logger.info("copyDirStructure -> Start...");

		boolean esit = true;
		String destRootPath = destinationRootDir.getAbsolutePath();

		// only first round recreates the source dir - if all the time cycle never ends
		if(recreateRoot) {
			destRootPath = destRootPath+"/"+sourceDir.getName();
			destRootPath = FileVarious.getUniqueNameFile(new File(destRootPath));
			new File(destRootPath).mkdir();
		}

		File[] foundDirectories = sourceDir.listFiles(CustomFileFilters.customTypeFilter(CustomFileFilters.DIR_ONLY));
		for(File current : foundDirectories) {
			File destCurrent = new File(destRootPath + "/" + current.getName());

			// recursive repeat for current source folder inside root
			if(!copyDirStructure(current, destCurrent, false) && !destCurrent.exists()) {
				esit = false;
			};

			// copy current directory
			if(!destCurrent.mkdirs() && !destCurrent.exists()) {
				esit = false;
			}

		}

		logger.info("copyDirStructure -> Finished in " + String.valueOf(System.currentTimeMillis()-startTime) + " ms");
		return esit;
	}

	/**
	 * this method delete recursively the given directory's content, deleting only files that match the given extensions (upper or lower case is the same).
	 * @param rootDir
	 * @param extListCommaSeparated list of extension to delete separated by a comma (spaces will be removed)
	 * @return true if all is deleted, false if something is still present
	 */
	public static DeleteFilesByExtensionDTO emptyDirContentByExt(File rootDir, String extListCommaSeparated) {
		DeleteFilesByExtensionDTO response = new DeleteFilesByExtensionDTO();

		// validate input before start
		if(rootDir== null || !rootDir.exists()) {
			response.setEsit(false);
			return response;
		}

		boolean esit = true;
		extListCommaSeparated = StringWorker.trimToEmpty(extListCommaSeparated);
		// every file only when nothing at all is specified: an empty item of a list ("jpg,,txt") matches nothing
		boolean everyFile = extListCommaSeparated.isEmpty() || extListCommaSeparated.equals("*");
		String[] extensionsList = extListCommaSeparated.split(",");
		for(String currExtension : extensionsList) {
			currExtension = currExtension.trim(); // remove whitespaces at start and at end
			if (currExtension.startsWith("*")) {
				currExtension = currExtension.substring(1); // "*.txt"
			}
			currExtension = FileVarious.removeIllegalCharsFromExtension(currExtension);
			if (!everyFile && currExtension.replace(".", "").isEmpty()) {
				continue;
			}

			// delete content of current cleaned extension: "txt" is ".txt", not every name that ends with those letters
			String suffix = everyFile || currExtension.startsWith(".") ? currExtension : "." + currExtension;
			File[] foundCurrExtContent = rootDir.listFiles(CustomFileFilters.customTypeFilter(CustomFileFilters.FILE_ONLY, suffix, false));
			if (foundCurrExtContent == null) {
				esit = false; // folder that cannot be read
				continue;
			}
			boolean found = foundCurrExtContent.length != 0;

			for(File current : foundCurrExtContent) {
				// delete current if file
				if(!FileUtils.deleteQuietly(current)) {
					esit = false;
				}
			}

			// recursion for found folders inside current
			File[] foundCurrDirs = rootDir.listFiles(CustomFileFilters.customTypeFilter(CustomFileFilters.DIR_ONLY));
			for(File currentFoundDir : foundCurrDirs == null ? new File[0] : foundCurrDirs) {
				if (isFolderLink(currentFoundDir)) {
					continue;
				}
				DeleteFilesByExtensionDTO subResponse = emptyDirContentByExt(currentFoundDir, currExtension);
				esit = (subResponse.isEsit() == false)? false : esit;
				found |= !subResponse.isNothingFound();
			}

			// "not found" only if neither this folder nor the ones inside it had such files
			if (found) {
				response.setNothingFound(false);
			} else if (!response.getNotFoundExtensionResult().contains(currExtension)) {
				response.getNotFoundExtensionResult().add(currExtension);
			}
		}

		response.setEsit(esit);

		return response;
	}

	/**
	 * this method delete recursively the given directory's content, without deleting the folders in it.
	 * @param dirToEmpy
	 * @return true if all is deleted, false if something is still present
	 */
	public static boolean emptyDirContentFolderOnly(File dirToEmpy) {
		if(!dirToEmpy.exists()) {
			return false;
		}

		boolean esit = true;

		File[] foundContent = dirToEmpy.listFiles(CustomFileFilters.customTypeFilter(CustomFileFilters.ALL_FOUND));
		if (foundContent == null) {
			return false; // folder that cannot be read
		}
		for(File current : foundContent) {

			// delete current if file
			if(current.isFile() && !FileUtils.deleteQuietly(current)) {
				esit = false;
			}

			// recursive delete content if folder
			if(current.isDirectory() && !isFolderLink(current) && !emptyDirContentFolderOnly(current)) {
				esit = false;
			};
		}

		return esit;
	}

	/**
	 * List all files in directory and his subdirectories.
	 * Use CustomFileFilters class and his parameters to select type of search.
	 * @param sourceDir
	 * @param filterType
	 * @return
	 */
	public static List<File> getAllContent(File sourceDir, String filterType) {
		List<File> result = new ArrayList<>();
		File[] children = sourceDir.listFiles();
		if(children == null) {
			return result; // not there yet, or not readable
		}
		for(File found : children) {
			if(found.isDirectory()) {
				result.addAll(getAllContent(found, filterType));
			}else if(CustomFileFilters.fileAccepted(filterType)){
				result.add(found);
			}
		}
		return result;
	}

	public static File copyFileIntoDir(File source, File destdir, boolean overwrite, String tempDir) {

		if(destdir == null || source == null || !source.exists()) {
			return null;
		}

		long startTime = System.currentTimeMillis();
		File targetNewFile = new File(destdir.getAbsolutePath() + File.separator + source.getName());
		logger.info("copyFileIntoDir -> Start...");

		boolean esit = false;

		// if dir not existing or dest file not existing
		if(!destdir.exists()) {
			destdir.getParentFile().mkdirs();
			destdir.mkdir();
		}

		if(!overwrite) {
			logger.debug("File exists: "+targetNewFile.getAbsolutePath()+" -> starting rename");
			// Create unique file name and write a copy into temp folder, using it as source
			targetNewFile = FileVarious.uniqueJavaObjFile(targetNewFile);
			copyFile(source, new File(tempDir + targetNewFile.getName()), true);
			source = new File(tempDir + targetNewFile.getName());
			logger.debug("File renamed and -> " + targetNewFile.getAbsolutePath()+" -> copied into temp directory: " + tempDir);
		}

		try {
		    FileUtils.copyFileToDirectory(source, destdir, true);
		    logger.debug("File written: "+destdir.getAbsolutePath()+"\nSize: " + ConversionUtils.coolFileSize(destdir));
		    esit = true;
		} catch (IOException e) {
			logger.error("Exception happened!", e);
		   esit = false;
		}

		logger.info("copyFileIntoDir -> Finished in " + String.valueOf(System.currentTimeMillis()-startTime) + " ms");

		return (esit)? new File(destdir.getAbsolutePath()+File.separator + source.getName()) : null;
	}

	public static final void mkDirs(String... mkdirList) {
		if(mkdirList != null) {
			for(String dir : mkdirList) {
				try {
					new File(dir).mkdirs();
				} catch (Exception e) {
					logger.warn("Cannot apply mkDirs to given source: " + dir);
				}
			}
		}
	}

	public static final void cleanupDirs(String... mkdirList) {
		if(mkdirList != null) {
			for(String dir : mkdirList) {
				try {
					deleteDirContentRecursive(new File(dir));
				} catch (Exception e) {
					logger.warn("Cannot cleanup given source: " + dir);
				}
			}
		}
	}
}
