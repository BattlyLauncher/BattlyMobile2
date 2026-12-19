package net.kdt.pojavlaunch.utils;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** One Minecraft-written Quick Play log per account, installation and exact client. */
final class QuickPlayState {
    final File log, enabled, game;
    final String version;

    QuickPlayState(File root, String account, String profile, File game, String client, String version)
            throws IOException {
        this.game = game.getCanonicalFile();
        this.version = version;
        String scope = key(account, profile, this.game.getPath(), client, version);
        log = new File(root, scope + ".json");
        enabled = new File(root, scope + ".enabled");
    }

    static String key(String... parts) {
        StringBuilder text = new StringBuilder();
        for (String part : parts) text.append(part.length()).append(':').append(part);
        return UUID.nameUUIDFromBytes(text.toString().getBytes(StandardCharsets.UTF_8)).toString();
    }

    static boolean supports(String version, Object[] args) {
        if (version == null || !version.matches("(?:1\\.[2-9][0-9]|2[6-9]\\.\\d+)(?:\\.\\d+)?")
                || args == null) return false;
        for (String name : Arrays.asList("quickPlayPath", "quickPlaySingleplayer", "quickPlayMultiplayer")) {
            List<String> pair = Arrays.asList("--" + name, "$" + "{" + name + "}");
            boolean present = false;
            for (Object arg : args) {
                if (arg instanceof Map && pair.equals(((Map<?, ?>) arg).get("value"))) present = true;
            }
            if (!present) return false;
        }
        return true;
    }

    static boolean conflicts(List<String> args) {
        for (String arg : args) {
            if (arg == null) continue;
            String flag = arg.toLowerCase(Locale.ROOT).split("=", 2)[0];
            if (flag.startsWith("--quickplay") || flag.equals("--server")
                    || flag.equals("--port") || flag.equals("--demo")) return true;
        }
        return false;
    }

    static final class Target {
        final boolean server;
        final String id;

        Target(boolean server, String id) {
            this.server = server;
            this.id = id;
        }
    }

    String ticket(Target target) {
        return key(log.getName(), Boolean.toString(target.server), target.id);
    }

    void append(List<String> args, Target confirmed) {
        if (!enabled.isFile() || conflicts(args)) return;
        args.add("--quickPlayPath");
        args.add(log.getAbsolutePath());
        if (confirmed != null) {
            args.add(confirmed.server ? "--quickPlayMultiplayer" : "--quickPlaySingleplayer");
            args.add(confirmed.id);
        }
    }

    interface WorldVersion {
        String read(File directory);
    }

    Target read(boolean online, WorldVersion worldVersion) {
        if (!enabled.isFile() || !log.isFile() || log.length() > 32768) return null;
        try (InputStreamReader input = new InputStreamReader(new FileInputStream(log), StandardCharsets.UTF_8)) {
            JsonArray entries = JsonParser.parseReader(input).getAsJsonArray();
            if (entries.size() != 1) return null;
            JsonObject entry = entries.get(0).getAsJsonObject();
            JsonElement raw = entry.get("id");
            if (raw == null || !raw.isJsonPrimitive() || !raw.getAsJsonPrimitive().isString()) return null;
            String id = raw.getAsString();
            String type = entry.get("type").getAsString();
            if (id.isEmpty() || id.length() > 259 || id.startsWith("-") || !id.trim().equals(id)
                    || id.matches("(?s).*[\\p{Cc}\\p{Cf}/\\\\].*")) return null;
            if ("multiplayer".equals(type)) {
                return online && publicAddress(id) ? new Target(true, id) : null;
            }
            if (!"singleplayer".equals(type) || id.equals(".") || id.equals("..") || id.contains(":")) return null;
            File world = new File(new File(game, "saves"), id);
            File level = new File(world, "level.dat");
            if (!level.equals(level.getCanonicalFile()) || !level.isFile() || level.length() == 0
                    || !version.equals(worldVersion.read(world))) return null;
            return new Target(false, id);
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    // Exclude LAN, loopback and virtual rooms without performing a DNS lookup.
    private static boolean publicAddress(String address) {
        String[] parts = address.toLowerCase(Locale.ROOT).split(":", -1);
        if (parts.length > 2 || parts.length == 2 && (!parts[1].matches("[1-9][0-9]{0,4}")
                || Integer.parseInt(parts[1]) > 65535)) return false;
        String host = parts[0];
        if (host.length() > 253 || host.endsWith(".local") || host.endsWith(".localhost")
                || host.endsWith(".lan") || host.endsWith(".internal")) return false;
        if (host.matches("(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}")) return true;
        String[] octets = host.split("\\.", -1);
        if (octets.length != 4) return false;
        for (String octet : octets) {
            if (!octet.matches("0|[1-9][0-9]{0,2}") || Integer.parseInt(octet) > 255) return false;
        }
        int a = Integer.parseInt(octets[0]), b = Integer.parseInt(octets[1]);
        return a > 0 && a < 224 && a != 10 && a != 127 && !(a == 169 && b == 254)
                && !(a == 172 && b >= 16 && b <= 31) && !(a == 192 && b == 168)
                && !(a == 100 && b >= 64 && b <= 127) && !(a == 198 && (b == 18 || b == 19));
    }
}
