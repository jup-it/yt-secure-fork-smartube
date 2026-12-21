package com.liskovsoft.smartyoutubetv2.common.misc;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Enumeration;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public class ZipHelper2 {
    static final int MAX_ENTRIES = 4096;
    static final long MAX_FILE_BYTES = 32L * 1024 * 1024;
    static final long MAX_ARCHIVE_BYTES = 256L * 1024 * 1024;

    public static boolean zipBackup(File backupDir, File zipFile, String packageName) {
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zipFile))) {
            if (!backupDir.isDirectory()) throw new IOException("Backup directory unavailable");
            zipFileRecursive(zos, backupDir, "data/" + packageName + "/Backup/");
            return true;
        } catch (IOException e) {
            zipFile.delete();
            return false;
        }
    }

    private static void zipFileRecursive(ZipOutputStream zos, File file, String base) throws IOException {
        if (Files.isSymbolicLink(file.toPath())) throw new IOException("Backup contains a symbolic link");
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    zipFileRecursive(zos, child, base + child.getName() + "/");
                }
            }
        } else {
            zos.putNextEntry(new ZipEntry(base.substring(0, base.length() - 1)));
            try (FileInputStream fis = new FileInputStream(file)) {
                byte[] buf = new byte[8192];
                int len;
                while ((len = fis.read(buf)) > 0) zos.write(buf, 0, len);
            }
            zos.closeEntry();
        }
    }

    /** Extract only a supported settings-backup layout into an empty private staging directory. */
    static void unzipBackup(File zipFile, File targetRoot, Set<String> allowedPackages) throws IOException {
        Path root = targetRoot.toPath().toAbsolutePath().normalize();
        boolean hasPreferences = false;
        Boolean hasDataRoot = null;
        long totalBytes = 0;
        int entries = 0;
        try (ZipFile archive = new ZipFile(zipFile)) {
            Enumeration<? extends ZipEntry> contents = archive.entries();
            byte[] buffer = new byte[8192];
            while (contents.hasMoreElements()) {
                if (++entries > MAX_ENTRIES) throw new IOException("Too many backup entries");
                ZipEntry entry = contents.nextElement();
                String name = entry.getName();
                if (name.isEmpty() || name.length() > 1024 || name.startsWith("/") || name.indexOf('\\') >= 0
                        || name.indexOf('\0') >= 0) throw new IOException("Invalid backup path");
                boolean rooted = name.startsWith("data/");
                if (hasDataRoot == null) hasDataRoot = rooted;
                else if (hasDataRoot != rooted) throw new IOException("Mixed backup roots");
                if (name.equals("data/") && entry.isDirectory()) continue;
                if (rooted) name = name.substring(5);
                if (entry.isDirectory() && name.endsWith("/")) name = name.substring(0, name.length() - 1);
                String[] parts = name.split("/", -1);
                if (parts.length > 12) throw new IOException("Backup path too deep");
                for (String part : parts) {
                    if (part.isEmpty() || part.equals(".") || part.equals("..")) throw new IOException("Invalid backup path segment");
                }
                if (!isAllowedPath(parts, entry.isDirectory(), allowedPackages)) throw new IOException("Unsupported backup layout");
                Path out = root.resolve(name).normalize();
                if (!out.startsWith(root)) throw new IOException("Blocked archive path");
                if (entry.isDirectory()) {
                    Files.createDirectories(out);
                    continue;
                }
                if (entry.getSize() < 0 || entry.getSize() > MAX_FILE_BYTES) throw new IOException("Backup file too large");
                Files.createDirectories(out.getParent());
                long fileBytes = 0;
                CRC32 crc = new CRC32();
                try (InputStream in = archive.getInputStream(entry);
                     OutputStream stream = Files.newOutputStream(out, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                    int count;
                    while ((count = in.read(buffer)) != -1) {
                        fileBytes += count;
                        totalBytes += count;
                        if (fileBytes > MAX_FILE_BYTES || totalBytes > MAX_ARCHIVE_BYTES) throw new IOException("Expanded backup exceeds limit");
                        crc.update(buffer, 0, count);
                        stream.write(buffer, 0, count);
                    }
                }
                if (fileBytes != entry.getSize() || crc.getValue() != entry.getCrc()) throw new IOException("Incomplete or corrupted backup entry");
                hasPreferences |= "shared_prefs".equals(parts[2]);
            }
        }
        if (!hasPreferences) throw new IOException("Backup has no supported preference files");
    }

    private static boolean isAllowedPath(String[] parts, boolean directory, Set<String> allowedPackages) {
        if (!allowedPackages.contains(parts[0])) return false;
        if (parts.length == 1) return directory;
        if (!"Backup".equals(parts[1])) return false;
        if (parts.length == 2) return directory;
        if ("shared_prefs".equals(parts[2])) {
            return parts.length == 3 ? directory : parts.length == 4 && !directory && isAllowedPreferences(parts[3], allowedPackages);
        }
        if (!"files".equals(parts[2])) return false;
        if (parts.length == 3) return directory;
        if (!"app_prefs".equals(parts[3]) && !"yt_service_prefs".equals(parts[3])) return false;
        return parts.length > 4 || directory;
    }

    static boolean isAllowedPreferences(String name, Set<String> allowedPackages) {
        if ("yt_service_prefs.xml".equals(name) || "com.liskovsoft.appupdatechecker2.preferences.xml".equals(name)) return true;
        for (String packageName : allowedPackages) {
            if ((packageName + "_preferences.xml").equals(name)) return true;
        }
        return false;
    }
}
