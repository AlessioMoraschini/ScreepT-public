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
package various.common.light.utility.hash;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.List;

import various.common.light.utility.log.SafeLogger;
import various.common.light.utility.manipulation.ConversionUtils;
import various.common.light.utility.properties.PropertiesManager;

public class ChecksumHasher {

	private static final long RETRY_MILLIS = 250;

	public static SafeLogger logger = new SafeLogger(ChecksumHasher.class);

	/**
	 * Use only in case of a small file, cause this reads all the bytes from source into memory,
	 * potentially leading to an outOfMemoryException. It's preferrable to use <i>getFileHashBuffered()</i> method.
	 */
	@Deprecated
	public static String getFileHash(File file, HashingFunction algorithm, boolean uppercase) throws Throwable {
		
		if(file == null) return "";
	
		logger.info("Generating hash for file: " + file.getAbsolutePath() + " with algorithm:" + algorithm);
		
		MessageDigest messageDigest = MessageDigest.getInstance(algorithm.algorithmCode);
		messageDigest.update(Files.readAllBytes(file.toPath()));
		byte[] digest = messageDigest.digest();
		
		String result;
		try {
			// NB: hex is not case sensitive!
			result = ConversionUtils.printHexBinary(digest);
			result = (uppercase) ? result.toUpperCase() : result.toLowerCase();
		} catch (Error e) {
			result = "";
		}
		
		logger.info("Generated hash for file: " + file.getAbsolutePath() + ", HASHED:"+result);
		
		return result;
	}
	
	public static String getFileHash(String filePath, HashingFunction algorithm) throws Throwable {
		
		if(filePath == null) return "";
		
		logger.info("Generating hash for file: " + filePath + " with algorithm:"+algorithm);
	         
	    String result = getFileHashBuffered(new File(filePath), algorithm, true);
	    
	    logger.info("Generated hash for file: " + filePath + ", HASHED:"+result);
	    
	    return result;
	}
	
	/**
	 * Use this when reading a big file, cause normal <i>getFileHash()</> can cause a outOfMemoryException 
	 */
	public static String getFileHashBuffered(String file, HashingFunction algorithm) throws NoSuchAlgorithmException {
		
		return getFileHashBuffered(new File(file), algorithm, true);
	}

	/**
	 * Use this when reading a big file, cause normal <i>getFileHash()</> can cause a outOfMemoryException 
	 */
	public static String getFileHashBuffered(String file, HashingFunction algorithm, boolean uppercase) throws NoSuchAlgorithmException {
	
		return getFileHashBuffered(new File(file), algorithm, uppercase);
	}
	
	/**
	 * Use this when reading a big file, cause normal <i>getFileHash()</> can cause a outOfMemoryException 
	 */
	public static String getFileHashBuffered(File file, HashingFunction algorithm, boolean uppercase) throws NoSuchAlgorithmException {
	    try {
	    	return readHash(file, algorithm, uppercase);
	    } catch (NoSuchAlgorithmException ex) {
	    	logger.error("Unsupported algorithm "+ex);
	        throw ex;
	    } catch(Exception e){
	        logger.error("Something has gone wrong while hashing file: " + file, e);
	        return "";
	    }
	}

	private static String readHash(File file, HashingFunction algorithm, boolean uppercase) throws NoSuchAlgorithmException, IOException {
		MessageDigest messageDigest = MessageDigest.getInstance(algorithm.algorithmCode);
		
	    // plain reads: a memory mapped file stays locked on Windows until the garbage collector runs, and a plugin zip just checked
	    // could not be overwritten or deleted ("user-mapped section open")
	    try(InputStream in = Files.newInputStream(file.toPath())) {
	        byte[] buffer = new byte[1 << 16];
	        int read;
	        while((read = in.read(buffer)) != -1) {
	            messageDigest.update(buffer, 0, read);
	        }
	    }
	    
	    String result = ConversionUtils.printHexBinary(messageDigest.digest());
	    result = (uppercase) ? result.toUpperCase() : result.toLowerCase();
	    
	    return result;
	}

	/**
	 * The hash of a file that has just been written, or an exception that says it cannot be read: an antivirus can hold a
	 * download for an instant, and that is not a wrong file. Not on the screen thread, unless {@code maxWaitMillis} is 0.
	 *
	 * @throws UnreadableFileException if the file is missing, or still cannot be read after {@code maxWaitMillis}
	 */
	public static String getReadableFileHash(File file, HashingFunction algorithm, long maxWaitMillis) throws NoSuchAlgorithmException, UnreadableFileException {
		long start = System.nanoTime();
		while (true) {
			try {
				return readHash(file, algorithm, true);
			} catch (IOException e) {
				boolean mayChange = !(e instanceof NoSuchFileException) && !file.isDirectory();
				if (!mayChange || (System.nanoTime() - start) / 1000000 >= maxWaitMillis) {
					throw new UnreadableFileException(file, e);
				}
				logger.warn("Cannot read " + file + " now, trying again: " + e);
			}
			try {
				Thread.sleep(RETRY_MILLIS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new UnreadableFileException(file, e);
			}
		}
	}

	/** True if {@code hash} is the expected one, which can be in a line with other text ("hash  file name"); never for an empty hash */
	public static boolean isExpectedHash(String hash, String expected) {
		if (hash == null || hash.isEmpty() || expected == null) {
			return false;
		}
		for (String word : expected.split("[^0-9A-Za-z]+")) {
			if (word.equalsIgnoreCase(hash)) {
				return true;
			}
		}
		return false;
	}

	public static String getFolderHash(File directory, HashingFunction algorithm, boolean uppercase) throws Throwable {
		if(directory == null) {
			return "";
		} else if (directory.isFile()) {
			return getFileHashBuffered(directory, algorithm, uppercase);
		} else {
			byte[] hashAccumulator = new byte[0];
			File[] contents =  directory.listFiles();
			
			if(contents != null && contents.length > 0) {
				for (File curr : contents) {
					if (curr.isDirectory()) {
						hashAccumulator = ChecksumHasher.xorBytes(getFolderHash(curr, algorithm, uppercase).getBytes("UTF-8"), hashAccumulator);
					} else {
						hashAccumulator = ChecksumHasher.xorBytes(getFileHashBuffered(curr, algorithm, uppercase).getBytes("UTF-8"), hashAccumulator);
					}
				}
			
			} else {
				hashAccumulator = ChecksumHasher.xorBytes(getFileHashBuffered(directory, algorithm, uppercase).getBytes("UTF-8"), hashAccumulator);
			}
			
			return ConversionUtils.printHexBinary(hashAccumulator);
		}
	}

	public static byte[] xorBytes(byte[] first, byte[] second) {
		
		// Select longest as first
		byte[] A = first.length >= second.length ? first : second;
		byte[] B = A.length == first.length ? second : first;
		byte[] xorResult = new byte[A.length];
	
		int i = 0;
		for (byte firstiByte : A) {
			xorResult[i] = (i < B.length) ? (byte) (firstiByte ^ B[i]) : firstiByte;
			i++;
		}
		
		return xorResult;
	}

	//Add salt
	public static byte[] getSalt() throws NoSuchAlgorithmException
	{
	    SecureRandom sr = SecureRandom.getInstance("SHA1PRNG");
	    byte[] salt = new byte[16];
	    sr.nextBytes(salt);
	    return salt;
	}
	
	
	public static boolean equalsFilesChecksum(File A, File B, HashingFunction algorithm) throws Throwable {
		
		String hashA = ChecksumHasher.getFileHashBuffered(A, algorithm, true);
		String hashB = ChecksumHasher.getFileHashBuffered(B, algorithm, true);
		
		// empty: not readable
		return !hashA.isEmpty() && hashA.equals(hashB);
	}

	public static boolean checkFileHash(String filePath, String checksum, HashingFunction algorithm) throws Throwable {
		
		if(filePath == null || checksum == null) return false;
		
		String myChecksum = getFileHashBuffered(filePath, algorithm, true);
		
		return isExpectedHash(myChecksum, checksum);
	}

	public static boolean checkFileHash(File file, String checksum, HashingFunction algorithm) throws Throwable {
		
		if(file == null || checksum == null) return false;
		
		String myChecksum = getFileHashBuffered(file, algorithm, true);
		
		return isExpectedHash(myChecksum, checksum);
	}

	public static boolean checkHashesFromProperties(List<File> filesToCheck, PropertiesManager propsManifest, HashingFunction hashingFunction) throws Throwable {
		if(filesToCheck == null || filesToCheck.isEmpty()) {
			return true;
		}
		
		boolean checked = true;
		String checksum = "";
		boolean tempResult = false;
		
		for(File current : filesToCheck) {
			checksum = propsManifest.getProperty(current.getName());
			if (checksum != null && !"".equals(checksum.trim())) {
				tempResult = checkFileHash(current, checksum, hashingFunction);
				checked = tempResult == false ? false : checked;
			}
		}
		
		return checked;
	}

	public static boolean checkHashFromProperties(File toCheck, PropertiesManager propsManifest, HashingFunction hashingFunction) throws Throwable {
		if(propsManifest == null || toCheck == null || !toCheck.exists()) {
			return false;
		} else {
			String checksum = propsManifest.getProperty(toCheck.getName());
			if (checksum != null && !"".equals(checksum.trim())) {
				// If checksum defined then check current file for it
				return checkFileHash(toCheck, checksum, hashingFunction);
			} else {
				// If reference checksum not defined continue
				return true;
			}
		}
	}
	
}
