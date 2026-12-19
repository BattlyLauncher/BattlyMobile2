package net.kdt.pojavlaunch.modloaders.modpacks.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.kdt.pojavlaunch.utils.DownloadUtils;

import java.io.IOException;
import java.net.URI;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Repair stale mrpack links only with the exact file from the same Modrinth project. */
final class ModrinthFileLookup {
    private static final Pattern FILE = Pattern.compile("/data/([a-zA-Z0-9]+)/versions/[a-zA-Z0-9]+/([^/]+)");

    private ModrinthFileLookup() {}

    static Matcher cdnFile(String url) {
        try {
            URI uri = URI.create(url);
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || !"cdn.modrinth.com".equalsIgnoreCase(uri.getRawAuthority())) return null;
            Matcher match = FILE.matcher(uri.getPath());
            return match.matches() ? match : null;
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    static String resolve(String project, String sha1, String sha512, long size) {
        try {
            String response = DownloadUtils.downloadString("https://api.modrinth.com/v2/version_file/"
                    + sha1.toLowerCase(Locale.ROOT) + "?algorithm=sha1");
            return exactFile(JsonParser.parseString(response).getAsJsonObject(), project, sha1, sha512, size);
        } catch (IOException | RuntimeException unavailable) {
            // The manifest URLs still work for renamed files and when the API is offline.
            return null;
        }
    }

    static String exactFile(JsonObject version, String project, String sha1, String sha512, long size) {
        if (!project.equals(version.get("project_id").getAsString())) return null;
        for (JsonElement element : version.getAsJsonArray("files")) {
            JsonObject file = element.getAsJsonObject();
            JsonObject hashes = file.getAsJsonObject("hashes");
            if (!sha1.equalsIgnoreCase(hashes.get("sha1").getAsString())) continue;
            if (sha512 != null && !sha512.equalsIgnoreCase(hashes.get("sha512").getAsString())) continue;
            if (size > 1 && file.get("size").getAsLong() != size) continue;
            String url = file.get("url").getAsString();
            Matcher match = cdnFile(url);
            if (match != null && project.equals(match.group(1))) return url;
        }
        return null;
    }
}
