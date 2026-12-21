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
