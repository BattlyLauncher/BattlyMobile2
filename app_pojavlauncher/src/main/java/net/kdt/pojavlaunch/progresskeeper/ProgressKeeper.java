package net.kdt.pojavlaunch.progresskeeper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;

public class ProgressKeeper {
    private static final HashMap<String, List<ProgressListener>> sProgressListeners = new HashMap<>();
    private static final LinkedHashMap<String, ProgressState> sProgressStates = new LinkedHashMap<>();
    // Concurrent downloads share one installation record for the foreground service.
    private static final LinkedHashMap<DownloaderProgressWrapper, ProgressState> sBatches = new LinkedHashMap<>();
    private static final List<TaskCountListener> sTaskCountListeners = new ArrayList<>();

    public static void submitProgress(String key, int progress, int resid, Object... args) {
        publish(key, progress, resid, args, null);
    }

    public static void submitTransfer(String key, TransferProgress sample, int resid, Object... args) {
        if (sample == null) return;
        publish(key, sample.percent(), resid, args, sample);
    }

    static synchronized void reportBatch(DownloaderProgressWrapper source, ProgressState state) {
        sBatches.put(source, state);
        publish(state.key, state.progress, state.resid, state.varArg, state.transfer);
    }

    static synchronized void endBatch(DownloaderProgressWrapper source) {
        ProgressState finished = sBatches.remove(source);
        if (finished != null) refreshVisibility(finished.key);
    }

    public static synchronized void publish(String key, int progress, int resid, Object[] args, TransferProgress sample) {
        boolean ended = resid == -1 && progress == -1;
        boolean started = !sProgressStates.containsKey(key);
        if (ended) {
            for (ProgressState batch : sBatches.values()) {
                if (key.equals(batch.key)) {
                    publish(key, batch.progress, batch.resid, batch.varArg, batch.transfer);
                    return;
                }
            }
            if (sProgressStates.remove(key) == null) return;
        } else {
            sProgressStates.put(key, new ProgressState(key, progress, resid, args, sample));
        }
        if (started || ended) updateTaskCount();
        List<ProgressListener> listeners = sProgressListeners.get(key);
        if (listeners == null) return;
        for (ProgressListener listener : new ArrayList<>(listeners)) {
            if (ended) listener.onProgressEnded();
            else {
                if (started) listener.onProgressStarted();
                listener.onProgressUpdated(progress, resid, args);
            }
        }
    }

    public static synchronized ProgressState current(String key) {
        return sProgressStates.get(key);
    }

    public static synchronized void refreshVisibility(String key) {
        List<ProgressListener> listeners = sProgressListeners.get(key);
        if (listeners != null) {
            for (ProgressListener listener : new ArrayList<>(listeners)) listener.onVisibilityChanged();
        }
    }

    public static synchronized List<ProgressState> snapshot() {
        List<ProgressState> rows = new ArrayList<>();
        for (ProgressState state : sProgressStates.values()) {
            int before = rows.size();
            for (ProgressState batch : sBatches.values()) {
                if (state.key.equals(batch.key)) rows.add(batch);
            }
            if (rows.size() == before) rows.add(state);
        }
        return rows;
    }

    private static synchronized void updateTaskCount() {
        int count = sProgressStates.size();
        for(TaskCountListener listener : new ArrayList<>(sTaskCountListeners)) {
            listener.onUpdateTaskCount(count);
        }
    }

    public static synchronized void addListener(String progressRecord, ProgressListener listener) {
        ProgressState state = sProgressStates.get(progressRecord);
        if(state != null && (state.resid != -1 || state.progress != -1)) {
            listener.onProgressStarted();
            listener.onProgressUpdated(state.progress, state.resid, state.varArg);
        }else{
            listener.onProgressEnded();
        }
        List<ProgressListener> listenerWeakReferenceList = sProgressListeners.get(progressRecord);
        if(listenerWeakReferenceList == null) sProgressListeners.put(progressRecord, (listenerWeakReferenceList = new ArrayList<>()));
        listenerWeakReferenceList.add(listener);
    }

    public static synchronized void removeListener(String progressRecord, ProgressListener listener) {
        List<ProgressListener> listenerWeakReferenceList = sProgressListeners.get(progressRecord);
        if(listenerWeakReferenceList != null) listenerWeakReferenceList.remove(listener);
    }

    public static synchronized void addTaskCountListener(TaskCountListener listener) {
        listener.onUpdateTaskCount(sProgressStates.size());
        if(!sTaskCountListeners.contains(listener)) sTaskCountListeners.add(listener);
    }
    public static synchronized void addTaskCountListener(TaskCountListener listener, boolean runUpdate) {
        if(runUpdate) listener.onUpdateTaskCount(sProgressStates.size());
        if(!sTaskCountListeners.contains(listener)) sTaskCountListeners.add(listener);
    }
    public static synchronized void removeTaskCountListener(TaskCountListener listener) {
        sTaskCountListeners.remove(listener);
    }

    /**
     * Waits until all tasks are done and runs the runnable, or if there were no pending process remaining
     * The runnable runs from the thread that updated the task count last, and it might be the UI thread,
     * so don't put long running processes in it
     * @param runnable the runnable to run when no tasks are remaining
     */
    public static void waitUntilDone(final Runnable runnable) {
        // If we do it the other way the listener would be removed before it was added, which will cause a listener object leak
        if(getTaskCount() == 0) {
            runnable.run();
            return;
        }
        TaskCountListener listener = new TaskCountListener() {
            @Override
            public void onUpdateTaskCount(int taskCount) {
                if(taskCount == 0) {
                    runnable.run();
                    removeTaskCountListener(this);
                }
            }
        };
        addTaskCountListener(listener);
    }

    public static synchronized int getTaskCount() {
        return sProgressStates.size();
    }

    public static boolean hasOngoingTasks() {
        return getTaskCount() > 0;
    }
}
