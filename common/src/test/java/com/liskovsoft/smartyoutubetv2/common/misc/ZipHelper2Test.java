package com.liskovsoft.smartyoutubetv2.common.misc;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class ZipHelper2Test {
    private static final String PACKAGE = "org.ytsecure.tv";
    private static final String PREFERENCES = PACKAGE + "/Backup/shared_prefs/" + PACKAGE + "_preferences.xml";
    private static final Set<String> PACKAGES = Collections.singleton(PACKAGE);

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void acceptsRootedAndBareBackupLayouts() throws Exception {
        for (String root : new String[]{"data/", ""}) {
            File target = folder.newFolder();
            ZipHelper2.unzipBackup(archive(root + PREFERENCES), target, PACKAGES);
            assertEquals("<map/>", new String(Files.readAllBytes(new File(target, PREFERENCES).toPath()), StandardCharsets.UTF_8));
        }
    }

    @Test
    public void rejectsTraversalMixedRootsAndUnrelatedFiles() throws Exception {
        reject("../outside.xml");
        reject("data/" + PREFERENCES, PACKAGE + "/Backup/files/app_prefs/setting");
        reject("data/com.other.app/Backup/shared_prefs/com.other.app_preferences.xml");
        reject("data/" + PACKAGE + "/Backup/shared_prefs/private_auth.xml");
        reject("data/" + PACKAGE + "/Backup/files/other/secret");
        reject("data/" + PACKAGE + "/Backup/files/app_prefs/../../escape");
    }

    @Test
    public void exportContainsOnlyTheSelectedBackup() throws Exception {
        File backup = folder.newFolder();
        File prefs = new File(backup, "shared_prefs");
        assertTrue(prefs.mkdir());
        Files.write(new File(prefs, PACKAGE + "_preferences.xml").toPath(), "<map/>".getBytes(StandardCharsets.UTF_8));
        File zip = folder.newFile("export.zip");
        assertTrue(ZipHelper2.zipBackup(backup, zip, PACKAGE));
        File target = folder.newFolder();
        ZipHelper2.unzipBackup(zip, target, PACKAGES);
        assertTrue(new File(target, PREFERENCES).isFile());
        assertFalse(new File(target, "data").exists());
    }

    private File preparedBackup() throws IOException {
        File root = folder.newFolder();
        File prefs = new File(root, "shared_prefs");
        assertTrue(prefs.mkdir());
        Files.write(new File(prefs, PACKAGE + "_preferences.xml").toPath(), "<map/>".getBytes(StandardCharsets.UTF_8));
        return root;
    }

    @Test
    public void refusesUnexpectedFilesAddedAfterPreparation() throws IOException {
        for (String path : new String[]{"shared_prefs/private_auth.xml", "shared_prefs/other_preferences.xml",
                "files/unrelated/value", "outside.xml"}) {
            File root = preparedBackup();
            File extra = new File(root, path);
            Files.createDirectories(extra.getParentFile().toPath());
            Files.write(extra.toPath(), new byte[]{1});
            File zip = folder.newFile();
            assertFalse(ZipHelper2.zipBackup(root, zip, PACKAGE));
            assertFalse(zip.exists());
        }
    }

    @Test
    public void refusesSymlinksAndMissingPreferences() throws IOException {
        File root = preparedBackup();
        File link = new File(root, "shared_prefs/yt_service_prefs.xml");
        Files.createSymbolicLink(link.toPath(), folder.newFile().toPath());
        assertFalse(ZipHelper2.zipBackup(root, folder.newFile(), PACKAGE));
        assertFalse(ZipHelper2.zipBackup(folder.newFolder(), folder.newFile(), PACKAGE));
    }

    @Test
    public void roundTripsBothSupportedSettingsDirectories() throws IOException {
        File root = preparedBackup();
        File target = folder.newFolder();
        File zip = folder.newFile();
        String[] paths = {"files/app_prefs/profile/settings", "files/yt_service_prefs/settings"};
        for (String path : paths) {
            File item = new File(root, path);
            Files.createDirectories(item.getParentFile().toPath());
            Files.write(item.toPath(), new byte[]{42});
        }
        assertTrue(ZipHelper2.zipBackup(root, zip, PACKAGE));
        ZipHelper2.unzipBackup(zip, target, PACKAGES);
        for (String path : paths) {
            assertEquals(42, Files.readAllBytes(new File(target, PACKAGE + "/Backup/" + path).toPath())[0]);
        }
    }

    @Test
    public void refusesCorruptCrcAfterValidEntry() throws IOException {
        File zip = archive(PREFERENCES, PACKAGE + "/Backup/files/app_prefs/settings");
        byte[] data = Files.readAllBytes(zip.toPath());
        // The last central directory record carries the second entry's CRC at offset 16.
        int offset = data.length - 46;
        while (offset >= 0 && !(data[offset] == 'P' && data[offset + 1] == 'K'
                && data[offset + 2] == 1 && data[offset + 3] == 2)) offset--;
        assertTrue(offset >= 0);
        data[offset + 16] ^= 1;
        Files.write(zip.toPath(), data);
        File stage = folder.newFolder();
        try {
            ZipHelper2.unzipBackup(zip, stage, PACKAGES);
            fail("Corrupted archive accepted");
        } catch (IOException expected) {
            assertTrue(new File(stage, PREFERENCES).isFile());
        }
    }

    private File archive(String... entries) throws IOException {
        File file = folder.newFile();
        try (ZipOutputStream output = new ZipOutputStream(new FileOutputStream(file))) {
            for (String entry : entries) {
                output.putNextEntry(new ZipEntry(entry));
                output.write("<map/>".getBytes(StandardCharsets.UTF_8));
                output.closeEntry();
            }
        }
        return file;
    }

    private void reject(String... entries) throws IOException {
        try {
            ZipHelper2.unzipBackup(archive(entries), folder.newFolder(), PACKAGES);
            fail("Invalid backup accepted");
        } catch (IOException expected) {
            // Rejection is required before publishing any backup.
        }
    }
}
