package au.com.newint.newinternationalist;

import android.content.Context;
import android.os.Environment;
import android.os.Looper;
import android.preference.PreferenceManager;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Resolves storage once per process; never waits for Android's storage service on the UI thread. */
final class StorageDirectories {
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static volatile File activeDirectory;
    private static Future<?> initialization;
    private static volatile Throwable failure;

    static synchronized void initialize(Context context) {
        if (initialization != null) return;
        Context app = context.getApplicationContext();
        initialization = IO.submit(() -> {
            try {
                boolean external = PreferenceManager.getDefaultSharedPreferences(app)
                        .getBoolean(app.getString(R.string.use_external_storage), false);
                activeDirectory = resolve(app, external);
            } catch (RuntimeException e) {
                failure = e;
                android.util.Log.e("Storage", "Unable to initialize storage", e);
            }
        });
    }

    static Throwable failure() {
        return failure;
    }

    static synchronized void retry(Context context) {
        if (failure == null) return;
        failure = null;
        initialization = null;
        initialize(context);
    }

    static boolean isReady() {
        return activeDirectory != null;
    }

    static File get() {
        if (!isReady()) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                throw new IllegalStateException("Storage must be initialized before displaying library content");
            }
            initialize(MainActivity.applicationContext);
            try {
                initialization.get();
                if (failure != null) throw new IllegalStateException("Storage unavailable", failure);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Storage initialization interrupted", e);
            } catch (java.util.concurrent.ExecutionException e) {
                throw new IllegalStateException("Storage initialization failed", e.getCause());
            }
        }
        return activeDirectory;
    }

    /** Worker-only, fresh discovery for startup and explicit storage migrations. */
    static File resolve(Context context, boolean external) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            throw new IllegalStateException("Storage discovery must run on a worker");
        }
        File internal = context.getFilesDir();
        if (!external) return internal;
        File[] directories = context.getExternalFilesDirs(null);
        if (directories == null) return internal;
        for (File directory : directories) {
            if (directory != null && !Environment.isExternalStorageEmulated(directory)
                    && Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState(directory))) {
                return directory;
            }
        }
        return internal;
    }
}
