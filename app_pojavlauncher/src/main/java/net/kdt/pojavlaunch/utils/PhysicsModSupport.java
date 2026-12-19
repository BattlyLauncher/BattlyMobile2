package net.kdt.pojavlaunch.utils;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Enumeration;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Collects PhysX providers during the launcher's existing archive check. */
public final class PhysicsModSupport {
    private static final String LOADER = "de/fabmax/physxjni/Loader.class";
    private static final String LINUX = "de/fabmax/physxjni/linux/libPhysXJniBindings_64.so";
    private static final String JARJAR = "META-INF/jarjar/physx-jni-";
    private static final String CORE = JARJAR + "2.5.1.jar";
    private static final String NATIVES = JARJAR + "natives-linux-2.5.1.jar";
    private static final String CORE_SHA256 = "a221adcee2bac6c7125c8235f2fb25fabefacc036f1ef0e0cc7dd544be9c19a1";
    private static final String NATIVES_SHA256 = "5a486ebc5833c8e22149acec55352da90d35aacbecd6dfdff34cea0ec88cb294";
    private final File nativeDir;
    private final int sdk;
    private final long pageSize;
    private boolean adapter, desktop, ambiguous, knownConfig;
    private String binding;
    private File legacyMod;

    public PhysicsModSupport(File nativeDir, int sdk) {
        this(nativeDir, sdk, 4096);
    }

    public PhysicsModSupport(File nativeDir, int sdk, long pageSize) {
        this.nativeDir = nativeDir;
        this.sdk = sdk;
        this.pageSize = pageSize;
    }

    public void inspect(JarFile jar) {
        inspect(jar, true);
    }

    public void inspect(JarFile jar, boolean checkSettings) {
        if (jar.getEntry("ca/dnamobile/physicsdroid/PhysicsDroidBootstrap.class") != null
                || jar.getEntry("ca/dnamobile/physicsdroid/") != null
                || jar.getEntry("ca/dnamobile/physicsdroid/PhysicsDroid.class") != null) {
            adapter = true;
        }
        ZipEntry loader = jar.getEntry(LOADER);
        ZipEntry core = jar.getEntry(CORE);
        ZipEntry natives = jar.getEntry(NATIVES);
        boolean nested = core != null || natives != null;
        if (loader == null && !nested) return;
        if (desktop || jar.getEntry("net/diebuddies/physics/PhysicsMod.class") == null) {
            ambiguous = true;
            return;
        }
        String version;
        if (nested) {
            if (loader != null || core == null || natives == null || jar.getEntry(LINUX) != null
                    || !uniquePair(jar)) {
                ambiguous = true;
                return;
            }
            version = nestedBinding(jar, core, natives);
            if (version == null) {
                ambiguous = true;
                return;
            }
        } else {
            if (!isDesktopPhysX(jar)) {
                ambiguous = true;
                return;
            }
            version = bindingVersion(classDigest(jar, loader));
        }
        desktop = true;
        if (nativeDir == null || adapter || ambiguous) return;
        binding = version;
        if ("1.1.0".equals(binding)) legacyMod = new File(jar.getName());
        knownConfig = checkSettings && binding != null && PhysicsModPerformance.matchesConfig(jar);
    }

    private static boolean uniquePair(JarFile jar) {
        if (jar.size() > 16384) return false;
        int providers = 0;
        for (Enumeration<JarEntry> entries = jar.entries(); entries.hasMoreElements();) {
            String name = entries.nextElement().getName();
            if (!name.startsWith(JARJAR) || !name.endsWith(".jar")) continue;
            if (name.startsWith(JARJAR + "natives-") && !name.startsWith(JARJAR + "natives-linux")) continue;
            if (!CORE.equals(name) && !NATIVES.equals(name)) return false;
            providers++;
        }
        return providers == 2;
    }

    private static String nestedBinding(JarFile jar, ZipEntry core, ZipEntry natives) {
        // Forge 26.x ships these two archives unchanged. Pin before inflating any inner
        // entry, including entries ZipInputStream would implicitly drain while searching.
        try (ZipInputStream classes = verifiedArchive(jar, core, 1024 * 1024, CORE_SHA256)) {
            if (!find(classes, LOADER) || !"2.5.1".equals(bindingVersion(digest(classes, 65536, -1)))) {
                return null;
            }
        } catch (IOException e) {
            return null;
        }
        try (ZipInputStream linux = verifiedArchive(jar, natives, 4 * 1024 * 1024, NATIVES_SHA256)) {
            return find(linux, LINUX) && desktopElf(linux) ? "2.5.1" : null;
        } catch (IOException e) {
            return null;
        }
    }

    private static ZipInputStream verifiedArchive(JarFile jar, ZipEntry entry, int limit, String expected)
            throws IOException {
        if (entry.getSize() <= 0 || entry.getSize() > limit
                || entry.getCompressedSize() <= 0 || entry.getCompressedSize() > limit) {
            throw new IOException("Invalid PhysX JarJar size");
        }
        byte[] bytes = new byte[(int) entry.getSize()];
        try (DataInputStream input = new DataInputStream(jar.getInputStream(entry))) {
            input.readFully(bytes);
            if (input.read() != -1) throw new IOException("Overlong PhysX JarJar entry");
        }
        if (!expected.equals(digest(new ByteArrayInputStream(bytes), limit, bytes.length))) {
            throw new IOException("Unknown PhysX JarJar archive");
        }
        return new ZipInputStream(new ByteArrayInputStream(bytes));
    }

    private static boolean find(ZipInputStream zip, String path) throws IOException {
        for (int i = 0; i < 1024; i++) {
            ZipEntry entry = zip.getNextEntry();
            if (entry == null) break;
            if (path.equals(entry.getName())) return true;
        }
        return false;
    }

    static String classDigest(JarFile jar, ZipEntry entry) {
        if (entry == null || entry.getSize() <= 0 || entry.getSize() > 65536) return "";
        try (InputStream stream = jar.getInputStream(entry)) {
            return digest(stream, 65536, entry.getSize());
        } catch (IOException ignored) {
            return "";
        }
    }

    private static String digest(InputStream stream, int limit, long expectedSize) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] data = new byte[4096];
            int total = 0;
            for (int n; (n = stream.read(data)) != -1;) {
                total += n;
                if (total > limit) return "";
                digest.update(data, 0, n);
            }
            if (expectedSize >= 0 && total != expectedSize) return "";
            StringBuilder hash = new StringBuilder(64);
            for (byte b : digest.digest()) {
                hash.append(Character.forDigit((b & 255) >>> 4, 16));
                hash.append(Character.forDigit(b & 15, 16));
            }
            return hash.toString();
        } catch (NoSuchAlgorithmException ignored) {
            return "";
        }
    }

    static String bindingVersion(String sha256) {
        switch (sha256) {
            case "d3068b6b96d8f4e4571b63293d6d8468e4c6671ab4e8b3f4c2ec4b82419114e8":
                return "0.4.15";
            case "76689b8d43d0741db64496c922b59991a77191b6e1bcd3a8e74ea619be9047b9":
            case "131ba322e0fa0a1e9b31515bf5d8173ef2fd1293816138b1740dce72e0ccde62":
                return "1.0.0";
            case "93df89d8c6b49ae925535c7c31ca7385fc9e60e06886e14c67d11c6a6e4aa0eb":
            case "28b9872bdfabc4cd774d91560014aff9759a4e527e47b2ce25bd9c7ef96372d2":
                return "1.1.0";
            case "2687df6076934c979eab15ea76635a34c13ae2f8e7211bd4fc71833aa1fd05df":
                return "2.2.2";
            case "94e0d87826aa78f628de910bf616e35eb1081a7da6abb5efd543c03f14db430a":
            case "e18e692911a25f1162e2ffe96a8ed0dadd1994c177525fffb941782bb6166a9a":
                return "2.3.2";
            case "df57ee6db1d9309aa1d97b66dd7cd0ae62439277eb9eca9e71ee9c74bde84208":
            case "4e24a87bc513f435a8465386f10fc7a14c7335b5f2036da2dbf38d5e129ee3eb":
                return "2.5.1";
            default:
                return null;
        }
    }

    private static boolean isDesktopPhysX(JarFile jar) {
        ZipEntry so = jar.getEntry(LINUX);
        if (so == null) so = jar.getEntry("linux/libPhysXJniBindings_64.so");
        if (so == null) so = jar.getEntry("linux64/libPhysXJniBindings_64.so");
        if (so == null) return false;
        try (InputStream input = jar.getInputStream(so)) {
            return desktopElf(input);
        } catch (IOException ignored) {
            return false;
        }
    }

    private static boolean desktopElf(InputStream input) throws IOException {
        byte[] header = new byte[20];
        new DataInputStream(input).readFully(header);
        return header[0] == 0x7f && header[1] == 'E' && header[2] == 'L' && header[3] == 'F'
                && header[4] == 2 && header[5] == 1 && header[18] == 62 && header[19] == 0;
    }

    public File legacyModFile() {
        return library() == null ? null : legacyMod;
    }

    public File library() {
        if (adapter || ambiguous || binding == null || nativeDir == null || sdk < 24) return null;
        // Only the SDK 4 builds are linked for 16 KiB pages.
        if (pageSize != 4096 && pageSize != 16384) return null;
        boolean latest = "2.5.1".equals(binding);
        // 2.5.1 contains R_AARCH64_TLSDESC relocations, unsupported before Android 10.
        if (latest && (sdk < 29 || !new File(nativeDir, "libbattly_physx_scene_2_5_1.so").isFile())) return null;
        String nativeVersion = "2.2.2".equals(binding) ? "2.3.2" : binding;
        if ("1.0.0".equals(binding)) nativeVersion = "1.1.0";
        File file = new File(nativeDir, "libbattly_physx_" + nativeVersion.replace('.', '_') + ".so");
        return file.isFile() ? file : null;
    }

    public String binding() { return binding; }

    public boolean hasKnownConfig() { return knownConfig; }

    public boolean needsAdapter() {
        return desktop && !adapter && !ambiguous && library() == null;
    }
}
