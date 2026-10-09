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
}
