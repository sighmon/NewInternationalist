package au.com.newint.newinternationalist;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.test.AndroidTestCase;
import org.apache.commons.io.FileUtils;
import java.io.File;
import java.nio.charset.StandardCharsets;

public class StorageMigrationTest extends AndroidTestCase {
    private File root, source, destination;
    private SharedPreferences prefs;
    private Context context;

    @Override protected void setUp() throws Exception {
        super.setUp();
        root = new File(getContext().getCacheDir(), "migration-test").getCanonicalFile();
        FileUtils.deleteDirectory(root);
        source = new File(root, "source");
        destination = new File(root, "destination");
        source.mkdirs();
        destination.mkdirs();
        prefs = getContext().getSharedPreferences("migration-test", 0);
        prefs.edit().clear().commit();
        context = new ContextWrapper(getContext()) {
            @Override public File getFilesDir() { return source; }
            @Override public File[] getExternalFilesDirs(String type) { return new File[]{destination}; }
            @Override public SharedPreferences getSharedPreferences(String name, int mode) { return prefs; }
        };
    }

    @Override protected void tearDown() throws Exception {
        prefs.edit().clear().commit();
        FileUtils.deleteDirectory(root);
        super.tearDown();
    }

    private void write(File dir, String name, String text) throws Exception {
        FileUtils.writeStringToFile(new File(dir, name), text, StandardCharsets.UTF_8);
    }

    public void testCleanupWaitsForDestinationActivationAndPreservesPrivateFiles() throws Exception {
        write(source, "123/article.json", "magazine");
        write(source, "issues.json", "index");
        write(source, "private-sdk-file", "private");
        assertTrue(StorageMigration.copyAndRecord(context, source, destination, true));
        assertTrue(new File(source, "123/article.json").exists());
        StorageMigration.cleanupAfterActivation(context, source); // Card absent on restart.
        assertTrue(new File(source, "123/article.json").exists());
        StorageMigration.cleanupAfterActivation(context, destination);
        assertFalse(new File(source, "123").exists());
        assertFalse(new File(source, "issues.json").exists());
        assertTrue(new File(destination, "123/article.json").exists());
        assertTrue(new File(source, "private-sdk-file").exists());
        assertFalse(new File(destination, "private-sdk-file").exists());
        assertFalse(prefs.contains("storage.cleanup.source"));
        StorageMigration.cleanupAfterActivation(context, destination); // Idempotent.
    }

    public void testChangedOrMissingDestinationDoesNotDeleteSourceAndCanRetry() throws Exception {
        write(source, "123/article.json", "original");
        assertTrue(StorageMigration.copyAndRecord(context, source, destination, true));
        write(source, "123/article.json", "updated");
        StorageMigration.cleanupAfterActivation(context, destination);
        assertTrue(new File(source, "123/article.json").exists());
        assertTrue(prefs.contains("storage.cleanup.source"));
        new File(destination, "123/article.json").delete();
        StorageMigration.cleanupAfterActivation(context, destination);
        assertTrue(new File(source, "123/article.json").exists());
        write(destination, "123/article.json", "updated");
        StorageMigration.cleanupAfterActivation(context, destination);
        assertFalse(new File(source, "123").exists());
        assertFalse(prefs.contains("storage.cleanup.source"));
    }
}
