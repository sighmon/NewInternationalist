package au.com.newint.newinternationalist;

import android.content.ContextWrapper;
import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;

import java.io.File;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class StorageDirectoriesTest extends AndroidTestCase {
    public void testInternalStorageNeverQueriesExternalVolumes() {
        File internal = new File("/internal/files");
        ContextWrapper context = new ContextWrapper(getContext()) {
            @Override public File getFilesDir() { return internal; }
            @Override public File[] getExternalFilesDirs(String type) {
                throw new AssertionError("Internal storage must not query external volumes");
            }
        };
        assertSame(internal, StorageDirectories.resolve(context, false));
    }

    public void testMissingExternalVolumesFallBackToInternal() {
        File internal = new File("/internal/files");
        ContextWrapper context = new ContextWrapper(getContext()) {
            @Override public File getFilesDir() { return internal; }
            @Override public File[] getExternalFilesDirs(String type) { return new File[]{null}; }
        };
        assertSame(internal, StorageDirectories.resolve(context, true));
    }

    public void testDiscoveryRejectsMainThreadBeforeTouchingStorage() throws Exception {
        CountDownLatch finished = new CountDownLatch(1);
        AtomicReference<Throwable> result = new AtomicReference<>();
        ContextWrapper context = new ContextWrapper(getContext()) {
            @Override public File getFilesDir() {
                throw new AssertionError("No storage access should run on the UI thread");
            }
        };
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                StorageDirectories.resolve(context, true);
            } catch (Throwable error) {
                result.set(error);
            } finally {
                finished.countDown();
            }
        });
        assertTrue("UI callback did not complete", finished.await(5, TimeUnit.SECONDS));
        assertTrue("Expected worker-only guard, got " + result.get(),
                result.get() instanceof IllegalStateException);
    }
    public void testWorkerRefreshRebindsExistingFileCachesInBothDirections() throws Exception {
        StorageDirectories.IO.submit(() -> {}).get(5, TimeUnit.SECONDS);
        java.lang.reflect.Field active = StorageDirectories.class.getDeclaredField("activeDirectory");
        active.setAccessible(true);
        File previous = (File) active.get(null);
        File root = new File(getContext().getCacheDir(), "storage-refresh-test");
        File card = new File(root, "card");
        File internal = new File(root, "internal");
        AtomicReference<File> available = new AtomicReference<>(internal);
        android.content.SharedPreferences prefs = getContext().getSharedPreferences("refresh-test", 0);
        prefs.edit().clear().commit();
        ContextWrapper context = new ContextWrapper(getContext()) {
            @Override public android.content.Context getApplicationContext() { return this; }
            @Override public File getFilesDir() { return available.get(); }
            @Override public android.content.SharedPreferences getSharedPreferences(String name, int mode) {
                return prefs;
            }
            @Override public File[] getExternalFilesDirs(String type) {
                throw new AssertionError("Internal selection must not probe external storage");
            }
        };
        try {
            active.set(null, card);
            FileCacheStreamFactory cache = new FileCacheStreamFactory(new File(card, "123/article.json"), null);
            StorageDirectories.refresh(context);
            StorageDirectories.IO.submit(() -> {}).get(5, TimeUnit.SECONDS);
            assertEquals(internal, StorageDirectories.get());
            assertEquals(new File(internal, "123/article.json"), cache.currentFile());
            try (java.io.OutputStream out = cache.createCacheOutputStream()) {
                assertNotNull(out);
                out.write(42);
            }
            assertTrue(new File(internal, "123/article.json").isFile());
            available.set(card);
            StorageDirectories.refresh(context);
            StorageDirectories.IO.submit(() -> {}).get(5, TimeUnit.SECONDS);
            assertEquals(card, StorageDirectories.get());
            assertEquals(new File(card, "123/article.json"), cache.currentFile());
        } finally {
            active.set(null, previous);
            prefs.edit().clear().commit();
            org.apache.commons.io.FileUtils.deleteDirectory(root);
        }
    }
}
