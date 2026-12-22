package com.liskovsoft.smartyoutubetv2.common.misc;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build.VERSION;
import android.provider.OpenableColumns;

import com.liskovsoft.sharedutils.helpers.DateHelper;
import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.BackupSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.OnError;
import com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity.OnResult;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class BackupAndRestoreHelper implements OnResult {
    public static final String BACKUP_FOLDER_NAME = "SmartTubeBackup";
    private static final int REQ_PICK_FILES = 1001;
    private final Context mContext;
    private Runnable mOnSuccess;
    private final String[] mPreferredFileManagers = {
            "com.ghisler.android.TotalCommander",
            "com.lonelycatgames.Xplore",
            "com.alphainventor.filemanager",
            "pl.solidexplorer2"
    };

    public BackupAndRestoreHelper(Context context) {
        mContext = context;
    }

    public void exportAppMediaFolder() {
        File mediaDir = FileHelpers.getExternalMediaDirectory(mContext);
        File dataDir = new File(mediaDir, "data");
        File backupDir = new File(dataDir, mContext.getPackageName() + "/Backup");
        if (!backupDir.exists() || FileHelpers.isEmpty(backupDir) || VERSION.SDK_INT < 29) return;

        String backupZipName = getSavedBackupZipName();

        MediaStoreFile file = new MediaStoreFile(mContext, backupZipName, BACKUP_FOLDER_NAME);
        if (!file.isWritable()) {
            backupZipName = createBackupZipNameWithTimestamp();
            getGeneralData().setBackupZipName(backupZipName);
            file = new MediaStoreFile(mContext, backupZipName, BACKUP_FOLDER_NAME);
        }

        if (!file.isWritable()) {
            deleteTimeStamp(); // User copied full old media directory (with the old timestamp)
            backupZipName = createBackupZipNameWithTimestamp();
            getGeneralData().setBackupZipName(backupZipName);
            file = new MediaStoreFile(mContext, backupZipName, BACKUP_FOLDER_NAME);
        }

        if (file.isWritable()) {
            File zipFile = null;
            try {
                zipFile = File.createTempFile("backup-export-", ".zip", mContext.getCacheDir());
                if (!ZipHelper2.zipBackup(backupDir, zipFile, mContext.getPackageName())) {
                    throw new IOException("Backup validation failed");
                }
                file.copyFrom(zipFile);
            } catch (IOException | SecurityException e) {
                MessageHelpers.showLongMessage(mContext, "Failed to export backup");
            } finally {
                if (zipFile != null) zipFile.delete();
            }
        } else {
            MessageHelpers.showLongMessage(mContext, "Backup destination unavailable");
        }

        //Uri uri = FileProvider.getUriForFile(
        //        mContext,
        //        mContext.getPackageName() + ".update_provider",
        //        zipFile
        //);
        //
        //try {
        //    openFileManager(uri);
        //} catch (Exception e) {
        //    // Activity launch may fail if called from background (e.g. WorkManager)
        //    // Exception details are intentionally omitted from production logs.
        //}
    }

    private void openFileManager(Uri uri) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        //intent.setType("application/zip");
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_STREAM, uri);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        PackageManager pm = mContext.getPackageManager();

        for (String pkg : mPreferredFileManagers) {
            Intent targeted = new Intent(intent);
            targeted.setPackage(pkg);
            if (targeted.resolveActivity(pm) != null) {
                mContext.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                mContext.startActivity(targeted);
                return;
            }
        }

        mContext.startActivity(Intent.createChooser(intent, mContext.getString(R.string.app_backup)));
    }

    /**
     * NOTE: The file picker relies on apps that support the Storage Access Framework (SAF).
     * At the moment, no known third-party file manager properly supports selecting ZIP
     * archives through this API, so the backup file may not appear in the picker.
     */
    public void importAppMediaFolder(Runnable onSuccess) {
        if (VERSION.SDK_INT < 19 || onSuccess == null) {
            return;
        }

        mOnSuccess = onSuccess;

        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("*/*");
        //intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        //intent.addCategory(Intent.CATEGORY_OPENABLE);
        //intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
        //        "application/zip",
        //        "application/x-zip-compressed"
        //});

        ((MotherActivity) mContext).addOnResult(this);

        ((Activity) mContext).startActivityForResult(intent, REQ_PICK_FILES);
    }

    @Override
    public void onResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_PICK_FILES && resultCode == Activity.RESULT_OK) {
            if (data == null) return;

            Uri uri = data.getData();
            if (uri == null && data.getClipData() != null) {
                uri = data.getClipData().getItemAt(0).getUri();
            }

            unpackTempZip(uri, () -> mOnSuccess.run(), null);
        }
    }

    public void handleIncomingZip(Intent intent) {
        if (intent == null) {
            return;
        }

        Uri zipUri = null;

        if (Intent.ACTION_VIEW.equals(intent.getAction())) {
            zipUri = intent.getData();
        } else if (Intent.ACTION_SEND.equals(intent.getAction())) {
            zipUri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        }

        unpackTempZip(
                zipUri,
                () -> BackupSettingsPresenter.instance(mContext).showLocalRestoreDialogApi30(),
                error -> MessageHelpers.showLongMessage(mContext, "Failed to restore backup: " + error.getMessage())
        );
    }

    public boolean unpackTempZip(File tempZip) {
        if (!tempZip.exists()) {
            return false;
        }
        Path privateStage = null;
        try {
            if (tempZip.length() > ZipHelper2.MAX_ARCHIVE_BYTES) throw new IOException("Backup exceeds size limit");
            privateStage = Files.createTempDirectory(mContext.getCacheDir().toPath(), "backup-stage-");
            ZipHelper2.unzipBackup(tempZip, privateStage.toFile(), allowedBackupPackages(mContext));
            publishBackup(privateStage, FileHelpers.getExternalMediaDirectory(mContext).toPath());
            return true;
        } catch (IOException e) {
            return false;
        } finally {
            if (privateStage != null) deleteTreeQuietly(privateStage);
        }
    }

    static Set<String> allowedBackupPackages(Context context) {
        Set<String> packages = new HashSet<>(Arrays.asList(Utils.KNOWN_PACKAGES));
        packages.addAll(Arrays.asList("org.ytsecure.tv", "org.ytsecure.tv.beta", "org.ytsecure.tv.fdroid", context.getPackageName()));
        return packages;
    }

    private static synchronized void publishBackup(Path stage, Path mediaDir) throws IOException {
        Path target = mediaDir.resolve("data");
        Path replacement = Files.createTempDirectory(mediaDir, ".backup-import-");
        Path previous = mediaDir.resolve(".backup-previous-" + UUID.randomUUID());
        boolean previousMoved = false;
        try {
            copyTree(stage, replacement, false);
            if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                if (!Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid backup directory");
                Files.move(target, previous);
                previousMoved = true;
            }
            try {
                Files.move(replacement, target);
            } catch (IOException failure) {
                if (previousMoved) {
                    try {
                        Files.move(previous, target);
                    } catch (IOException rollback) {
                        failure.addSuppressed(rollback);
                    }
                }
                throw failure;
            }
            if (previousMoved) deleteTreeQuietly(previous);
        } finally {
            deleteTreeQuietly(replacement);
        }
    }

    static void copyTree(Path source, Path destination, boolean replaceExisting) throws IOException {
        if (!Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid source directory");
        try (Stream<Path> paths = Files.walk(source)) {
            List<Path> items = paths.limit(ZipHelper2.MAX_ENTRIES + 1L).collect(Collectors.toList());
            if (items.size() > ZipHelper2.MAX_ENTRIES) throw new IOException("Too many backup files");
            long totalBytes = 0;
            for (Path item : items) {
                if (Files.isSymbolicLink(item)) throw new IOException("Symbolic link in backup");
                Path output = destination.resolve(source.relativize(item));
                if (Files.isSymbolicLink(output)) throw new IOException("Invalid backup destination");
                if (Files.isDirectory(item, LinkOption.NOFOLLOW_LINKS)) {
                    Files.createDirectories(output);
                } else if (Files.isRegularFile(item, LinkOption.NOFOLLOW_LINKS)) {
                    totalBytes += copyFileBounded(item, output, replaceExisting, ZipHelper2.MAX_ARCHIVE_BYTES - totalBytes);
                } else {
                    throw new IOException("Invalid backup file");
                }
            }
        }
    }

    static long copyFileBounded(Path source, Path destination, boolean replaceExisting, long remainingBudget) throws IOException {
        long limit = Math.min(ZipHelper2.MAX_FILE_BYTES, remainingBudget);
        if (!Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS) || Files.size(source) > limit
                || Files.isSymbolicLink(destination)) throw new IOException("Invalid backup file");
        Path temporary = Files.createTempFile(destination.getParent(), ".backup-copy-", ".tmp");
        long total = 0;
        try {
            try (InputStream in = Files.newInputStream(source, LinkOption.NOFOLLOW_LINKS);
                 OutputStream out = Files.newOutputStream(temporary)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) != -1) {
                    total += count;
                    if (total > limit) throw new IOException("Backup exceeds size limit");
                    out.write(buffer, 0, count);
                }
            }
            if (replaceExisting) Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            else Files.move(temporary, destination);
            return total;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static void deleteTreeQuietly(Path directory) {
        try {
            deleteTree(directory);
        } catch (IOException ignored) {
            // A failed rollback or cleanup leaves the previous backup available for recovery.
        }
    }

    static void deleteTree(Path directory) throws IOException {
        if (!Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) return;
        try (Stream<Path> paths = Files.walk(directory)) {
            for (Path item : paths.sorted(Comparator.reverseOrder()).collect(Collectors.toList())) Files.deleteIfExists(item);
        }
    }

    private void unpackTempZip(Uri zipUri, Runnable onSuccess, OnError onError) {
        if (zipUri == null) {
            MessageHelpers.showLongMessage(mContext, "No ZIP received");
            return;
        }

        // Cannot use async calls because the app usually isn't started yet.
        try {
            unpackTempZip(zipUri);
            if (onSuccess != null) {
                onSuccess.run();
            }
        } catch (Exception ex) {
            // Exception details are intentionally omitted from production logs.
            if (onError != null) {
                onError.onError(ex);
            }
        }
    }

    private void unpackTempZip(Uri zipUri) {
        if (zipUri == null) {
            return;
        }

        File tempZip = null;
        try {
            tempZip = File.createTempFile("backup-import-", ".zip", mContext.getCacheDir());
            copyUriToFile(zipUri, tempZip);
            if (!unpackTempZip(tempZip)) throw new IOException("Invalid or incomplete backup");
        } catch (IOException e) {
            throw new IllegalStateException("Failed to prepare backup", e);
        } finally {
            if (tempZip != null) tempZip.delete();
        }
    }

    private void copyUriToDir(Uri uri, File targetDir) {
        try {
            String fileName = getFileName(uri);
            if (fileName == null) fileName = "imported_" + DateHelper.createTimestamp();

            File outFile = new File(targetDir, fileName);

            InputStream in = mContext.getContentResolver().openInputStream(uri);
            OutputStream out = new FileOutputStream(outFile);

            byte[] buffer = new byte[8192];
            int len;
            while ((len = in.read(buffer)) != -1) {
                out.write(buffer, 0, len);
            }

            in.close();
            out.close();

        } catch (Exception e) {
            // Exception details are intentionally omitted from production logs.
            throw new IllegalStateException("Failed to copyUriToDir", e);
        }
    }

    private void copyUriToFile(Uri uri, File outFile) {
        try (InputStream in = mContext.getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(outFile)) {
            if (in == null) throw new IOException("Backup input unavailable");

            byte[] buffer = new byte[8192];
            int len;
            long bytes = 0;
            while ((len = in.read(buffer)) != -1) {
                bytes += len;
                if (bytes > ZipHelper2.MAX_ARCHIVE_BYTES) throw new IOException("Backup exceeds size limit");
                out.write(buffer, 0, len);
            }


        } catch (Exception e) {
            // Exception details are intentionally omitted from production logs.
            throw new IllegalStateException("Failed to copyUriToFile", e);
        }
    }

    private String getFileName(Uri uri) {
        Cursor cursor = mContext.getContentResolver().query(uri, null, null, null, null);
        if (cursor != null) {
            int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
            cursor.moveToFirst();
            String name = cursor.getString(nameIndex);
            cursor.close();
            return name;
        }
        return null;
    }

    private GeneralData getGeneralData() {
        return GeneralData.instance(mContext);
    }
    
    private String createBackupZipNameWithTimestamp() {
        return mContext.getPackageName() + "_" + getTimeStamp() + ".zip";
    }

    private String getTimeStamp() {
        File timestampFile = getTimestampFile();
        if (timestampFile.exists()) {
            return FileHelpers.getFileContents(timestampFile);
        }

        String timestamp = DateHelper.createTimestamp();
        FileHelpers.stringToFile(timestamp, timestampFile);
        return timestamp;
    }

    private void deleteTimeStamp() {
        File timestampFile = getTimestampFile();
        if (timestampFile.exists()) {
            timestampFile.delete();
        }
    }

    private File getTimestampFile() {
        File mediaDir = FileHelpers.getExternalMediaDirectory(mContext);
        File timestampFile = new File(mediaDir, "timestamp.txt");
        return timestampFile;
    }

    private String getSavedBackupZipName() {
        String oldBackupZipName = getGeneralData().getBackupZipName();
        if (oldBackupZipName == null || !oldBackupZipName.endsWith(".zip")) {
            oldBackupZipName = createBackupZipNameWithTimestamp();
            getGeneralData().setBackupZipName(oldBackupZipName);
        }
        return oldBackupZipName;
    }
}
