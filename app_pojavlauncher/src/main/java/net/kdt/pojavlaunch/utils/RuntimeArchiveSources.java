package net.kdt.pojavlaunch.utils;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.Map;

final class RuntimeArchiveSources {
    private static final String PRIMARY = "https://github.com/BattlyLauncher/battly-openjdk-build/releases/download/last-release/";
    private static final String MIRROR = "https://cdn.battlylauncher.com/public/mobile/runtimes/";
    private static final Map<String, String> SHA256 = new HashMap<>();

    static {
        SHA256.put("jre17-android-arm.tar.xz", "4a9134f1ebf6340dd855805d351712462cddab6f3c2684da7e7da10ccf06648d");
        SHA256.put("jre17-android-arm64.tar.xz", "e162c860fe05ee4a4e4af7606437419879f6c748386a7b09fa77d10db6a64091");
        SHA256.put("jre17-android-x86.tar.xz", "223a2d54606a9eb853c8451cf1d6bda1a8f09cb357f40b790140e57d45731ed7");
        SHA256.put("jre17-android-x86_64.tar.xz", "893e27d2aed8b40407f29fe939e2a0f193e5d55f72892a303db634b0808a2b61");
        SHA256.put("jre21-android-arm.tar.xz", "96c297487def64666e379a9a363d9955c05b1a0b091b0cf24af88359a66f394a");
        SHA256.put("jre21-android-arm64.tar.xz", "8d41ec401ee59f7722df60ed991f81ad146e130452804bfdd8a05d3436f7bbfe");
        SHA256.put("jre21-android-x86.tar.xz", "9b8c7d10c5f751acb3b33506593da44ece52a0fd03e0b3c283ba08a7f285a40f");
        SHA256.put("jre21-android-x86_64.tar.xz", "cb88723961f5f9ad63afa1f212eb199816c27cabfd7dc66567bde1d8fb69713b");
        SHA256.put("jre25-android-arm64.tar.xz", "c4ee53fc699be07ff10930261f12e335cbf411dd53e13a29d4cf7d6be8c35065");
        SHA256.put("jre25-android-x86_64.tar.xz", "97ce82b7b9ef3753d4040323cedd5e5e06bf70273e9cf3a47c9df6d7e74d5ce6");
        SHA256.put("jre8-android-arm.tar.xz", "9dbee3b09af5f170e2ed9dd596bc81d0e573c88f8bf760c59c8fadbb9073d1e7");
        SHA256.put("jre8-android-arm64.tar.xz", "9a59124d9791957d55c68be664ab76831f336cf2e1e1cd4414220c6fdbf0e06d");
        SHA256.put("jre8-android-x86.tar.xz", "b96ce49fab52b28688dccc1a7d85dfc6d0f4048636aac826e1967524b28f75af");
        SHA256.put("jre8-android-x86_64.tar.xz", "b1fbcef4965c17925894febe8216d089c6dd47b37950b5f945a89616443c1d0e");
    }

    private RuntimeArchiveSources() {}

    static boolean supports(String name) {
        return SHA256.containsKey(name);
    }

    static String[] urls(String name) {
        String hash = SHA256.get(name);
        if (hash == null) throw new IllegalArgumentException("Unrecognized runtime archive");
        return new String[]{PRIMARY + name, MIRROR + hash + "/" + name};
    }

    static boolean matches(String name, File file) throws IOException {
        return file.isFile() && matchesDigest(file, SHA256.get(name));
    }

    static boolean matchesDigest(File file, String expected) throws IOException {
        if (expected == null) return false;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (FileInputStream input = new FileInputStream(file)) {
                byte[] buffer = new byte[65536];
                int count;
                while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
            }
            StringBuilder actual = new StringBuilder(64);
            for (byte value : digest.digest()) {
                actual.append(Character.forDigit((value & 0xFF) >>> 4, 16));
                actual.append(Character.forDigit(value & 0xF, 16));
            }
            return expected.contentEquals(actual);
        } catch (NoSuchAlgorithmException error) {
            throw new IOException("SHA-256 unavailable", error);
        }
    }
}
