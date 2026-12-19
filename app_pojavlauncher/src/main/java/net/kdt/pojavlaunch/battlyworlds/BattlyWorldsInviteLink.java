package net.kdt.pojavlaunch.battlyworlds;

import java.util.Locale;
import java.util.regex.Pattern;

public final class BattlyWorldsInviteLink {
    // Keep the room code out of HTTP requests made by browsers and link previews.
    private static final String PREFIX = "https://battlylauncher.com/mobile/worlds/join#";
    private static final Pattern CODE = Pattern.compile("[A-Za-z0-9]{6}");

    private BattlyWorldsInviteLink() {}

    public static String create(String code) {
        if (code == null || !CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("Invalid Battly Worlds short code");
        }
        return PREFIX + code.toUpperCase(Locale.ROOT);
    }

    public static String parse(String link) {
        // Match the entire raw URL. Never decode an authority, query, or nested URL.
        if (link == null || link.length() != PREFIX.length() + 6 || !link.startsWith(PREFIX)) {
            return null;
        }
        String code = link.substring(PREFIX.length());
        return CODE.matcher(code).matches() ? code.toUpperCase(Locale.ROOT) : null;
    }
}
