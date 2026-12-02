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

import java.io.File;
import java.util.ArrayList;
import java.util.concurrent.Executors;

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
    private Button btInstall;
    private Button btOpenSite;
    private Container container;
    private File launcherShortcut;
    private ArrayList<File> setupCandidates = new ArrayList<>();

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
        btInstall = findViewById(R.id.BTInstall);
        btOpenSite = findViewById(R.id.BTOpenSite);

        btPlay.setOnClickListener((v) -> launchGame());
        btRetry.setOnClickListener((v) -> startSetup());
        btInstall.setOnClickListener((v) -> chooseAndRunInstaller());
        btOpenSite.setOnClickListener((v) -> openOfficialSite());
        findViewById(R.id.BTLicenses).setOnClickListener((v) -> (new AboutDialog(this)).show());
        findViewById(R.id.BTSendLogs).setOnClickListener((v) -> sendLogs());
        com.winlator.kiyamet.SessionLog.installCrashHandler(this);

        if (!requestAppPermissions()) startSetup();
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.setSystemLocale(newBase));
    }

    private void setStatus(int textResId, boolean busy) {
        setStatus(getString(textResId), busy);
    }

    private void setStatus(String text, boolean busy) {
        tvStatus.setText(text);
        progressBar.setVisibility(busy ? View.VISIBLE : View.INVISIBLE);
    }

    private void hideActionButtons() {
        btPlay.setEnabled(false);
        btRetry.setVisibility(View.GONE);
        btInstall.setVisibility(View.GONE);
        btOpenSite.setVisibility(View.GONE);
    }

    private void showError(int textResId) {
        hideActionButtons();
        setStatus(textResId, false);
        btRetry.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Kurulum sihirbazından dönüldüğünde oluşan launcher kısayolunu yakala.
        if (!editInputControls && container != null && launcherShortcut == null) refreshGameState();
    }

    /** Kurulum zinciri: sistem dosyaları (rootfs) -> oyun container'ı -> hazır. */
    private void startSetup() {
        hideActionButtons();
        setStatus(R.string.kiyamet_status_checking_system, true);

        // Paketlenmiş varlıklar (rootfs vb.) değiştiyse eski kurulumu bir kez sil.
        final android.content.SharedPreferences prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(this);
        if (prefs.getInt("kiyamet_assets_revision", 0) != GameSetup.ASSETS_REVISION) {
            setStatus(R.string.kiyamet_status_resetting, true);
            Executors.newSingleThreadExecutor().execute(() -> {
                com.winlator.core.FileUtils.delete(com.winlator.xenvironment.RootFS.find(this).getRootDir());
                prefs.edit().putInt("kiyamet_assets_revision", GameSetup.ASSETS_REVISION).commit();
                runOnUiThread(this::startSetup);
            });
            return;
        }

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
                refreshGameState();
            });
        });
    }

    /** Launcher kurulu mu, değilse kurulum dosyası var mı? Ekranı buna göre günceller. */
    private void refreshGameState() {
        hideActionButtons();
        launcherShortcut = GameSetup.getSavedLauncherShortcut(container);

        if (launcherShortcut == null) {
            ArrayList<File> shortcuts = GameSetup.findLauncherShortcuts(container);
            if (shortcuts.size() == 1 || (!shortcuts.isEmpty() && GameSetup.isGameNamed(shortcuts.get(0)))) {
                launcherShortcut = shortcuts.get(0);
                GameSetup.saveLauncherShortcut(container, launcherShortcut);
            }
            else if (!shortcuts.isEmpty()) {
                askWhichShortcut(shortcuts);
                return;
            }
        }

        if (launcherShortcut != null) {
            setStatus(getString(R.string.kiyamet_status_ready_with, GameSetup.displayName(launcherShortcut)), false);
            btPlay.setEnabled(true);
            btInstall.setText(R.string.kiyamet_reinstall);
            btInstall.setVisibility(View.VISIBLE);
            return;
        }

        setupCandidates = GameSetup.findSetupCandidates();
        btInstall.setText(R.string.kiyamet_install);
        if (!setupCandidates.isEmpty()) {
            setStatus(getString(R.string.kiyamet_status_setup_found, setupCandidates.get(0).getName()), false);
            btInstall.setVisibility(View.VISIBLE);
        }
        else {
            setStatus(R.string.kiyamet_status_setup_missing, false);
            btOpenSite.setVisibility(View.VISIBLE);
            btRetry.setVisibility(View.VISIBLE);
        }
    }

    private void askWhichShortcut(ArrayList<File> shortcuts) {
        String[] names = new String[shortcuts.size()];
        for (int i = 0; i < names.length; i++) names[i] = GameSetup.displayName(shortcuts.get(i));
        setStatus(R.string.kiyamet_status_choose_shortcut, false);
        ContentDialog.showSelectionList(this, R.string.kiyamet_choose_shortcut_title, names, false, (positions) -> {
            if (positions.isEmpty()) return;
            GameSetup.saveLauncherShortcut(container, shortcuts.get(positions.get(0)));
            refreshGameState();
        });
    }

    private void chooseAndRunInstaller() {
        if (setupCandidates.isEmpty()) setupCandidates = GameSetup.findSetupCandidates();
        if (setupCandidates.isEmpty()) {
            ContentDialog.alert(this, R.string.kiyamet_status_setup_missing, null);
            return;
        }
        if (setupCandidates.size() == 1) {
            confirmAndRunInstaller(setupCandidates.get(0));
            return;
        }
        String[] names = new String[setupCandidates.size()];
        for (int i = 0; i < names.length; i++) names[i] = setupCandidates.get(i).getName();
        ContentDialog.showSelectionList(this, R.string.kiyamet_choose_setup_title, names, false, (positions) -> {
            if (!positions.isEmpty()) confirmAndRunInstaller(setupCandidates.get(positions.get(0)));
        });
    }

    private void confirmAndRunInstaller(final File setupFile) {
        ContentDialog dialog = new ContentDialog(this);
        dialog.setMessage(getString(R.string.kiyamet_confirm_install, setupFile.getName()));
        dialog.setOnConfirmCallback(() -> {
            hideActionButtons();
            setStatus(R.string.kiyamet_status_copying_setup, true);
            Executors.newSingleThreadExecutor().execute(() -> {
                final File copied = GameSetup.copyInstallerIntoContainer(container, setupFile);
                runOnUiThread(() -> {
                    if (copied == null) {
                        showError(R.string.kiyamet_error_copy_setup);
                        return;
                    }
                    // Eski kısayol kaydını sil: kurulumdan sonra yenisi aranacak.
                    GameSetup.saveLauncherShortcut(container, null);
                    launcherShortcut = null;
                    setStatus(R.string.kiyamet_status_installer_running, false);
                    Intent intent = new Intent(this, XServerDisplayActivity.class);
                    intent.putExtra("container_id", container.id);
                    intent.putExtra("exec_path", copied.getPath());
                    startActivity(intent);
                });
            });
        });
        dialog.show();
    }

    private void sendLogs() {
        setStatus(R.string.kiyamet_status_collecting_logs, true);
        Executors.newSingleThreadExecutor().execute(() -> {
            File zip = com.winlator.kiyamet.SessionLog.buildZip(this);
            runOnUiThread(() -> {
                progressBar.setVisibility(View.INVISIBLE);
                if (zip == null) {
                    AppUtils.showToast(this, R.string.kiyamet_error_logs);
                    return;
                }
                tvStatus.setText(getString(R.string.kiyamet_logs_saved, "İndirilenler/KiyametLoglari/" + zip.getName()));
                try {
                    com.winlator.kiyamet.SessionLog.share(this, zip);
                }
                catch (Exception e) {
                    AppUtils.showToast(this, R.string.kiyamet_error_logs);
                }
            });
        });
    }

    private void openOfficialSite() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(GameSetup.OFFICIAL_SITE)));
        }
        catch (Exception e) {
            AppUtils.showToast(this, GameSetup.OFFICIAL_SITE);
        }
    }

    private void launchGame() {
        if (container == null || launcherShortcut == null) return;
        Intent intent = new Intent(this, XServerDisplayActivity.class);
        intent.putExtra("container_id", container.id);
        intent.putExtra("shortcut_path", launcherShortcut.getPath());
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
