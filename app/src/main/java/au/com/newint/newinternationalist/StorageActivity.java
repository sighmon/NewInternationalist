package au.com.newint.newinternationalist;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ProgressBar;

import androidx.appcompat.app.AppCompatActivity;

/** Keeps a focusable loading window while cold-start storage discovery runs. */
public abstract class StorageActivity extends AppCompatActivity {
    private static final String WAITING = "storage.waiting";
    private static final String ORIGINAL_STATE = "storage.originalState";
    private boolean contentReady;
    private Bundle originalState;
    private java.io.File displayedDirectory;
    private final Runnable storageChanged = () -> {
        if (contentReady && !StorageDirectories.get().equals(displayedDirectory)) {
            displayedDirectory = StorageDirectories.get();
            onStorageDirectoryChanged();
        }
    };
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable checkStorage = new Runnable() {
        @Override public void run() {
            if (StorageDirectories.isReady()) recreate();
            else if (StorageDirectories.failure() != null) showRetry();
            else handler.postDelayed(this, 100);
        }
    };

    // Detail screens retain the opened article/issue if its card disappears.
    protected void onStorageDirectoryChanged() { }

    protected Bundle storageState(Bundle state) {
        return state != null && state.getBoolean(WAITING) ? state.getBundle(ORIGINAL_STATE) : state;
    }

    protected boolean isStorageReadyForActivity() {
        return contentReady;
    }

    @Override protected void onCreate(Bundle state) {
        originalState = state;
        contentReady = StorageDirectories.isReady();
        if (contentReady) displayedDirectory = StorageDirectories.get();
        super.onCreate(contentReady ? state : null);
        if (!contentReady) {
            FrameLayout loading = new FrameLayout(this);
            loading.addView(new ProgressBar(this), new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
            setContentView(loading);
        }
    }

    private void showRetry() {
        android.widget.Button retry = new android.widget.Button(this);
        retry.setText(R.string.storage_retry);
        retry.setOnClickListener(view -> {
            StorageDirectories.retry(this);
            recreate();
        });
        setContentView(retry);
    }

    @Override public boolean onCreatePanelMenu(int featureId, android.view.Menu menu) {
        return contentReady && super.onCreatePanelMenu(featureId, menu);
    }

    @Override protected void onResume() {
        super.onResume();
        if (!contentReady) handler.post(checkStorage);
        else {
            StorageDirectories.addListener(storageChanged);
            storageChanged.run();
            StorageDirectories.refresh(this);
        }
    }

    @Override protected void onPause() {
        StorageDirectories.removeListener(storageChanged);
        handler.removeCallbacks(checkStorage);
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (!contentReady) {
            state.putBoolean(WAITING, true);
            state.putBundle(ORIGINAL_STATE, originalState);
        }
    }
}
