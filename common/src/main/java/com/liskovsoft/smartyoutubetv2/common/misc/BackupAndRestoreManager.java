package com.liskovsoft.smartyoutubetv2.common.misc;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build.VERSION;
import android.os.Environment;
import android.os.Handler;

import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.sharedutils.helpers.PermissionHelpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.HiddenPrefs;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import io.reactivex.disposables.Disposable;

public class BackupAndRestoreManager implements MotherActivity.OnPermissions {
    private static final String TAG = BackupAndRestoreManager.class.getSimpleName();
    private static final String BACKUP_DIR_NAME = "Backup";
    private final Context mContext;
    private static final String SHARED_PREFS_SUBDIR = "shared_prefs";
    private static final String FILES_SUBDIR = "files";
    private final File mSharedPrefsDir;
    private final File mFilesDir;
    private final List<File> mBackupDirs;
    private final BackupAndRestoreHelper mHelper;
    private final boolean mForceApi30;
    private Runnable mPendingHandler;
    private Disposable mZipAction;

    public interface OnBackupNames {
        void onBackupNames(List<String> backupNames);
    }

    public BackupAndRestoreManager(Context context) {
        this(context, false);
    }

    public BackupAndRestoreManager(Context context, boolean forceApi30) {
        mContext = context;
        mForceApi30 = forceApi30;

        mHelper = new BackupAndRestoreHelper(context);

        mSharedPrefsDir = new File(mContext.getApplicationInfo().dataDir, SHARED_PREFS_SUBDIR);
        mFilesDir = FileHelpers.getFilesDir(context);

        mBackupDirs = new ArrayList<>();
    }

    private void initBackupDirs() {
        if (!mBackupDirs.isEmpty()) {
            return;
        }

        File externalDir = getExternalStorageDirectory();
        // Main backup dir
        mBackupDirs.add(createBackupDir(new File(externalDir, String.format("data/%s", mContext.getPackageName()))));

        File dataDir = new File(externalDir, "data");

        if (!dataDir.exists()) {
            dataDir.mkdirs();
        }

        File[] appDirs = dataDir.listFiles();

        if (appDirs == null) {
            return;
        }

        // Fallback dirs: in case multiple app flavors installed
        Set<String> allowedPackages = BackupAndRestoreHelper.allowedBackupPackages(mContext);
        for (File appDir : appDirs) {
            if (!allowedPackages.contains(appDir.getName()) || Files.isSymbolicLink(appDir.toPath())) continue;
            File backupDir = createBackupDir(appDir);
            if (!mBackupDirs.contains(backupDir)) {
                mBackupDirs.add(backupDir);
            }
        }
    }

    private File createBackupDir(File appDir) {
        return new File(appDir, BACKUP_DIR_NAME);
    }

    private File getExternalStorageDirectory() {
        File result;

        if (hasAccessOnlyToAppFolders()) {
            result = FileHelpers.getExternalMediaDirectory(mContext);
        } else {
            result = Environment.getExternalStorageDirectory();
        }

        return result;
    }

    public void checkPermAndRestore() {
        List<String> backupNames = getBackupNames();

        if (!backupNames.isEmpty()) {
            checkPermAndRestore(backupNames.get(0));
        }
    }

    public void checkPermAndRestore(String backupName) {
        if (backupName == null) {
            return;
        }

        if (FileHelpers.isExternalStorageReadable()) {
            if (hasStoragePermissions(mContext)) {
                restoreData(backupName);
            } else {
                mPendingHandler = () -> restoreData(backupName);
                verifyStoragePermissionsAndReturn();
            }
        }
    }

    public void checkPermAndBackup() {
        if (FileHelpers.isExternalStorageWritable()) {
            if (hasStoragePermissions(mContext)) {
                backupData();
            } else {
                mPendingHandler = this::backupData;
                verifyStoragePermissionsAndReturn();
            }
        }
    }

    public void backupData() {
        Log.d(TAG, "App has been updated or installed. Doing data backup...");

        File currentBackup = getBackup();

        if (currentBackup == null || !hasStoragePermissions(mContext)) {
            Log.d(TAG, "Oops. Backup location not writable.");
            return;
        }

        //if (hasAccessOnlyToAppFolders()) {
        //    File mediaDir = FileHelpers.getExternalMediaDirectory(mContext);
        //    File dataDir = new File(mediaDir, "data");
        //    FileHelpers.delete(dataDir);
        //} else if (currentBackup.isDirectory()) { // plain sdcard storage
        //    // remove old backup <app_id>/Backup
        //    FileHelpers.delete(currentBackup);
        //}
        //
        //if (mSharedPrefsDir.isDirectory() && !FileHelpers.isEmpty(mSharedPrefsDir)) {
        //    File destination = new File(currentBackup, mSharedPrefsDir.getName());
        //    FileHelpers.copy(mSharedPrefsDir, destination, fileName -> Helpers.endsWithAny(fileName.toString(), Utils.BACKUP_PATTERNS), null);
        //
        //    // Don't store unique id
        //    FileHelpers.delete(new File(destination, HiddenPrefs.SHARED_PREFERENCES_NAME + ".xml"));
        //}
        //
        //if (mFilesDir.isDirectory() && !FileHelpers.isEmpty(mFilesDir)) {
        //    File destination = new File(currentBackup, mFilesDir.getName());
        //    FileHelpers.copy(mFilesDir, destination, null, fileName -> Helpers.endsWithAny(fileName.toString(), Utils.BACKUP_DIR_PATTERNS));
        //}

        backupToDir(currentBackup);

        if (hasAccessOnlyToAppFolders()) {
            mHelper.exportAppMediaFolder();
        } else {
            RxHelper.disposeActions(mZipAction);
            mZipAction = RxHelper.runAsync(() -> saveDataToZip(currentBackup));
        }
    }

    public void backupToDir(File target) {
        if (Files.isSymbolicLink(target.toPath())) throw new IllegalStateException("Invalid backup target");
        if (target.isDirectory()) { // plain sdcard storage
            try {
                BackupAndRestoreHelper.deleteTree(target.toPath());
            } catch (IOException e) {
                throw new IllegalStateException("Cannot replace previous backup", e);
            }
        }

        if (mSharedPrefsDir.isDirectory() && !FileHelpers.isEmpty(mSharedPrefsDir)) {
            File destination = new File(target, mSharedPrefsDir.getName());
            Set<String> allowedPackages = BackupAndRestoreHelper.allowedBackupPackages(mContext);
            FileHelpers.copy(mSharedPrefsDir, destination, file -> !Files.isSymbolicLink(file.toPath())
                    && ZipHelper2.isAllowedPreferences(file.getName(), allowedPackages), null);

            // Don't store unique id
            FileHelpers.delete(new File(destination, HiddenPrefs.SHARED_PREFERENCES_NAME + ".xml"));
        }

        if (mFilesDir.isDirectory() && !FileHelpers.isEmpty(mFilesDir)) {
            File destination = new File(target, mFilesDir.getName());
            FileHelpers.copy(mFilesDir, destination, null, dir -> Helpers.equalsAny(dir.getName(), Utils.BACKUP_DIRS));
        }
    }

    private void restoreData(String backupName) {
        Log.d(TAG, "App just updated. Restoring data...");

        File currentBackup = getBackupCheck(backupName);
        if (currentBackup == null || !Files.isDirectory(currentBackup.toPath(), LinkOption.NOFOLLOW_LINKS)) {
            MessageHelpers.showLongMessage(mContext, "Backup folder unavailable.");
            return;
        }
        File sharedPrefsBackupDir = new File(currentBackup, SHARED_PREFS_SUBDIR);
        File filesBackupDir = new File(currentBackup, FILES_SUBDIR);

        if (!Files.isDirectory(sharedPrefsBackupDir.toPath(), LinkOption.NOFOLLOW_LINKS)) {
            Log.d(TAG, "Oops. Backup folder is empty.");
            MessageHelpers.showLongMessage(mContext, "Oops. Backup folder is empty.");
            return;
        }

        try {
            restorePreferenceFiles(sharedPrefsBackupDir, backupName);
            for (String dirName : Utils.BACKUP_DIRS) {
                File source = new File(filesBackupDir, dirName);
                if (source.exists()) {
                    BackupAndRestoreHelper.copyTree(source.toPath(), new File(mFilesDir, dirName).toPath(), true);
                }
            }
        } catch (IOException e) {
            MessageHelpers.showLongMessage(mContext, "Invalid or incomplete backup.");
            return;
        }

        MessageHelpers.showMessage(mContext, R.string.msg_done);

        // NOTE: Don't restart the app, just kill. The reboot will broke the files.
        // To apply settings we need to kill the app
        new Handler(mContext.getMainLooper()).postDelayed(() -> Runtime.getRuntime().exit(0), 1_000);
    }

    /**
     * Fix file names from other app versions
     */
    private void restorePreferenceFiles(File source, String backupName) throws IOException {
        if (!Files.isDirectory(source.toPath(), LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid preference directory");
        Set<String> allowedPackages = BackupAndRestoreHelper.allowedBackupPackages(mContext);
        File[] files = source.listFiles();
        if (files == null) throw new IOException("Cannot read backup preferences");
        Files.createDirectories(mSharedPrefsDir.toPath());
        boolean restored = false;
        for (File file : files) {
            String name = file.getName();
            if (!ZipHelper2.isAllowedPreferences(name, allowedPackages)) continue;
            if (!Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS) || file.length() > ZipHelper2.MAX_FILE_BYTES) {
                throw new IOException("Invalid preference file");
            }
            if (name.endsWith("_preferences.xml")) {
                if (!name.equals(backupName + "_preferences.xml")) continue;
                name = mContext.getPackageName() + "_preferences.xml";
            }
            BackupAndRestoreHelper.copyFileBounded(file.toPath(), new File(mSharedPrefsDir, name).toPath(), true, ZipHelper2.MAX_FILE_BYTES);
            restored = true;
        }
        if (!restored) throw new IOException("No restorable preferences");
    }

    private void verifyStoragePermissionsAndReturn() {
        if (mContext instanceof MotherActivity) {
            ((MotherActivity) mContext).addOnPermissions(this);

            PermissionHelpers.verifyStoragePermissions(mContext);
        }
    }

    private File getBackup() {
        List<File> dirs = getBackupDirs();
        return dirs.isEmpty() ? null : dirs.get(0);
    }

    private File getBackupCheck(String backupName) {
        File currentBackup = null;

        for (File backupDir : getBackupDirs()) {
            File parentFile = backupDir.getParentFile(); // backupDir: /data/<app_id>/Backup

            if (parentFile == null) {
                continue;
            }

            if (backupDir.exists() && Helpers.equals(parentFile.getName(), backupName)) {
                currentBackup = backupDir;
                break;
            }
        }

        return currentBackup;
    }

    private File getBackupCheck() {
        for (File backupDir : getBackupDirs()) {
            if (backupDir.exists()) {
                return backupDir.getParentFile();
            }
        }

        return null;
    }

    @Override
    public void onPermissions(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == PermissionHelpers.REQUEST_EXTERNAL_STORAGE) {
            if (grantResults.length >= 1 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "REQUEST_EXTERNAL_STORAGE permission has been granted");

                if (mPendingHandler != null) {
                    mPendingHandler.run();
                    mPendingHandler = null;
                }
            }
        }
    }

    public String getBackupRootPath() {
        // NOTE: Android 11+ only backup through the file manager (no shared dir)
        if (hasAccessOnlyToAppFolders() && VERSION.SDK_INT > 29) {
            String backupZipName = GeneralData.instance(mContext).getBackupZipName();
            backupZipName = backupZipName != null ? "/" + backupZipName : "";
            return Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS).getAbsolutePath()
                    + "/" + BackupAndRestoreHelper.BACKUP_FOLDER_NAME + backupZipName;
        }

        return getRestoreRootPath();
    }

    public String getRestoreRootPath() {
        // NOTE: Android 11+ only restore through the file manager (no shared dir)
        if (hasAccessOnlyToAppFolders()) {
            return getExternalStorageDirectory().toString();
        }

        return String.format("%s/data", getExternalStorageDirectory());
    }

    public void getBackupNames(OnBackupNames callback) {
        if (FileHelpers.isExternalStorageReadable()) {
            if (hasStoragePermissions(mContext)) {
                if (hasAccessOnlyToAppFolders()) {
                    // Try to restore externally copied backup zip (if any)
                    unpackBackupZip();
                }
                callback.onBackupNames(getBackupNames());
            } else {
                mPendingHandler = () -> callback.onBackupNames(getBackupNames());
                verifyStoragePermissionsAndReturn();
            }
        }
    }

    private List<String> getBackupNames() {
        List<String> names = new ArrayList<>();

        for (File backupDir : getBackupDirs()) {
            File parentFile = backupDir.getParentFile();

            if (parentFile == null) {
                continue;
            }

            if (backupDir.exists()) {
                names.add(parentFile.getName());
            }
        }

        return names;
    }

    private List<File> getBackupDirs() {
        initBackupDirs();

        return mBackupDirs;
    }

    private boolean hasStoragePermissions(Context context) {
        return hasAccessOnlyToAppFolders() || PermissionHelpers.hasStoragePermissions(context);
    }

    public boolean hasBackup() {
        return getBackupCheck() != null;
    }

    // Android 11+: only backup through the file manager (no shared dir)
    private boolean hasAccessOnlyToAppFolders() {
        return VERSION.SDK_INT >= 30 || mForceApi30;
    }

    private void saveDataToZip(File currentBackup) { // /data/<app_id>/Backup
        if (!FileHelpers.isEmpty(currentBackup)) {
            File tmp = null;
            try {
                tmp = File.createTempFile("backup-export-", ".zip", mContext.getCacheDir());
                if (ZipHelper2.zipBackup(currentBackup, tmp, mContext.getPackageName())) {
                    File zipFile = new File(getExternalStorageDirectory(), "SmartTubeBackup.zip");
                    Files.copy(tmp.toPath(), zipFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                } else {
                    MessageHelpers.showLongMessage(mContext, "Failed to prepare backup");
                }
            } catch (IOException | SecurityException e) {
                MessageHelpers.showLongMessage(mContext, "Failed to export backup");
            } finally {
                if (tmp != null) tmp.delete();
            }
        }
    }

    private void unpackBackupZip() {
        File[] files = FileHelpers.getExternalMediaDirectory(mContext).listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.getName().endsWith(".zip")) {
                    if (mHelper.unpackTempZip(file)) file.delete();
                    // More than one zip file
                    //break;
                }
            }
        }
    }
}
