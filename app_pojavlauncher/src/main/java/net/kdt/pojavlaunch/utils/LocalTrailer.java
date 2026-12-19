package net.kdt.pojavlaunch.utils;

import android.app.Activity;
import android.os.SystemClock;
import android.widget.VideoView;

import net.kdt.pojavlaunch.PojavApplication;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

final class LocalTrailer {
    private static final long MAX_BYTES = 32 * 1024 * 1024;
    private volatile boolean closed;
    private File playingFile;

    void start(Activity activity, VideoView video, String address, Runnable onUnavailable) {
        PojavApplication.sExecutorService.execute(() -> {
            File downloaded = null;
            try {
                if (!closed) downloaded = download(activity.getCacheDir(), address);
            } catch (IOException error) {
                android.util.Log.w("BattlyTrailer", "Trailer download failed", error);
            }
            File result = downloaded;
            activity.runOnUiThread(() -> {
                if (closed || activity.isFinishing() || activity.isDestroyed()) {
                    if (result != null) result.delete();
                    return;
                }
                if (result == null) {
                    onUnavailable.run();
                    return;
                }
                playingFile = result;
                video.setVideoPath(result.getAbsolutePath());
            });
        });
    }

    void close() {
        closed = true;
        if (playingFile != null) {
            playingFile.delete();
            playingFile = null;
        }
    }

    private File download(File cache, String address) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(5_000);
        connection.setReadTimeout(5_000);
        File file = null;
        boolean complete = false;
        long start = SystemClock.elapsedRealtime();
        try {
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK
                    || connection.getContentLength() > MAX_BYTES) return null;
            file = File.createTempFile("battly-trailer-", ".mp4", cache);
            long total = 0;
            try (InputStream input = connection.getInputStream();
                 FileOutputStream output = new FileOutputStream(file)) {
                byte[] buffer = new byte[32 * 1024];
                int count;
                while (!closed && (count = input.read(buffer)) != -1) {
                    total += count;
                    if (total > MAX_BYTES || SystemClock.elapsedRealtime() - start > 20_000) return null;
                    output.write(buffer, 0, count);
                }
            }
            complete = !closed && total > 0;
            return complete ? file : null;
        } finally {
            connection.disconnect();
            if (!complete && file != null) file.delete();
        }
    }
}
