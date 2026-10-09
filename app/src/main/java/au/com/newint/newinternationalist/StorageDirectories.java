package au.com.newint.newinternationalist;

import android.content.Context;
import android.os.Environment;
import android.os.Looper;
import android.preference.PreferenceManager;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Resolves storage on a worker and refreshes it when removable volumes change. */
final class StorageDirectories {
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static volatile File activeDirectory;
    private static Future<?> initialization;
    private static volatile Throwable failure;
    private static boolean receiverRegistered;
    private static final java.util.concurrent.CopyOnWriteArrayList<Runnable> listeners =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    static void addListener(Runnable listener) { listeners.add(listener); }
    static void removeListener(Runnable listener) { listeners.remove(listener); }

    static void refresh(Context context) {
        Context app = context.getApplicationContext();
        IO.execute(() -> {
            try {
                File selected = resolve(app, PreferenceManager.getDefaultSharedPreferences(app)
                        .getBoolean(app.getString(R.string.use_external_storage), false));
                File previous = activeDirectory;
                activeDirectory = selected;
                if (!selected.equals(previous)) {
                    new android.os.Handler(Looper.getMainLooper()).post(() -> {
                        for (Runnable listener : listeners) listener.run();
                    });
                }
            } catch (RuntimeException e) {
                android.util.Log.e("Storage", "Unable to refresh storage", e);
            }
        });
    }

    private static void registerStorageReceiver(Context app) {
        if (receiverRegistered) return;
        android.content.IntentFilter filter = new android.content.IntentFilter();
        filter.addAction(android.content.Intent.ACTION_MEDIA_MOUNTED);
        filter.addAction(android.content.Intent.ACTION_MEDIA_UNMOUNTED);
        filter.addAction(android.content.Intent.ACTION_MEDIA_EJECT);
        filter.addAction(android.content.Intent.ACTION_MEDIA_REMOVED);
        filter.addAction(android.content.Intent.ACTION_MEDIA_BAD_REMOVAL);
        filter.addDataScheme("file");
        // These are protected system broadcasts; the receiver only schedules worker IO.
        app.registerReceiver(new android.content.BroadcastReceiver() {
            @Override public void onReceive(Context context, android.content.Intent intent) {
                refresh(context);
            }
        }, filter);
        receiverRegistered = true;
    }

    static synchronized void initialize(Context context) {
        if (initialization != null) return;
        Context app = context.getApplicationContext();
        registerStorageReceiver(app);
        initialization = IO.submit(() -> {
            try {
                boolean external = PreferenceManager.getDefaultSharedPreferences(app)
                        .getBoolean(app.getString(R.string.use_external_storage), false);
                File selected = resolve(app, external);
                try {
                    StorageMigration.cleanupAfterActivation(app, selected);
                } catch (java.io.IOException | RuntimeException e) {
                    // Keep the journal and source for a later retry; the copied library is usable.
                    android.util.Log.e("Storage", "Deferred cleanup remains pending", e);
                }
                activeDirectory = selected;
            } catch (RuntimeException e) {
                failure = e;
                android.util.Log.e("Storage", "Unable to initialize storage", e);
            }
        });
    }

    static String relativePath(File file) {
        String prefix = get().getAbsolutePath() + File.separator;
        String path = file.getAbsolutePath();
        return path.startsWith(prefix) ? path.substring(prefix.length()) : null;
    }

    static File currentFile(File original, String relativePath) {
        return relativePath == null ? original : new File(get(), relativePath);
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
            try {
                if (directory != null && !Environment.isExternalStorageEmulated(directory)
                        && Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState(directory))) {
                    return directory;
                }
            } catch (IllegalArgumentException ignored) {
                // The volume can disappear between enumeration and the state query.
            }
        }
        return internal;
    }
}
