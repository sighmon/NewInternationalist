package au.com.newint.newinternationalist;

import android.app.ProgressDialog;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.preference.EditTextPreference;
import android.preference.Preference;
import android.preference.PreferenceActivity;
import android.preference.PreferenceFragment;
import android.preference.PreferenceManager;
import androidx.appcompat.app.AlertDialog;

import java.io.File;
import java.util.Map;

/**
 * A {@link PreferenceActivity} that presents a set of application settings. On
 * handset devices, settings are presented as a single list. On tablets,
 * settings are split by category, with category headers shown to the left of
 * the list of settings.
 * <p/>
 * See <a href="http://developer.android.com/design/patterns/settings.html">
 * Android Design: Settings</a> for design guidelines and the <a
 * href="http://developer.android.com/guide/topics/ui/settings.html">Settings
 * API Guide</a> for more information on developing a Settings UI.
 */
public class SettingsActivity extends PreferenceActivity {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Display the fragment as the main content.
        if (savedInstanceState == null) {
            getFragmentManager().beginTransaction()
                    .replace(android.R.id.content, new SettingsFragment())
                    .commit();
        }

        PreferenceManager.setDefaultValues(this, R.xml.preferences, false);
    }

    /*** App Preferences Fragment ***/
    public static class SettingsFragment extends PreferenceFragment implements SharedPreferences.OnSharedPreferenceChangeListener {
        @Override
        public void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);

            // Load the preferences from an XML resource
            addPreferencesFromResource(R.xml.preferences);
            setRetainInstance(true);
            findPreference(getString(R.string.use_external_storage)).setOnPreferenceChangeListener((preference, value) -> {
                if (busy) return false;
                final boolean external = (Boolean) value;
                new AlertDialog.Builder(getActivity())
                        .setTitle(R.string.move_storage_question_dialog_title)
                        .setMessage(R.string.move_storage_question_dialog_message)
                        .setPositiveButton(R.string.move_storage_dialog_ok_button,
                                (dialog, which) -> migrate(external))
                        .setNegativeButton(R.string.move_storage_dialog_cancel_button, null)
                        .show();
                // Persist only after the background copy succeeds.
                return false;
            });

        }
        @Override
        public void onResume() {
            super.onResume();
            resumed = true;
            renderMigration();

            // Send Google Analytics if the user allows it
            Helpers.sendGoogleAnalytics(getResources().getString(R.string.title_activity_settings));

            // Set the summary to the current values
            Map<String, ?> sharedPreferencesMap = getPreferenceScreen().getSharedPreferences().getAll();
            for (Map.Entry<String, ?> entry : sharedPreferencesMap.entrySet()) {
                // Log.d("map values", entry.getKey() + ": " + entry.getValue().toString());
                Preference pref = findPreference(entry.getKey());
                if (pref instanceof EditTextPreference) {
                    pref.setSummary(entry.getValue().toString());
                }
            }

            // Register for changes in settings
            getPreferenceManager().getSharedPreferences().registerOnSharedPreferenceChangeListener(this);

        }

        @Override
        public void onPause() {
            getPreferenceManager().getSharedPreferences().unregisterOnSharedPreferenceChangeListener(this);
            resumed = false;
            dismissProgress();
            if (resultDialog != null) resultDialog.dismiss();
            resultDialog = null;
            super.onPause();
        }

        public void onSharedPreferenceChanged(SharedPreferences sharedPreferences,
                                              final String key) {
            Preference pref = findPreference(key);
            // Set summary to be the user-description for the selected value
            if (pref instanceof EditTextPreference) {
                EditTextPreference editTextPref = (EditTextPreference) pref;
                pref.setSummary(editTextPref.getText());
            }

        }

        private boolean busy;
        private boolean resumed;
        private int resultMessage;
        private int resultTitle;
        private boolean succeeded;
        private ProgressDialog progress;
        private AlertDialog resultDialog;
        private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());

        // The preference must reach disk before offering to restart; this runs on IO.
        @android.annotation.SuppressLint("ApplySharedPref")
        private void migrate(boolean external) {
            busy = true;
            renderMigration();
            final android.content.Context context = getActivity().getApplicationContext();
            StorageDirectories.IO.execute(() -> {
                int message = R.string.move_storage_failed_dialog_message;
                int title = R.string.move_storage_failed_dialog_title;
                boolean success = false;
                try {
                    File source = Helpers.getStorageDirectory();
                    File destination = Helpers.getStorageDirectory(external);
                    if (source.equals(destination) && external) {
                        message = R.string.move_storage_no_external_dialog_message;
                        title = R.string.move_storage_no_external_dialog_title;
                    } else if (!source.equals(destination) && Helpers.bytesAvailable(destination) <= Helpers.directorySize(source)) {
                        message = R.string.move_storage_failed_no_space_dialog_message;
                        title = R.string.move_storage_failed_no_space_dialog_title;
                    } else {
                        // Keep the source intact: existing cache objects can still reference it
                        // until restart, and a failed copy must not lose downloaded magazines.
                        if (!source.equals(destination)) {
                            org.apache.commons.io.FileUtils.copyDirectory(source, destination);
                        }
                        success = PreferenceManager.getDefaultSharedPreferences(context).edit()
                                .putBoolean(context.getString(R.string.use_external_storage), external).commit();
                        if (!success) {
                            // commit() updates memory even when the disk write fails.
                            PreferenceManager.getDefaultSharedPreferences(context).edit()
                                    .putBoolean(context.getString(R.string.use_external_storage), !external).commit();
                        }
                        if (success) {
                            message = R.string.move_storage_success_dialog_message;
                            title = R.string.move_storage_success_dialog_title;
                        }
                    }
                } catch (Exception e) {
                    android.util.Log.e("MoveStorage", "Storage migration failed", e);
                }
                final int completedMessage = message;
                final int completedTitle = title;
                final boolean completedSuccessfully = success;
                main.post(() -> {
                    busy = false;
                    resultMessage = completedMessage;
                    resultTitle = completedTitle;
                    succeeded = completedSuccessfully;
                    renderMigration();
                });
            });
        }

        private void renderMigration() {
            if (!resumed || getActivity() == null || getActivity().isFinishing()) return;
            findPreference(getString(R.string.use_external_storage)).setEnabled(!busy && !succeeded);
            if (busy) {
                if (progress == null) {
                    progress = new ProgressDialog(getActivity());
                    progress.setTitle(R.string.move_directory_progress_title);
                    progress.setMessage(getString(R.string.move_directory_progress_message));
                    progress.setCancelable(false);
                    progress.show();
                }
            } else {
                dismissProgress();
                if (resultMessage != 0 && resultDialog == null) {
                    resultDialog = new AlertDialog.Builder(getActivity())
                            .setTitle(resultTitle).setMessage(resultMessage)
                            .setCancelable(!succeeded)
                            .setPositiveButton(R.string.move_storage_dialog_ok_button, (dialog, which) -> {
                                resultMessage = 0;
                                resultDialog = null;
                                if (succeeded) Helpers.restartApp(getActivity());
                            }).create();
                    resultDialog.setOnCancelListener(dialog -> {
                        resultMessage = 0;
                        resultDialog = null;
                    });
                    resultDialog.show();
                }
            }
        }

        private void dismissProgress() {
            if (progress != null) progress.dismiss();
            progress = null;
        }
    }
}
