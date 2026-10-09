package au.com.newint.newinternationalist;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;
import org.apache.commons.io.FileUtils;
import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

/** Durable copy/activate/cleanup journal. All methods run on the storage executor. */
final class StorageMigration {
    private static final String SOURCE = "storage.cleanup.source";
    private static final String DESTINATION = "storage.cleanup.destination";
    private static final String ENTRIES = "storage.cleanup.entries";

    static boolean copyAndRecord(Context context, File source, File destination, boolean external)
            throws IOException {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        if (prefs.contains(SOURCE)) {
            throw new IOException("Previous storage cleanup is still pending; restart with both locations available");
        }
        Set<String> entries = new HashSet<>();
        if (!source.equals(destination)) {
            File[] children = source.listFiles();
            if (children == null) throw new IOException("Cannot read source storage");
            for (File child : children) {
                // filesDir also contains SDK/private files that must stay internal.
                if (!isLibraryEntry(child.getName())) continue;
                File target = new File(destination, child.getName());
                if (child.isDirectory()) FileUtils.copyDirectory(child, target);
                else FileUtils.copyFile(child, target);
                entries.add(child.getName());
            }
        }
        String key = context.getString(R.string.use_external_storage);
        boolean previous = prefs.getBoolean(key, false);
        SharedPreferences.Editor edit = prefs.edit().putBoolean(key, external);
        if (!entries.isEmpty()) {
            edit.putString(SOURCE, source.getCanonicalPath())
                    .putString(DESTINATION, destination.getCanonicalPath())
                    .putStringSet(ENTRIES, entries);
        }
        if (edit.commit()) return true;
        // commit also changes memory on failure; restore the previous selection.
        prefs.edit().putBoolean(key, previous).remove(SOURCE).remove(DESTINATION).remove(ENTRIES).commit();
        return false;
    }

    static boolean isLibraryEntry(String name) {
        return name.equals("issues.json") || name.matches("[0-9]+(?:\\.json)?");
    }

    /** Called only during cold initialization, before readers can use the selected root. */
    static void cleanupAfterActivation(Context context, File active) throws IOException {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String sourcePath = prefs.getString(SOURCE, null);
        String targetPath = prefs.getString(DESTINATION, null);
        if (sourcePath == null || targetPath == null || !active.getCanonicalPath().equals(targetPath)) return;
        active = active.getCanonicalFile();
        File source = new File(sourcePath);
        if (source.equals(active) || !active.isDirectory() || !active.canRead() || !active.canWrite()) return;
        // Never act on an arbitrary saved path or on a currently absent volume.
        boolean knownSource = source.equals(context.getFilesDir().getCanonicalFile());
        File[] externalDirs = context.getExternalFilesDirs(null);
        if (externalDirs != null) {
            for (File dir : externalDirs) {
                if (dir != null && source.equals(dir.getCanonicalFile())) knownSource = true;
            }
        }
        if (!knownSource || !source.isDirectory() || !source.canRead()) return;
        boolean complete = true;
        for (String name : prefs.getStringSet(ENTRIES, java.util.Collections.emptySet())) {
            if (!isLibraryEntry(name)) throw new IOException("Invalid storage cleanup entry");
            complete &= deleteVerifiedCopy(new File(source, name), new File(active, name));
        }
        if (complete) prefs.edit().remove(SOURCE).remove(DESTINATION).remove(ENTRIES).commit();
    }

    /** Retryable: delete only data that is still present and identical at the destination. */
    static boolean deleteVerifiedCopy(File source, File target) throws IOException {
        if (!source.exists()) return true;
        if (!source.getCanonicalFile().equals(source.getAbsoluteFile())
                || !target.getCanonicalFile().equals(target.getAbsoluteFile())) return false;
        if (source.isDirectory()) {
            if (!target.isDirectory()) return false;
            File[] children = source.listFiles();
            if (children == null) return false;
            boolean complete = true;
            for (File child : children) {
                complete &= deleteVerifiedCopy(child, new File(target, child.getName()));
            }
            return complete && source.delete();
        }
        return target.isFile() && FileUtils.contentEquals(source, target) && source.delete();
    }
}
