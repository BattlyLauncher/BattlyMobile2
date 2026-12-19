package net.kdt.pojavlaunch.presencex;

/** Pure protocol policy shared by the sender and its unit tests. */
public final class PresenceRules {
    public static boolean mayPublishLauncher(boolean foreground, boolean returningFromGame) {
        return foreground && !returningFromGame;
    }
    public static String loader(String explicit, String version) {
        String value = explicit != null && !explicit.trim().isEmpty() ? explicit : version;
        String lower = value == null ? "" : value.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("neoforge")) return "NeoForge";
        if (lower.contains("forge")) return "Forge";
        if (lower.contains("fabric")) return "Fabric";
        if (lower.contains("quilt")) return "Quilt";
        if (lower.contains("optifine")) return "OptiFine";
        if (lower.contains("battly client")) return "Battly Client";
        return explicit == null || explicit.trim().isEmpty() ? "Vanilla" : explicit.trim().substring(0, Math.min(128, explicit.trim().length()));
    }
    public static boolean mayTakeOver(boolean game, boolean sameSession, String owner, long lease, long now) {
        return game || sameSession || !"game".equals(owner) || lease <= now || lease - now >= 60000;
    }
    public static boolean mayShare(String kind, String location, boolean worlds, boolean servers) {
        return location != null && !location.isEmpty()
                && (("world".equals(kind) && worlds) || ("server".equals(kind) && servers));
    }
    public static String targetPackage(boolean debug) {
        return debug ? "com.tecnobros.tecnorpc.debug" : "com.tecnobros.tecnorpc";
    }
    private PresenceRules() {}
}
