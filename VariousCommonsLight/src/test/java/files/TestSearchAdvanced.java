package files;

import java.io.File;
import java.io.IOException;
import java.util.List;

import org.junit.Ignore;
import org.junit.Test;

import various.common.light.files.search.FileNameSearchAdvanced;
import various.common.light.files.search.FileNameSearchAdvanced.SearchType;

public class TestSearchAdvanced {

//	private static final String MATCH = "MATCH_TEST";
//	private static final File rootFolder = new File("TEST_ROOT_FOLDER");

	private static final boolean IGNORE_CASE = false;
	private static final String MATCH = "sAmple";
	private static final String MATCH_wildcard = "*Ample*";
	private static final File rootFolder = new File("C:\\Users\\xx\\Desktop\\Crypter Test\\BACKUP_ECLIPSE");
//	private static final File rootFolderLight = new File("C:\\Users\\xx\\Desktop\\Crypter Test\\BACKUP_ECLIPSE\\RemoteSystemsTempFiles");
	
	@Test
//	@Ignore
	public void testAllSearchDeepWildcard() throws IOException {
		
		System.out.print("TEST_SEARCH ALL (DEEP SEARCH) INSIDE: " + rootFolder.getCanonicalPath());
		searchTest(MATCH_wildcard, SearchType.ALL, true, true);
	}
	
	
	// ######## UTILITY ###########
	private void searchTest(String match, SearchType type, boolean deepSearch, boolean wildcardMode) {
		long start = System.currentTimeMillis();
		
		List<File> result = FileNameSearchAdvanced.findByMatch(
				rootFolder, match, false, type, deepSearch, IGNORE_CASE, wildcardMode);
		
		long end = System.currentTimeMillis();
		printElapsed(result.size(), start, end);
		
		int i = 1;
		for(File res : result) {
			System.out.println("RESULT N� " + i + " -> " +  res);
			i++;
		}
		
		System.out.println("\n\n ############################# END ##################################\n\n");
	}
	
	private void printElapsed(int i, long start, long end) {
		System.out.println ("   => TEST COMPLETED with " 
				+ i + " results (" + "Elapsed milliseconds: " + (end-start) + ")\n\n");
	}
}
