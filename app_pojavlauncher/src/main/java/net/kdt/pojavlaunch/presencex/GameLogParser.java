package net.kdt.pojavlaunch.presencex;

import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only standard logger messages, never chat or arbitrary paths. */
public final class GameLogParser {
    private static final Pattern SERVER = Pattern.compile("^Connecting to ([^\\s,]{1,253}), ([0-9]{1,5})$");
    private static final Pattern WORLD = Pattern.compile("^Preparing start region for (?:level|dimension) (.{1,128})$");
    private static final Pattern NAMED_WORLD = Pattern.compile("^Preparing level \"([^\"\\r\\n\\p{Cntrl}]{1,128})\"$");
    private static final Pattern INTEGRATED = Pattern.compile("^Starting integrated minecraft server(?: version [^\\s]+)?$",
            Pattern.CASE_INSENSITIVE);
    private static final int MAX_LINE = 2048;
    public static final class Event {
        public final String phase, kind, location;
        final boolean startupOnly;
        Event(String phase, String kind, String location) {
            this(phase, kind, location, false);
        }
        Event(String phase, String kind, String location, boolean startupOnly) {
            this.phase = phase; this.kind = kind; this.location = location;
            this.startupOnly = startupOnly;
        }
    }
    public static Event parse(String line) {
        if (line == null || line.length() > MAX_LINE || !line.startsWith("[")) return null;
        int threadStart = line.indexOf("] [");
        if (threadStart < 0) return null;
        int threadEnd = line.indexOf(']', threadStart + 3);
        if (threadEnd < 0) return null;
        int suffix = threadEnd;
        // Forge and NeoForge can include the logger name after the thread/level.
        if (line.startsWith(" [", threadEnd + 1)) suffix = line.indexOf(']', threadEnd + 3);
        if (suffix < 0 || !line.startsWith("]: ", suffix)) return null;
        int levelStart = line.lastIndexOf('/', threadEnd);
        if (levelStart < threadStart + 3) return null;
        String thread = line.substring(threadStart + 3, levelStart);
        String level = line.substring(levelStart + 1, threadEnd);
        if (!"INFO".equals(level) && !"WARN".equals(level) && !"ERROR".equals(level)) return null;
        String message = line.substring(suffix + 3).trim();
        boolean client = "Render thread".equals(thread) || "Client thread".equals(thread);
        if (client || thread.startsWith("Server Connector #")) {
            if (message.startsWith("Connecting to ")) {
                Matcher server = SERVER.matcher(message);
                if (!server.matches()) return null;
                int port = Integer.parseInt(server.group(2));
                String host = server.group(1);
                if (host.indexOf(':') >= 0 && !host.startsWith("[")) host = "[" + host + "]";
                return port > 0 && port <= 65535 ? new Event("playing", "server", host + ":" + port) : null;
            }
            if (message.equals("Disconnected from server") || message.startsWith("Lost connection: ")
                    || message.startsWith("Couldn't connect to server")) return new Event("menu", null, null);
        }
        if ("Server thread".equals(thread)) {
            if (message.equals("Stopping server")) return new Event("menu", null, null);
            if (INTEGRATED.matcher(message).matches() || WORLD.matcher(message).matches()) {
                return new Event("playing", "world", null);
            }
            Matcher namedWorld = NAMED_WORLD.matcher(message);
            if (namedWorld.matches()) return new Event("playing", "world", namedWorld.group(1));
        }
        if (message.startsWith("OpenAL initialized") || message.equals("Sound engine started"))
            return new Event("menu", null, null, true);
        return null;
    }

    static final class Stream {
        private final StringBuilder line = new StringBuilder();
        private boolean tooLong;

        synchronized void accept(String text, Consumer<Event> listener) {
            if (text == null) return;
            for (int i = 0; i < text.length(); i++) {
                char ch = text.charAt(i);
                if (ch == '\n') {
                    Event event = tooLong ? null : parse(line.toString());
                    line.setLength(0);
                    tooLong = false;
                    if (event != null) listener.accept(event);
                } else if (line.length() < MAX_LINE) {
                    line.append(ch);
                } else {
                    tooLong = true;
                }
            }
        }
    }
    private GameLogParser() {}
}
