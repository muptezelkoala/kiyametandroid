package com.winlator;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.IntRange;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.winlator.container.Container;
import com.winlator.contentdialog.AboutDialog;
import com.winlator.contentdialog.ContentDialog;
import com.winlator.core.AppUtils;
import com.winlator.core.Callback;
import com.winlator.core.LocaleHelper;
import com.winlator.core.PreloaderDialog;
import com.winlator.kiyamet.GameSetup;
import com.winlator.xenvironment.RootFSInstaller;

/**
 * Kıyametin Öncüleri başlatıcısının tek ana ekranı: Aç -> (ilk sefer) kurulum -> Oyna.
 * "edit_input_controls" ile açıldığında XServerDisplayActivity için kontrol profili düzenleyicisini barındırır.
 */
public class MainActivity extends AppCompatActivity {
    public static final boolean DEBUG_MODE = false;
    public static final @IntRange(from = 1, to = 19) byte CONTAINER_PATTERN_COMPRESSION_LEVEL = 9;
    public static final byte PERMISSION_WRITE_EXTERNAL_STORAGE_REQUEST_CODE = 1;
    public static final byte OPEN_FILE_REQUEST_CODE = 2;
    public static final byte EDIT_INPUT_CONTROLS_REQUEST_CODE = 3;
    public static final byte OPEN_DIRECTORY_REQUEST_CODE = 4;
    public final PreloaderDialog preloaderDialog = new PreloaderDialog(this);
    private boolean editInputControls = false;
    private Callback<Uri> openFileCallback;

    private TextView tvStatus;
    private ProgressBar progressBar;
    private Button btPlay;
    private Button btRetry;
    private Container container;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        AppUtils.setActivityTheme(this);
        super.onCreate(savedInstanceState);

        Intent intent = getIntent();
        editInputControls = intent.getBooleanExtra("edit_input_controls", false);
        if (editInputControls) {
            setContentView(R.layout.fragment_host_activity);
            setSupportActionBar(findViewById(R.id.Toolbar));
            ActionBar actionBar = getSupportActionBar();
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setHomeAsUpIndicator(R.drawable.icon_action_bar_back);
            int selectedProfileId = intent.getIntExtra("selected_profile_id", 0);
            getSupportFragmentManager().beginTransaction()
                .replace(R.id.FLFragmentContainer, new InputControlsFragment(selectedProfileId))
                .commit();
            return;
        }

        setContentView(R.layout.launcher_activity);
        tvStatus = findViewById(R.id.TVStatus);
        progressBar = findViewById(R.id.ProgressBar);
        btPlay = findViewById(R.id.BTPlay);
        btRetry = findViewById(R.id.BTRetry);

        btPlay.setOnClickListener((v) -> launchGame());
        btRetry.setOnClickListener((v) -> startSetup());
        findViewById(R.id.BTLicenses).setOnClickListener((v) -> (new AboutDialog(this)).show());

        if (!requestAppPermissions()) startSetup();
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.setSystemLocale(newBase));
    }

    private void setStatus(int textResId, boolean busy) {
        tvStatus.setText(textResId);
        progressBar.setVisibility(busy ? View.VISIBLE : View.INVISIBLE);
    }

    private void showError(int textResId) {
        setStatus(textResId, false);
        btPlay.setEnabled(false);
        btRetry.setVisibility(View.VISIBLE);
    }

    /** Kurulum zinciri: sistem dosyaları (rootfs) -> oyun container'ı -> hazır. */
    private void startSetup() {
        btRetry.setVisibility(View.GONE);
        btPlay.setEnabled(false);
        setStatus(R.string.kiyamet_status_checking_system, true);

        RootFSInstaller.installIfNeeded(this, (success) -> {
            if (!success) {
                showError(R.string.unable_to_install_system_files);
                return;
            }

            setStatus(R.string.kiyamet_status_preparing_container, true);
            GameSetup.ensureContainer(this, (container) -> {
                if (container == null) {
                    showError(R.string.kiyamet_error_container);
                    return;
                }
                this.container = container;
                setStatus(R.string.kiyamet_status_ready, false);
                btPlay.setEnabled(true);
            });
        });
    }

    private void launchGame() {
        if (container == null) return;
        Intent intent = new Intent(this, XServerDisplayActivity.class);
        intent.putExtra("container_id", container.id);
        // (b) aşamasında burada resmi launcher'ın yolu "exec_path" olarak verilecek.
        startActivity(intent);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_WRITE_EXTERNAL_STORAGE_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startSetup();
            }
            else ContentDialog.alert(this, R.string.kiyamet_error_storage_permission, this::finish);
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == MainActivity.OPEN_FILE_REQUEST_CODE && resultCode == Activity.RESULT_OK) {
            if (openFileCallback != null) {
                openFileCallback.call(data.getData());
                openFileCallback = null;
            }
        }
    }

    public void setOpenFileCallback(Callback<Uri> openFileCallback) {
        this.openFileCallback = openFileCallback;
    }

    private boolean requestAppPermissions() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) return false;

        String[] permissions = new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE};
        ActivityCompat.requestPermissions(this, permissions, PERMISSION_WRITE_EXTERNAL_STORAGE_REQUEST_CODE);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem menuItem) {
        if (editInputControls && menuItem.getItemId() == android.R.id.home) {
            setResult(RESULT_OK);
            finish();
            return true;
        }
        return super.onOptionsItemSelected(menuItem);
    }

    @Override
    public void onBackPressed() {
        if (editInputControls) setResult(RESULT_OK);
        super.onBackPressed();
    }
}
