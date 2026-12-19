package net.kdt.pojavlaunch.modloaders.modpacks.api;

import net.kdt.pojavlaunch.utils.DownloadUtils;
import net.kdt.pojavlaunch.utils.FileUtils;
import net.kdt.pojavlaunch.utils.SafeFilePaths;

import org.apache.commons.codec.binary.Hex;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;

final class ModFileDownload {
    private ModFileDownload() {}

    interface Transfer {
        void download(String url, File staged, boolean refresh) throws IOException;
    }

    static void install(File root, File target, long size, String sha1, String sha512, String[] urls,
                        Transfer transfer) throws IOException {
        SafeFilePaths.requireInside(root, target);
        if (sha1 != null) {
            sha1 = sha1.trim();
            if (!sha1.matches("[0-9a-fA-F]{40}")) {
                throw new IOException("Invalid SHA-1 in manifest: " + target.getName());
            }
        }
        if (sha512 != null && !sha512.matches("[0-9a-fA-F]{128}")) {
            throw new IOException("Invalid SHA-512 in manifest: " + target.getName());
        }
        if (target.isFile() && mismatch(target, size, sha1, sha512) == null) return;

        Set<String> sources = new LinkedHashSet<>();
        if (urls != null) {
            for (String url : urls) {
                if (url != null && !url.trim().isEmpty()) sources.add(url.trim());
            }
        }
        if (sources.isEmpty()) throw new IOException("No download URL for " + target.getName());
        String project = null;
        boolean lookedUp = false;
        // Single-mod installs use a temporary name and a placeholder size, not an mrpack path.
        if (sha1 != null && size > 1) {
            Matcher cdn = ModrinthFileLookup.cdnFile(sources.iterator().next());
            if (cdn != null) {
                project = cdn.group(1);
                // Some packs (Pixelmon 9.4.4) still point at the previous version's large JAR.
                if (!target.getName().equals(cdn.group(2))) {
                    lookedUp = true;
                    String exact = ModrinthFileLookup.resolve(project, sha1, sha512, size);
                    if (exact != null) {
                        sources.remove(sources.iterator().next());
                        sources.add(exact);
                    }
                }
            }
        }
        FileUtils.ensureParentDirectory(target);
        IOException failure = new IOException("Download failed: " + target.getName());
        // Transport retries can resume a partial transfer. A bad digest must start from byte zero.
        Set<String> retry = new LinkedHashSet<>();
        for (int pass = 0; pass < 2; pass++) {
            for (String url : pass == 0 ? sources : retry) {
                checkInterrupted();
                File staged = File.createTempFile(".battly-", ".part", target.getParentFile());
                try {
                    try {
                        transfer.download(url, staged, pass != 0);
                    } catch (IOException | IllegalArgumentException e) {
                        checkInterrupted();
                        failure = new IOException("Download failed: " + target.getName(), e);
                        continue;
                    }
                    checkInterrupted();
                    String error = mismatch(staged, size, sha1, sha512);
                    if (error != null) {
                        failure = new DownloadUtils.SHA1VerificationException(target.getName() + ": " + error);
                        if (pass == 0) retry.add(url);
                        continue;
                    }
                    checkInterrupted();
                    SafeFilePaths.requireInside(root, target);
                    SafeFilePaths.requireInside(root, staged);
                    FileUtils.replaceFile(staged, target);
                    return;
                } finally {
                    staged.delete();
                }
            }
            if (pass == 0 && project != null && !lookedUp) {
                checkInterrupted();
                String exact = ModrinthFileLookup.resolve(project, sha1, sha512, size);
                if (exact != null && !sources.contains(exact)) {
                    retry.clear();
                    retry.add(exact);
                }
            }
        }
        throw failure;
    }

    private static String mismatch(File file, long size, String sha1, String sha512) throws IOException {
        if (size > 1 && file.length() != size) return file.length() + "/" + size + " bytes";
        if (sha1 == null && sha512 == null) return file.length() == 0 ? "Empty file" : null;
        MessageDigest shortHash, longHash;
        try {
            shortHash = sha1 == null ? null : MessageDigest.getInstance("SHA-1");
            longHash = sha512 == null ? null : MessageDigest.getInstance("SHA-512");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
        try (InputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[65536];
            int count;
            while ((count = input.read(buffer)) != -1) {
                checkInterrupted();
                if (shortHash != null) shortHash.update(buffer, 0, count);
                if (longHash != null) longHash.update(buffer, 0, count);
            }
        }
        if (shortHash != null) {
            String actual = new String(Hex.encodeHex(shortHash.digest()));
            if (!sha1.equalsIgnoreCase(actual)) return "expected SHA-1 " + sha1 + ", got " + actual;
        }
        if (longHash != null && !sha512.equalsIgnoreCase(new String(Hex.encodeHex(longHash.digest())))) {
            return "SHA-512 mismatch";
        }
        return null;
    }

    private static void checkInterrupted() throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Download interrupted");
    }
}
