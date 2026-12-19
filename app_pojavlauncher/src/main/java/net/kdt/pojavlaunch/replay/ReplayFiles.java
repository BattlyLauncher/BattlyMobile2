package net.kdt.pojavlaunch.replay;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;

import androidx.annotation.RequiresApi;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

final class ReplayFiles {
    private ReplayFiles() {}

    static String save(Context app, ReplayEncoder.Clip clip) throws IOException {
        String name = "Battly-" + System.currentTimeMillis() + ".mp4";
        if (Build.VERSION.SDK_INT >= 29) {
            publishLocal(app.getContentResolver(), name, clip);
            return "Movies/Battly/" + name;
        }
        File base = app.getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        if (base == null) throw new IOException("No movie folder");
        File file = new File(base, name);
        boolean saved = false;
        try {
            mux(new MediaMuxer(file.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4), clip);
            saved = true;
            return file.getAbsolutePath();
        } finally {
            if (!saved) file.delete();
        }
    }

    @RequiresApi(29)
    private static void publishLocal(ContentResolver resolver, String name, ReplayEncoder.Clip clip)
            throws IOException {
        ContentValues meta = new ContentValues();
        meta.put(MediaStore.Video.Media.DISPLAY_NAME, name);
        meta.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        meta.put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Battly");
        meta.put(MediaStore.Video.Media.IS_PENDING, 1);
        Uri uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, meta);
        if (uri == null) throw new IOException("No movie destination");
        boolean done = false;
        try {
            try (ParcelFileDescriptor file = resolver.openFileDescriptor(uri, "rw")) {
                if (file == null) throw new IOException("Movie not writable");
                mux(new MediaMuxer(file.getFileDescriptor(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4), clip);
            }
            meta.clear();
            meta.put(MediaStore.Video.Media.IS_PENDING, 0);
            if (resolver.update(uri, meta, null, null) < 1) throw new IOException("Cannot finish movie");
            done = true;
        } finally {
            if (!done) resolver.delete(uri, null, null);
        }
    }

    static void mux(MediaMuxer muxer, ReplayEncoder.Clip clip) throws IOException {
        try {
            int track = muxer.addTrack(clip.format);
            muxer.start();
            long first = clip.frames.get(0).time;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            int max = 0;
            for (ClipWindow.Sample frame : clip.frames) if (frame.segment != null) max = Math.max(max, frame.length);
            ByteBuffer scratch = max == 0 ? null : ByteBuffer.allocateDirect(max);
            for (ClipWindow.Sample frame : clip.frames) {
                info.set(0, frame.length, frame.time - first,
                        frame.key ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0);
                if (frame.segment != null) frame.segment.read(scratch, frame.offset, frame.length);
                muxer.writeSampleData(track, frame.segment != null ? scratch : ByteBuffer.wrap(frame.data), info);
            }
            muxer.stop();
        } finally {
            muxer.release();
        }
    }
}
