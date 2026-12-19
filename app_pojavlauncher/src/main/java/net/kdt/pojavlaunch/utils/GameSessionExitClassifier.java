package net.kdt.pojavlaunch.utils;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class GameSessionExitClassifier {
    private static final Pattern EXIT_CODE = Pattern.compile("java\\s+exit\\s+code:\\s*(-?\\d+)", Pattern.CASE_INSENSITIVE);

    private GameSessionExitClassifier() {
    }

    public static boolean endedUnexpectedly(int reportedExitCode, String details, String log) {
        if (details != null && !details.trim().isEmpty()) return true;
        if (reportedExitCode == 0) return false;
        if (log == null || log.trim().isEmpty()) return true;
        return endedUnexpectedly(log);
    }

    public static boolean endedUnexpectedly(String log) {
        if (log == null || log.trim().isEmpty()) return false;
        String lower = log.toLowerCase(Locale.ROOT);
        boolean fatal = lower.contains("game crashed!")
                || lower.contains("a fatal error has been detected by the java runtime environment")
                || lower.contains("fatal error in native method: processing of -javaagent failed")
                || lower.contains("---- minecraft crash report ----")
                || lower.contains("exception in thread \"main\"")
                || lower.contains("unable to launch")
                || lower.contains("fatal exception")
                || lower.contains("error during pre-loading phase")
                || lower.contains("modloadingexception")
                || lower.contains("needs language provider javafml");
        if (fatal) return true;

        // Optional native features (for example the Forge narrator) can fail to load and
        // still let Minecraft run and shut down normally. A clean shutdown therefore wins
        // over recoverable native-link errors, but never over the fatal markers above.
        if (lower.contains("stopping!")
                || lower.contains("shutting down")
                || lower.contains("fastquit. exiting")
                || lower.contains("eglbridge: terminating")) {
            return false;
        }
        if (lower.contains("unsatisfiedlinkerror")) return true;

        Integer exitCode = lastExitCode(log);
        return exitCode != null && exitCode != 0;
    }

    static Integer lastExitCode(String log) {
        Matcher matcher = EXIT_CODE.matcher(log);
        Integer result = null;
        while (matcher.find()) {
            try {
                result = Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException ignored) {
            }
        }
        return result;
    }
}
