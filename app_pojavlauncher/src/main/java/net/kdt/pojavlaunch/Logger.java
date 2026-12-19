package net.kdt.pojavlaunch;

import androidx.annotation.Keep;

import java.util.concurrent.CopyOnWriteArrayList;

/** Singleton class made to log on one file
 * The singleton part can be removed but will require more implementation from the end-dev
 */
@Keep
public class Logger {
    private static final CopyOnWriteArrayList<eventLogListener> logListeners = new CopyOnWriteArrayList<>();

    /** Print the text to the log file if not censored */
    public static native void appendToLog(String text);

    /** Reset the log file, effectively erasing any previous logs */
    public static native void begin(String logFilePath);

    /** Add a listener for the logfile, ask the native side for a listener if needed */
    public static synchronized void addLogListener(eventLogListener logListeners) {
        boolean wasEmpty = Logger.logListeners.isEmpty();
        Logger.logListeners.add(logListeners);
        if (wasEmpty) setLogListener(Logger::onEventLogged);
    }

    /** Remove a listener for the logfile, unset the native listener if no listeners left */
    public static synchronized void removeLogListener(eventLogListener logListener) {
        Logger.logListeners.remove(logListener);
        if (Logger.logListeners.isEmpty()){
            // Makes the JNI code be able to skip expensive logger callbacks
            // NOTE: was tested by rapidly smashing the log on/off button, no sync issues found :)
            setLogListener(null);
        }
    }

    private static void onEventLogged(String text) {
        dispatch(text, true);
    }

    @Keep
    private static void onLauncherLog(String text) {
        dispatch(text, false);
    }

    private static void dispatch(String text, boolean gameOutput) {
        for (eventLogListener logListener: Logger.logListeners) {
            if (!gameOutput && logListener instanceof RawLogListener) continue;
            String value = text;
            if (!(logListener instanceof RawLogListener) && value != null && value.endsWith("\n")) {
                value = value.substring(0, value.length() - 1);
            }
            logListener.onEventLogged(value);
        }
    }

    /** Receives stdout/stderr fragments with line endings preserved, without standalone launcher messages. */
    public interface RawLogListener extends eventLogListener {}

    /** Small listener for anything listening to the log
     *  Performs double duty as being the interface for java listeners and the native callback
     */
    @Keep
    public interface eventLogListener {
        void onEventLogged(String text);
    }

    /** Link a log listener to the logger */
    private static native void setLogListener(eventLogListener logListener);
}
