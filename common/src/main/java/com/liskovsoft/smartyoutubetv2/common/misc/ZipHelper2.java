package com.liskovsoft.smartyoutubetv2.common.misc;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Collections;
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
            Path root = backupDir.toPath();
            if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Backup directory unavailable");
            if (packageName.isEmpty() || packageName.contains("/") || packageName.equals(".") || packageName.equals("..")) {
                throw new IOException("Invalid backup package");
            }
            Export export = new Export(zos, packageName);
            export.add(root, packageName + "/Backup");
            if (!export.hasPreferences) throw new IOException("No supported preferences to export");
        } catch (IOException e) {
            zipFile.delete();
            return false;
        }
        if (zipFile.length() > MAX_ARCHIVE_BYTES) {
            zipFile.delete();
            return false;
        }
        return true;
    }

    private static final class Export {
        private final ZipOutputStream output;
        private final Set<String> packages;
        private final byte[] buffer = new byte[8192];
        private int entries;
        private long totalBytes;
        private boolean hasPreferences;

        Export(ZipOutputStream output, String packageName) {
            this.output = output;
            packages = Collections.singleton(packageName);
        }

        void add(Path path, String name) throws IOException {
            // Recheck the staging tree at export time, including files added after preparation.
            if (++entries > MAX_ENTRIES - 1 || name.length() + 5 > 1024 || name.indexOf('\\') >= 0) {
                throw new IOException("Invalid or oversized backup tree");
            }
            String[] parts = name.split("/", -1);
            boolean directory = Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS);
            if (parts.length > 12 || !isAllowedPath(parts, directory, packages)) {
                throw new IOException("Unsupported export path");
            }
            if (directory) {
                File[] children = path.toFile().listFiles();
                if (children == null) throw new IOException("Cannot list backup directory");
                for (File child : children) add(child.toPath(), name + "/" + child.getName());
                return;
            }
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid backup file");
            output.putNextEntry(new ZipEntry("data/" + name));
            long bytes = 0;
            try (InputStream input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
                int count;
                while ((count = input.read(buffer)) != -1) {
                    bytes += count;
                    totalBytes += count;
                    if (bytes > MAX_FILE_BYTES || totalBytes > MAX_ARCHIVE_BYTES) throw new IOException("Backup too large");
                    output.write(buffer, 0, count);
                }
            }
            output.closeEntry();
            hasPreferences |= "shared_prefs".equals(parts[2]);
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
