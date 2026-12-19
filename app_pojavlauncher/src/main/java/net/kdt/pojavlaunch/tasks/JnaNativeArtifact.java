package net.kdt.pojavlaunch.tasks;

final class JnaNativeArtifact {
    private static final String MOJANG_JNA = "net.java.dev.jna:jna:5.19.1-mojang";
    static final String CENTRAL = "https://repo.maven.apache.org/maven2/";
    static final String JNA_5_19_1_SHA1 = "af25a9b1e286a62e2786388671c703b9a1f75a65";
    static final long JNA_5_19_1_SIZE = 525093;

    private JnaNativeArtifact() {}

    static boolean usesOfficialAndroidAar(String coordinate) {
        return MOJANG_JNA.equals(coordinate) || "net.java.dev.jna:jna:5.19.1".equals(coordinate);
    }

    static String androidPath(String coordinate, String originalAarPath) {
        if (usesOfficialAndroidAar(coordinate)) {
            return "net/java/dev/jna/jna/5.19.1/jna-5.19.1.aar";
        }
        return originalAarPath;
    }
}
